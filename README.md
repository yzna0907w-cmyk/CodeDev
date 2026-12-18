# CodeDev

CodeDev is a native Android code editor built with Kotlin and Jetpack Compose.

## Editor and project workspace

- Multi-file project workspace stored locally on the device.
- Open project files as tabs and create nested paths such as src/main.js.
- Automatic local saving while editing, plus explicit project save.
- Import and export files through Android's document picker.
- Toggle between dark and light editor themes.
- Recognises HTML, CSS, JavaScript, TypeScript, Python, Java, Kotlin, Rust, Go, C, C++, JSON, SQL, Shell, Ruby, PHP and Swift source extensions.
- Lightweight syntax highlighting, line numbers and context-aware code completions based on the active language, current prefix, nearby code and common member access such as `console.`.
- A compact, horizontally scrollable bottom navigation keeps Terminal and Settings at the left, followed by Preview, Editor, Files, Tools and Languages.
- An embedded CPython 3.11 runtime executes Python files locally on supported Android devices, without a compiler server or internet connection.
- The Languages screen explains which runtimes are bundled, which toolchains can be downloaded, which browser libraries install into a project, and which languages need an online compiler.
- A dedicated Project Terminal screen supports project file commands, bounded HTTPS downloads, local Python execution with an optional stdin field, `pip install` for verified standalone universal pure-Python wheels, and `npm install/list/uninstall` for pinned browser libraries. Python packages are stored in app-private storage; browser packages are stored under the project `vendor/` directory.
- Suggestions are inserted only when tapped; CodeDev does not silently rewrite source.

## Running web projects

The web workspace runs HTML, CSS and JavaScript in Android WebView. Local stylesheet and script references are bundled into the preview so an HTML entry file can load the other files in the project. When a CSS or JavaScript file is selected, CodeDev previews it against the project HTML entry when one exists, applying the selected editor contents even if that file is not linked yet. Standalone CSS and JavaScript files still receive a dedicated sample/runtime page. The standalone Preview screen can be refreshed on demand. Project-local images, fonts, JSON and other assets are served from the workspace; console output and runtime errors are displayed in the preview. The editor offers context-aware, non-AI completion suggestions while typing; the editor surface stays focused on code, with Preview, Terminal and Settings on their own screens. Python uses an embedded CPython 3.11 runtime packaged in the APK and can execute locally with stdin and captured output.

The preview is an on-device web runtime, not a native compiler. The Code Runner also supports a Piston-compatible compiler server: enter an HTTPS endpoint, load its live runtime list, select a language/version, provide optional stdin, and run the current project. The client sends the active source and other recognised source files in the project to that server only when **Run current project** is tapped, then displays compiler output, runtime output and the exit code. The authorization token is session-only and is not saved by CodeDev.

Python is bundled and executes locally through CPython 3.11 on supported Android ABIs. The app declares Android INTERNET permission, so Python code can make outbound requests with standard-library clients such as `urllib.request` (network behavior must still be verified on the target device and depends on connectivity). Python scripts execute in the app process, not an isolated OS sandbox: run only code you trust and do not paste bot tokens or other secrets into source files. CodeDev's Project Terminal is a workspace command console (`help`, `pwd`, `ls`, `cat`, `touch`, `rm`, HTTPS `download`, `python`, `pip`, and a curated `npm` subset); it is not a full Linux/Termux shell. `pip install` accepts only verified `py3-none-any` wheels with no declared dependencies; native wheels and automatic dependency resolution are not supported. `npm install` is restricted to the pinned browser-library catalog shown in Languages & libraries. `pkg`, `apt`, and arbitrary npm registry packages are not system commands. A persistent Discord bot needs an always-on hosted process; a foreground editor run is not a reliable 24/7 bot host. HTML/CSS/JavaScript preview runs locally in Android WebView. Rust, C/C++, C#, Node.js, Go, Java, Kotlin, PHP, Ruby, Swift, Dart, Lua, SQL and shell runtimes are not bundled as tiny downloads: they require a Piston-compatible compiler endpoint that you control or are authorized to use. The Language Manager labels these as remote-only rather than claiming they are installed. Browser libraries are downloaded into the active project's vendor/ directory and remain available offline after installation. The upstream public Piston API may require authorization, so CodeDev does not assume that a free public endpoint is available. Python source runs inside the CodeDev app process, so only execute code you trust.

The preview blocks external navigation and external network resource requests while serving only paths inside the local project workspace. This keeps previews self-contained and avoids exposing private workspace files to remote pages.

## Discord Rich Presence

CodeDev includes the official Discord Social SDK 1.11.24259 AAR and a C++/JNI bridge for Android Rich Presence. The registered application ID is `1580248222146756711`. The integration uses the SDK's unauthenticated Android RPC presence path: it does not request OAuth login and does not use a bot token or selfbot.

Rich Presence is updated automatically when the user opens a source file or edits code; no Discord login prompt, Enable button, or bot token is required. The activity follows active editing: the large image is the current language PNG and the small image is the CodeDev PNG. The native bridge converts the short image keys into public HTTPS URLs hosted from the repository's `discord-assets` branch, so no manual Art Assets upload is required. The details line shows the project-relative file path and the state line shows the language and cursor line. After two minutes without editor activity, only the CodeDev image is shown.

The native bridge is compiled through CMake and Android NDK using the SDK's Prefab package. CI verifies that the native library links and that the APK packages successfully. Actual presence delivery still needs to be checked on a device with the Discord Android app installed.

## Development builds and Early Access

GitHub Actions runs real C/C++ compile-and-execute smoke tests, Android unit tests, Android lint, and a debug APK build. On a successful push to `main`, the workflow publishes the first verified build as the **CodeDev 1.1.9 Early Access** GitHub prerelease and attaches the debug APK. Later pushes do not silently replace that prerelease; a new preview should use a new version/tag.

Early Access is experimental. C/C++ compilation and execution are verified in the CI Node/WASI environment, but offline installation, cached-runtime behavior, and actual app execution still need physical Android device testing. C++ exceptions are disabled in this preview. The APK is a debug build, not a production-signed Play Store package. See [Early Access limitations and installation notes](docs/EARLY_ACCESS.md).



GitHub Actions runs unit tests, Android lint and a debug APK build for device testing. The APK is uploaded as a 30-day Actions artifact. This workflow does not publish a GitHub Release or create a public app release.


## Generated artwork

The CodeDev artwork pack contains a Y7Z launcher foreground and 24 transparent 512 × 512 PNG assets for Discord Rich Presence. Upload `CodeDev_Artwork_Pack.zip` to `artwork/CodeDev_Artwork_Pack.zip`; CI validates and installs the images, publishes the `discord-assets` branch, and only then publishes the new Early Access APK. React, Next.js and Three.js projects are detected from `package.json` for matching activity artwork.
