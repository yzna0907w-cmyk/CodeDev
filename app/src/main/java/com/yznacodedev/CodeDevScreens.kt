package com.yznacodedev

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

@Composable
fun CodeDevSettingsScreen(
    displayName: String,
    avatar: ImageBitmap?,
    theme: String,
    accent: Int,
    syntaxColors: Map<String, Int>,
    onNameChange: (String) -> Unit,
    onChooseAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onThemeChange: (String) -> Unit,
    onAccentChange: (Int) -> Unit,
    onSyntaxColorChange: (String, Int) -> Unit
) {
    val foreground = if (theme == "light") Color(0xFF17212B) else Color(0xFFF4EFF8)
    val subtle = if (theme == "light") Color(0xFF687887) else Color(0xFF9A91A8)
    val surface = when (theme) {
        "light" -> Color.White
        "black" -> Color(0xFF080808)
        "graphite" -> Color(0xFF20232B)
        else -> Color(0xFF121019)
    }
    val border = if (theme == "light") Color(0xFFDCE2E8) else Color(0xFF30283B)
    val accentColor = Color(accent)
    val swatches = listOf(0xFFFFFFFF.toInt(), 0xFFBDBDBD.toInt(), 0xFF8A8A8A.toInt(), 0xFF4A4A4A.toInt(), 0xFF000000.toInt())
    val syntaxSwatches = listOf(0xFFC5A5FF.toInt(), 0xFFE6B982.toInt(), 0xFF78958B.toInt(), 0xFF93C7FF.toInt(), 0xFFFF65B7.toInt(), 0xFF78DCC8.toInt(), 0xFFFFFFFF.toInt())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 760.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", color = foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Your profile and editor preferences. Profile images are stored only in this app's private storage.", color = subtle, fontSize = 12.sp, lineHeight = 18.sp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (avatar != null) Image(avatar, null, Modifier.size(64.dp).background(surface, CircleShape), contentScale = ContentScale.Crop)
            else Box(Modifier.size(64.dp).background(surface, CircleShape), contentAlignment = Alignment.Center) { Text("</>", color = accentColor, fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f)) {
                Text(displayName.ifBlank { "Developer" }, color = foreground, fontWeight = FontWeight.Bold)
                Text("Device-only profile picture", color = subtle, fontSize = 10.sp)
            }
            TextButton(onClick = onChooseAvatar) { Text("Choose") }
        }
        if (avatar != null) TextButton(onClick = onRemoveAvatar) { Text("Remove picture") }
        OutlinedTextField(value = displayName, onValueChange = onNameChange, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Display name") })
        Divider(color = border)
        Text("THEME", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        listOf("black" to "Pure black", "graphite" to "Graphite", "midnight" to "Midnight", "light" to "Light").forEach { item ->
            Row(Modifier.fillMaxWidth().background(if (theme == item.first) accentColor.copy(alpha = .13f) else surface, RoundedCornerShape(11.dp)).border(1.dp, border, RoundedCornerShape(11.dp)).clickable { onThemeChange(item.first) }.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.second, Modifier.weight(1f), color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (theme == item.first) Text("SELECTED", color = accentColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Divider(color = border)
        Text("ACCENT COLOR", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            swatches.forEach { color ->
                Box(Modifier.size(34.dp).background(Color(color), CircleShape).border(if (accent == color) 3.dp else 1.dp, foreground.copy(alpha = .7f), CircleShape).clickable { onAccentChange(color) })
            }
        }
        Divider(color = border)
        Text("SYNTAX COLORS", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        listOf("keyword" to "Keywords", "string" to "Strings", "comment" to "Comments", "number" to "Numbers").forEach { entry ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.second, Modifier.weight(1f), color = foreground, fontSize = 12.sp)
                syntaxSwatches.forEach { color ->
                    Box(Modifier.padding(start = 5.dp).size(23.dp).background(Color(color), CircleShape).border(if (syntaxColors[entry.first] == color) 2.dp else 0.dp, foreground, CircleShape).clickable { onSyntaxColorChange(entry.first, color) })
                }
            }
        }
    }
}

@Composable
fun CodeDevLanguagesScreen(
    theme: String,
    installedPaths: Set<String>,
    busy: Boolean,
    cppInstalled: Boolean,
    cppBusy: Boolean,
    message: String,
    onInstall: (WebLibrary) -> Unit,
    onInstallCpp: () -> Unit,
    onOpenRunner: () -> Unit
) {
    val foreground = if (theme == "light") Color(0xFF17212B) else Color(0xFFF4EFF8)
    val subtle = if (theme == "light") Color(0xFF687887) else Color(0xFF9A91A8)
    val accent = if (theme == "light") Color(0xFF171717) else Color.White
    val surface = if (theme == "light") Color.White else if (theme == "black") Color(0xFF080808) else if (theme == "graphite") Color(0xFF20232B) else Color(0xFF121019)
    val line = if (theme == "light") Color(0xFFDCE2E8) else Color(0xFF30283B)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).widthIn(max = 760.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("Languages & libraries", color = foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Editing support and execution engines are different. This page shows what is actually available.", color = subtle, fontSize = 12.sp, lineHeight = 18.sp)
        Column(
            Modifier.fillMaxWidth().background(surface, RoundedCornerShape(14.dp))
                .border(1.dp, line, RoundedCornerShape(14.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("HOW TO INSTALL LANGUAGES & TOOLS", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
            Text("1 · Ready to use", color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("HTML, CSS, JavaScript and Python are already included. Create a file with the matching extension and press Run. No language download is needed.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
            Divider(color = line)
            Divider(color = line)
            Text("2 · TypeScript, React, Three.js and web libraries", color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Scroll to Project Libraries and tap Install beside the tool you need. Files are added to the current project under vendor/. React projects usually need React + ReactDOM and Babel; TypeScript preview needs the TypeScript Compiler library.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
            Divider(color = line)
            Text("3 · Other native languages", color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Rust, Go, Java, Kotlin and similar languages currently use an online compiler when a matching version is available. They are not installed as local phone compilers in this build.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
            Divider(color = line)
            Text("4 · Python packages", color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Open Terminal and use pip install package-name. This currently accepts standalone pure-Python wheels only; packages needing native code or extra dependencies may not install.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
        }
        Row(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(13.dp)).border(1.dp, line, RoundedCornerShape(13.dp)).clickable(onClick = onOpenRunner).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Code Runner", color = foreground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("HTML, CSS, JavaScript and Python run locally. C/C++ can add an offline compiler; supported native languages can also run online.", color = subtle, fontSize = 10.sp)
            }
            Text("OPEN →", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(13.dp)).border(1.dp, line, RoundedCornerShape(13.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("C / C++ offline compiler", color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Real Clang WebAssembly toolchain · runs on this device after installation.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
                    Text(if (cppInstalled) "Installed · offline ready" else "Optional download · about 90 MB compressed · 180 MB free space required", color = if (cppInstalled) Color(0xFF55C7A5) else subtle, fontSize = 9.sp)
                }
                TextButton(enabled = !busy && !cppBusy && !cppInstalled, onClick = onInstallCpp) {
                    Text(when { cppInstalled -> "Installed"; cppBusy -> "Installing…"; else -> "Install" })
                }
            }
            Text("Python is already bundled. HTML, CSS and browser JavaScript run locally. TypeScript, React and Three.js install as project libraries below. Rust, Go, Java, Kotlin and the other listed remote languages are not local compiler downloads yet; they run only when a compatible online compiler is available.", color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
        }
        Divider(color = line)
        Text("LANGUAGE SUPPORT", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        CompilerCapabilities.all.forEach { capability ->
            val (state, stateColor) = when (capability.mode) {
                ExecutionMode.LOCAL -> "Runs locally" to Color(0xFF55C7A5)
                ExecutionMode.WEB_LIBRARY -> "Install project tools" to accent
                ExecutionMode.REMOTE_ENDPOINT -> if (capability.language in setOf("C", "C++")) "Offline pack available" to accent else "Online only · when listed" to subtle
                ExecutionMode.EDITOR_ONLY -> "Editor support" to subtle
            }
            Column(
                Modifier.fillMaxWidth().background(surface, RoundedCornerShape(11.dp))
                    .border(1.dp, line, RoundedCornerShape(11.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(capability.language, Modifier.weight(1f), color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(state, color = stateColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Text(capability.description, color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
        Divider(color = line)
        Text("PROJECT LIBRARIES", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("Choose only the libraries your project uses. Tap Install once; CodeDev downloads the pinned version into this project vendor/ folder. Installed files stay with this project and can be used offline.", color = subtle, fontSize = 11.sp, lineHeight = 17.sp)
        WebLibraryInstaller.catalog.forEach { library ->
            val installed = library.files.all { it.path in installedPaths }
            Row(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(12.dp)).border(1.dp, line, RoundedCornerShape(12.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(library.name + " · " + library.version, color = foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(library.description, color = subtle, fontSize = 10.sp, lineHeight = 15.sp)
                    Text(library.sizeLabel + " · " + if (installed) "Installed in vendor/" else "HTTPS · pinned version", color = if (installed) Color(0xFF55C7A5) else subtle, fontSize = 9.sp)
                }
                TextButton(enabled = !busy && !installed, onClick = { onInstall(library) }) { Text(if (installed) "Installed" else "Install") }
            }
        }
        Column(Modifier.fillMaxWidth().background(surface, RoundedCornerShape(12.dp)).border(1.dp, line, RoundedCornerShape(12.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Online compiler connection", color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Connect a Piston-compatible compiler server to use additional language versions online. Your source is sent only when you choose Run Online.", color = subtle, fontSize = 10.sp, lineHeight = 16.sp)
            TextButton(onClick = onOpenRunner) { Text("Configure online compiler") }
        }
        if (message.isNotBlank()) Text(message, color = accent, fontSize = 11.sp, lineHeight = 16.sp)
        Text("TypeScript and TSX preview use the installed TypeScript compiler. React JSX uses Babel Standalone plus React/ReactDOM. Three.js is available as a local script for WebGL scenes. Browser libraries are project dependencies, not native Android compilers.", color = subtle, fontSize = 10.sp, lineHeight = 16.sp)
    }
}
