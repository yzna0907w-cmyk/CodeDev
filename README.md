# CodeDev

A native Android code editor built with Kotlin and Jetpack Compose.

## Current capabilities

- Open and save source files through Android's document picker.
- Recognize HTML, CSS, JavaScript, Kotlin, C and C++ file extensions.
- Run HTML and CSS previews in the built-in Android WebView.
- Execute JavaScript in the WebView and display console output and runtime errors.
- Show local, context-aware completion suggestions. Suggestions are inserted only when the user taps them; the editor never rewrites code automatically.
- Keep editing and previewing on-device.

## Runtime scope

The built-in runner currently executes web code (HTML, CSS and JavaScript). Recognizing a Kotlin, C or C++ file does not mean those languages can be compiled or executed by the app. Native-language toolchains are not bundled yet.

## Discord Rich Presence

The registered application ID is `1580248222146756711`. Android Rich Presence without OAuth is officially supported by Discord Social SDK 1.10+, but it requires Discord's native SDK package (`discord_partner_sdk.aar`) and a C++/JNI bridge. The AAR is distributed through the Discord Developer Portal and is not included in this repository. Until that licensed SDK package is added and the native bridge is built and tested, Discord presence is not active. CodeDev does not use a bot token or selfbot.

## Build

GitHub Actions runs unit tests, Android lint and a release APK build. A release is published only after all required checks succeed.
