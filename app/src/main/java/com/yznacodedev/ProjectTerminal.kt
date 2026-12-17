package com.yznacodedev

import android.content.Context
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** A small project terminal, not an Android/Termux system shell. */
object ProjectTerminal {
    private const val MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024

    fun execute(context: Context, workspace: WorkspaceStore, rawCommand: String): String {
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
                pip/pkg/npm system installation is not available in this terminal yet.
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
                val result = LocalPythonRunner.execute(context, workspace.read(path), filename = path)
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
            "pip", "pkg", "apt", "npm", "node", "bash", "sh" ->
                "'${args[0]}' is not a system command in CodeDev. Use help for supported workspace commands."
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
