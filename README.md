# CodeDev

Native Android source editor for C, C++ and JavaScript.

The complete Android Studio project is packaged in [CodeDev-source.tar.xz](./CodeDev-source.tar.xz). Extract it to a folder and open that folder in Android Studio.

## CI

GitHub Actions runs unit tests, Android lint and a debug APK build on pushes and pull requests to `main`, and can also be started manually. A successful run publishes the APK as the `CodeDev-debug-apk` workflow artifact for 14 days.

## Status

The source includes Kotlin, Jetpack Compose, Rosemoe Sora Editor, SAF-based project browsing, local completions and TextMate grammars. Discord Rich Presence is **not yet integrated**: the official Discord Social SDK Android package and a registered Application ID are required before it can be built and verified. See `docs/DISCORD.md` in the source archive.

No source-code upload service, account system, telemetry or GitHub publishing feature is included in the app.
