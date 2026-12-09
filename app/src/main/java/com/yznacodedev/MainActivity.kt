package com.yznacodedev

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CodeDevApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeDevApp() {
    val context = LocalContext.current
    var code by remember { mutableStateOf("// Welcome to CodeDev\n\nfun main() {\n    println(\"Hello, world!\")\n}\n") }
    var fileName by remember { mutableStateOf("Untitled.kt") }
    var status by remember { mutableStateOf("Ready") }
    var dark by remember { mutableStateOf(true) }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    code = BufferedReader(InputStreamReader(input)).readText()
                } ?: error("Unable to open file")
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Opened file"
                status = "Opened successfully"
            }.onFailure { status = "Open failed: ${it.message}" }
        }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(code) }
                    ?: error("Unable to save file")
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: fileName
                status = "Saved successfully"
            }.onFailure { status = "Save failed: ${it.message}" }
        }
    }

    val bg = if (dark) Color(0xFF101114) else Color(0xFFF5F5F5)
    val panel = if (dark) Color(0xFF191B20) else Color.White
    val fg = if (dark) Color(0xFFE8EAF0) else Color(0xFF202124)
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            containerColor = bg,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("CodeDev", fontSize = 18.sp)
                            Text(fileName, fontSize = 11.sp, color = fg.copy(alpha = .65f))
                        }
                    },
                    actions = {
                        TextButton(onClick = { openFile.launch(arrayOf("text/*", "application/json", "application/javascript")) }) { Text("Open") }
                        TextButton(onClick = { saveFile.launch(fileName.substringAfterLast('/')) }) { Text("Save") }
                        TextButton(onClick = { dark = !dark }) { Text(if (dark) "Light" else "Dark") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = panel, titleContentColor = fg)
                )
            },
            bottomBar = {
                Surface(color = panel) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(status, color = fg.copy(alpha = .7f), fontSize = 12.sp)
                        Text("${code.lines().size} lines  ·  ${code.length} chars", color = fg.copy(alpha = .7f), fontSize = 12.sp)
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().background(panel).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("EDITOR", color = Color(0xFF9AA4B2), fontSize = 11.sp)
                    TextButton(onClick = { code = "" }) { Text("Clear") }
                }
                Row(Modifier.fillMaxSize().padding(10.dp)) {
                    val lines = code.lines().size
                    Column(Modifier.padding(end = 12.dp).verticalScroll(rememberScrollState())) {
                        repeat(lines) { index ->
                            Text((index + 1).toString(), color = Color(0xFF687386), fontSize = 13.sp, lineHeight = 21.sp)
                        }
                    }
                    BasicTextField(
                        value = code,
                        onValueChange = { code = it; status = "Modified" },
                        modifier = Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()),
                        textStyle = TextStyle(color = fg, fontSize = 14.sp, lineHeight = 21.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFF80CBC4))
                    )
                }
            }
        }
    }
}
