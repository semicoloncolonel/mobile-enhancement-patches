"""Tests for launch_check.py: a framework restart is not blamed on the app.

Run from the repository root: python3 -m unittest discover -s .github/scripts -p 'test_*.py'
"""

import contextlib
import io
import json
import re
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

import launch_check

PACKAGE = "com.example.app"
CRASH_LOG = f"""--------- beginning of crash
E AndroidRuntime: FATAL EXCEPTION: main
E AndroidRuntime: Process: {PACKAGE}, PID: 4242
E AndroidRuntime: java.lang.IllegalStateException: boom
"""
SOLOADER_LOG = CRASH_LOG.replace(
    "java.lang.IllegalStateException: boom",
    "com.facebook.soloader.SoLoaderDSONotFoundError: couldn't find DSO to load: libreactnative.so")


class VerdictTest(unittest.TestCase):
    def test_running_app_opened(self):
        self.assertEqual(launch_check.verdict(PACKAGE, 20, "4242", "", False),
                         "opened and was still running after 20 seconds")

    def test_gone_app_closed(self):
        self.assertTrue(launch_check.verdict(PACKAGE, 20, "", "", False).startswith("closed"))

    def test_crash_in_log(self):
        result = launch_check.verdict(PACKAGE, 20, "", CRASH_LOG, False)
        self.assertTrue(result.startswith("crashed on launch"))
        self.assertIn("IllegalStateException", result)

    def test_crash_of_another_app_is_ignored(self):
        log = CRASH_LOG.replace(PACKAGE, "com.android.systemui")
        self.assertEqual(launch_check.verdict(PACKAGE, 20, "4242", log, False),
                         "opened and was still running after 20 seconds")

    def test_restart_wins_over_closed_and_crashed(self):
        self.assertEqual(launch_check.verdict(PACKAGE, 20, "", "", True), launch_check.RESTARTED)
        self.assertEqual(launch_check.verdict(PACKAGE, 20, "", CRASH_LOG, True), launch_check.RESTARTED)

    def test_restart_is_not_a_failure(self):
        # main() treats these prefixes as a failure that needs a manual check.
        self.assertFalse(launch_check.RESTARTED.startswith(("crashed", "closed", "did not install")))

    def test_soloader_crash_under_translation_is_not_tested(self):
        self.assertEqual(launch_check.verdict(PACKAGE, 20, "", SOLOADER_LOG, False, translated=True),
                         launch_check.TRANSLATED)
        self.assertFalse(launch_check.TRANSLATED.startswith(("crashed", "closed", "did not install")))

    def test_soloader_crash_with_native_code_is_a_crash(self):
        result = launch_check.verdict(PACKAGE, 20, "", SOLOADER_LOG, False, translated=False)
        self.assertTrue(result.startswith("crashed on launch"))

    def test_other_crash_under_translation_is_a_crash(self):
        result = launch_check.verdict(PACKAGE, 20, "", CRASH_LOG, False, translated=True)
        self.assertTrue(result.startswith("crashed on launch"))


class NativeAbisTest(unittest.TestCase):
    def abis(self, names):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp, "app.apk")
            with zipfile.ZipFile(apk, "w") as z:
                for name in names:
                    z.writestr(name, b"")
            return launch_check.native_abis(apk)

    def test_reads_lib_folders(self):
        self.assertEqual(self.abis(["classes.dex", "lib/arm64-v8a/libreactnative.so",
                                    "lib/arm64-v8a/libfbjni.so", "lib/x86_64/libfoo.so"]),
                         {"arm64-v8a", "x86_64"})

    def test_no_native_code(self):
        self.assertEqual(self.abis(["classes.dex", "assets/lib/arm64-v8a/x.so", "lib/arm64-v8a/readme.txt"]),
                         set())


class RestartedSinceTest(unittest.TestCase):
    def check(self, before, now):
        with mock.patch.object(launch_check, "framework", return_value=now):
            return launch_check.restarted_since(before)

    def test_same_framework(self):
        self.assertFalse(self.check(("3", "100"), ("3", "100")))

    def test_new_process(self):
        self.assertTrue(self.check(("3", "100"), ("4", "200")))

    def test_new_start_count_alone(self):
        self.assertTrue(self.check(("3", "100"), ("4", "100")))

    def test_down_before_and_after(self):
        # Run 45493658715: Peacock's install failed while system_server was down,
        # and both reads came back empty.
        self.assertTrue(self.check(("3", ""), ("3", "")))

    def test_down_now(self):
        self.assertTrue(self.check(("3", "100"), ("3", "")))


