package com.yznacodedev

import android.content.Context
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import org.json.JSONObject

/** A small project terminal, not an Android/Termux system shell. */
object ProjectTerminal {
    private const val MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024

    fun execute(context: Context, workspace: WorkspaceStore, rawCommand: String, stdin: String = ""): String {
        val args = tokenize(rawCommand.trim())
        if (args.isEmpty()) return ""
        return when (args[0].lowercase()) {
            "help" -> """
                CodeDev Project Terminal
                help                         Show commands
                pwd                          Show workspace location
                ls [folder]                  List project files
                cat <file>                   Print a text file
                touch <file>                 Create an empty file
                rm <file>                    Delete a project file
                download <https-url> <path>  Download a file into the project
                python <file.py>             Run a Python file locally
                clear                        Clear terminal output

                This is a workspace terminal, not Termux or a device shell.
                Downloads require HTTPS. Python code runs with the app's network permission.
                pip install <name>             Install a standalone pure-Python wheel
                pip list                       List installed Python packages
                pip uninstall <name>           Remove an installed Python package
                npm install <package>          Install a pinned browser package
                npm list                       List installed browser packages
                npm uninstall <package>        Remove a browser package
            """.trimIndent()
            "pwd" -> "/workspace"
            "ls" -> {
                val folder = args.getOrNull(1)?.trim('/')?.let { "$it/" }.orEmpty()
                val files = workspace.listFiles().filter { it.startsWith(folder) }
                if (files.isEmpty()) "(empty)" else files.joinToString("\n")
            }
            "cat" -> workspace.read(args.getOrNull(1) ?: error("Usage: cat <file>"))
            "touch" -> {
                val path = args.getOrNull(1) ?: error("Usage: touch <file>")
                require(path.isNotBlank()) { "A file path is required." }
                if (path !in workspace.listFiles()) workspace.write(path, "")
                "Created $path"
            }
            "rm" -> {
                val path = args.getOrNull(1) ?: error("Usage: rm <file>")
                if (workspace.delete(path)) "Deleted $path" else "File not found: $path"
            }
            "download" -> {
                val source = args.getOrNull(1) ?: error("Usage: download <https-url> <project-path>")
                val destination = args.getOrNull(2) ?: error("Usage: download <https-url> <project-path>")
                val bytes = downloadHttps(source)
                workspace.writeBytes(destination, bytes)
                "Downloaded ${bytes.size} bytes → $destination"
            }
            "python" -> {
                val path = args.getOrNull(1) ?: error("Usage: python <file.py>")
                require(path.endsWith(".py", true)) { "Only .py files can be run with this command." }
                val result = LocalPythonRunner.execute(context, workspace.read(path), stdin = stdin, filename = path)
                buildString {
                    if (result.output.isNotBlank()) append(result.output.trimEnd())
                    if (result.error.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(result.error.trimEnd())
                    }
                    if (isBlank()) append("Program finished with no output.")
                    append("\n\nExit code: ")
                    append(if (result.succeeded) "0" else "1")
                }
            }
            "clear" -> "__CODEDEV_CLEAR__"
            "pip" -> when (args.getOrNull(1)?.lowercase()) {
                "install" -> {
                    val packageName = args.getOrNull(2) ?: error("Usage: pip install <package-name>")
                    PythonPackageInstaller.install(context, packageName)
                }
                "list" -> {
                    val root = java.io.File(context.filesDir, "python-packages")
                    val metadata = if (root.exists()) root.walkTopDown().filter { it.isFile && it.name == "METADATA" }.toList() else emptyList()
                    if (metadata.isEmpty()) "No Python packages installed." else metadata.mapNotNull { file ->
                        val lines = file.readLines()
                        val name = lines.firstOrNull { it.startsWith("Name: ") }?.removePrefix("Name: ")
                        val version = lines.firstOrNull { it.startsWith("Version: ") }?.removePrefix("Version: ")
                        if (name == null) null else "$name ${version.orEmpty()}"
                    }.distinct().sorted().joinToString("\n")
                }
                "uninstall", "remove" -> {
                    val requested = args.getOrNull(2) ?: error("Usage: pip uninstall <package-name>")
                    val root = java.io.File(context.filesDir, "python-packages").canonicalFile
                    val matches = if (root.exists()) root.walkTopDown().filter { it.isFile && it.name == "METADATA" }.filter { file ->
                        file.readLines().firstOrNull { it.startsWith("Name: ") }?.removePrefix("Name: ")?.equals(requested, true) == true
                    }.toList() else emptyList()
                    if (matches.isEmpty()) "Package not found: $requested" else {
                        matches.forEach { metadata ->
                            val dist = metadata.parentFile
                            val topLevel = java.io.File(dist, "top_level.txt")
                            val names = if (topLevel.exists()) topLevel.readLines().filter { it.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) } else emptyList()
                            val distName = dist.name
                            val normalized = distName.substringBefore(".dist-info")
                            val fallback = normalized.substringBeforeLast("-").replace('-', '_')
                            (names.ifEmpty { listOf(fallback) }).forEach { packageName ->
                                val target = java.io.File(root, packageName).canonicalFile
                                if (target.path.startsWith(root.path + java.io.File.separator) && target.exists()) target.deleteRecursively()
                            }
                            dist.deleteRecursively()
                        }
                        "Uninstalled $requested"
                    }
                }
                else -> "Usage: pip install <package-name> | pip list | pip uninstall <package-name>"
            }
            "npm" -> {
                val action = args.getOrNull(1)?.lowercase() ?: error("Usage: npm install|list|uninstall <package>")
                val aliases = mapOf(
                    "react" to "react", "react-dom" to "react", "three" to "three", "typescript" to "typescript",
                    "babel" to "babel", "@babel/standalone" to "babel", "vue" to "vue",
                    "alpinejs" to "alpine", "alpine" to "alpine", "lucide" to "lucide",
                    "lodash" to "lodash", "axios" to "axios"
                )
                when (action) {
                    "install", "i" -> {
                        val requested = args.drop(2)
                        require(requested.isNotEmpty()) { "Usage: npm install <package> [package...]" }
                        requested.joinToString("\n") { raw ->
                            val packageName = (if (raw.startsWith("@")) raw.substringBeforeLast('@').takeIf { raw.count { ch -> ch == '@' } > 1 } ?: raw else raw.substringBefore('@')).lowercase()
                            val id = aliases[packageName] ?: error("Package '$raw' is not in CodeDev's pinned browser package catalog. Open Languages & libraries to see supported packages.")
                            val library = WebLibraryInstaller.catalog.first { it.id == id }
                            val installed = WebLibraryInstaller.install(library, workspace)
                            val manifestFile = workspace.listFiles().contains("package.json")
                            val manifest = if (manifestFile) JSONObject(workspace.read("package.json")) else JSONObject()
                            val deps = if (manifest.has("dependencies")) manifest.getJSONObject("dependencies") else JSONObject()
                            deps.put(library.id, library.version)
                            manifest.put("name", manifest.optString("name", "codedev-project"))
                            manifest.put("dependencies", deps)
                            workspace.write("package.json", manifest.toString(2))
                            "added ${library.id}@${library.version}\n" + installed.joinToString("\n")
                        }
                    }
                    "list", "ls" -> {
                        val installed = WebLibraryInstaller.catalog.filter { lib -> lib.files.all { it.path in workspace.listFiles() } }
                        if (installed.isEmpty()) "No browser packages installed." else installed.joinToString("\n") { "${it.id}@${it.version}" }
                    }
                    "uninstall", "remove", "rm" -> {
                        val raw = args.getOrNull(2) ?: error("Usage: npm uninstall <package>")
                        val packageName = (if (raw.startsWith("@")) raw.substringBeforeLast('@').takeIf { raw.count { ch -> ch == '@' } > 1 } ?: raw else raw.substringBefore('@')).lowercase()
                        val id = aliases[packageName] ?: error("Package is not in the pinned catalog.")
                        val library = WebLibraryInstaller.catalog.first { it.id == id }
                        library.files.forEach { if (it.path in workspace.listFiles()) workspace.delete(it.path) }
                        val manifest = if ("package.json" in workspace.listFiles()) JSONObject(workspace.read("package.json")) else JSONObject()
                        val deps = manifest.optJSONObject("dependencies") ?: JSONObject()
                        deps.remove(id)
                        manifest.put("dependencies", deps)
                        workspace.write("package.json", manifest.toString(2))
                        "removed $id"
                    }
                    else -> "Usage: npm install|list|uninstall <package>"
                }
            }
            "pkg", "apt", "node", "bash", "sh" ->
                "'${args[0]}' is not an Android system command in CodeDev. Use pip or npm for supported project packages."
            else -> "Unknown command: ${args[0]}. Type help to see supported commands."
        }
    }

    private fun downloadHttps(rawUrl: String): ByteArray {
        var current = URI(rawUrl)
        repeat(4) { attempt ->
            require(current.scheme.equals("https", true) && current.host != null && current.userInfo == null) {
                "Downloads are restricted to HTTPS URLs without embedded credentials."
            }
            val connection = (URL(current.toASCIIString()).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 45_000
                setRequestProperty("User-Agent", "CodeDev-Android")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    require(attempt < 3) { "Too many download redirects." }
                    val location = connection.getHeaderField("Location")
                        ?: error("Download redirect did not include a destination.")
                    current = current.resolve(location)
                    require(current.scheme.equals("https", true)) { "Insecure HTTP redirect blocked." }
                    return@repeat
                }
                require(status in 200..299) { "Download failed with HTTP $status." }
                val declared = connection.contentLengthLong
                require(declared < 0 || declared <= MAX_DOWNLOAD_BYTES) { "File exceeds the 10 MB download limit." }
                return connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_DOWNLOAD_BYTES) { "File exceeds the 10 MB download limit." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        error("Download did not complete.")
    }

    private fun tokenize(command: String): List<String> {
        val result = mutableListOf<String>()
        val token = StringBuilder()
        var quote: Char? = null
        var escaped = false
        for (char in command) {
            if (escaped) {
                token.append(char)
                escaped = false
            } else if (char == '\\' && quote != null) {
                escaped = true
            } else if (quote != null && char == quote) {
                quote = null
            } else if (quote == null && (char == '"' || char == '\'')) {
                quote = char
            } else if (quote == null && char.isWhitespace()) {
                if (token.isNotEmpty()) {
                    result += token.toString()
                    token.clear()
                }
            } else {
                token.append(char)
            }
        }
        require(quote == null) { "Unclosed quote in command." }
        if (token.isNotEmpty()) result += token.toString()
        return result
    }
}
