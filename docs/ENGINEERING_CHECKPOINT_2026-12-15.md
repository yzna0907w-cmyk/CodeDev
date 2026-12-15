# CodeDev — engineering checkpoint
Updated: 2026-12-15

## User's requested direction
Build a real multi-language Android code editor and runner. Keep both online and offline execution where practical:
- Online: discover real compiler/runtime versions from live providers, submit only when the user taps Run Online, support stdin, compiler diagnostics, and multi-file source projects.
- Offline: C and C++ are the first native toolchains to support locally; do not claim offline readiness until the complete compiler runtime and a real compile-and-run smoke test pass.
- Existing local paths: HTML/CSS/JavaScript in WebView, Python through embedded CPython, TypeScript/JSX/TSX preview with project-installed web libraries.
- Continue supporting Discord Rich Presence, current editor UX, themes, files and project library management.

## Latest verified repository state
- Branch: main
- Commit: c03ba51994fe7447013503b3bbb79312ae0e9874
- CI run: https://github.com/yzna0907w-cmyk/CodeDev/actions/runs/49535133397
- CI conclusion: success
- Verified in CI: JVM unit tests, Android lint, debug APK build, Node syntax checks for the C/C++ worker, Discord asset export and artifact uploads.
- APK artifact: https://api.github.com/repos/yzna0907w-cmyk/CodeDev/actions/artifacts/16876504289/zip
- Discord assets artifact: https://api.github.com/repos/yzna0907w-cmyk/CodeDev/actions/artifacts/16877239050/zip

## Important verification boundary
CI success does NOT prove C/C++ compiles and runs on a physical Android device. No device execution test has been recorded. The current YoWASP Clang integration must be treated as experimental until its full compiler runtime assets are present locally and a smoke test passes with network disabled. The npm package's documented API is `runClang`; the runtime documentation says a no-argument call preloads resources, and reports resource download progress. Do not mark the toolchain installed based only on the presence of `bundle.js`.

## Next engineering steps
1. Finish the YoWASP Clang integration using the documented `runClang` API and explicitly provision/cache every required runtime asset before offline use.
2. Add an automated C and C++ smoke test that compiles and runs small programs, checks stdout/stderr/exit status, stdin, headers and multiple source files.
3. Ensure offline readiness is persisted only after all runtime assets are verified; expose install size/progress and allow safe uninstall.
4. Keep the WASI sandbox capability-limited (no filesystem/network/process spawning) and clearly describe unsupported features such as C++ exceptions if still disabled.
5. Improve online catalog mapping per language and never label a runtime available unless the live provider actually supplies it.
6. Add real online/offline integration tests for Rust, Go, Java, C#, Node.js and the remaining requested runtimes as support is implemented.
7. Do not publish a GitHub Release unless the user explicitly asks. Do not claim physical-device verification unless it happened.

## User workflow constraints
- Preserve existing features and files; avoid destructive rewrites.
- Prefer complete implementation, build/test evidence, and clear copy-ready outputs.
- Do not claim a compiler is complete merely because its language appears in a menu.
