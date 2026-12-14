package com.yznacodedev

import java.net.HttpURLConnection
import java.net.URL

data class WebLibraryFile(val path: String, val url: String)
data class WebLibrary(val id: String, val name: String, val version: String, val description: String, val files: List<WebLibraryFile>)

object WebLibraryInstaller {
    val catalog = listOf(
        WebLibrary("react", "React + ReactDOM", "18.3.1", "React UI runtime. JSX requires a separate build step.", listOf(
            WebLibraryFile("vendor/react-18.3.1.production.min.js", "https://cdn.jsdelivr.net/npm/react@18.3.1/umd/react.production.min.js"),
            WebLibraryFile("vendor/react-dom-18.3.1.production.min.js", "https://cdn.jsdelivr.net/npm/react-dom@18.3.1/umd/react-dom.production.min.js")
        )),
        WebLibrary("three", "Three.js", "0.160.0", "Three-dimensional WebGL library for browser projects.", listOf(
            WebLibraryFile("vendor/three-0.160.0.min.js", "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js")
        ))
    )

    fun install(library: WebLibrary, workspace: WorkspaceStore): List<String> {
        require(catalog.any { it.id == library.id && it.version == library.version }) { "Package is not in the approved catalog." }
        return library.files.map { asset ->
            val uri = URL(asset.url)
            require(uri.protocol == "https" && uri.host == "cdn.jsdelivr.net") { "Package source is not approved." }
            val connection = uri.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            try {
                val status = connection.responseCode
                require(status in 200..299) { "Download failed with HTTP $status." }
                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 8 * 1024 * 1024) { "Package exceeds the 8 MB file limit." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                require(bytes.isNotEmpty()) { "Package download was empty." }
                workspace.writeBytes(asset.path, bytes)
                asset.path
            } finally { connection.disconnect() }
        }
    }
}
