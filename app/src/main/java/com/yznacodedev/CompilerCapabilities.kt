package com.yznacodedev

/**
 * Editing support and execution are separate capabilities. "Remote" means CodeDev
 * can use a compiler returned by the user's configured Piston-compatible endpoint.
 */
enum class ExecutionMode { LOCAL, REMOTE_ENDPOINT, WEB_LIBRARY, EDITOR_ONLY }

data class LanguageCapability(
    val language: String,
    val engine: String,
    val description: String,
    val mode: ExecutionMode
) {
    val available: Boolean get() = mode == ExecutionMode.LOCAL || mode == ExecutionMode.WEB_LIBRARY
}

object CompilerCapabilities {
    val all: List<LanguageCapability> = listOf(
        LanguageCapability("HTML", "Android WebView", "Render project pages and local assets on this device.", ExecutionMode.LOCAL),
        LanguageCapability("CSS", "Android WebView", "Style the live project preview on this device.", ExecutionMode.LOCAL),
        LanguageCapability("JavaScript", "Android WebView", "Run browser JavaScript and inspect console output locally.", ExecutionMode.LOCAL),
        LanguageCapability("Python", "Embedded CPython 3.11", "Run Python files locally inside CodeDev.", ExecutionMode.LOCAL),
        LanguageCapability("TypeScript", "TypeScript compiler library", "Download the lightweight compiler library to transpile TypeScript for WebView projects; this is not Node.js.", ExecutionMode.WEB_LIBRARY),
        LanguageCapability("React / JSX", "React + Babel libraries", "Install React and Babel into a web project; JSX/TSX runs in the WebView after transpilation.", ExecutionMode.WEB_LIBRARY),
        LanguageCapability("Three.js", "Three.js browser library", "Install the WebGL 3D library into a web project.", ExecutionMode.WEB_LIBRARY),
        LanguageCapability("Rust", "Configured remote compiler", "Compilation requires a Rust runtime on a compiler endpoint you control or are authorized to use.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("C", "Configured remote compiler", "Compilation requires a C runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("C++", "Configured remote compiler", "Compilation requires a C++ runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("C#", "Configured remote compiler", "Compilation requires a C# runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Node.js", "Configured remote compiler", "Node.js execution requires a Node runtime; the Android WebView is not Node.js.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Go", "Configured remote compiler", "Compilation requires a Go runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Java", "Configured remote compiler", "Compilation requires a Java runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Kotlin", "Configured remote compiler", "Compilation requires a Kotlin runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("PHP", "Configured remote compiler", "Execution requires a PHP runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Ruby", "Configured remote compiler", "Execution requires a Ruby runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Swift", "Configured remote compiler", "Compilation requires a Swift runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Dart", "Configured remote compiler", "Compilation requires a Dart runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Lua", "Configured remote compiler", "Execution requires a Lua runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("SQL", "Configured remote compiler", "SQL execution requires a database/runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT),
        LanguageCapability("Shell", "Configured remote compiler", "Shell execution requires a compatible runtime on a configured compiler endpoint.", ExecutionMode.REMOTE_ENDPOINT)
    )

    fun forLanguage(language: String): LanguageCapability? =
        all.firstOrNull { it.language.equals(language.trim(), ignoreCase = true) }
}
