package com.yznacodedev

import android.net.Uri
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.webkit.WebView
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.input.PasswordVisualTransformation
import java.io.ByteArrayInputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

private val Ink = Color(0xFF09080D)
private val Panel = Color(0xFF121019)
private val Raised = Color(0xFF1D1926)
private val Line = Color(0xFF30283B)
private val Muted = Color(0xFF9A91A8)
private val Bright = Color(0xFFF4EFF8)
private val Accent = Color(0xFFF4F4F4)
private val Blue = Color(0xFFB8B8B8)

class MainActivity : ComponentActivity() {
    private val discordHandler = Handler(Looper.getMainLooper())
    private val discordCallbackLoop = object : Runnable {
        override fun run() {
            runCatching { DiscordPresenceBridge.runCallbacks() }
            discordHandler.postDelayed(this, 16L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiscordPresenceBridge.initialize(this)
        setContent { CodeDevApp() }
    }

    override fun onStart() {
        super.onStart()
        discordHandler.removeCallbacks(discordCallbackLoop)
        discordHandler.post(discordCallbackLoop)
    }

    override fun onResume() {
        super.onResume()
        runCatching { DiscordPresenceBridge.replayLastPresence() }
    }

    override fun onStop() {
        discordHandler.removeCallbacks(discordCallbackLoop)
        super.onStop()
    }

    override fun onDestroy() {
        discordHandler.removeCallbacks(discordCallbackLoop)
        if (isFinishing && !isChangingConfigurations) {
            runCatching {
                DiscordPresenceBridge.clearPresence()
                DiscordPresenceBridge.runCallbacks()
                DiscordPresenceBridge.shutdown()
            }
        }
        super.onDestroy()
    }
}

internal enum class CodeLanguage(val label: String, val extension: String) {
    HTML("HTML", "html"), CSS("CSS", "css"), JAVASCRIPT("JavaScript", "js"),
    TYPESCRIPT("TypeScript", "ts"), PYTHON("Python", "py"), JAVA("Java", "java"),
    KOTLIN("Kotlin", "kt"), RUST("Rust", "rs"), GO("Go", "go"),
    CPP("C++", "cpp"), C("C", "c"), CSHARP("C#", "cs"), DART("Dart", "dart"),
    JSON("JSON", "json"), SQL("SQL", "sql"),
    SHELL("Shell", "sh"), RUBY("Ruby", "rb"), PHP("PHP", "php"), SWIFT("Swift", "swift"),
    TEXT("Text", "txt");

    companion object {
        fun fromName(name: String): CodeLanguage = when (name.substringAfterLast('.', "").lowercase()) {
            "html", "htm" -> HTML
            "css" -> CSS
            "js", "mjs", "jsx" -> JAVASCRIPT
            "ts", "tsx" -> TYPESCRIPT
            "py", "pyw" -> PYTHON
            "java" -> JAVA
            "kt", "kts" -> KOTLIN
            "rs" -> RUST
            "go" -> GO
            "c", "h" -> C
            "cc", "cpp", "cxx", "hpp", "hxx" -> CPP
            "cs", "csharp" -> CSHARP
            "dart" -> DART
            "json" -> JSON
            "sql" -> SQL
            "sh", "bash" -> SHELL
            "rb" -> RUBY
            "php" -> PHP
            "swift" -> SWIFT
            else -> TEXT
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeDevApp() {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("codedev_profile", android.content.Context.MODE_PRIVATE) }
    var hasEntered by remember { mutableStateOf(preferences.getBoolean("entered", false)) }
    var profileName by remember { mutableStateOf(preferences.getString("name", "").orEmpty()) }
    if (!hasEntered) {
        CodeDevWelcomeScreen(
            initialName = profileName,
            onContinue = { name ->
                profileName = name
                preferences.edit().putString("name", name).putBoolean("entered", true).apply()
                hasEntered = true
            }
        )
        return
    }
    val workspace = remember(context) {
        WorkspaceStore(File(context.filesDir, "workspace")).apply { createStarterProject() }
    }
    val projectFiles = remember(workspace) {
        mutableStateListOf<String>().apply { addAll(workspace.listFiles()) }
    }
    var showNewFile by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("new-file.txt") }
    var fileName by remember { mutableStateOf("index.html") }
    var language by remember { mutableStateOf(CodeLanguage.HTML) }
    var editor by remember {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(workspace.read("index.html")))
    }
    var status by remember { mutableStateOf("All changes saved locally") }
    var showPreview by remember { mutableStateOf(false) }
    var showRunOutput by remember { mutableStateOf(false) }
    var runOutput by remember { mutableStateOf("") }
    var runError by remember { mutableStateOf("") }
    var runBusy by remember { mutableStateOf(false) }
    var previewRevision by remember { mutableStateOf(0) }
    var previewHtml by remember { mutableStateOf("") }
    var previewBasePath by remember { mutableStateOf("") }
    var terminalOutput by remember { mutableStateOf("CodeDev Project Terminal\nType help to see available commands.\n") }
    var extractStatus by remember { mutableStateOf("Select a ZIP archive to extract its contents into this project.") }
    var extractingArchive by remember { mutableStateOf(false) }
    var showDiscord by remember { mutableStateOf(false) }
    var showCompiler by remember { mutableStateOf(false) }
    var showPythonInputDialog by remember { mutableStateOf(false) }
    var pythonInputConfirmed by remember { mutableStateOf(false) }
    var activeDestination by remember { mutableStateOf("Editor") }
    var editorPresenceActive by remember { mutableStateOf(true) }
    var compilerEndpoint by remember { mutableStateOf("") }
    var compilerToken by remember { mutableStateOf("") }
    var compilerRuntimes by remember { mutableStateOf<List<CompilerRuntime>>(emptyList()) }
    var selectedCompilerRuntime by remember { mutableStateOf<CompilerRuntime?>(null) }
    var compilerRuntimeQuery by remember { mutableStateOf("") }
    var compilerStdin by remember { mutableStateOf("") }
    var compilerOutput by remember { mutableStateOf("") }
    var compilerError by remember { mutableStateOf("") }
    var compilerBusy by remember { mutableStateOf(false) }
    var showCppOfflineRunner by remember { mutableStateOf(false) }
    var cppToolchainInstalled by remember { mutableStateOf(CppWasmToolchainInstaller.isInstalled(context)) }
    var cppToolchainBusy by remember { mutableStateOf(false) }
    var cppToolchainMessage by remember { mutableStateOf("") }
    var wandboxCompilers by remember { mutableStateOf<List<WandboxCompiler>>(emptyList()) }
    var selectedWandboxCompiler by remember { mutableStateOf<WandboxCompiler?>(null) }
    var wandboxBusy by remember { mutableStateOf(false) }
    var wandboxError by remember { mutableStateOf("") }
    val compilerScope = rememberCoroutineScope()

    LaunchedEffect(showCompiler, language) {
        if (showCompiler && language !in setOf(CodeLanguage.HTML, CodeLanguage.CSS, CodeLanguage.JSON, CodeLanguage.TEXT)) {
            wandboxBusy = true
            wandboxError = ""
            try {
                val available = wandboxCompilers.ifEmpty {
                    withContext(Dispatchers.IO) { WandboxService.fetchCompilers() }.also { wandboxCompilers = it }
                }
                val languageName = when (language) {
                    CodeLanguage.JAVASCRIPT -> "JavaScript"
                    CodeLanguage.TYPESCRIPT -> "TypeScript"
                    CodeLanguage.PYTHON -> "Python"
                    CodeLanguage.JAVA -> "Java"
                    CodeLanguage.KOTLIN -> "Kotlin"
                    CodeLanguage.RUST -> "Rust"
                    CodeLanguage.GO -> "Go"
                    CodeLanguage.C -> "C"
                    CodeLanguage.CPP -> "C++"
                    CodeLanguage.CSHARP -> "C#"
                    CodeLanguage.DART -> "Dart"
                    CodeLanguage.SQL -> "SQL"
                    CodeLanguage.SHELL -> "Shell"
                    CodeLanguage.RUBY -> "Ruby"
                    CodeLanguage.PHP -> "PHP"
                    CodeLanguage.SWIFT -> "Swift"
                    else -> language.label
                }
                val matching = WandboxService.findCompilers(available, languageName)
                selectedWandboxCompiler = matching.firstOrNull()
                if (matching.isEmpty()) {
                    wandboxError = "No online compiler is currently listed for ${language.label}. You can use the configured compiler server below."
                }
            } catch (error: Exception) {
                wandboxError = error.message ?: "Could not connect to the online compiler catalog."
            } finally {
                wandboxBusy = false
            }
        } else {
            selectedWandboxCompiler = null
            wandboxError = ""
        }
    }
    var discordStatus by remember { mutableStateOf("Starting automatic Discord presence…") }
    var themeChoice by remember { mutableStateOf(preferences.getString("theme_choice", "black") ?: "black") }
    var dark by remember { mutableStateOf(themeChoice != "light") }
    var pureBlack by remember { mutableStateOf(themeChoice == "black") }
    var accentArgb by remember { mutableIntStateOf(preferences.getInt("accent_color", Color.White.toArgb())) }
    LaunchedEffect(Unit) {
if (accentArgb == 0xFFFF65B7.toInt()) {
            accentArgb = Color.White.toArgb()
            preferences.edit().putInt("accent_color", Color.White.toArgb()).apply()
        }
    }
    var keywordArgb by remember { mutableIntStateOf(preferences.getInt("syntax_keyword", 0xFFC5A5FF.toInt())) }
    var stringArgb by remember { mutableIntStateOf(preferences.getInt("syntax_string", 0xFFE6B982.toInt())) }
    var commentArgb by remember { mutableIntStateOf(preferences.getInt("syntax_comment", 0xFF78958B.toInt())) }
    var numberArgb by remember { mutableIntStateOf(preferences.getInt("syntax_number", 0xFF93C7FF.toInt())) }
    var avatarPath by remember { mutableStateOf(preferences.getString("avatar_path", "").orEmpty()) }
    var libraryStatus by remember { mutableStateOf("") }
    val Ink = if (themeChoice == "black") Color.Black else if (themeChoice == "graphite") Color(0xFF17191F) else Color(0xFF09080D)
    val Panel = if (themeChoice == "black") Color(0xFF080808) else if (themeChoice == "graphite") Color(0xFF20232B) else Color(0xFF121019)
    val Raised = if (themeChoice == "black") Color(0xFF111111) else if (themeChoice == "graphite") Color(0xFF292D37) else Color(0xFF1D1926)
    val Line = if (themeChoice == "black") Color(0xFF242424) else if (themeChoice == "graphite") Color(0xFF393F4B) else Color(0xFF30283B)
    val Muted = if (themeChoice == "black") Color(0xFF969696) else Color(0xFF9A91A8)
    val Bright = Color(0xFFF4EFF8)
    val Accent = Color(accentArgb)
    val Blue = Color(0xFFB8B8B8)
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val destination = File(context.filesDir, "profile/avatar")
            destination.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
                ?: error("Could not read selected image")
            avatarPath = destination.absolutePath
            preferences.edit().putString("avatar_path", avatarPath).apply()
            status = "Profile image saved on this device"
        }.onFailure { status = "Image could not be saved: " + (it.message ?: "unknown error") }
    }
    val profileBitmap = remember(avatarPath) {
        avatarPath.takeIf { it.isNotBlank() }?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
    }
    val code = editor.text
    val editorScroll = rememberScrollState()

