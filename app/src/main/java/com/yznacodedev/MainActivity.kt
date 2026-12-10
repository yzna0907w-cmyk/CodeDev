package com.yznacodedev

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

private val Ink = Color(0xFF0B0E12)
private val Panel = Color(0xFF121820)
private val Raised = Color(0xFF19232D)
private val Line = Color(0xFF263341)
private val Muted = Color(0xFF8493A3)
private val Bright = Color(0xFFE8EEF5)
private val Accent = Color(0xFF78DCC8)
private val Blue = Color(0xFF83B7FF)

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
        discordHandler.post(discordCallbackLoop)
        setContent { CodeDevApp() }
    }

    override fun onDestroy() {
        discordHandler.removeCallbacks(discordCallbackLoop)
        if (!isChangingConfigurations) {
            runCatching {
                DiscordPresenceBridge.clearPresence()
                DiscordPresenceBridge.runCallbacks()
                DiscordPresenceBridge.shutdown()
            }
        }
        super.onDestroy()
    }
}

private enum class CodeLanguage(val label: String, val extension: String) {
    HTML("HTML", "html"), CSS("CSS", "css"), JAVASCRIPT("JavaScript", "js"),
    KOTLIN("Kotlin", "kt"), CPP("C++", "cpp"), C("C", "c"), TEXT("Text", "txt");

    companion object {
        fun fromName(name: String): CodeLanguage = when (name.substringAfterLast('.', "").lowercase()) {
            "html", "htm" -> HTML
            "css" -> CSS
            "js", "mjs" -> JAVASCRIPT
            "kt", "kts" -> KOTLIN
            "c", "h" -> C
            "cc", "cpp", "cxx", "hpp" -> CPP
            else -> TEXT
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeDevApp() {
    val context = LocalContext.current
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
    var showFiles by remember { mutableStateOf(false) }
    var showDiscord by remember { mutableStateOf(false) }
    var showCompiler by remember { mutableStateOf(false) }
    var activeDestination by remember { mutableStateOf("Editor") }
    var discordStatus by remember { mutableStateOf("Ready to enable Rich Presence") }
    var discordPresenceEnabled by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var dark by remember { mutableStateOf(true) }
    var undoHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var redoHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    val code = editor.text

    fun updateEditor(next: androidx.compose.ui.text.input.TextFieldValue) {
        if (next.text != editor.text) {
            undoHistory = (undoHistory + editor.text).takeLast(100)
            redoHistory = emptyList()
        }
        editor = next
    }

    fun undo() {
        if (undoHistory.isNotEmpty()) {
            val previous = undoHistory.last()
            redoHistory = redoHistory + editor.text
            undoHistory = undoHistory.dropLast(1)
            editor = androidx.compose.ui.text.input.TextFieldValue(previous)
            status = "Undo"
        }
    }

    fun redo() {
        if (redoHistory.isNotEmpty()) {
            val next = redoHistory.last()
            undoHistory = (undoHistory + editor.text).takeLast(100)
            redoHistory = redoHistory.dropLast(1)
            editor = androidx.compose.ui.text.input.TextFieldValue(next)
            status = "Redo"
        }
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

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.use { editor = androidx.compose.ui.text.input.TextFieldValue(BufferedReader(InputStreamReader(it)).readText()) }
                ?: error("Could not read this file")
            fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "untitled"
            language = CodeLanguage.fromName(fileName)
            workspace.write(fileName, editor.text)
            if (fileName !in projectFiles) projectFiles.add(fileName)
            status = "Imported $fileName"
        }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(code) }
                ?: error("Could not save this file")
            fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: fileName
            language = CodeLanguage.fromName(fileName)
            workspace.write(fileName, code)
            if (fileName !in projectFiles) projectFiles.add(fileName)
            status = "Saved $fileName"
        }.onFailure { status = "Save failed: ${it.localizedMessage ?: "unknown error"}" }
    }

