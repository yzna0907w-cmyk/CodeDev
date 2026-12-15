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
        else -> null
    }
}
