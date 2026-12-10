# CodeDev

CodeDev is a native Android code editor built with Kotlin and Jetpack Compose.

## Editor and project workspace

- Multi-file project workspace stored locally on the device.
- Open project files as tabs and create nested paths such as src/main.js.
- Automatic local saving while editing, plus explicit project save.
- Import and export files through Android's document picker.
- Find and replace all matches, plus undo and redo history.
- Toggle between dark and light editor themes.
- Recognises HTML, CSS, JavaScript, TypeScript, Python, Java, Kotlin, Rust, Go, C, C++, JSON, SQL, Shell, Ruby, PHP and Swift source extensions.
- Lightweight syntax highlighting, line numbers and manual contextual completions.
- A compact bottom navigation bar provides direct access to Editor, Files, Run and Code Runner.
- An embedded CPython 3.11 runtime executes Python files locally on supported Android devices, without a compiler server or internet connection.
- A Code Runner screen offers the local Python runtime and discovers additional language runtimes from a configured compiler server.
- Suggestions are inserted only when tapped; CodeDev does not silently rewrite source.

## Running web projects

The web workspace runs HTML, CSS and JavaScript in Android WebView. Local stylesheet and script references are bundled into the preview so an HTML entry file can load the other files in the project. When a CSS or JavaScript file is selected, CodeDev previews it against the project HTML entry when one exists, applying the selected editor contents even if that file is not linked yet. Standalone CSS and JavaScript files still receive a dedicated sample/runtime page. The full-screen preview can be refreshed on demand, and console output and runtime errors are displayed in the preview. Python uses an embedded CPython 3.11 runtime packaged in the APK and can execute locally with stdin and captured output.

The preview is an on-device web runtime, not a native compiler. The Code Runner also supports a Piston-compatible compiler server: enter an HTTPS endpoint, load its live runtime list, select a language/version, provide optional stdin, and run the current project. The client sends the active source and other recognised source files in the project to that server only when **Run current project** is tapped, then displays compiler output, runtime output and the exit code. The authorization token is session-only and is not saved by CodeDev.

Python is bundled and executes locally through CPython 3.11 on supported Android ABIs. HTML/CSS/JavaScript preview runs locally in Android WebView. Other compiled/interpreted languages still require a Piston-compatible endpoint that you control or are authorized to use; CodeDev does not pretend those compilers are bundled. The upstream public Piston API may require authorization, so CodeDev does not assume that a free public endpoint is available. Python source runs inside the CodeDev app process, so only execute code you trust.

The preview blocks external navigation and external network resource requests. This keeps project previews self-contained and avoids exposing private workspace files to remote pages.

## Discord Rich Presence

CodeDev includes the official Discord Social SDK 1.11.24259 AAR and a C++/JNI bridge for Android Rich Presence. The registered application ID is `1580248222146756711`. The integration uses the SDK's unauthenticated Android RPC presence path: it does not request OAuth login and does not use a bot token or selfbot.

Open the Discord control in CodeDev and choose **Enable** to publish **Playing CodeDev**. The activity updates as you move through the editor: the details line shows the project-relative file path, and the state line shows the detected language and current cursor line (for example, `Kotlin • Line 42`). Updates are lightly debounced while typing or moving the cursor. Discord must be installed and signed in on the device. Choose **Stop** to clear the activity. The app pumps the SDK callbacks while it is running and attempts to clear the activity when the activity is destroyed.

The native bridge is compiled through CMake and Android NDK using the SDK's Prefab package. CI verifies that the native library links and that the APK packages successfully. Actual presence delivery still needs to be checked on a device with the Discord Android app installed.

## Build and release

GitHub Actions runs unit tests, Android lint and a release APK build. Each verified APK is uploaded as a 30-day Actions artifact. A normal push does not replace the published APK. Publishing or updating the single CodeDev v1.0.0 release requires a manual workflow run with publish_release explicitly enabled, after the checks pass.
