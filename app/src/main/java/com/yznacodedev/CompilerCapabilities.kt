package com.yznacodedev

/**
 * Honest capability registry for the execution engines shipped in this APK.
 * Editing/highlighting support is intentionally separate from compile/run support.
 */
data class LanguageCapability(
    val language: String,
    val engine: String,
    val description: String,
    val available: Boolean
)

object CompilerCapabilities {
    val all: List<LanguageCapability> = listOf(
        LanguageCapability(
            language = "HTML",
            engine = "Android System WebView",
            description = "Renders local HTML documents and project assets.",
            available = true
        ),
        LanguageCapability(
            language = "CSS",
            engine = "WebView CSS engine",
            description = "Applies styles in the live web preview.",
            available = true
        ),
        LanguageCapability(
            language = "JavaScript",
            engine = "WebView JavaScript runtime",
            description = "Executes project JavaScript and exposes console output and runtime errors.",
            available = true
        ),
        LanguageCapability(
            language = "Kotlin",
            engine = "No Kotlin compiler bundled",
            description = "Editing and syntax highlighting only; compilation is not available yet.",
            available = false
        ),
        LanguageCapability(
            language = "C",
            engine = "No C toolchain bundled",
            description = "Editing and syntax highlighting only; compilation is not available yet.",
            available = false
        ),
        LanguageCapability(
            language = "C++",
            engine = "No C++ toolchain bundled",
            description = "Editing and syntax highlighting only; compilation is not available yet.",
            available = false
        )
    )

    fun forLanguage(language: String): LanguageCapability? =
        all.firstOrNull { it.language.equals(language, ignoreCase = true) }
}
