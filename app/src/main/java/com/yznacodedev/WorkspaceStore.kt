package com.yznacodedev

import java.io.File

/** Small on-device project store. Every path is resolved inside the workspace root. */
class WorkspaceStore(rootDirectory: File) {
    private val root = rootDirectory.canonicalFile

    init {
        check(root.isDirectory || root.mkdirs()) { "Could not create the workspace directory" }
    }

    fun listFiles(): List<String> = root.walkTopDown()
        .filter { it.isFile }
        .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
        .sorted()
        .toList()

    fun read(path: String): String {
        val file = resolve(path)
        check(file.isFile) { "File does not exist: $path" }
        return file.readText(Charsets.UTF_8)
    }

    fun readBytes(path: String): ByteArray {
        val file = resolve(path)
        check(file.isFile) { "File does not exist: $path" }
        return file.readBytes()
    }

    fun readAll(): Map<String, String> = listFiles().associateWith(::read)

    fun write(path: String, content: String) {
        val file = resolve(path)
        val parent = file.parentFile
        check(parent == null || parent.isDirectory || parent.mkdirs()) {
            "Could not create the parent directory for $path"
        }
        file.writeText(content, Charsets.UTF_8)
    }

    fun writeBytes(path: String, content: ByteArray) {
        val file = resolve(path)
        val parent = file.parentFile
        check(parent == null || parent.isDirectory || parent.mkdirs()) {
            "Could not create the parent directory for $path"
        }
        file.writeBytes(content)
    }

    fun createDirectory(path: String) {
        val directory = resolve(path)
        check(directory.isDirectory || directory.mkdirs()) { "Could not create directory: $path" }
    }

    fun delete(path: String): Boolean {
        val file = resolve(path)
        if (!file.exists()) return false
        require(file.isFile) { "Only files can be deleted from the editor" }
        return file.delete()
    }

    fun createStarterProject() {
        if (listFiles().isNotEmpty()) return
        write("index.html", """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>My project</title>
  <link rel="stylesheet" href="style.css">
  <script src="script.js"></script>
</head>
<body>
  <main class="card">
    <p class="eyebrow">CODEDEV WORKSPACE</p>
    <h1>Hello, world.</h1>
    <p>Your project has separate HTML, CSS and JavaScript files.</p>
    <button id="action">Try it</button>
    <p id="message" aria-live="polite"></p>
  </main>
</body>
</html>
""")
        write("style.css", """* { box-sizing: border-box; }
body {
  min-height: 100vh; margin: 0; display: grid; place-items: center;
  padding: 24px; background: #101820; color: #edf4f7;
  font-family: system-ui, sans-serif;
}
.card {
  width: min(100%, 520px); padding: 36px; border: 1px solid #30404b;
  border-radius: 22px; background: #182630;
}
.eyebrow { color: #78dcc8; letter-spacing: .14em; font-size: 11px; }
h1 { margin: 12px 0; font-size: clamp(32px, 8vw, 54px); }
button {
  border: 0; border-radius: 10px; padding: 12px 18px;
  background: #78dcc8; color: #09211d; font-weight: 700;
}
""")
        write("script.js", """const button = document.querySelector("#action");
const message = document.querySelector("#message");
button.addEventListener("click", () => {
  message.textContent = "JavaScript is running inside your project.";
  console.log("Button clicked");
});
""")
    }

    private fun resolve(path: String): File {
        val normalized = normalizePath(path)
        val target = File(root, normalized).canonicalFile
        val rootPrefix = root.path + File.separator
        require(target.path == root.path || target.path.startsWith(rootPrefix)) {
            "The requested path is outside the project"
        }
        return target
    }

    private fun normalizePath(path: String): String {
        val raw = path.trim().replace('\\', '/')
        require(raw.isNotEmpty() && !raw.startsWith('/') && !Regex("^[A-Za-z]:").containsMatchIn(raw)) {
            "A project-relative file path is required"
        }
        val parts = mutableListOf<String>()
        raw.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> {
                    require(parts.isNotEmpty()) { "The requested path is outside the project" }
                    parts.removeAt(parts.lastIndex)
                }
                else -> {
                    require(part.none { it == '\u0000' || it == '\n' || it == '\r' }) {
                        "The file name contains an invalid character"
                    }
                    parts += part
                }
            }
        }
        require(parts.isNotEmpty()) { "A file name is required" }
        return parts.joinToString("/")
    }
}
