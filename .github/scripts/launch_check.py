#!/usr/bin/env python3
"""Installs each fully patched app on an emulator and checks that it opens.

Runs after app_updates.py, inside the emulator job. For every patched APK
the daily check kept, it installs the app, opens it, waits, and reports
whether the app is still running or crashed (a "FATAL EXCEPTION" in the
log). With --issues it adds the result as a comment on the app's "App
update" issue.

An app that is not bumped, such as one without a recorded certificate, comes
back in every run. Its result is posted again only when the version, the
result, or the applied patches changed, and the app is not launched again
while the patched APK and the emulator are the same. The comments hold this
state: the script reads its own earlier ones.

This shows that the patched app starts. It cannot show that each patch
still does its job, because most apps need a sign-in or a real device for
that.

    python3 .github/scripts/launch_check.py app-updates --issues

With --pending and the API level of the emulator, it launches nothing and
prints whether any app needs a launch, so the workflow can leave the emulator
off.
"""

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import zipfile
from pathlib import Path

TITLE_PREFIX = "App update: "
ISSUE_LABEL = "type: app update"
REVIEW_LABEL = "status: needs review"
READY_LABEL = "status: ready to bump"


def adb(*args, timeout=120):
    return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)


# The emulator reports boot_completed a few seconds before the package service
# answers, and an install then fails with "Failure calling service package:
# Broken pipe" (run 43661824151). These errors mean "not ready yet", not a
# problem with the app.
NOT_READY = ("Broken pipe", "Can't find service: package", "device offline", "Is the system running?")


def wait_for_package_service(timeout=180):
    """Waits until the package service lists the framework package."""
    deadline = time.time() + timeout
    while time.time() < deadline:
        if "package:" in adb("shell", "pm", "path", "android").stdout:
            return True
        time.sleep(5)
    return False


def system_server():
    """The process ID of the Android framework, or "" while it is down."""
    return adb("shell", "pidof", "system_server").stdout.strip()


def framework():
    """Identifies one run of the Android framework: its start count and process ID."""
    starts = adb("shell", "getprop", "sys.system_server.start_count").stdout.strip()
    return starts, system_server()


def restarted_since(before):
    """Whether the framework was down at `before`, is down now, or restarted in between."""
    now = framework()
    return not before[1] or not now[1] or now != before


# The Android 17 image (api-level 37.0) restarted its framework every 15 to 30
# seconds, for as long as the job ran (run 45488152905). Every restart kills
# every app, so each app "closed soon after launch", and an install that landed
# mid-restart failed with "Can't find service: package". A restart during a
# launch says nothing about the app.
def wait_for_stable_system(settle=60, timeout=600):
    """Waits until system_server has kept one process ID for `settle` seconds."""
    deadline = time.time() + timeout
    pid, since = system_server(), time.time()
    while time.time() < deadline:
        if pid and time.time() - since >= settle and "package:" in adb("shell", "pm", "path", "android").stdout:
            return True
        time.sleep(5)
        now = system_server()
        if now != pid:
            pid, since = now, time.time()
    return False


def android_version():
    """The emulator's Android version, such as "15"."""
    return adb("shell", "getprop", "ro.build.version.release").stdout.strip() or "unknown"


def install(apk):
    """adb install, retried while the package service is not ready."""
    for attempt in range(4):
        result = adb("install", "-r", "-g", str(apk), timeout=600)
        output = result.stdout + result.stderr
        if result.returncode == 0 and "Success" in result.stdout:
            return result
        if attempt == 3 or not any(sign in output for sign in NOT_READY):
            return result
        wait_for_package_service()
        time.sleep(15)
    return result


RESTARTED = "not tested: the emulator's Android system restarted during the check"


def native_abis(apk):
    """The processor types the APK has native code for, such as {"arm64-v8a"}."""
    with zipfile.ZipFile(apk) as z:
        return {parts[1] for parts in (n.split("/") for n in z.namelist())
                if len(parts) == 3 and parts[0] == "lib" and parts[2].endswith(".so")}


def emulator_abis():
    """The processor types the emulator runs natively, without ARM translation."""
    primary = adb("shell", "getprop", "ro.product.cpu.abi").stdout.strip()
    return {"x86", "x86_64"} if primary.startswith("x86") else {primary}


# An x86_64 emulator runs an app with only ARM native code under ARM
# translation. Yahoo News 101.0.0 crashed there with "SoLoaderDSONotFoundError:
# couldn't find DSO to load: libreactnative.so" (run 46821291543, issue 288),
# and the same APK opened normally on an arm64 phone. SoLoader, the native
# library loader of React Native apps, does not find ARM libraries under
# translation, so that crash says nothing about the app.
TRANSLATED = "not tested: the app's native code is for another processor, and SoLoader cannot load it on the emulator"