    val pageBg = if (dark) Ink else Color(0xFFF4F6F8)
    val surface = if (dark) Panel else Color.White
    val foreground = if (dark) Bright else Color(0xFF17212B)
    val subtle = if (dark) Muted else Color(0xFF687887)
    MaterialTheme(colorScheme = if (dark) darkColorScheme(
        background = pageBg, surface = surface, primary = Accent, onBackground = foreground,
        onSurface = foreground, secondary = Blue
    ) else lightColorScheme(primary = Color(0xFF087E70))) {
        Scaffold(
            containerColor = pageBg,
            topBar = {
                Column(Modifier.background(surface)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("CodeDev", color = foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("A focused space for building", color = subtle, fontSize = 11.sp)
                        }
                        HeaderAction("Explorer") { showFiles = true }
                        Spacer(Modifier.width(6.dp))
                        HeaderAction("Save") {
                            runCatching { workspace.write(fileName, code) }
                                .onSuccess { status = "Saved $fileName in project" }
                                .onFailure { status = "Save failed: ${it.localizedMessage ?: "unknown error"}" }
                        }
                        Spacer(Modifier.width(6.dp))
                        HeaderAction("Run", true) { showPreview = true }
                        Spacer(Modifier.width(6.dp))
                        HeaderAction("Tools") { showCompiler = true }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(46.dp).border(width = 1.dp, color = Line.copy(alpha = .65f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.padding(start = 16.dp).size(7.dp).background(Accent, CircleShape))
                        Text(fileName, Modifier.weight(1f).padding(start = 9.dp), color = foreground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(language.label, Modifier.padding(horizontal = 12.dp).background(Raised, RoundedCornerShape(7.dp)).padding(horizontal = 10.dp, vertical = 6.dp), color = Accent, fontSize = 11.sp)
                    }
                }
            },
            bottomBar = {
                Column(Modifier.background(surface)) {
                    Divider(color = Line)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(if (status.contains("failed", true)) Color(0xFFFF8A80) else Accent, CircleShape))
                        Text(status, Modifier.weight(1f).padding(start = 8.dp), color = subtle, fontSize = 11.sp, maxLines = 1)
                        Text("Ln ${editor.text.substring(0, editor.selection.start.coerceIn(0, code.length)).count { it == '\n' } + 1}", color = subtle, fontSize = 11.sp)
                        Text("  UTF-8", color = subtle, fontSize = 11.sp)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 10.dp, end = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Undo", Modifier.background(Raised, RoundedCornerShape(7.dp)).clickable { undo() }.padding(horizontal = 10.dp, vertical = 8.dp), color = foreground, fontSize = 11.sp)
                        Text("Redo", Modifier.background(Raised, RoundedCornerShape(7.dp)).clickable { redo() }.padding(horizontal = 10.dp, vertical = 8.dp), color = foreground, fontSize = 11.sp)
                        listOf("<", ">", "/", "{", "}", "(", ")", ";", "=", "\"").forEach { symbol ->
                            Box(Modifier.background(Raised, RoundedCornerShape(7.dp)).clickable {
                                val p = editor.selection.start.coerceIn(0, code.length)
                                val next = code.substring(0, p) + symbol + code.substring(p)
                                updateEditor(androidx.compose.ui.text.input.TextFieldValue(next, TextRange(p + symbol.length)))
                            }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(symbol, color = foreground, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        listOf("Editor", "Files", "Run", "Compilers").forEach { destination ->
                            val selected = activeDestination == destination
                            Box(
                                Modifier.weight(1f)
                                    .background(if (selected) Accent.copy(alpha = .16f) else Raised, RoundedCornerShape(9.dp))
                                    .clickable {
                                        when (destination) {
                                            "Editor" -> { activeDestination = "Editor"; showFiles = false; showPreview = false; showCompiler = false }
                                            "Files" -> { activeDestination = "Files"; showFiles = true }
                                            "Run" -> { activeDestination = "Run"; showPreview = true }
                                            "Compilers" -> { activeDestination = "Compilers"; showCompiler = true }
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(destination, color = if (selected) Accent else foreground, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    projectFiles.forEach { path ->
                        val selected = path == fileName
                        Text(
                            path.substringAfterLast('/'),
                            Modifier.background(if (selected) Raised else surface, RoundedCornerShape(8.dp))
                                .clickable {
                                    runCatching {
                                        editor = androidx.compose.ui.text.input.TextFieldValue(workspace.read(path))
                                        fileName = path
                                        language = CodeLanguage.fromName(path)
                                        status = "Opened $path"
                                    }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
                                }
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            color = if (selected) Accent else subtle,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        "+",
                        Modifier.background(Raised, RoundedCornerShape(8.dp)).clickable {
                            newFilePath = ""
                            showNewFile = true
                        }.padding(horizontal = 13.dp, vertical = 7.dp),
                        color = Accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("EDITOR", color = subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text("Auto suggestions", color = Accent, fontSize = 10.sp)
                }
                Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp)) {
                    Column(Modifier.width(34.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 12.dp), horizontalAlignment = Alignment.End) {
                        repeat(maxOf(1, code.count { it == '\n' } + 1)) { index ->
                            Text((index + 1).toString(), color = subtle.copy(alpha = .65f), fontSize = 12.sp, lineHeight = 22.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp, end = 4.dp, bottom = 8.dp).background(surface, RoundedCornerShape(12.dp)).border(1.dp, Line, RoundedCornerShape(12.dp))) {
                        BasicTextField(
                            value = editor,
                            onValueChange = { updateEditor(it); status = "Unsaved changes" },
                            modifier = Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState()),
                            textStyle = TextStyle(color = foreground, fontSize = 13.sp, lineHeight = 22.sp, fontFamily = FontFamily.Monospace),
                            visualTransformation = CodeSyntaxHighlighting(language.label, dark),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent)
                        )
                        if (code.isEmpty()) Text("Start typing…", Modifier.padding(14.dp), color = subtle, fontSize = 13.sp)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SUGGESTIONS", color = subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.weight(1f))
                        Text("Tap to insert · never inserts by itself", color = subtle, fontSize = 9.sp)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        suggestions.forEach { suggestion ->
                            Text(suggestion, Modifier.background(Raised, RoundedCornerShape(8.dp)).clickable {
                                val p = editor.selection.start.coerceIn(0, code.length)
                                val before = code.substring(0, p)
                                val match = Regex("[A-Za-z-]*$").find(before)?.value.orEmpty()
                                val start = p - match.length
                                val next = code.substring(0, start) + suggestion + code.substring(p)
                                updateEditor(androidx.compose.ui.text.input.TextFieldValue(next, TextRange(start + suggestion.length)))
                                status = "Inserted suggestion"
                            }.padding(horizontal = 11.dp, vertical = 8.dp), color = Blue, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
        if (showFiles) AlertDialog(
            onDismissRequest = { showFiles = false },
            containerColor = surface,
            title = { Text("Open a file", color = foreground) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("PROJECT FILES", color = subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    projectFiles.forEach { path ->
                        TextButton(
                            onClick = {
                                runCatching {
                                    editor = androidx.compose.ui.text.input.TextFieldValue(workspace.read(path))
                                    fileName = path
                                    language = CodeLanguage.fromName(path)
                                    status = "Opened $path"
                                    showFiles = false
                                }.onFailure { status = "Open failed: ${it.localizedMessage ?: "unknown error"}" }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(path, color = if (path == fileName) Accent else foreground) }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { showFiles = false; showNewFile = true; newFilePath = "" }) { Text("New file") }
                    TextButton(onClick = { showFiles = false; openFile.launch(arrayOf("text/*", "application/*")) }) { Text("Import") }
                    TextButton(onClick = { showFiles = false; showFindReplace = true }) { Text("Find / Replace") }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { dark = !dark }) { Text(if (dark) "Light theme" else "Dark theme") }
                    TextButton(onClick = { showFiles = false }) { Text("Close") }
                }
            }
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
        if (showFindReplace) AlertDialog(
            onDismissRequest = { showFindReplace = false },
            containerColor = surface,
            title = { Text("Find and replace", color = foreground) },
            text = {
                Column {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        singleLine = true,
                        label = { Text("Find") }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        singleLine = true,
                        label = { Text("Replace with") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (findText.isNotEmpty()) {
                        val count = Regex(Regex.escape(findText)).findAll(code).count()
                        val updated = code.replace(findText, replaceText)
                        if (updated != code) {
                            updateEditor(androidx.compose.ui.text.input.TextFieldValue(updated, TextRange(updated.length)))
                            status = "Replaced $count occurrence(s)"
                        } else status = "No matches found"
                    } else status = "Enter text to find"
                    showFindReplace = false
                }) { Text("Replace all") }
            },
            dismissButton = { TextButton(onClick = { showFindReplace = false }) { Text("Cancel") } }
        )
        if (showPreview) AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = surface,
            title = { Text("Live preview", color = foreground) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        when (language) {
                            CodeLanguage.CSS -> "Previewing this stylesheet in a sample page."
                            CodeLanguage.JAVASCRIPT -> "Running this JavaScript module in the project preview."
                            CodeLanguage.HTML -> "Previewing the HTML page with local CSS and JavaScript files."
                            else -> "The web preview supports HTML, CSS and JavaScript."
                        },
                        color = subtle,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(390.dp).background(Color.White, RoundedCornerShape(10.dp)),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                        val uri = request?.url ?: return null
                                        if (uri.host == "codedev.local" || uri.scheme == "data" || uri.scheme == "about") return null
                                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                setBackgroundColor(android.graphics.Color.WHITE)
                            }
                        },
                        update = { web ->
                            val project = workspace.readAll().toMutableMap()
                            project[fileName] = code
                            val html = WebPreviewBuilder.build(fileName, project)
                            web.loadDataWithBaseURL("https://codedev.local/", html, "text/html", "UTF-8", null)
                        }
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showPreview = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { showPreview = false; saveFile.launch(fileName) }) { Text("Save") } }
        )
        if (showCompiler) AlertDialog(
            onDismissRequest = { showCompiler = false },
            containerColor = surface,
            title = { Text("Language runtimes", color = foreground) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text("CodeDev runs web projects locally in Android WebView. Native toolchains are not bundled, so unsupported languages are clearly marked instead of pretending to compile.", color = subtle, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    CompilerCapabilities.all.forEach { capability ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.padding(top = 5.dp).size(8.dp).background(if (capability.available) Accent else Color(0xFFE0A36B), CircleShape))
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(capability.language, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(capability.engine, color = if (capability.available) Accent else subtle, fontSize = 11.sp)
                                Text(capability.description, color = subtle, fontSize = 10.sp)
                            }
                        }
                        Divider(color = Line.copy(alpha = .65f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("To run HTML, CSS or JavaScript, open the matching file and tap Run. Kotlin, C and C++ editing and highlighting work, but compilation is not available in this build.", color = subtle, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showCompiler = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { showCompiler = false; showPreview = true }) { Text("Open web runner") } }
        )
        val cursorLine = editor.text
            .substring(0, editor.selection.start.coerceIn(0, editor.text.length))
            .count { it == '\n' } + 1
        LaunchedEffect(fileName, language, cursorLine, discordPresenceEnabled) {
            if (discordPresenceEnabled) {
                delay(800)
                val details = "Editing " + fileName.replace('\\', '/').take(120)
                val presenceState = language.label + " • Line " + cursorLine
                runCatching {
                    DiscordPresenceBridge.updatePresence(details, presenceState.take(128))
                    discordStatus = "Live · " + presenceState
                }.onFailure {
                    discordStatus = "Presence update failed: " + (it.localizedMessage ?: "unknown error")
                }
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
                        "Share that you are coding in CodeDev. Discord must be installed and signed in on this device. This uses the official Social SDK RPC path and does not use a bot token or OAuth login.",
                        color = subtle
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(discordStatus, color = Accent, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        discordPresenceEnabled = true
                        discordStatus = "Updating current file and cursor position…"
                    }) { Text("Enable") }
                    TextButton(onClick = {
                        discordPresenceEnabled = false
                        runCatching {
                            DiscordPresenceBridge.clearPresence()
                            discordStatus = "Rich Presence stopped"
                        }.onFailure {
                            discordStatus = "Could not clear presence: ${it.localizedMessage ?: "unknown error"}"
                        }
                    }) { Text("Stop") }
                    TextButton(onClick = { showDiscord = false }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun HeaderAction(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) Accent else Raised
    val fg = if (primary) Color(0xFF09211D) else Bright
    Text(label, Modifier.background(bg, RoundedCornerShape(9.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

private fun completionSuggestions(code: String, cursor: Int, language: CodeLanguage): List<String> {
    val before = code.substring(0, cursor.coerceIn(0, code.length))
    val prefix = Regex("[A-Za-z-]*$").find(before)?.value.orEmpty().lowercase()
    val candidates = when (language) {
        CodeLanguage.HTML -> listOf("html", "head", "body", "main", "header", "footer", "section", "div", "span", "p", "h1", "h2", "button", "a", "img", "script", "style", "link", "meta", "class", "id", "href", "src", "alt")
        CodeLanguage.CSS -> listOf("display", "flex", "grid", "color", "background", "padding", "margin", "border", "border-radius", "font-size", "font-family", "width", "height", "gap", "align-items", "justify-content", "position", "hover", "transition", "transform")
        CodeLanguage.JAVASCRIPT -> listOf("const", "let", "function", "return", "console", "document", "querySelector", "addEventListener", "classList", "map", "filter", "async", "await")
        CodeLanguage.KOTLIN -> listOf("fun", "val", "var", "class", "data", "when", "if", "else", "return", "println")
        CodeLanguage.C, CodeLanguage.CPP -> listOf("include", "stdio.h", "iostream", "int", "main", "return", "printf", "cout", "const", "struct")
        CodeLanguage.TEXT -> listOf("TODO", "NOTE")
    }
    return candidates.filter { prefix.isEmpty() || it.startsWith(prefix) }.take(8).ifEmpty { candidates.take(6) }
}
