package com.yznacodedev

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProjectTerminalScreen(
    workspace: WorkspaceStore,
    theme: String,
    accent: Int,
    output: String,
    onOutputChange: (String) -> Unit,
    onWorkspaceChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf("") }
    var stdin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(output) { scroll.animateScrollTo(scroll.maxValue) }

    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        color = if (theme == "light") Color(0xFFF7F8FA) else if (theme == "graphite") Color(0xFF20232B) else Color(0xFF080808),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Terminal", color = if (theme == "light") Color(0xFF17212B) else Color.White, fontSize = 21.sp)
                        Text("PROJECT WORKSPACE · PYTHON + WEB PACKAGES", color = if (theme == "light") Color(0xFF687887) else Color(0xFF999999), fontSize = 9.sp)
                    }
                    TextButton(onClick = { if (!busy) onDismiss() }) { Text("Back", color = if (theme == "light") Color(0xFF17212B) else Color.White) }
                }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .background(if (theme == "light") Color(0xFFEFF2F5) else if (theme == "graphite") Color(0xFF171A21) else Color(0xFF111111), RoundedCornerShape(12.dp))
                        .padding(12.dp).verticalScroll(scroll)
                ) {
                    Text(
                        output,
                        color = if (theme == "light") Color(0xFF17212B) else Color(0xFFE5E5E5),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = stdin,
                    onValueChange = { stdin = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 1,
                    maxLines = 3,
                    enabled = !busy,
                    label = { Text("Program input (optional)") },
                    placeholder = { Text("One input value per line") }
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !busy,
                    label = { Text("Command") },
                    placeholder = { Text("help") }
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && command.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(accent), contentColor = if (theme == "light") Color.White else Color.Black),
                    onClick = {
                        val entered = command.trim()
                        command = ""
                        busy = true
                        scope.launch {
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    ProjectTerminal.execute(context, workspace, entered, stdin)
                                }
                                onOutputChange(if (result == "__CODEDEV_CLEAR__") "" else
                                    (output + "\n\$ $entered\n$result\n").takeLast(24_000))
                                onWorkspaceChanged()
                            } catch (error: Exception) {
                                onOutputChange((output + "\n\$ $entered\nError: ${error.message ?: "command failed"}\n").takeLast(24_000))
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) { Text(if (busy) "Running…" else "Run command") }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Python accepts input through the field above. pip installs supported standalone pure-Python wheels; npm installs pinned browser libraries. This is a project terminal, not a full Linux shell.",
                    color = Color(0xFF888888),
                    fontSize = 10.sp
                )
        }
    }
}