def launch(apk, package, wait):
    before = framework()
    installed = install(apk)
    if installed.returncode != 0 or "Success" not in installed.stdout:
        if restarted_since(before):
            return RESTARTED
        reason = (installed.stdout + installed.stderr).strip().splitlines()[-1:] or ["unknown"]
        if "NO_MATCHING_ABIS" in reason[0]:
            return "not tested: the app has no code for the emulator's processor"
        return f"did not install ({reason[0]})"
    adb("logcat", "-c")
    adb("shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(wait)
    running = adb("shell", "pidof", package).stdout.strip()
    log = adb("logcat", "-d", "-b", "crash").stdout
    restarted = restarted_since(before)
    adb("uninstall", package)
    abis = native_abis(apk)
    translated = bool(abis) and not abis & emulator_abis()
    return verdict(package, wait, running, log, restarted, translated)


def verdict(package, wait, running, log, restarted, translated=False):
    """Reads one launch: the app's process, the crash log, whether Android
    restarted, and whether the app's native code runs under ARM translation."""
    if restarted:
        return RESTARTED
    if translated and "SoLoaderDSONotFoundError" in log and package in log:
        return TRANSLATED
    if "FATAL EXCEPTION" in log and package in log:
        lines = [l for l in log.splitlines() if "Exception" in l or "Error" in l][:6]
        return "crashed on launch:\n\n```\n" + "\n".join(lines) + "\n```"
    if not running:
        return "closed soon after launch, without a crash in the log"
    return f"opened and was still running after {wait} seconds"


FAILURES = ("crashed", "closed", "did not install")

# The account the workflow comments with. Anyone can comment on an issue, so
# only its comments count as earlier results.
BOT = "github-actions[bot]"
COMMENT = re.compile(r"Launch check on an Android \S+ emulator: the patched .+? `([^`]+)` (.+)", re.S)
MARKER = re.compile(r"\n*<!-- launch-check (\{.*?\}) -->\s*$")


def gh(*args, stdin=None):
    return subprocess.run(["gh", *args], input=stdin, capture_output=True, text=True)


def find_issue(name, version):
    """The number of the app's open update issue, or None."""
    title = f"{TITLE_PREFIX}{name} {version}"
    issues = json.loads(gh("issue", "list", "--label", ISSUE_LABEL, "--state", "open", "--search",
                           f'in:title "{title}"', "--json", "number,title").stdout or "[]")
    return next((i["number"] for i in issues if i["title"] == title), None)


def tested_state(record, apk, api_level):
    """What a launch result depends on, besides the version: the applied patches,
    the patched APK's content, and the emulator's API level. Patching the same
    APK with the same patches gives the same content, so the checksums in the
    APK's file list are enough to see a change."""
    patches = sorted((record.get("patches") or {}).get("applied") or [])
    with zipfile.ZipFile(apk) as z:
        entries = sorted((i.filename, i.CRC, i.file_size) for i in z.infolist())
    return {"patches": hashlib.sha256(json.dumps(patches).encode()).hexdigest()[:16],
            "build": hashlib.sha256(json.dumps(entries).encode()).hexdigest()[:16],
            "api": str(api_level)}


def outcome(result):
    """The part of a result that is the same when the same thing happens again.
    A crash log has times and process IDs, and an install error can end in
    different lines, so only the exception or the install error code counts."""
    if result.startswith("crashed"):
        exception = re.search(r"[\w.$]+(?:Exception|Error)\b", result)
        return f"crashed {exception.group(0) if exception else ''}"
    if result.startswith("did not install"):
        code = re.search(r"INSTALL_[A-Z_]+", result)
        return f"did not install {code.group(0) if code else ''}"
    return result.splitlines()[0]


def previous_result(number, version):
    """The newest result this script posted on the issue for the version, or None.
    Its state is empty when the comment is from before the state was recorded."""
    listing = gh("api", "--paginate", f"repos/{{owner}}/{{repo}}/issues/{number}/comments?per_page=100", "--jq",
                 f'.[] | select(.user.login == "{BOT}") | {{id, body}} | @json')
    if listing.returncode != 0:
        # The app is launched and the result posted. A repeated comment is
        # better than a crash nobody hears about.
        print(f"The comments on issue {number} could not be read.", file=sys.stderr, flush=True)
        return None
    newest = None
    for line in listing.stdout.splitlines():
        comment = json.loads(line)
        match = COMMENT.match(comment["body"])
        if match and match.group(1) == version:
            marker = MARKER.search(comment["body"])
            newest = {"id": comment["id"], "body": comment["body"],
                      "result": MARKER.sub("", match.group(2)).strip(),
                      "state": json.loads(marker.group(1)) if marker else {}}
    return newest


def carries_over(previous, state):
    """Whether the earlier result still holds, so the app is not launched again.
    A failure is tried again, since the emulator can be at fault."""
    return (previous is not None and previous["state"] == state
            and not previous["result"].startswith((*FAILURES, RESTARTED)))


def worth_posting(previous, result, state):
    """Whether the result says something the newest comment for the version does not."""
    if previous is None:
        return True
    if result == RESTARTED:
        return False
    return outcome(result) != outcome(previous["result"]) or patches_changed(previous, state)


def patches_changed(previous, state):
    return bool(previous and previous["state"]) and previous["state"]["patches"] != state["patches"]


def with_state(text, state):
    return f"{MARKER.sub('', text).rstrip()}\n\n<!-- launch-check {json.dumps(state)} -->\n"


def report_result(number, previous, record, result, state, android):
    """Comments on the issue when the result is new, and labels a failure."""
    needs_review = result.startswith(FAILURES)
    if worth_posting(previous, result, state):
        text = f"Launch check on an Android {android} emulator: the patched {record['name']} `{record['latest']}` {result}"
        if patches_changed(previous, state):
            text += "\n\nThe applied patches changed since the last result."
        if needs_review:
            text += "\n\nThis needs a manual check: open the patched app on a device."
        gh("issue", "comment", str(number), "--body-file", "-", stdin=with_state(text, state))
    elif result != RESTARTED and previous["state"] != state:
        # The same result for a new build. Recording the build in the comment,
        # which notifies nobody, lets the next run skip the launch.
        gh("api", "--method", "PATCH", f"repos/{{owner}}/{{repo}}/issues/comments/{previous['id']}", "--input", "-",
           stdin=json.dumps({"body": with_state(previous["body"], state)}))
    if needs_review:
        # app_updates.py resets the label in every run, so a repeated failure needs it again.
        owner = os.environ.get("GITHUB_REPOSITORY_OWNER")
        gh("issue", "edit", str(number), "--add-label", REVIEW_LABEL, "--remove-label", READY_LABEL,
           *(["--add-assignee", owner] if owner else []))


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("report", type=Path, help="the app-updates output folder")
    parser.add_argument("--wait", type=int, default=20)
    parser.add_argument("--issues", action="store_true")
    parser.add_argument("--pending", metavar="API_LEVEL",
                        help="launch nothing, and print true when an app needs a launch on this emulator, else false")
    args = parser.parse_args()

    results = json.loads((args.report / "app-updates.json").read_text())
    launches = {}
    pending = False
    lines = ["", "## Launch check", "", "| App | Version | Result |", "|-----|---------|--------|"]
    if args.pending:
        api_level = args.pending.split(".")[0]  # "37.0" is reported as 37 by the emulator
    else:
        if not wait_for_stable_system():
            print("The emulator's Android system did not stay up for a minute; the results may say so.", flush=True)
        android = android_version()
        api_level = adb("shell", "getprop", "ro.build.version.sdk").stdout.strip()
    for r in results:
        apk = args.report / "patched" / str(r.get("patched_apk", ""))
        if not r.get("patched_apk") or not apk.exists():
            continue
        state = tested_state(r, apk, api_level)
        number = find_issue(r.get("issue_name", r["name"]), r["latest"]) if args.issues else None
        previous = previous_result(number, r["latest"]) if number else None
        note = ""
        if carries_over(previous, state):
            result, note = previous["result"], " (unchanged since an earlier run, not launched again)"
        elif args.pending:
            pending = True
            continue
        else:
            result = launch(apk, r["package"], args.wait)
            if number:
                report_result(number, previous, r, result, state, android)
        first = result.splitlines()[0]
        launches[r["package"]] = {"version": r["latest"], "result": first, "ok": not result.startswith(FAILURES)}
        print(f"{r['name']} {r['latest']}: {first}{note}", file=sys.stderr if args.pending else sys.stdout, flush=True)
        lines.append(f"| {r['name']} | `{r['latest']}` | {first}{note} |")
    if args.pending:
        print("true" if pending else "false")
        if pending:
            # The run on the emulator writes the results of every app.
            return
    (args.report / "launch.json").write_text(json.dumps(launches, indent=2))
    if len(lines) > 5:
        with open(args.report / "app-updates.md", "a") as summary:
            summary.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
