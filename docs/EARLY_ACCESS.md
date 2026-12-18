# CodeDev 1.2.0 — Early Access

**Status: experimental preview. Not a stable release.**

This build is published so testers can evaluate the current Android app and report issues. The APK is a debug build intended for manual installation and testing, not a Play Store or production-signed release.

## Included and CI-verified

- Android unit tests and Android Lint pass on the tagged source.
- The editor toolbar stays focused on code. Context-aware completions now inspect the active language, typed prefix, declared project symbols, function parameters, member access, HTML tag attributes and CSS value contexts; suggestions are suppressed inside comments and strings.
- The Languages screen has a direct one-tap C/C++ offline Clang installer, with installed state and honest separation between local runtimes, project libraries and online-only compilers.
- React, Next.js and Three.js projects select matching Discord artwork from package.json.
- The Android debug APK builds successfully in GitHub Actions.
- The pinned YoWASP Clang WebAssembly package compiles and executes C17 and C++20 smoke programs in the CI test environment.
- The C/C++ runner is designed to compile and execute locally in a WebView sandbox after its optional compiler package and runtime assets have been installed.

## Important limitations

- CI success does not prove installation or runtime behavior on every physical Android device. Device testing is still required.
- C/C++ offline operation has been verified in the CI Node/WASI environment, not yet verified end-to-end on a physical Android phone. The first on-device compiler runtime download requires internet and substantial temporary storage; after installation, cached runtime behavior must still be confirmed on the target device.
- C++ exceptions are disabled in the current WASI build (`-fno-exceptions`). Code that relies on `throw`, `try`, or `catch` is not supported by this preview.
- The WASI runner is sandboxed. It does not provide arbitrary Android filesystem access, process spawning, or network access.
- Python runs through the embedded CPython runtime; the editor detects `input()` calls and opens a prompt for one or more input lines before execution. The terminal Python command accepts scripts without interactive prompts; use the editor runner when a script needs input. HTML, CSS, and browser JavaScript run in Android WebView.
- The remote runner forwards stdin to the selected Piston-compatible runtime and displays output with real line breaks and the exit code.
- The Languages screen now explains how to use bundled runtimes, install the optional C/C++ toolchain, install project browser libraries, and run remote-only languages.
- React, TypeScript, and Three.js are project-installed web libraries, not separate native compiler toolchains.
- Rust, C#, Node.js, Go, Java, Kotlin, PHP, Ruby, Swift, Dart, Lua, SQL, and shell require a configured compatible remote compiler endpoint unless a local runtime is explicitly added later. The language list in the editor is not a claim that all these runtimes are installed.
- Discord Rich Presence uses public HTTPS PNG artwork generated from the repository's SVG assets and published to the `discord-assets` branch. CI publishes and checks the assets; actual image rendering still needs confirmation in the Discord Android client on a physical device.
- This debug APK is not production-signed. Do not use it for sensitive or production workloads.

## Install

1. Download the APK asset attached to this GitHub prerelease.
2. Install it on an Android test device. Android may ask you to allow installation from the app used to open the APK.
3. Open CodeDev and test normal editing first.
4. Install the optional C/C++ toolchain from the app when connected to the internet, then test small C and C++ programs.
5. Report reproducible bugs with the device model, Android version, selected language, steps, and error output. Do not include private source code or credentials.

## Feedback

Use the repository Issues page: https://github.com/yzna0907w-cmyk/CodeDev/issues

This preview may contain bugs, incomplete workflows, or device-specific failures. Back up important projects before testing.
