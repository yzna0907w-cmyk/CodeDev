package com.yznacodedev

/** Discord Developer Portal asset keys used by Rich Presence. */
object DiscordLanguageAssets {
    fun keyFor(language: String): String? = when (language.uppercase()) {
        "HTML" -> "lang_html"
        "CSS" -> "lang_css"
        "JAVASCRIPT" -> "lang_javascript"
        "TYPESCRIPT" -> "lang_typescript"
        "PYTHON" -> "lang_python"
        "JAVA" -> "lang_java"
        "KOTLIN" -> "lang_kotlin"
        "RUST" -> "lang_rust"
        "GO" -> "lang_go"
        "C" -> "lang_c"
        "CPP", "C++" -> "lang_cpp"
        "CSHARP", "C#" -> "lang_csharp"
        "DART" -> "lang_dart"
        "JSON" -> "lang_json"
        "SQL" -> "lang_sql"
        "SHELL" -> "lang_shell"
        "RUBY" -> "lang_ruby"
        "PHP" -> "lang_php"
        "SWIFT" -> "lang_swift"
        "REACT" -> "lang_react"
        "NODE", "NODEJS", "NODE.JS" -> "lang_nodejs"
        "NEXT", "NEXTJS", "NEXT.JS" -> "lang_nextjs"
        "THREE", "THREEJS", "THREE.JS" -> "lang_threejs"
        else -> null
    }

    /** Detect an installed browser framework from the project's package.json. */
    fun frameworkKeyFor(projectFiles: Map<String, String>): String? {
        val manifest = projectFiles.entries
            .firstOrNull { it.key.substringAfterLast('/').equals("package.json", ignoreCase = true) }
            ?.value ?: return null
        return when {
            Regex("[\"']next[\"']\\s*:").containsMatchIn(manifest) -> "lang_nextjs"
            Regex("[\"']three[\"']\\s*:").containsMatchIn(manifest) -> "lang_threejs"
            Regex("[\"']react[\"']\\s*:").containsMatchIn(manifest) -> "lang_react"
            Regex("[\"']node[\"']\\s*:").containsMatchIn(manifest) -> "lang_nodejs"
            else -> null
        }
    }
}
