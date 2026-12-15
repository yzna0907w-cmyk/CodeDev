package com.yznacodedev

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WandboxCompiler(
    val name: String,
    val language: String,
    val version: String,
    val displayName: String
) {
    val label: String get() = "$displayName · $version"
}

data class WandboxExecution(
    val output: String,
    val compileOutput: String,
    val exitCode: Int?,
    val succeeded: Boolean
)

/**
 * Public Wandbox online compiler adapter.
 *
 * Only the active source file is uploaded, and only after the user taps Run Online.
 * Compiler IDs are always discovered from the live list endpoint rather than guessed.
 */
object WandboxService {
    const val COMPILERS_URL = "https://wandbox.org/api/list.json"
    const val EXECUTE_URL = "https://wandbox.org/api/compile.json"

    fun fetchCompilers(): List<WandboxCompiler> {
        val connection = (URL(COMPILERS_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("Online compiler catalog returned HTTP $status.")
            return parseCompilers(body)
        } finally {
            connection.disconnect()
        }
    }

    fun parseCompilers(body: String): List<WandboxCompiler> {
        val json = JSONArray(body)
        return buildList {
            for (i in 0 until json.length()) {
                val item = json.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val language = item.optString("language").trim()
                if (name.isBlank() || language.isBlank()) continue
                val version = item.optString("version").ifBlank { "unknown" }
                val displayName = item.optString("display-name").ifBlank { name }
                add(WandboxCompiler(name, language, version, displayName))
            }
        }.distinctBy { it.name }.sortedWith(
            compareBy<WandboxCompiler> { it.language.lowercase() }.thenByDescending { it.version }
        )
    }

    fun findCompilers(compilers: List<WandboxCompiler>, language: String): List<WandboxCompiler> {
        val aliases = when (language.trim().lowercase()) {
            "c++", "cpp" -> setOf("c++", "cpp")
            "c#", "csharp" -> setOf("c#", "csharp")
            "node.js", "javascript", "js" -> setOf("javascript", "node.js", "nodejs")
            "typescript", "ts" -> setOf("typescript")
            "shell", "bash" -> setOf("bash", "shell")
            else -> setOf(language.trim().lowercase())
        }
        return compilers.filter { it.language.trim().lowercase() in aliases }
    }

    fun execute(
        compiler: WandboxCompiler,
        source: String,
        stdin: String = "",
        timeoutMs: Int = 45_000
    ): WandboxExecution {
        require(source.isNotBlank()) { "The active source file is empty." }
        require(source.length <= 500_000) { "The active source file exceeds the 500 KB online limit." }
        require(stdin.length <= 20_000) { "Program input exceeds the 20 KB limit." }
        require(compiler.name.matches(Regex("[A-Za-z0-9._+-]{1,120}"))) {
            "Invalid online compiler identifier."
        }

        val payload = JSONObject()
            .put("compiler", compiler.name)
            .put("code", source)
            .put("stdin", stdin)
            .put("save", false)
        val connection = (URL(EXECUTE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException(detail.ifBlank { "Wandbox returned HTTP $status." })
            }
            val response = JSONObject(body)
            val compilerOut = buildString {
                val normal = response.optString("compiler_output")
                val error = response.optString("compiler_error")
                if (normal.isNotBlank()) append(normal.trimEnd())
                if (error.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(error.trimEnd())
                }
            }
            val programOut = buildString {
                val normal = response.optString("program_output")
                val error = response.optString("program_error")
                if (normal.isNotBlank()) append(normal.trimEnd())
                if (error.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(error.trimEnd())
                }
            }
            val statusValue = response.optString("status")
            val exitCode = statusValue.toIntOrNull()
            val signal = response.optString("signal").takeIf { it.isNotBlank() && it != "null" }
            val output = buildString {
                if (compilerOut.isNotBlank()) {
                    append("COMPILER\n")
                    append(compilerOut)
                }
                if (programOut.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append("PROGRAM\n")
                    append(programOut)
                }
                if (signal != null) {
                    if (isNotEmpty()) append("\n\n")
                    append("Signal: ")
                    append(signal)
                }
                if (isBlank()) append("Program finished with no output.")
            }
            return WandboxExecution(
                output = output,
                compileOutput = compilerOut,
                exitCode = exitCode,
                succeeded = exitCode == 0 && signal == null
            )
        } finally {
            connection.disconnect()
        }
    }
}
