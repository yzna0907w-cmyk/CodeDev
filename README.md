# CodeDev

CodeDev is a native Android code editor built with Kotlin and Jetpack Compose.

## Editor and project workspace

- Multi-file project workspace stored locally on the device.
- Open project files as tabs and create nested paths such as src/main.js.
- Automatic local saving while editing, plus explicit project save.
- Import and export files through Android's document picker.
- Find and replace all matches, plus undo and redo history.
- Toggle between dark and light editor themes.
- Recognises HTML, CSS, JavaScript, Kotlin, C and C++ source extensions.
- Lightweight syntax highlighting, line numbers and manual contextual completions.
- Suggestions are inserted only when tapped; CodeDev does not silently rewrite source.

## Running web projects

The preview runs HTML, CSS and JavaScript in Android WebView. Local stylesheet and script references are bundled into the preview so an HTML entry file can load the other files in the project. JavaScript runs as an ES module in its own runner page, and console output and runtime errors are displayed in the preview panel.

The preview is an on-device web runtime, not a native compiler. Recognising a Kotlin, C or C++ file does not mean those languages can be compiled or executed. Native compiler toolchains are not bundled yet.

The preview blocks external navigation and external network resource requests. This keeps project previews self-contained and avoids exposing private workspace files to remote pages.

## Discord Rich Presence

The registered application ID is 1580248222146756711. Android Rich Presence without OAuth is supported by Discord Social SDK 1.10+, but integration requires Discord's native SDK package (discord_partner_sdk.aar) and a C++/JNI bridge. The AAR is distributed through the Discord Developer Portal and is not included in this repository. Until that package is available in the project and the native bridge is built and tested, Discord presence is not active. CodeDev does not use a bot token or selfbot.

## Build and release

GitHub Actions runs unit tests, Android lint and a release APK build. Each verified APK is uploaded as a 30-day Actions artifact. A normal push does not replace the published APK. Publishing or updating the single CodeDev v1.0.0 release requires a manual workflow run with publish_release explicitly enabled, after the checks pass.
