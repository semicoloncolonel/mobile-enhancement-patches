# libnfkill

Source for `patches/src/main/resources/native/arm64-v8a/libnfkill.so`, which the
Netflix "Bypass tamper protection" patch bundles and loads at startup.
semicoloncolonel wrote it for this project in November 2026.

## What it does

On `JNI_OnLoad`, the library resolves libc's process-kill primitives with `dlsym`
and inline-hooks them with And64InlineHook: `kill`, `killpg`, `raise`,
`pthread_kill`, `abort`, and `syscall`. Calls that would deliver a fatal signal
(SIGKILL, SIGABRT, SIGSEGV, SIGTERM, SIGBUS, or SIGQUIT) are logged with the
calling module and dropped, so the app's tamper check cannot terminate the
re-signed process. `abort` parks the calling thread instead of returning.

It also hooks `getaddrinfo` and `android_getaddrinfofornet` and returns
`EAI_NONAME` for two telemetry hosts, `bugsnag.com` and `logs.netflix.com`. All
other lookups pass through. Log output uses the tag `NFKill`.

The library is arm64-v8a only, because And64InlineHook supports AArch64 only.

## Build

Requirements: Android NDK 28.2.13676358 and `curl`.

```sh
./build.sh
```

`build.sh` runs `fetch-deps.sh` when `third_party/` is missing, then compiles with
the same command used for the shipped binary:

```sh
aarch64-linux-android21-clang++ -shared -fPIC -O2 -fvisibility=hidden -static-libstdc++ \
  -o libnfkill.so netflix_hook.cpp third_party/And64InlineHook/And64InlineHook.cpp \
  -Ithird_party/And64InlineHook -llog
llvm-strip --strip-unneeded libnfkill.so
```

With NDK 28.2.13676358, the output is byte-identical to the shipped
`libnfkill.so` (SHA-1 `7aab99d1212abd3160c249d6631061b46767fa37`).
`CMakeLists.txt` builds the same sources, but the NDK toolchain adds its default
flags, so that output is not byte-identical.

## Third-party code

| Component | Version | License | Use |
| --- | --- | --- | --- |
| [And64InlineHook](https://github.com/Rprop/And64InlineHook) | commit `2787585191552b291c508e7ae639557164441a13` | MIT | Compiled in |

`fetch-deps.sh` downloads it at that commit and checks the SHA-256 of each file.