    fun markEditorActive() {
        editorPresenceActive = true
    }

    LaunchedEffect(activeDestination) {
        editorPresenceActive = activeDestination == "Editor"
    }

    fun updateEditor(next: androidx.compose.ui.text.input.TextFieldValue) {
        editor = next
    }

    LaunchedEffect(fileName, code) {
        delay(450)
        runCatching {
            withContext(Dispatchers.IO) { workspace.write(fileName, code) }
        }.onSuccess {
            if (status == "Unsaved changes") status = "Saved in project"
        }.onFailure {
            status = "Project save failed: ${it.localizedMessage ?: "unknown error"}"
        }
    }

    val suggestions = remember(code, editor.selection, language) { completionSuggestions(code, editor.selection.start, language) }
    val completionPrefix = remember(code, editor.selection) {
        val cursor = editor.selection.start.coerceIn(0, code.length)
        Regex("[A-Za-z_][A-Za-z0-9_]*$").find(code.substring(0, cursor))?.value.orEmpty()
    }

    LaunchedEffect(activeDestination, fileName, code, previewRevision, projectFiles.size) {
        if (activeDestination == "Preview") {
            runCatching {
                withContext(Dispatchers.IO) {
                    val project = workspace.readAll().toMutableMap()
                    project[fileName] = code
                    WebPreviewBuilder.buildProjectPreview(fileName, project) to
                        WebPreviewBuilder.previewBasePath(fileName, project)
                }
            }.onSuccess {
                previewHtml = it.first
                previewBasePath = it.second
            }
                .onFailure { status = "Preview build failed: ${it.localizedMessage ?: "unknown error"}" }
        }
    }

