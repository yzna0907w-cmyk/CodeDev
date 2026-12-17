package com.yznacodedev

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Installs verified universal pure-Python wheels into app-private storage. */
object PythonPackageInstaller {
    private const val MAX_WHEEL_BYTES = 20 * 1024 * 1024
    private const val MAX_EXPANDED_BYTES = 40 * 1024 * 1024

    fun install(context: Context, rawName: String): String {
        val name = rawName.trim()
        require(Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$").matches(name)) { "Use: pip install package-name" }
        val metadata = fetchJson("https://pypi.org/pypi/$name/json")
        val info = metadata.getJSONObject("info")
        val canonicalName = info.optString("name", name)
        val dependencies = info.optJSONArray("requires_dist")
        require(dependencies == null || dependencies.length() == 0) {
            "$canonicalName declares dependencies. This lightweight installer currently accepts standalone pure-Python packages only; dependency resolution is not enabled yet."
        }
        val releases = metadata.getJSONArray("urls")
        var wheel: JSONObject? = null
        for (i in 0 until releases.length()) {
            val candidate = releases.getJSONObject(i)
            if (candidate.optString("filename").endsWith("py3-none-any.whl") || candidate.optString("filename").endsWith("py2.py3-none-any.whl")) { wheel = candidate; break }
        }
        val selected = wheel ?: error("No universal py3-none-any wheel found for $canonicalName. Native/Android-specific packages are not supported.")
        val wheelUrl = URL(selected.getString("url"))
        require(wheelUrl.protocol == "https" && wheelUrl.host == "files.pythonhosted.org") { "PyPI returned an untrusted wheel host." }
        val bytes = download(wheelUrl.toString(), MAX_WHEEL_BYTES)
        val expected = selected.getJSONObject("digests").optString("sha256")
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        require(expected.isNotBlank() && actual.equals(expected, true)) { "Wheel checksum verification failed." }

        val root = File(context.filesDir, "python-packages").canonicalFile
        check(root.isDirectory || root.mkdirs()) { "Could not create Python package directory." }
        val entries = mutableListOf<Pair<String, ByteArray>>()
        var expanded = 0
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name.replace('\\', '/')
                require(!path.startsWith("/") && path.split('/').none { it == ".." }) { "Wheel contains an unsafe file path." }
                if (!entry.isDirectory) {
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        expanded += count
                        require(expanded <= MAX_EXPANDED_BYTES) { "Expanded wheel exceeds the 40 MB safety limit." }
                        output.write(buffer, 0, count)
                    }
                    entries += path to output.toByteArray()
                    require(entries.size <= 3000) { "Wheel contains too many files." }
                }
                zip.closeEntry()
            }
        }
        require(entries.isNotEmpty()) { "The downloaded wheel was empty." }
        entries.forEach { (path, data) ->
            val destination = File(root, path).canonicalFile
            require(destination.path.startsWith(root.path + File.separator)) { "Unsafe wheel destination." }
            destination.parentFile?.mkdirs()
            destination.writeBytes(data)
        }
        return "$canonicalName " + info.optString("version") + " installed in app-private Python packages."
    }

    private fun fetchJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "CodeDev-Android")
        return try {
            require(connection.responseCode in 200..299) { "PyPI request failed with HTTP " + connection.responseCode + "." }
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }

    private fun download(address: String, limit: Int): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        return try {
            require(connection.responseCode in 200..299) { "Wheel download failed with HTTP " + connection.responseCode + "." }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= limit) { "Wheel exceeds the 20 MB download limit." }
                    output.write(buffer, 0, count)
                }
            }
            output.toByteArray()
        } finally { connection.disconnect() }
    }
}
