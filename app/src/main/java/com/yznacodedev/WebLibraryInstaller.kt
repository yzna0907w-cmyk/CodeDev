package com.yznacodedev

import java.net.HttpURLConnection
import java.net.URL

data class WebLibraryFile(val path: String, val url: String)
data class WebLibrary(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val sizeLabel: String,
    val files: List<WebLibraryFile>
)

/**
 * Downloads pinned browser libraries into the current project. These are project
 * dependencies, not native Android language toolchains.
 */
object WebLibraryInstaller {
    private fun jsdelivr(path: String) = "https://cdn.jsdelivr.net/npm/$path"

    val catalog = listOf(
        WebLibrary("react", "React + ReactDOM", "18.3.1", "React UI runtime. Use Babel to transform JSX/TSX before loading it.", "~150 KB", listOf(
            WebLibraryFile("vendor/react-18.3.1.production.min.js", jsdelivr("react@18.3.1/umd/react.production.min.js")),
            WebLibraryFile("vendor/react-dom-18.3.1.production.min.js", jsdelivr("react-dom@18.3.1/umd/react-dom.production.min.js"))
        )),
        WebLibrary("three", "Three.js", "0.160.0", "WebGL 3D library for interactive scenes and browser-based 3D projects.", "~670 KB", listOf(
            WebLibraryFile("vendor/three-0.160.0.min.js", jsdelivr("three@0.160.0/build/three.min.js"))
        )),
        WebLibrary("typescript", "TypeScript Compiler", "5.7.3", "Transpiles TypeScript/TSX source for the local WebView preview. It is not Node.js or tsc on the Android shell.", "~9 MB", listOf(
            WebLibraryFile("vendor/typescript-5.7.3.js", jsdelivr("typescript@5.7.3/lib/typescript.js"))
        )),
        WebLibrary("babel", "Babel Standalone", "7.26.4", "Transforms JSX and modern JavaScript in browser projects; pair it with React when needed.", "~3 MB", listOf(
            WebLibraryFile("vendor/babel-7.26.4.min.js", jsdelivr("@babel/standalone@7.26.4/babel.min.js"))
        )),
        WebLibrary("vue", "Vue", "3.5.13", "Progressive UI framework with a browser-ready global build.", "~150 KB", listOf(
            WebLibraryFile("vendor/vue-3.5.13.global.prod.js", jsdelivr("vue@3.5.13/dist/vue.global.prod.js"))
        )),
        WebLibrary("alpine", "Alpine.js", "3.14.8", "Small declarative interaction library for HTML projects.", "~45 KB", listOf(
            WebLibraryFile("vendor/alpine-3.14.8.min.js", jsdelivr("alpinejs@3.14.8/dist/cdn.min.js"))
        )),
        WebLibrary("lucide", "Lucide Icons", "0.468.0", "Lightweight icon set for web interfaces.", "~700 KB", listOf(
            WebLibraryFile("vendor/lucide-0.468.0.min.js", jsdelivr("lucide@0.468.0/dist/umd/lucide.min.js"))
        )),
        WebLibrary("lodash", "Lodash", "4.17.21", "Utility helpers for arrays, objects and common JavaScript tasks.", "~70 KB", listOf(
            WebLibraryFile("vendor/lodash-4.17.21.min.js", jsdelivr("lodash@4.17.21/lodash.min.js"))
        )),
        WebLibrary("axios", "Axios", "1.7.9", "HTTP client for web projects. Network access still depends on the target server and CORS policy.", "~45 KB", listOf(
            WebLibraryFile("vendor/axios-1.7.9.min.js", jsdelivr("axios@1.7.9/dist/axios.min.js"))
        ))
    )

    fun install(library: WebLibrary, workspace: WorkspaceStore): List<String> {
        val approved = catalog.firstOrNull { it.id == library.id && it.version == library.version }
            ?: throw IllegalArgumentException("Package is not in the approved catalog.")
        val downloaded = approved.files.map { asset ->
            val uri = URL(asset.url)
            require(uri.protocol == "https" && uri.host == "cdn.jsdelivr.net") {
                "Package source is not approved."
            }
            val connection = uri.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            try {
                val status = connection.responseCode
                require(status in 200..299) {
                    if (status in 300..399) "Package CDN redirected unexpectedly; retry later."
                    else "Download failed with HTTP $status."
                }
                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 20 * 1024 * 1024) { "A package file exceeds the 20 MB safety limit." }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                require(bytes.isNotEmpty()) { "Package download was empty." }
                asset.path to bytes
            } finally {
                connection.disconnect()
            }
        }
        // Write only after every file has downloaded successfully, avoiding half-installed packages.
        downloaded.forEach { (path, bytes) -> workspace.writeBytes(path, bytes) }
        return downloaded.map { it.first }
    }
}