    fun runCurrentFile() {
        when (language) {
            CodeLanguage.HTML, CodeLanguage.CSS, CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> {
                showPreview = true
                activeDestination = "Preview"
                previewRevision++
            }
            CodeLanguage.PYTHON -> {
                if (!pythonInputConfirmed) {
                    showPythonInputDialog = true
                } else {
                    pythonInputConfirmed = false
                    compilerScope.launch {
                runBusy = true
                runError = ""
                runOutput = ""
                try {
                    val result = withContext(Dispatchers.IO) { LocalPythonRunner.execute(context, code, compilerStdin, fileName) }
                    runOutput = buildString {
                        if (result.output.isNotBlank()) append(result.output.trimEnd())
                        if (result.error.isNotBlank()) {
                            if (isNotEmpty()) append("\n\n")
                            append(result.error.trimEnd())
                        }
                        if (isBlank()) append("Program finished with no output.")
                        append("\n\nExit code: ")
                        append(if (result.succeeded) "0" else "1")
                    }
                    status = if (result.succeeded) "Python finished locally" else "Python finished with errors"
                } catch (error: Exception) {
                    runError = error.message ?: "Python execution failed"
                    status = "Python run failed"
                } finally {
                    runBusy = false
                    showRunOutput = true
                }
                    }
                }
            }
            CodeLanguage.C, CodeLanguage.CPP -> {
                if (cppToolchainInstalled) showCppOfflineRunner = true else showCompiler = true
            }
            CodeLanguage.JSON, CodeLanguage.TEXT -> {
                runError = if (language == CodeLanguage.JSON) "JSON is a data format, not an executable program. Validate or inspect it instead." else "Choose a programming language file to run."
                runOutput = ""
                showRunOutput = true
            }
            else -> showCompiler = true
        }
    }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            workspace.write(fileName, code)
            val importedName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                ?: "untitled"
            val importedText = context.contentResolver.openInputStream(uri)?.use {
                BufferedReader(InputStreamReader(it)).readText()
            } ?: error("Could not read this file")
            val requestedName = importedName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "untitled" }
            val extension = requestedName.substringAfterLast('.', "").takeIf { requestedName.contains('.') }
            val stem = if (extension == null) requestedName else requestedName.removeSuffix(".$extension")
            var destinationName = requestedName
            var suffix = 2
            while (destinationName in projectFiles) {
                destinationName = if (extension == null) "$stem ($suffix)" else "$stem ($suffix).$extension"
                suffix++
            }
            fileName = destinationName
            language = CodeLanguage.fromName(fileName)
            editor = androidx.compose.ui.text.input.TextFieldValue(importedText)
            workspace.write(fileName, importedText)
            if (fileName !in projectFiles) projectFiles.add(fileName)
            activeDestination = "Editor"
            markEditorActive()
            status = "Imported $fileName"
        }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
    }
    val extractArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && !extractingArchive) {
            compilerScope.launch {
                extractingArchive = true
                extractStatus = "Extracting archive…"
                try {
                    val result = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { ArchiveExtractor.extract(it, workspace) }
                            ?: error("Could not open this archive")
                    }
                    projectFiles.clear()
                    projectFiles.addAll(workspace.listFiles())
                    extractStatus = "Extracted ${result.files.size} files · ${result.bytesWritten / 1024} KB"
                    status = "Archive extracted successfully"
                } catch (error: Exception) {
                    extractStatus = "Extraction failed: ${error.message ?: "unknown error"}"
                    status = "Archive extraction failed"
                } finally {
                    extractingArchive = false
                }
            }
        }
    }

    val displayFileName = fileName.substringAfterLast('/').substringBeforeLast('.', fileName.substringAfterLast('/'))
    val pageBg = if (dark) Ink else Color(0xFFF4F6F8)
    val surface = if (dark) Panel else Color.White
    val foreground = if (dark) Bright else Color(0xFF17212B)
    val subtle = if (dark) Muted else Color(0xFF687887)
    MaterialTheme(colorScheme = if (dark) darkColorScheme(
        background = pageBg, surface = surface, primary = Accent, onBackground = foreground,
        onSurface = foreground, secondary = Blue
    ) else lightColorScheme(primary = Color(0xFF171717))) {
        Scaffold(
            containerColor = pageBg,
            topBar = {
                if (activeDestination == "Editor") {
                    Row(
                        Modifier.fillMaxWidth().background(surface).height(48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("</>", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(displayFileName, color = foreground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(language.label, color = subtle, fontSize = 9.sp, maxLines = 1)
                        }
                        TextButton(onClick = { showDiscord = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Discord", color = subtle, fontSize = 10.sp)
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().background(surface).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("CodeDev", color = foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                when (activeDestination) {
                                    "Files" -> "Project files"
                                    "Tools" -> "Project tools"
                                    "Languages" -> "Languages & libraries"
                                    "Terminal" -> "Project terminal"
                                    "Preview" -> "Live project preview"
                                    else -> "Personalize CodeDev"
                                },
                                color = subtle, fontSize = 10.sp
                            )
                        }
                        when (activeDestination) {
                            "Files" -> HeaderAction("Import", true) { openFile.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript")) }
                            "Tools" -> HeaderAction("Choose ZIP", true) { extractArchive.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                            "Languages" -> HeaderAction("Run settings") { showCompiler = true }
                            "Settings" -> HeaderAction("Choose photo") { avatarPicker.launch("image/*") }
                        }
                    }
                }
            },
            bottomBar = {
                Column(Modifier.fillMaxWidth().background(surface)) {
                    if (activeDestination == "Editor") {
                        Row(
                            Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(5.dp).background(if (status.contains("failed", true)) Color(0xFFFF7777) else Accent, CircleShape))
                            Text(status, Modifier.weight(1f).padding(start = 7.dp), color = subtle, fontSize = 9.sp, maxLines = 1)
                            Text("Ln ${editor.text.substring(0, editor.selection.start.coerceIn(0, code.length)).count { it.code == 10 } + 1}", color = subtle, fontSize = 9.sp)
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                .navigationBarsPadding().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            listOf("Terminal", "Settings", "Preview", "Editor", "Files", "Tools", "Languages").forEach { destination ->
                                val selected = activeDestination == destination
                                Column(
                                    Modifier.width(66.dp).background(if (selected) Accent.copy(alpha = .15f) else Raised, RoundedCornerShape(12.dp))
                                        .border(1.dp, if (selected) Accent.copy(alpha = .45f) else Line, RoundedCornerShape(12.dp))
                                        .clickable {
                                            activeDestination = destination
                                            showPreview = destination == "Preview"
                                            showCompiler = false
                                            if (destination == "Editor") markEditorActive()
                                        }.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(when (destination) { "Terminal" -> ">_"; "Settings" -> "⚙"; "Preview" -> "◫"; "Editor" -> "</>"; "Files" -> "▤"; "Tools" -> "ZIP"; else -> "λ" },
                                        color = if (selected) Accent else subtle, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Text(destination, color = if (selected) Accent else foreground, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val compact = maxWidth < 420.dp
                val wide = maxWidth >= 720.dp
                if (activeDestination == "Editor") {
                    Box(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxSize()) {
                            Column(
                                Modifier.width(66.dp).fillMaxHeight().background(surface)
                                    .border(width = 0.5.dp, color = Line)
                                    .verticalScroll(rememberScrollState()).padding(horizontal = 5.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text("FILES", color = subtle, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                projectFiles.forEach { path ->
                                    val name = path.substringAfterLast('/')
                                    val stem = name.substringBeforeLast('.', name)
                                    val ext = name.substringAfterLast('.', "").uppercase().take(4).ifBlank { "FILE" }
                                    val selected = path == fileName
                                    Column(
                                        Modifier.fillMaxWidth().background(if (selected) Raised else Color.Transparent, RoundedCornerShape(9.dp))
                                            .clickable {
                                                runCatching {
                                                    workspace.write(fileName, code)
                                                    editor = androidx.compose.ui.text.input.TextFieldValue(workspace.read(path))
                                                    fileName = path
                                                    language = CodeLanguage.fromName(path)
                                                    activeDestination = "Editor"
                                                    markEditorActive()
                                                    status = "Opened $path"
                                                }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
                                            }.padding(vertical = 7.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(Modifier.size(31.dp).background(if (selected) Accent.copy(alpha = .16f) else Raised, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                            Text(ext.take(3), color = if (selected) Accent else subtle, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(stem, color = if (selected) foreground else subtle, fontSize = 8.sp, maxLines = 1)
                                    }
                                }
                                Text(
                                    "+",
                                    Modifier.fillMaxWidth().clickable { newFilePath = ""; showNewFile = true }.padding(vertical = 8.dp),
                                    color = Accent, fontSize = 21.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                            Column(Modifier.weight(1f).fillMaxHeight()) {
                                if (suggestions.isNotEmpty()) {
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        suggestions.forEach { suggestion ->
                                            TextButton(
                                                onClick = {
                                                    val cursor = editor.selection.start.coerceIn(0, code.length)
                                                    val start = cursor - completionPrefix.length
                                                    val updated = code.replaceRange(start, cursor, suggestion)
                                                    updateEditor(androidx.compose.ui.text.input.TextFieldValue(updated, TextRange(start + suggestion.length)))
                                                    status = "Suggestion inserted"
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text(suggestion, fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
                                        }
                                    }
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Row(
                                        Modifier.weight(1f).fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 6.dp, bottom = 4.dp)
                                            .background(surface, RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))
                                            .padding(vertical = 7.dp)
                                    ) {
                                        Column(
                                            Modifier.width(35.dp).fillMaxHeight().background(Raised.copy(alpha = .5f))
                                                .verticalScroll(editorScroll).padding(top = 8.dp, end = 6.dp, start = 3.dp),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            repeat(maxOf(1, code.count { it.code == 10 } + 1)) { index ->
                                                Text(
                                                    (index + 1).toString(),
                                                    color = if (index + 1 == editor.text.substring(0, editor.selection.start.coerceIn(0, code.length)).count { it.code == 10 } + 1) Accent else subtle.copy(alpha = .65f),
                                                    fontSize = 10.sp, lineHeight = 22.sp, fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 8.dp, top = 8.dp)) {
                                            BasicTextField(
                                                value = editor,
                                                onValueChange = { next ->
                                                    val textChanged = next.text != code
                                                    updateEditor(next)
                                                    if (textChanged) status = "Unsaved changes"
                                                    activeDestination = "Editor"
                                                    markEditorActive()
                                                },
                                                modifier = Modifier.fillMaxSize().verticalScroll(editorScroll),
                                                textStyle = TextStyle(
                                                    color = foreground, fontSize = if (compact) 13.sp else 14.sp,
                                                    lineHeight = 22.sp, fontFamily = FontFamily.Monospace,
                                                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                                                ),
                                                visualTransformation = CodeSyntaxHighlighting(language.label, dark, Color(keywordArgb), Color(stringArgb), Color(commentArgb), Color(numberArgb)),
                                                cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent)
                                            )
                                            if (code.isEmpty()) Text("Start writing code…", color = subtle.copy(alpha = .8f), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                }
                            }
                        }
                        FloatingActionButton(
                            onClick = { if (!runBusy) runCurrentFile() },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp).size(48.dp),
                            shape = CircleShape, containerColor = Accent, contentColor = Ink
                        ) { Text(if (runBusy) "…" else "▶", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    }
                } else if (activeDestination == "Preview") {
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Live preview", color = foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Local project · WebView", color = subtle, fontSize = 10.sp)
                            }
                            TextButton(onClick = { previewRevision++ }) { Text("Refresh") }
                            TextButton(onClick = { activeDestination = "Editor"; showPreview = false; markEditorActive() }) { Text("Editor") }
                        }
                        AndroidView(
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .border(1.dp, Line, RoundedCornerShape(12.dp)),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                            val uri = request?.url ?: return null
                                            if (uri.scheme == "data" || uri.scheme == "about") return null
                                            if (uri.host == "codedev.local") {
                                                val localPath = Uri.decode(uri.path.orEmpty()).trimStart('/')
                                                if (localPath.isBlank()) return null
                                                val bytes = runCatching { workspace.readBytes(localPath) }.getOrNull()
                                                    ?: return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                                val mime = when (localPath.substringAfterLast('.', "").lowercase()) {
                                                    "png" -> "image/png"
                                                    "jpg", "jpeg" -> "image/jpeg"
                                                    "webp" -> "image/webp"
                                                    "gif" -> "image/gif"
                                                    "svg" -> "image/svg+xml"
                                                    "ico" -> "image/x-icon"
                                                    "css" -> "text/css"
                                                    "js", "mjs" -> "text/javascript"
                                                    "json", "map" -> "application/json"
                                                    "woff" -> "font/woff"
                                                    "woff2" -> "font/woff2"
                                                    "ttf" -> "font/ttf"
                                                    "otf" -> "font/otf"
                                                    "html", "htm" -> "text/html"
                                                    else -> "application/octet-stream"
                                                }
                                                val encoding = if (mime.startsWith("text/") || mime == "application/json" || mime == "image/svg+xml") "UTF-8" else null
                                                return WebResourceResponse(mime, encoding, ByteArrayInputStream(bytes))
                                            }
                                            return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                        }
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.javaScriptCanOpenWindowsAutomatically = false
                                    settings.setSupportMultipleWindows(false)
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    settings.safeBrowsingEnabled = true
                                    setBackgroundColor(android.graphics.Color.WHITE)
                                }
                            },
                            update = { web ->
                                val html = previewHtml
                                if (html.isNotBlank() && web.tag != "$previewRevision:${html.hashCode()}") {
                                    web.tag = "$previewRevision:${html.hashCode()}"
                                    web.loadDataWithBaseURL(
                                        "https://codedev.local/$previewBasePath?refresh=$previewRevision",
                                        html,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }
                            }
                        )
                        Text(
                            "Preview stays in its own workspace. Edit your files, then refresh to load the latest saved project.",
                            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            color = subtle, fontSize = 10.sp
                        )
                    }
                } else if (activeDestination == "Files") {
                    Column(
                        Modifier.fillMaxSize().widthIn(max = 760.dp).align(Alignment.TopCenter)
                            .verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Your project", color = foreground, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("Only your project files live here. Open one to edit it, or import a file from your device.", color = subtle, fontSize = 12.sp, lineHeight = 18.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            HeaderAction("Import file", true) { openFile.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript")) }
                            HeaderAction("New file") { newFilePath = ""; showNewFile = true }
                        }
                        Text("${projectFiles.size} FILES", color = subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        projectFiles.forEach { path ->
                            Row(
                                Modifier.fillMaxWidth().background(surface, RoundedCornerShape(13.dp))
                                    .border(1.dp, Line, RoundedCornerShape(13.dp))
                                    .clickable {
                                        runCatching {
                                            workspace.write(fileName, code)
                                            editor = androidx.compose.ui.text.input.TextFieldValue(workspace.read(path))
                                            fileName = path
                                            language = CodeLanguage.fromName(path)
                                            activeDestination = "Editor"
                                            markEditorActive()
                                            status = "Opened $path"
                                        }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
                                    }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (path.contains('/')) "▱" else "▤", color = Accent, fontSize = 17.sp)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(path.substringAfterLast('/'), color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(path, color = subtle, fontSize = 10.sp, maxLines = 1)
                                }
                                Text(if (path == fileName) "OPEN" else "OPEN →", color = if (path == fileName) Accent else subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (projectFiles.isEmpty()) Text("No files yet. Import or create your first file.", color = subtle, fontSize = 12.sp)
                    }
                } else if (activeDestination == "Tools") {
                    Column(
                        Modifier.fillMaxSize().widthIn(max = 760.dp).align(Alignment.TopCenter)
                            .verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Project tools", color = foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(15.dp)).clickable { showCompiler = true }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Text("Code Runner · Python locally / remote compilers", color = foreground, modifier = Modifier.weight(1f), fontSize = 12.sp); Text("OPEN →", color = Accent, fontSize = 10.sp) }
                        Row(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(15.dp)).clickable { activeDestination = "Terminal" }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Text("Project Terminal · files / downloads / Python", color = foreground, modifier = Modifier.weight(1f), fontSize = 12.sp); Text("OPEN →", color = Accent, fontSize = 10.sp) }
                        Text("Unpack a ZIP archive", color = foreground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Choose an archive and CodeDev will extract its folders and files directly into your current project.", color = subtle, fontSize = 13.sp, lineHeight = 20.sp)
                        Box(
                            Modifier.fillMaxWidth().background(surface, RoundedCornerShape(18.dp))
                                .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("ZIP ARCHIVE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Text("Keep your project organized. Extracted files appear in the Files section.", color = foreground, fontSize = 13.sp, lineHeight = 19.sp)
                                Button(
                                    onClick = { extractArchive.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                                    enabled = !extractingArchive,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF080808))
                                ) { Text(if (extractingArchive) "Extracting…" else "Select ZIP archive") }
                            }
                        }
                        Text(extractStatus, color = if (extractStatus.startsWith("Extraction failed")) Color(0xFFFF8A80) else subtle, fontSize = 12.sp, lineHeight = 18.sp)
                        Text("Safety limits: up to 1,500 entries and 100 MB extracted data. Paths are restricted to the project folder.", color = subtle, fontSize = 10.sp, lineHeight = 16.sp)
                    }
                } else if (activeDestination == "Terminal") {
                    ProjectTerminalScreen(
                        workspace = workspace,
                        theme = themeChoice,
                        accent = accentArgb,
                        output = terminalOutput,
                        onOutputChange = { terminalOutput = it },
                        onWorkspaceChanged = { projectFiles.clear(); projectFiles.addAll(workspace.listFiles()) },
                        onDismiss = { activeDestination = "Editor" }
                    )
                } else if (activeDestination == "Languages") {
                    CodeDevLanguagesScreen(
                        theme = themeChoice,
                        installedPaths = projectFiles.toSet(),
                        busy = compilerBusy,
                        cppInstalled = cppToolchainInstalled,
                        cppBusy = cppToolchainBusy,
                        message = libraryStatus.ifBlank { cppToolchainMessage },
                        onInstallCpp = {
                            compilerScope.launch {
                                cppToolchainBusy = true
                                cppToolchainMessage = "Downloading and checking the offline Clang toolchain…"
                                try {
                                    val expanded = withContext(Dispatchers.IO) { CppWasmToolchainInstaller.install(context) }
                                    cppToolchainInstalled = CppWasmToolchainInstaller.isInstalled(context)
                                    cppToolchainMessage = if (expanded > 0) "C/C++ compiler installed · " + (expanded / (1024 * 1024)) + " MB extracted" else "C/C++ compiler is already installed."
                                } catch (error: Exception) {
                                    cppToolchainMessage = "Install failed: " + (error.message ?: "unknown error")
                                } finally {
                                    cppToolchainBusy = false
                                }
                            }
                        },
                        onOpenRunner = { showCompiler = true },
                        onInstall = { library ->
                            compilerScope.launch {
                                compilerBusy = true
                                libraryStatus = "Installing " + library.name
                                try {
                                    val installed = withContext(Dispatchers.IO) { WebLibraryInstaller.install(library, workspace) }
                                    projectFiles.clear()
                                    projectFiles.addAll(workspace.listFiles())
                                    libraryStatus = "Installed " + library.name + " · " + installed.size + " files"
                                } catch (error: Exception) {
                                    libraryStatus = "Install failed: " + (error.message ?: "unknown error")
                                } finally {
                                    compilerBusy = false
                                }
                            }
                        }
                    )
                } else if (activeDestination == "Settings") {
                    CodeDevSettingsScreen(
                        displayName = profileName,
                        avatar = profileBitmap,
                        theme = themeChoice,
                        accent = accentArgb,
                        syntaxColors = mapOf("keyword" to keywordArgb, "string" to stringArgb, "comment" to commentArgb, "number" to numberArgb),
                        onNameChange = { profileName = it; preferences.edit().putString("name", it).apply() },
                        onChooseAvatar = { avatarPicker.launch("image/*") },
                        onRemoveAvatar = {
                            runCatching { File(avatarPath).delete() }
                            avatarPath = ""
                            preferences.edit().remove("avatar_path").apply()
                        },
                        onThemeChange = { selected ->
                            themeChoice = selected
                            dark = selected != "light"
                            pureBlack = selected == "black"
                            preferences.edit().putString("theme_choice", selected).putBoolean("pure_black_theme", pureBlack).apply()
                        },
                        onAccentChange = { color ->
                            accentArgb = color
                            preferences.edit().putInt("accent_color", color).apply()
                        },
                        onSyntaxColorChange = { key, color ->
                            when (key) {
                                "keyword" -> { keywordArgb = color; preferences.edit().putInt("syntax_keyword", color).apply() }
                                "string" -> { stringArgb = color; preferences.edit().putInt("syntax_string", color).apply() }
                                "comment" -> { commentArgb = color; preferences.edit().putInt("syntax_comment", color).apply() }
                                "number" -> { numberArgb = color; preferences.edit().putInt("syntax_number", color).apply() }
                            }
                        }
                    )
                }
            }
        }
        if (showPythonInputDialog) AlertDialog(
            onDismissRequest = { showPythonInputDialog = false },
            containerColor = surface,
            title = { Text("Program input", color = foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("If your code calls input(), enter one response per line in the order requested. Leave this blank if the program does not need input.", color = subtle, fontSize = 12.sp, lineHeight = 18.sp)
                    OutlinedTextField(
                        value = compilerStdin,
                        onValueChange = { compilerStdin = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        label = { Text("Input values") },
                        placeholder = { Text("Example: 19") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pythonInputConfirmed = true
                    showPythonInputDialog = false
                    runCurrentFile()
                }) { Text("Run") }
            },
            dismissButton = {
                TextButton(onClick = { showPythonInputDialog = false }) { Text("Cancel") }
            }
        )
        if (showRunOutput) AlertDialog(
            onDismissRequest = { showRunOutput = false },
            containerColor = surface,
            title = { Text("Run output · $fileName", color = foreground) },
            text = {
                Column {
                    if (runError.isNotBlank()) Text(runError, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    if (runOutput.isNotBlank()) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(max = 420.dp)
                                .background(Ink, RoundedCornerShape(12.dp)).padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(runOutput, color = Color(0xFFE8E8E8), fontSize = 11.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    if (runError.isBlank() && runOutput.isBlank()) Text("No output.", color = subtle, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showRunOutput = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { showRunOutput = false; showCompiler = true }) { Text("Open runner") } }
        )
        if (showNewFile) AlertDialog(
            onDismissRequest = { showNewFile = false },
            containerColor = surface,
            title = { Text("Create project file", color = foreground) },
            text = {
                Column {
                    Text("Use a project-relative path, for example src/main.js.", color = subtle, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newFilePath,
                        onValueChange = { newFilePath = it },
                        singleLine = true,
                        label = { Text("File path") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val path = newFilePath.trim().replace('\\', '/')
                    runCatching {
                        require(path.isNotBlank()) { "Enter a file name" }
                        require(path !in projectFiles) { "That file already exists" }
                        workspace.write(path, "")
                        projectFiles.addAll(workspace.listFiles().filterNot { it in projectFiles })
                        activeDestination = "Editor"
                        markEditorActive()
                        fileName = path
                        language = CodeLanguage.fromName(path)
                        editor = androidx.compose.ui.text.input.TextFieldValue("")
                        status = "Created $path"
                        showNewFile = false
                    }.onFailure { status = "Create failed: ${it.localizedMessage ?: "invalid path"}" }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Cancel") } }
        )
        if (showCompiler) androidx.compose.ui.window.Dialog(
            onDismissRequest = { if (!compilerBusy) { showCompiler = false; activeDestination = "Editor" } },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(12.dp).heightIn(max = 760.dp),
                shape = RoundedCornerShape(22.dp),
                color = surface,
                tonalElevation = 8.dp
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Code Runner", color = foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("Compile and execute project files", color = subtle, fontSize = 11.sp)
                        }
                        Text("LOCAL + REMOTE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.background(Accent.copy(alpha = .12f), RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("ONLINE COMPILER", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Text(
                        "Compile and run using a remote compiler. CodeDev discovers real compiler versions live; project source files are sent only after you tap Run Online.",
                        color = subtle, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    if (wandboxBusy) {
                        Spacer(Modifier.height(7.dp))
                        Text("Connecting to Wandbox and checking compiler versions…", color = subtle, fontSize = 10.sp)
                    }
                    val onlineMatches = WandboxService.findCompilers(wandboxCompilers, when (language) {
                        CodeLanguage.JAVASCRIPT -> "JavaScript"
                        CodeLanguage.TYPESCRIPT -> "TypeScript"
                        CodeLanguage.PYTHON -> "Python"
                        CodeLanguage.JAVA -> "Java"
                        CodeLanguage.KOTLIN -> "Kotlin"
                        CodeLanguage.RUST -> "Rust"
                        CodeLanguage.GO -> "Go"
                        CodeLanguage.C -> "C"
                        CodeLanguage.CPP -> "C++"
                        CodeLanguage.CSHARP -> "C#"
                        CodeLanguage.DART -> "Dart"
                        CodeLanguage.SQL -> "SQL"
                        CodeLanguage.SHELL -> "Shell"
                        CodeLanguage.RUBY -> "Ruby"
                        CodeLanguage.PHP -> "PHP"
                        CodeLanguage.SWIFT -> "Swift"
                        else -> language.label
                    })
                    onlineMatches.take(5).forEach { compiler ->
                        Row(
                            Modifier.fillMaxWidth().clickable { selectedWandboxCompiler = compiler }
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedWandboxCompiler?.name == compiler.name,
                                onClick = { selectedWandboxCompiler = compiler },
                                colors = RadioButtonDefaults.colors(selectedColor = Accent)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(compiler.displayName, color = foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(compiler.version, color = subtle, fontSize = 9.sp)
                            }
                        }
                    }
                    if (onlineMatches.isEmpty() && !wandboxBusy) {
                        Text(wandboxError.ifBlank { "No matching online runtime is available for this language right now." }, color = Color(0xFFFFB454), fontSize = 10.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !wandboxBusy,
                            onClick = {
                                compilerScope.launch {
                                    wandboxBusy = true
                                    wandboxError = ""
                                    try {
                                        wandboxCompilers = withContext(Dispatchers.IO) { WandboxService.fetchCompilers() }
                                        val name = when (language) {
                                            CodeLanguage.JAVASCRIPT -> "JavaScript"
                                            CodeLanguage.TYPESCRIPT -> "TypeScript"
                                            CodeLanguage.PYTHON -> "Python"
                                            CodeLanguage.JAVA -> "Java"
                                            CodeLanguage.KOTLIN -> "Kotlin"
                                            CodeLanguage.RUST -> "Rust"
                                            CodeLanguage.GO -> "Go"
                                            CodeLanguage.C -> "C"
                                            CodeLanguage.CPP -> "C++"
                                            CodeLanguage.CSHARP -> "C#"
                                            CodeLanguage.DART -> "Dart"
                                            CodeLanguage.SQL -> "SQL"
                                            CodeLanguage.SHELL -> "Shell"
                                            CodeLanguage.RUBY -> "Ruby"
                                            CodeLanguage.PHP -> "PHP"
                                            CodeLanguage.SWIFT -> "Swift"
                                            else -> language.label
                                        }
                                        selectedWandboxCompiler = WandboxService.findCompilers(wandboxCompilers, name).firstOrNull()
                                    } catch (error: Exception) {
                                        wandboxError = error.message ?: "Could not refresh online compilers."
                                    } finally {
                                        wandboxBusy = false
                                    }
                                }
                            }
                        ) { Text("Refresh versions") }
                        Button(
                            enabled = !compilerBusy && !wandboxBusy && selectedWandboxCompiler != null,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val compiler = selectedWandboxCompiler ?: return@Button
                                compilerScope.launch {
                                    compilerBusy = true
                                    compilerError = ""
                                    compilerOutput = ""
                                    try {
                                        val sources = withContext(Dispatchers.IO) {
                                            workspace.readAll().toMutableMap().apply { put(fileName, code) }
                                        }
                                        val result = withContext(Dispatchers.IO) {
                                            WandboxService.execute(
                                                compiler = compiler,
                                                source = code,
                                                stdin = compilerStdin,
                                                projectFiles = sources,
                                                entryPath = fileName
                                            )
                                        }
                                        compilerOutput = result.output + "\n\nExit code: " + (result.exitCode?.toString() ?: "unknown")
                                        status = if (result.succeeded) "Online run completed successfully" else "Online run finished with errors"
                                    } catch (error: Exception) {
                                        compilerError = error.message ?: "Online execution failed."
                                    } finally {
                                        compilerBusy = false
                                    }
                                }
                            }
                        ) { Text(if (compilerBusy) "Running online…" else "Run Online") }
                    }
                    if (wandboxError.isNotBlank() && onlineMatches.isNotEmpty()) {
                        Text(wandboxError, color = Color(0xFFFFB454), fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Divider(color = Line)
                    Spacer(Modifier.height(12.dp))
                    if (language == CodeLanguage.C || language == CodeLanguage.CPP) {
                        Divider(color = Line)
                        Text("ON-DEVICE C / C++", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(
                            "Optional local Clang toolchain. It downloads once into CodeDev's private storage; after installation, C and C++ compile and run on this phone without sending source code to a server.",
                            color = subtle, fontSize = 10.sp, lineHeight = 15.sp
                        )
                        if (cppToolchainInstalled) {
                            Button(
                                enabled = !cppToolchainBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    showCompiler = false
                                    showCppOfflineRunner = true
                                }
                            ) { Text("Run ${language.label} Offline") }
                        } else {
                            Button(
                                enabled = !cppToolchainBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    compilerScope.launch {
                                        cppToolchainBusy = true
                                        cppToolchainMessage = "Downloading and installing Clang locally…"
                                        try {
                                            val expanded = withContext(Dispatchers.IO) {
                                                CppWasmToolchainInstaller.install(context)
                                            }
                                            cppToolchainInstalled = CppWasmToolchainInstaller.isInstalled(context)
                                            cppToolchainMessage = if (expanded == 0L) {
                                                "Offline compiler is already installed."
                                            } else {
                                                "Offline compiler installed · %.1f MB unpacked".format(expanded / (1024.0 * 1024.0))
                                            }
                                        } catch (error: Exception) {
                                            cppToolchainMessage = error.message ?: "Offline compiler installation failed."
                                        } finally {
                                            cppToolchainBusy = false
                                        }
                                    }
                                }
                            ) { Text(if (cppToolchainBusy) "Installing offline compiler…" else "Install C/C++ Offline Compiler") }
                        }
                        if (cppToolchainMessage.isNotBlank()) {
                            Text(cppToolchainMessage, color = if (cppToolchainInstalled) Color(0xFF55C7A5) else subtle, fontSize = 10.sp)
                        }
                    }
                    if (language == CodeLanguage.PYTHON) {
                        Text("ON-DEVICE PYTHON", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(
                            "CPython 3.11 runs inside CodeDev. No compiler URL, account or internet connection is needed. Only run code you trust; it executes inside the app process.",
                            color = subtle,
                            fontSize = 10.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = compilerStdin,
                            onValueChange = { compilerStdin = it },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            label = { Text("Python input (stdin)") },
                            placeholder = { Text("One input value per line") }
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = !compilerBusy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                compilerScope.launch {
                                    compilerBusy = true
                                    compilerError = ""
                                    compilerOutput = ""
                                    try {
                                        val result = withContext(Dispatchers.IO) {
                                            LocalPythonRunner.execute(context, code, compilerStdin)
                                        }
                                        compilerOutput = buildString {
                                            if (result.output.isNotBlank()) append(result.output.trimEnd())
                                            if (result.error.isNotBlank()) {
                                                if (isNotEmpty()) append("\n\n")
                                                append(result.error.trimEnd())
                                            }
                                            if (isBlank()) append("Program finished with no output.")
                                            append("\n\nExit code: ")
                                            append(if (result.succeeded) "0" else "1")
                                        }
                                        status = if (result.succeeded) "Python finished locally" else "Python finished with errors"
                                    } catch (error: Exception) {
                                        compilerError = error.message ?: "Local Python execution failed"
                                    } finally {
                                        compilerBusy = false
                                    }
                                }
                            }
                        ) { Text(if (compilerBusy) "Running locally…" else "Run Python on this device") }
                        Spacer(Modifier.height(16.dp))
                        Divider(color = Line)
                        Spacer(Modifier.height(12.dp))
                    }
                    Text("Alternative compiler endpoint (Piston-compatible)", color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = compilerEndpoint,
                        onValueChange = { compilerEndpoint = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Your compiler server URL") },
                        placeholder = { Text("https://your-own-compiler-host") }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = compilerToken,
                        onValueChange = { compilerToken = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Authorization token (optional)") }
                    )
                    Text("Code is sent to this server only after you tap Run. Use a server you trust; the token stays in this screen and is not saved.", color = subtle, fontSize = 10.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            enabled = !compilerBusy && compilerEndpoint.isNotBlank(),
                            onClick = {
                                compilerScope.launch {
                                    compilerBusy = true
                                    compilerError = ""
                                    try {
                                        val loaded = withContext(Dispatchers.IO) {
                                            CompilerService.fetchRuntimes(compilerEndpoint, compilerToken)
                                        }
                                        compilerRuntimes = loaded
                                        val preferred = when (language) {
                                            CodeLanguage.HTML -> "html"
                                            CodeLanguage.CSS -> "css"
                                            CodeLanguage.JAVASCRIPT -> "javascript"
                                            CodeLanguage.TYPESCRIPT -> "typescript"
                                            CodeLanguage.PYTHON -> "python"
                                            CodeLanguage.JAVA -> "java"
                                            CodeLanguage.KOTLIN -> "kotlin"
                                            CodeLanguage.RUST -> "rust"
                                            CodeLanguage.GO -> "go"
                                            CodeLanguage.C -> "c"
                                            CodeLanguage.CPP -> "cpp"
                                            CodeLanguage.CSHARP -> "csharp"
                                            CodeLanguage.DART -> "dart"
                                            CodeLanguage.JSON -> "json"
                                            CodeLanguage.SQL -> "sql"
                                            CodeLanguage.SHELL -> "bash"
                                            CodeLanguage.RUBY -> "ruby"
                                            CodeLanguage.PHP -> "php"
                                            CodeLanguage.SWIFT -> "swift"
                                            CodeLanguage.TEXT -> ""
                                        }
                                        selectedCompilerRuntime = loaded.firstOrNull {
                                            it.language.equals(preferred, true) || it.aliases.any { alias -> alias.equals(preferred, true) }
                                        } ?: loaded.firstOrNull()
                                        compilerRuntimeQuery = selectedCompilerRuntime?.label.orEmpty()
                                        status = "Loaded ${loaded.size} compiler runtimes"
                                    } catch (error: Exception) {
                                        compilerError = error.message ?: "Could not load compiler runtimes"
                                    } finally {
                                        compilerBusy = false
                                    }
                                }
                            }
                        ) { Text(if (compilerBusy) "Connecting…" else "Load languages") }
                        Text("${compilerRuntimes.size} runtimes", color = subtle, fontSize = 11.sp)
                    }
                    if (compilerRuntimes.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = compilerRuntimeQuery,
                            onValueChange = { compilerRuntimeQuery = it; selectedCompilerRuntime = null },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Choose language and version") },
                            placeholder = { Text("Search Python, Rust, Kotlin, C++…") }
                        )
                        compilerRuntimes.filter {
                            compilerRuntimeQuery.isBlank() ||
                                it.label.contains(compilerRuntimeQuery, true) ||
                                it.aliases.any { alias -> alias.contains(compilerRuntimeQuery, true) }
                        }.take(8).forEach { runtime ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selectedCompilerRuntime = runtime
                                    compilerRuntimeQuery = runtime.label
                                }.padding(vertical = 7.dp, horizontal = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(runtime.label, Modifier.weight(1f), color = if (selectedCompilerRuntime == runtime) Accent else foreground, fontSize = 12.sp)
                                if (selectedCompilerRuntime == runtime) Text("SELECTED", color = Accent, fontSize = 9.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = compilerStdin,
                            onValueChange = { compilerStdin = it },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2,
                            label = { Text("Program input (stdin)") },
                            placeholder = { Text("Optional input for your program") }
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            enabled = !compilerBusy && selectedCompilerRuntime != null,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val runtime = selectedCompilerRuntime ?: return@Button
                                compilerScope.launch {
                                    compilerBusy = true
                                    compilerError = ""
                                    compilerOutput = ""
                                    try {
                                        val sources = withContext(Dispatchers.IO) {
                                            workspace.readAll().toMutableMap().apply { put(fileName, code) }
                                        }
                                        val result = withContext(Dispatchers.IO) {
                                            CompilerService.execute(
                                                endpoint = compilerEndpoint,
                                                token = compilerToken,
                                                runtime = runtime,
                                                projectFiles = sources,
                                                entryPath = fileName,
                                                stdin = compilerStdin
                                            )
                                        }
                                        compilerOutput = result.output + "\n\nExit code: " + (result.exitCode?.toString() ?: "unknown")
                                        status = if (result.succeeded) "Program finished successfully" else "Program finished with errors"
                                    } catch (error: Exception) {
                                        compilerError = error.message ?: "Execution failed"
                                    } finally {
                                        compilerBusy = false
                                    }
                                }
                            }
                        ) { Text(if (compilerBusy) "Running…" else "Run current project") }
                    }
                    if (compilerError.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(compilerError, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    }
                    if (compilerOutput.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("OUTPUT", color = subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Box(Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(10.dp)).padding(12.dp)) {
                            Text(compilerOutput, color = Color(0xFFD6E4EC), fontSize = 11.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Offline: HTML/CSS/JavaScript preview and embedded Python. Online: supported languages through Wandbox, plus your own Piston-compatible endpoint. C/C++ offline toolchain is a separate install target and is not marked as available until the native compiler is installed.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { if (!compilerBusy) { showCompiler = false; activeDestination = "Editor" } }, modifier = Modifier.align(Alignment.End)) { Text("Close") }
                }
            }
        }
        if (showCppOfflineRunner) androidx.compose.ui.window.Dialog(
            onDismissRequest = { showCppOfflineRunner = false; activeDestination = "Editor" },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                color = surface,
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Line)
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Offline C/C++", color = foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Clang · WebAssembly · on this device", color = subtle, fontSize = 10.sp)
                        }
                        TextButton(onClick = { showCppOfflineRunner = false; activeDestination = "Editor" }) { Text("Close") }
                    }
                    val cppSources = workspace.readAll().filterKeys { path ->
                        path.substringAfterLast('.', "").lowercase() in setOf("c", "h", "cc", "cpp", "cxx", "hpp", "hxx")
                    }.toMutableMap().apply { put(fileName, code) }
                    val runnerHtml = CppOfflineRunnerPage.build(
                        language = if (language == CodeLanguage.C) "c" else "cpp",
                        source = code,
                        entryPath = fileName,
                        projectFiles = cppSources
                    )
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val uri = request?.url ?: return null
                                        if (uri.host == "codedev.local" && uri.path?.startsWith("/toolchain/") == true) {
                                            return CppWasmToolchainInstaller.serve(ctx, uri.path!!)
                                        }
                                        if (uri.scheme == "data" || uri.scheme == "about") return null
                                        if (uri.host == "codedev.local") return null
                                        // YoWASP downloads its pinned Clang WebAssembly runtime from jsDelivr.
                                        // Permit only this exact package/version path; all other remote requests stay blocked.
                                        if (
                                            uri.scheme == "https" &&
                                            uri.host == "cdn.jsdelivr.net" &&
                                            uri.path?.startsWith("/npm/@yowasp/clang@"+CppWasmToolchainInstaller.VERSION+"/") == true &&
                                            request?.method == "GET"
                                        ) return null
                                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                settings.setSupportMultipleWindows(false)
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.safeBrowsingEnabled = true
                                setBackgroundColor(android.graphics.Color.rgb(9, 8, 13))
                                loadDataWithBaseURL(
                                    "https://codedev.local/runner/",
                                    runnerHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                        }
                    )
                }
            }
        }
        val cursorLine = editor.text
            .substring(0, editor.selection.start.coerceIn(0, editor.text.length))
            .count { it == '\n' } + 1
        LaunchedEffect(
            fileName, displayFileName, language, cursorLine, activeDestination, editorPresenceActive,
            projectFiles.size, showPreview, showCompiler, compilerBusy, extractingArchive, compilerRuntimes.size
        ) {
            delay(350)
            val editorOpen = editorPresenceActive && activeDestination == "Editor" &&
                !showPreview && !showCompiler
            val editingLanguage = editorOpen && language != CodeLanguage.TEXT
            val frameworkAsset = if (editingLanguage) DiscordLanguageAssets.frameworkKeyFor(workspace.readAll()) else null
            val languageAsset = if (editingLanguage) frameworkAsset ?: DiscordLanguageAssets.keyFor(language.name) else null
            val largeAsset = languageAsset ?: "codedev"
            val details = when {
                editorOpen -> "Editing " + displayFileName
                showPreview -> "Previewing web project"
                showCompiler && compilerBusy -> "Running a project"
                showCompiler -> "Code runner"
                activeDestination == "Files" -> "Browsing project files"
                activeDestination == "Tools" -> "Using project tools"
                activeDestination == "Languages" -> "Managing languages"
                activeDestination == "Settings" -> "Customizing workspace"
                activeDestination == "Terminal" -> "Project terminal"
                else -> "Code workspace"
            }
            val presenceState = when {
                editorOpen -> language.label + " • " + displayFileName + " • Line " + cursorLine
                showPreview -> "HTML · CSS · JavaScript preview"
                showCompiler && compilerBusy -> "Compiling and running"
                showCompiler -> "Local and remote runtimes"
                activeDestination == "Files" -> projectFiles.size.toString() + " project files"
                activeDestination == "Tools" && extractingArchive -> "Extracting project archive"
                activeDestination == "Tools" -> "Project utilities"
                activeDestination == "Languages" && compilerBusy -> "Installing project library"
                activeDestination == "Languages" -> projectFiles.count { it.startsWith("vendor/") }.toString() + " library files installed"
                activeDestination == "Settings" -> "Editor preferences"
                activeDestination == "Terminal" -> "Terminal · project commands"
                else -> "Ready to build"
            }
            runCatching {
                DiscordPresenceBridge.updatePresence(
                    details.take(128), presenceState.take(128), largeAsset,
                    if (languageAsset != null) language.label else "CodeDev",
                    if (languageAsset != null) "codedev" else ""
                )
                discordStatus = "Automatic · " + details + " · " + presenceState
            }.onFailure {
                discordStatus = "Presence unavailable: " + (it.localizedMessage ?: "unknown error")
            }
        }
        LaunchedEffect(showDiscord) {
            if (showDiscord) {
                while (true) {
                    discordStatus = runCatching { DiscordPresenceBridge.status() }
                        .getOrElse { it.localizedMessage ?: "Discord status unavailable" }
                    delay(700)
                }
            }
        }
        if (showDiscord) AlertDialog(
            onDismissRequest = { showDiscord = false },
            containerColor = surface,
            title = { Text("Discord Rich Presence", color = foreground) },
            text = {
                Column {
                    Text(
                        "Rich Presence is automatic; there is no activation switch. It follows the editor, open file, line number, preview, tools and library manager. Language artwork is the large image with the CodeDev badge; when no language is active, CodeDev artwork appears by itself. The session timer stays continuous when you switch files or languages.",
                        color = subtle
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(discordStatus, color = Accent, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Theme and editor colors are available in Settings.", color = subtle, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiscord = false }) { Text("Close") }
            }
        )
    }
}


@Composable
private fun CodeDevWelcomeScreen(initialName: String, onContinue: (String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var showNameError by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Accent, onBackground = Bright,
        onSurface = Bright, secondary = Blue
    )) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Ink).padding(horizontal = 22.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val compact = maxHeight < 700.dp
            Column(
                Modifier.fillMaxWidth().widthIn(max = 460.dp)
                    .background(Panel, RoundedCornerShape(26.dp))
                    .border(1.dp, Line, RoundedCornerShape(26.dp))
                    .padding(if (compact) 22.dp else 28.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Box(Modifier.size(58.dp).background(Accent.copy(alpha = .14f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                    Text("</>", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.height(26.dp))
                Text("WELCOME TO", color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("CodeDev", color = Bright, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(9.dp))
                Text("Your code. Your workspace.\nBuild something worth sharing.", color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
                Spacer(Modifier.height(26.dp))
                Text("Set up your workspace", color = Bright, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; showNameError = false },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Your display name") },
                    placeholder = { Text("Developer") },
                    shape = RoundedCornerShape(13.dp),
                    isError = showNameError,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent, unfocusedBorderColor = Line,
                        focusedLabelColor = Accent, cursorColor = Accent
                    )
                )
                Spacer(Modifier.height(7.dp))
                Text("No account or password required. Your projects stay on this device.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                if (showNameError) {
                    Spacer(Modifier.height(5.dp))
                    Text("Enter a display name to continue.", color = Color(0xFFFF8A9B), fontSize = 11.sp)
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = { if (name.isBlank()) showNameError = true else onContinue(name.trim()) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF210D1A))
                ) {
                    Text("Open my workspace", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(16.dp))
                Text("HTML  ·  CSS  ·  JavaScript  ·  Python  ·  C++", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun HeaderAction(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Accent else Raised
    val fg = if (primary) Color(0xFF080808) else Bright
    Text(label, Modifier.background(bg, RoundedCornerShape(9.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

internal fun completionSuggestions(code: String, cursor: Int, language: CodeLanguage): List<String> {
    val safeCursor = cursor.coerceIn(0, code.length)
    val before = code.substring(0, safeCursor)
    val token = Regex("[A-Za-z_][A-Za-z0-9_]*$").find(before)?.value.orEmpty()
    val prefixStart = safeCursor - token.length
    val context = before.substring(0, prefixStart)
    val line = context.substringAfterLast('\n')

    // Suppress completion while the cursor is inside a comment or quoted string.
    fun insideCommentOrString(source: String): Boolean {
        var quote: Char? = null
        var escaped = false
        var lineComment = false
        var blockComment = false
        var i = 0
        while (i < source.length) {
            val ch = source[i]
            val nextChar = source.getOrNull(i + 1)
            if (lineComment) {
                if (ch == '\n') lineComment = false
            } else if (blockComment) {
                if (ch == '*' && nextChar == '/') { blockComment = false; i++ }
                else if (language == CodeLanguage.HTML && ch == '-' && source.startsWith("-->", i)) { blockComment = false; i += 2 }
            } else if (quote != null) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == quote) quote = null
            } else {
                when {
                    ch == '"' || ch == '\'' || ch.code == 96 -> quote = ch
                    ch == '/' && nextChar == '/' -> { lineComment = true; i++ }
                    ch == '/' && nextChar == '*' -> { blockComment = true; i++ }
                    ch == '#' && language in setOf(CodeLanguage.PYTHON, CodeLanguage.SHELL, CodeLanguage.RUBY) -> lineComment = true
                    ch == '-' && nextChar == '-' && language == CodeLanguage.SQL -> { lineComment = true; i++ }
                    ch == '<' && source.startsWith("!--", i + 1) && language == CodeLanguage.HTML -> { blockComment = true; i += 3 }
                }
            }
            i++
        }
        return quote != null || lineComment || blockComment
    }
    if (insideCommentOrString(context)) return emptyList()

    val keywords = when (language) {
        CodeLanguage.HTML -> listOf("html", "head", "body", "main", "header", "footer", "nav", "section", "article", "aside", "div", "span", "p", "h1", "h2", "h3", "button", "a", "img", "form", "input", "label", "textarea", "select", "option", "script", "style", "link", "meta", "table", "ul", "li", "canvas", "video", "audio")
        CodeLanguage.CSS -> listOf("display", "flex", "grid", "block", "inline", "none", "position", "relative", "absolute", "fixed", "sticky", "color", "background", "background-color", "padding", "margin", "border", "border-radius", "font-size", "font-family", "font-weight", "width", "height", "min-width", "max-width", "gap", "align-items", "justify-content", "place-items", "overflow", "opacity", "transition", "transform", "box-shadow", "z-index", "cursor")
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> listOf("const", "let", "var", "function", "return", "class", "extends", "new", "this", "if", "else", "for", "while", "switch", "case", "break", "continue", "try", "catch", "throw", "async", "await", "Promise", "import", "export", "from", "default", "interface", "type", "enum", "public", "private", "readonly", "typeof", "instanceof", "true", "false", "null", "undefined")
        CodeLanguage.PYTHON -> listOf("def", "class", "return", "print", "input", "self", "import", "from", "as", "if", "elif", "else", "for", "while", "break", "continue", "async", "await", "with", "try", "except", "finally", "raise", "pass", "lambda", "yield", "True", "False", "None", "and", "or", "not", "in", "is", "range", "len", "enumerate", "zip", "map", "filter", "sorted", "sum", "min", "max", "any", "all", "isinstance", "super")
        CodeLanguage.JAVA -> listOf("public", "private", "protected", "class", "static", "final", "void", "int", "long", "double", "float", "boolean", "char", "String", "return", "new", "this", "super", "import", "package", "interface", "extends", "implements", "enum", "record", "var", "if", "else", "for", "while", "try", "catch", "throw", "throws", "synchronized")
        CodeLanguage.KOTLIN -> listOf("fun", "val", "var", "class", "data", "sealed", "when", "if", "else", "return", "println", "suspend", "object", "companion", "interface", "override", "private", "public", "internal", "protected", "package", "import", "is", "in", "as", "null", "true", "false", "try", "catch", "finally", "throw", "listOf", "mutableListOf", "mapOf", "setOf", "arrayOf")
        CodeLanguage.RUST -> listOf("fn", "let", "mut", "pub", "struct", "impl", "enum", "trait", "match", "use", "mod", "self", "Self", "crate", "super", "where", "move", "async", "await", "loop", "while", "for", "in", "if", "else", "return", "println!", "format!", "vec!", "Some", "None", "Ok", "Err", "Result", "Option", "String", "Vec", "HashMap")
        CodeLanguage.GO -> listOf("package", "import", "func", "var", "const", "type", "struct", "interface", "return", "go", "defer", "chan", "select", "range", "map", "make", "new", "append", "len", "cap", "nil", "true", "false", "error", "string", "int", "byte", "rune")
        CodeLanguage.C, CodeLanguage.CPP -> listOf("include", "stdio.h", "stdlib.h", "string.h", "iostream", "vector", "string", "array", "map", "unordered_map", "set", "algorithm", "memory", "utility", "int", "char", "float", "double", "void", "bool", "auto", "const", "constexpr", "main", "return", "printf", "scanf", "cout", "cin", "cerr", "endl", "namespace", "using", "class", "struct", "public", "private", "template", "typename", "nullptr", "true", "false")
        CodeLanguage.CSHARP -> listOf("using", "namespace", "public", "private", "protected", "internal", "class", "struct", "record", "static", "void", "string", "int", "bool", "var", "return", "new", "async", "await", "Task", "List", "Dictionary", "if", "else", "foreach", "while", "try", "catch", "throw")
        CodeLanguage.DART -> listOf("import", "export", "class", "extends", "implements", "with", "void", "final", "const", "var", "late", "return", "async", "await", "Future", "Stream", "Widget", "State", "BuildContext", "List", "Map", "Set", "if", "else", "for", "while")
        CodeLanguage.JSON -> listOf("true", "false", "null")
        CodeLanguage.SQL -> listOf("SELECT", "FROM", "WHERE", "JOIN", "LEFT JOIN", "INNER JOIN", "ON", "AS", "INSERT INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE TABLE", "ALTER TABLE", "DROP TABLE", "ORDER BY", "GROUP BY", "HAVING", "LIMIT", "DISTINCT", "COUNT", "SUM", "AVG", "AND", "OR", "NOT", "NULL")
        CodeLanguage.SHELL -> listOf("echo", "printf", "if", "then", "elif", "else", "fi", "for", "while", "do", "done", "case", "esac", "export", "local", "readonly", "function", "return", "exit", "cd", "pwd", "ls", "grep", "find", "mkdir", "rm", "cp", "mv")
        CodeLanguage.RUBY -> listOf("def", "class", "module", "end", "puts", "print", "require", "return", "if", "elsif", "else", "unless", "each", "map", "select", "nil", "true", "false", "self", "attr_reader", "attr_writer", "attr_accessor")
        CodeLanguage.PHP -> listOf("function", "class", "public", "private", "protected", "static", "return", "echo", "print", "foreach", "namespace", "use", "new", "extends", "implements", "if", "else", "elseif", "try", "catch", "null", "true", "false")
        CodeLanguage.SWIFT -> listOf("func", "let", "var", "class", "struct", "enum", "protocol", "extension", "import", "return", "guard", "async", "await", "throws", "try", "catch", "self", "Self", "nil", "true", "false", "private", "public", "internal", "override")
        CodeLanguage.TEXT -> listOf("TODO", "NOTE")
    }

    val members = when (language) {
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> when {
            Regex("""\bconsole\s*\.\s*$""").containsMatchIn(context) -> listOf("log", "info", "warn", "error", "debug", "table", "assert", "time", "timeEnd", "group", "clear")
            Regex("""\bdocument\s*\.\s*$""").containsMatchIn(context) -> listOf("querySelector", "querySelectorAll", "getElementById", "getElementsByClassName", "createElement", "createTextNode", "addEventListener", "removeEventListener", "body", "head", "title", "cookie")
            Regex("""\bwindow\s*\.\s*$""").containsMatchIn(context) -> listOf("document", "location", "history", "localStorage", "sessionStorage", "innerWidth", "innerHeight", "setTimeout", "setInterval", "requestAnimationFrame", "fetch", "alert", "confirm")
            Regex("""\bMath\s*\.\s*$""").containsMatchIn(context) -> listOf("abs", "ceil", "floor", "max", "min", "pow", "random", "round", "sqrt", "trunc", "PI", "E", "sin", "cos", "tan")
            Regex("""\bJSON\s*\.\s*$""").containsMatchIn(context) -> listOf("parse", "stringify")
            Regex("""\bArray\s*\.\s*$""").containsMatchIn(context) -> listOf("from", "isArray", "of")
            Regex("""\bPromise\s*\.\s*$""").containsMatchIn(context) -> listOf("all", "allSettled", "any", "race", "reject", "resolve")
            Regex("""\b[A-Za-z_$][\w$]*\s*\.\s*$""").containsMatchIn(context) -> listOf("length", "map", "filter", "find", "findIndex", "forEach", "reduce", "some", "every", "includes", "indexOf", "slice", "splice", "push", "pop", "shift", "unshift", "join", "split", "toString", "toLowerCase", "toUpperCase", "trim", "then", "catch", "finally")
            else -> emptyList()
        }
        CodeLanguage.PYTHON -> when {
            Regex("""\bmath\s*\.\s*$""").containsMatchIn(context) -> listOf("sqrt", "ceil", "floor", "pi", "e", "sin", "cos", "tan", "factorial", "pow", "log")
            Regex("""\b(json|os|sys|re|random|datetime)\s*\.\s*$""").containsMatchIn(context) -> listOf("loads", "dumps", "load", "dump", "path", "getcwd", "listdir", "environ", "argv", "exit", "search", "match", "findall", "sub", "randint", "choice", "shuffle", "now", "today", "strftime")
            Regex("""\b[A-Za-z_]\w*\s*\.\s*$""").containsMatchIn(context) -> listOf("append", "extend", "insert", "remove", "pop", "clear", "copy", "count", "index", "sort", "reverse", "keys", "values", "items", "get", "update", "split", "join", "strip", "replace", "startswith", "endswith", "lower", "upper", "format")
            else -> emptyList()
        }
        CodeLanguage.C, CodeLanguage.CPP -> when {
            Regex("""\bstd\s*::\s*$""").containsMatchIn(context) -> listOf("cout", "cin", "cerr", "endl", "string", "vector", "array", "map", "unordered_map", "set", "sort", "find", "move", "unique_ptr", "shared_ptr", "optional", "pair")
            else -> emptyList()
        }
        CodeLanguage.CSS -> when {
            Regex(""":[ \t]*[A-Za-z-]*$""").containsMatchIn(line) -> listOf("auto", "none", "block", "inline", "flex", "grid", "absolute", "relative", "fixed", "center", "start", "end", "solid", "transparent", "inherit", "initial", "unset", "cover", "contain", "pointer", "hidden")
            Regex("""[.#A-Za-z0-9_-]+\s*\{\s*[A-Za-z-]*$""").containsMatchIn(line) -> keywords
            else -> emptyList()
        }
        else -> emptyList()
    }

    val html = if (language == CodeLanguage.HTML) when {
        Regex("""<\s*/?[A-Za-z0-9-]*$""").containsMatchIn(before) -> keywords
        Regex("""<\s*[A-Za-z][^<>]*\s+[A-Za-z-]*$""").containsMatchIn(before) -> listOf("class", "id", "style", "title", "role", "href", "src", "alt", "type", "name", "value", "placeholder", "disabled", "checked", "required", "aria-label", "data-testid", "target", "rel", "width", "height")
        else -> emptyList()
    } else emptyList()

    val declarations = when (language) {
        CodeLanguage.PYTHON -> Regex("""(?m)^\s*(?:def|class)\s+([A-Za-z_]\w*)|^\s*([A-Za-z_]\w*)\s*=""")
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> Regex("""\b(?:const|let|var|function|class|interface|type|enum)\s+([A-Za-z_$][\w$]*)|(?:^|[,{\s])([A-Za-z_$][\w$]*)\s*=""")
        CodeLanguage.RUST -> Regex("""\b(?:fn|let|mut|struct|enum|trait|type|const|static)\s+([A-Za-z_]\w*)""")
        CodeLanguage.GO -> Regex("""\b(?:func|var|const|type)\s+([A-Za-z_]\w*)""")
        else -> Regex("""\b(?:class|struct|interface|void|int|String|var|val|fun|func|public|private|static|final)\s+([A-Za-z_]\w*)""")
    }
    val localSymbols = declarations.findAll(code).mapNotNull { match ->
        match.groupValues.drop(1).firstOrNull(String::isNotBlank)
    }.toList().asReversed()
    val parameters = Regex("""(?:fun|fn|def|function|func)\s+[A-Za-z_]\w*\s*\(([^)]*)\)""")
        .findAll(code).flatMap { match ->
            Regex("""[A-Za-z_]\w*""").findAll(match.groupValues[1]).map { it.value }
        }.toList()

    val pool = (html + members + localSymbols + parameters + keywords).distinct()
    if (token.isBlank() && members.isEmpty() && html.isEmpty()) return emptyList()
    return pool.asSequence()
        .filter { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }
        .distinct()
        .sortedWith(
            compareBy<String> { if (localSymbols.contains(it) || parameters.contains(it)) 0 else if (members.contains(it) || html.contains(it)) 1 else 2 }
                .thenBy { it.length }
                .thenBy { it.lowercase() }
        )
        .take(9)
        .toList()
}