class StableSystemTest(unittest.TestCase):
    def run_with(self, pids, settle=10, timeout=60):
        clock = [0.0]
        pid_iter = iter(pids)
        last = [pids[0]]

        def pid():
            last[0] = next(pid_iter, last[0])
            return last[0]

        def sleep(seconds):
            clock[0] += seconds

        package_service = mock.Mock(stdout="package:/system/framework/framework-res.apk")
        with mock.patch.object(launch_check, "system_server", pid), \
                mock.patch.object(launch_check, "adb", return_value=package_service), \
                mock.patch.object(launch_check.time, "time", lambda: clock[0]), \
                mock.patch.object(launch_check.time, "sleep", sleep):
            return launch_check.wait_for_stable_system(settle=settle, timeout=timeout)

    def test_steady_pid_is_stable(self):
        self.assertTrue(self.run_with(["100"]))

    def test_restart_loop_never_settles(self):
        # A new system_server every 5 seconds, as on the Android 17 image.
        self.assertFalse(self.run_with([str(n) for n in range(100, 200)]))

    def test_settles_after_restarts_stop(self):
        self.assertTrue(self.run_with(["100", "", "101", "101"]))


OPENED = "opened and was still running after 20 seconds"
NO_CODE = "not tested: the app has no code for the emulator's processor"
CLOSED = "closed soon after launch, without a crash in the log"


def crashed(exception="java.lang.IllegalStateException", time="12-29 00:15:10.123  4242  4242"):
    return f"crashed on launch:\n\n```\n{time} E AndroidRuntime: {exception}: boom\n```"


class FakeGitHub:
    """Answers the gh and adb commands of launch_check.py for one open issue."""

    def __init__(self, title):
        self.title = title
        self.comments = []  # (login, body)
        self.labels = []
        self.readable = True
        self.sdk = "36"

    def run(self, cmd, input=None, **_):
        out, code = "", 0
        if cmd[:3] == ["gh", "issue", "list"]:
            out = json.dumps([{"number": 668, "title": self.title}])
        elif cmd[:3] == ["gh", "issue", "comment"]:
            self.comments.append(("github-actions[bot]", input))
        elif cmd[:3] == ["gh", "issue", "edit"]:
            self.labels.append(cmd[cmd.index("--add-label") + 1])
        elif cmd[:4] == ["gh", "api", "--method", "PATCH"]:
            index = int(cmd[4].rsplit("/", 1)[-1])
            self.comments[index] = (self.comments[index][0], json.loads(input)["body"])
        elif cmd[:2] == ["gh", "api"]:
            if self.readable:
                # The script asks for the ID and body of the bot's comments, one JSON object a line.
                login = re.search(r'login == "([^"]+)"', " ".join(cmd)).group(1)
                out = "\n".join(json.dumps({"id": n, "body": body})
                                for n, (author, body) in enumerate(self.comments) if author == login)
            else:
                code = 1
        elif cmd[:3] == ["adb", "shell", "getprop"]:
            out = {"ro.build.version.release": "16", "ro.build.version.sdk": self.sdk}.get(cmd[3], "")
        return mock.Mock(returncode=code, stdout=out, stderr="")


