package com.yznacodedev

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class CompilerRuntime(
    val language: String,
    val version: String,
    val aliases: List<String>
) {
    val label: String get() = "$language · $version"
}

data class CompilerExecution(
    val language: String,
    val version: String,
    val output: String,
    val exitCode: Int?,
    val compileOutput: String,
    val succeeded: Boolean
)

/**
 * Piston-compatible remote compiler client.
 *
 * The API endpoint is user-configured because the public Piston service may require
 * authorization. Source code is sent to that endpoint only after the user taps Run.
 */
object CompilerService {
    fun normalizeApiRoot(endpoint: String): String {
        val trimmed = endpoint.trim().trimEnd('/')
        require(trimmed.isNotBlank()) { "Enter a compiler server URL." }
        val uri = runCatching { URI(trimmed) }.getOrElse {
            throw IllegalArgumentException("Enter a valid compiler server URL.")
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        require(host != null && uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "The compiler URL must contain a host and must not include credentials, a query, or a fragment."
        }
        val localHost = host == "localhost" || host == "::1" || host == "127.0.0.1"
        val privateIpv4 = host.split(".").let { parts ->
            if (parts.size != 4) false else {
                val octets = parts.mapNotNull { it.toIntOrNull() }
                octets.size == 4 && octets.all { it in 0..255 } &&
                    (octets[0] == 10 || (octets[0] == 192 && octets[1] == 168) ||
                        (octets[0] == 172 && octets[1] in 16..31))
            }
        }
        require(scheme == "https" || (scheme == "http" && (localHost || privateIpv4))) {
            "Use HTTPS for remote servers. HTTP is allowed only for localhost or a private LAN address."
        }
        require(uri.port == -1 || uri.port in 1..65535) { "The compiler server port is invalid." }
        val normalized = uri.normalize().toASCIIString().trimEnd('/')
        return when {
            normalized.endsWith("/api/v2/piston") -> normalized
            normalized.endsWith("/api/v2") -> normalized
            else -> "$normalized/api/v2"
        }
    }

    fun fetchRuntimes(endpoint: String, token: String = ""): List<CompilerRuntime> {
        val root = normalizeApiRoot(endpoint)
        val connection = open("$root/runtimes", "GET", token)
        try {
            val status = connection.responseCode
            val body = readBody(connection, status)
            if (status !in 200..299) throw IllegalStateException(errorMessage(status, body))
            val json = JSONArray(body)
            return buildList {
                for (index in 0 until json.length()) {
                    val item = json.getJSONObject(index)
                    val aliasesJson = item.optJSONArray("aliases") ?: JSONArray()
                    val aliases = buildList {
                        for (aliasIndex in 0 until aliasesJson.length()) {
                            aliasesJson.optString(aliasIndex).takeIf(String::isNotBlank)?.let(::add)
                        }
                    }
                    add(
                        CompilerRuntime(
                            language = item.optString("language"),
                            version = item.optString("version"),
                            aliases = aliases
                        )
                    )
                }
            }.filter { it.language.isNotBlank() && it.version.isNotBlank() }
                .distinctBy { it.language.lowercase() to it.version }
                .sortedBy { it.language.lowercase() }
        } finally {
            connection.disconnect()
        }
    }

    fun execute(
        endpoint: String,
        token: String,
        runtime: CompilerRuntime,
        projectFiles: Map<String, String>,
        entryPath: String,
        stdin: String
    ): CompilerExecution {
        require(projectFiles.isNotEmpty()) { "There are no source files to compile." }
        require(projectFiles.values.all { it.length <= 500_000 }) {
            "A source file is too large for the remote runner (500 KB limit per file)."
        }
        require(projectFiles.values.sumOf { it.length } <= 1_000_000) {
            "The selected project exceeds the 1 MB remote-runner upload limit."
        }
        val safeEntry = safeRelativePath(entryPath)
        val selectedSource = projectFiles[safeEntry]
            ?: throw IllegalArgumentException("The active source file was not found in the project.")
        val sources = linkedMapOf(safeEntry to selectedSource)
        projectFiles.forEach { (path, content) ->
            val safePath = safeRelativePath(path)
            if (safePath != safeEntry && isSourceFile(safePath)) sources[safePath] = content
        }
        require(sources.size <= 30) { "The remote runner accepts up to 30 source files per run." }

        val files = JSONArray()
        sources.forEach { (path, content) ->
            files.put(JSONObject().put("name", path).put("content", content).put("encoding", "utf8"))
        }
        val payload = JSONObject()
            .put("language", runtime.language)
            .put("version", runtime.version)
            .put("files", files)
            .put("stdin", stdin.take(20_000))
            .put("args", JSONArray())
            .put("compile_timeout", 10_000)
            .put("run_timeout", 5_000)
        val connection = open("${normalizeApiRoot(endpoint)}/execute", "POST", token)
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val body = readBody(connection, status)
            if (status !in 200..299) throw IllegalStateException(errorMessage(status, body))
            val response = JSONObject(body)
            val compile = response.optJSONObject("compile")
            val run = response.optJSONObject("run") ?: JSONObject()
            val compileOutput = compile?.optString("output").orEmpty()
            val compileCode = compile?.takeIf { it.has("code") }?.optInt("code")
            val runOutput = run.optString("output").ifBlank {
                run.optString("stdout") + run.optString("stderr")
            }
            val runCode = if (run.has("code") && !run.isNull("code")) run.optInt("code") else null
            val compileFailed = compileCode != null && compileCode != 0
            val output = buildString {
                if (compileOutput.isNotBlank()) {
                    append("COMPILER OUTPUT\n")
                    append(compileOutput.trimEnd())
                    append("\n\n")
                }
                if (runOutput.isNotBlank()) append(runOutput.trimEnd())
                if (isBlank()) append(if (compileFailed) "Compilation failed." else "Program finished with no output.")
            }
            return CompilerExecution(
                language = response.optString("language", runtime.language),
                version = response.optString("version", runtime.version),
                output = output,
                exitCode = if (compileFailed) compileCode else runCode,
                compileOutput = compileOutput,
                succeeded = !compileFailed && (runCode == null || runCode == 0)
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, method: String, token: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 12_000
        connection.readTimeout = 35_000
        connection.setRequestProperty("Accept", "application/json")
        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${token.trim()}")
        return connection
    }

    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun errorMessage(status: Int, body: String): String {
        val message = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
        return when (status) {
            401, 403 -> "Compiler authorization was rejected. Check the endpoint token or use a server you control."
            429 -> "The compiler server is rate-limiting requests. Wait a moment and try again."
            else -> message.ifBlank { "Compiler server returned HTTP $status." }
        }
    }

    private fun safeRelativePath(path: String): String {
        val normalized = path.trim().replace('\\', '/')
        require(normalized.isNotBlank() && !normalized.startsWith('/') &&
            normalized.split('/').none { it == ".." || it.isBlank() }) {
            "Invalid project-relative source path: $path"
        }
        return normalized
    }

    private fun isSourceFile(path: String): Boolean =
        path.substringAfterLast('.', "").lowercase() in setOf(
            "c", "h", "cc", "cpp", "cxx", "hpp", "hxx", "java", "kt", "kts",
            "py", "rs", "go", "js", "jsx", "mjs", "ts", "tsx", "rb", "php", "cs", "swift",
            "scala", "sh", "lua", "r", "pl", "dart"
        )
}
