# libplatform_util_jni

Source for `patches/src/main/resources/native/arm64-v8a/libplatform_util_jni.so`,
which the Netflix "Bypass tamper protection" patch bundles and loads at startup.
semicoloncolonel wrote it for this project in November 2026. The neutral name
keeps it from standing out among the app's other support libraries.

## What it does

On `JNI_OnLoad`, the library resolves libc's process-kill primitives with `dlsym`
and inline-hooks them with And64InlineHook: `kill`, `killpg`, `raise`,
`pthread_kill`, `abort`, and `syscall`. Calls that would deliver a fatal signal
(SIGKILL, SIGABRT, SIGSEGV, SIGTERM, SIGBUS, or SIGQUIT) are dropped, so the
app's tamper check cannot terminate the re-signed process. `abort` parks the
calling thread instead of returning.

It also hooks `getaddrinfo` and `android_getaddrinfofornet` and returns
`EAI_NONAME` for two telemetry hosts, `bugsnag.com` and `logs.netflix.com`. All
other lookups pass through.

The library is arm64-v8a only, because And64InlineHook supports AArch64 only.

## Release builds carry no logging

Logging is compiled out by default. A release build makes no `__android_log`
calls and contains no log strings or tag, so nothing in logcat or the binary's
strings identifies the library. Build with `-DPUJ_DEBUG=1` to trace which module
calls each primitive and which signals are dropped; that mode is for local
debugging only and is never shipped.

## Hardening

The build exports only `JNI_OnLoad` (see `export.map`), so the dynamic symbol
table carries no hook-related names. It is compiled with hidden visibility,
AArch64 branch protection (`-mbranch-protection=standard`, BTI and PAC), a stack
protector, and full RELRO, and stripped of its symbol table.

## Build

Requirements: Android NDK 28.2.13676358 and `curl`.

```sh
./build.sh
```

`build.sh` runs `fetch-deps.sh` when `third_party/` is missing, then compiles with
the same command used for the shipped binary:

```sh
aarch64-linux-android21-clang++ -shared -fPIC -O2 \
  -fvisibility=hidden -fvisibility-inlines-hidden \
  -mbranch-protection=standard -fstack-protector-strong \
  -Wl,-z,relro,-z,now -Wl,--as-needed -Wl,--version-script=export.map -static-libstdc++ \
  -o libplatform_util_jni.so netflix_hook.cpp third_party/And64InlineHook/And64InlineHook.cpp \
  -Ithird_party/And64InlineHook -llog
llvm-strip --strip-unneeded libplatform_util_jni.so
```

With NDK 28.2.13676358, the output is byte-identical to the shipped
`libplatform_util_jni.so` (SHA-1 `19b8a867cdbba7d66ac307428decbc7d146175e0`).
`.github/workflows/native_lib.yml` rebuilds it from this source and fails if the
result does not match the committed binary, so the shipped artifact stays
auditable. `CMakeLists.txt` builds the same sources, but the NDK toolchain adds
its default flags, so that output is not byte-identical.

## Third-party code

| Component | Version | License | Use |
| --- | --- | --- | --- |
| [And64InlineHook](https://github.com/Rprop/And64InlineHook) | commit `2787585191552b291c508e7ae639557164441a13` | MIT | Compiled in |

`fetch-deps.sh` downloads it at that commit and checks the SHA-256 of each file.