class RepeatedResultTest(unittest.TestCase):
    """Issue 668: Instabridge has no recorded certificate, so it is never bumped,
    and every run launched it again and posted the same result."""

    def setUp(self):
        self.github = FakeGitHub("App update: Instabridge 26.12.27")
        self.launches = 0

    def check(self, result=OPENED, version="26.12.27", patches=("Hide launcher ads",), code=b"dex", args=()):
        """Runs the launch check once, and returns launch.json."""
        self.github.title = f"App update: Instabridge {version}"

        def launch(*_):
            self.launches += 1
            return result

        with tempfile.TemporaryDirectory() as tmp:
            report = Path(tmp)
            (report / "patched").mkdir()
            with zipfile.ZipFile(report / "patched" / "app.apk", "w") as z:
                z.writestr("classes.dex", code)
            (report / "app-updates.json").write_text(json.dumps([{
                "package": PACKAGE, "name": "Instabridge", "latest": version, "patched_apk": "app.apk",
                "patches": {"applied": list(patches), "failed": []}}]))
            self.stdout = io.StringIO()
            with mock.patch.object(launch_check.subprocess, "run", self.github.run), \
                    mock.patch.object(launch_check, "launch", launch), \
                    mock.patch.object(launch_check, "wait_for_stable_system", return_value=True), \
                    mock.patch("sys.argv", ["launch_check.py", str(report), "--issues", *args]), \
                    contextlib.redirect_stdout(self.stdout), contextlib.redirect_stderr(io.StringIO()):
                launch_check.main()
            summary = report / "app-updates.md"
            self.summary = summary.read_text() if summary.exists() else ""
            written = report / "launch.json"
            return json.loads(written.read_text()) if written.exists() else None

    def posted(self):
        return len(self.github.comments)

    def test_same_result_is_posted_once(self):
        for _ in range(3):
            self.check(OPENED)
        self.assertEqual(self.posted(), 1)

    def test_not_tested_is_posted_once(self):
        for _ in range(3):
            self.check(NO_CODE)
        self.assertEqual(self.posted(), 1)

    def test_unchanged_app_is_not_launched_again(self):
        first = self.check(OPENED)
        again = self.check(OPENED)
        self.assertEqual(self.launches, 1)
        # auto_bump.py needs a result for the version, or it reports "no launch check".
        self.assertEqual(again, first)
        self.assertIn(OPENED, self.summary)

    def test_comments_from_before_the_marker_are_not_repeated(self):
        self.github.comments.append(("github-actions[bot]", "Launch check on an Android 16 emulator: the patched "
                                     f"Instabridge `26.12.27` {NO_CODE}\n"))
        self.check(NO_CODE)
        self.assertEqual(self.posted(), 1)
        # Such a comment does not say which build was tested, so the app is launched once more.
        self.check(NO_CODE)
        self.assertEqual((self.posted(), self.launches), (1, 1))

    def test_crash_after_a_pass_is_posted(self):
        self.check(OPENED)
        self.check(crashed(), code=b"new dex")
        self.assertEqual(self.posted(), 2)
        self.assertIn("crashed on launch", self.github.comments[-1][1])

    def test_pass_after_a_crash_is_posted(self):
        self.check(crashed())
        self.check(OPENED)
        self.assertEqual(self.posted(), 2)

    def test_going_back_to_an_earlier_result_is_posted(self):
        self.check(OPENED)
        self.check(CLOSED, code=b"b")
        self.check(OPENED, code=b"c")
        self.assertEqual(self.posted(), 3)

    def test_new_version_is_posted(self):
        self.check(OPENED, version="26.12.23.1")
        self.check(OPENED, version="26.12.27")
        self.assertEqual((self.posted(), self.launches), (2, 2))

    def test_changed_patches_are_posted(self):
        self.check(OPENED)
        self.check(OPENED, patches=["Block Instabridge analytics & tracking", "Hide launcher ads"], code=b"b")
        self.assertEqual(self.posted(), 2)
        self.assertIn("patches changed", self.github.comments[-1][1])

    def test_changed_code_is_launched_but_the_same_result_is_not_posted(self):
        self.check(OPENED)
        self.check(OPENED, code=b"fixed patch")
        self.assertEqual((self.posted(), self.launches), (1, 2))
        # The comment now records the new build, so the next run skips it.
        self.check(OPENED, code=b"fixed patch")
        self.assertEqual((self.posted(), self.launches), (1, 2))

    def test_new_emulator_image_is_launched(self):
        self.check(OPENED)
        self.github.sdk = "37"
        self.check(OPENED)
        self.assertEqual((self.posted(), self.launches), (1, 2))

    def test_failure_is_launched_again_and_keeps_its_label(self):
        # app_updates.py sets the label back to "status: ready to bump" on every run.
        self.check(crashed())
        self.check(crashed(time="12-29 10:02:55.450  5151  5151"))
        self.assertEqual((self.posted(), self.launches), (1, 2))
        self.assertEqual(self.github.labels, [launch_check.REVIEW_LABEL] * 2)

    def test_different_crash_is_posted(self):
        self.check(crashed())
        self.check(crashed("java.lang.NullPointerException"))
        self.assertEqual(self.posted(), 2)

    def test_emulator_restart_is_retried_and_does_not_hide_the_result(self):
        self.check(launch_check.RESTARTED)
        self.check(launch_check.RESTARTED)
        self.assertEqual((self.posted(), self.launches), (1, 2))
        self.check(OPENED)
        self.check(launch_check.RESTARTED, code=b"b")
        self.check(OPENED, code=b"c")
        self.assertEqual(self.posted(), 2)

    def test_comments_by_other_people_are_ignored(self):
        self.check(OPENED)
        login, body = self.github.comments.pop()
        self.github.comments.append(("someone", body))
        self.check(OPENED)
        self.assertEqual((self.posted(), self.launches), (2, 2))

    def test_unreadable_comments_do_not_hide_a_result(self):
        self.check(OPENED)
        self.github.readable = False
        self.check(crashed())
        self.assertEqual((self.posted(), self.launches), (2, 2))

    def test_pending_without_an_earlier_result(self):
        self.check(OPENED, args=["--pending", "36"])
        self.assertEqual(self.stdout.getvalue().strip(), "true")
        self.assertEqual((self.posted(), self.launches, self.summary), (0, 0, ""))

    def test_nothing_pending_when_unchanged(self):
        first = self.check(OPENED)
        again = self.check(OPENED, args=["--pending", "36"])
        self.assertEqual(self.stdout.getvalue().strip(), "false")
        self.assertEqual(again, first)
        self.assertIn(OPENED, self.summary)

    def test_pending_on_a_new_emulator_image(self):
        self.check(OPENED)
        self.check(OPENED, args=["--pending", "37"])
        self.assertEqual(self.stdout.getvalue().strip(), "true")


if __name__ == "__main__":
    unittest.main()
