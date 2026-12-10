package com.yznacodedev

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Lightweight lexical highlighting. It never changes the source text. */
class CodeSyntaxHighlighting(
    private val language: String,
    private val darkTheme: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val comment = if (darkTheme) Color(0xFF78958B) else Color(0xFF54776A)
        val string = if (darkTheme) Color(0xFFE6B982) else Color(0xFF95601F)
        val keyword = if (darkTheme) Color(0xFFC5A5FF) else Color(0xFF7043A8)
        val number = if (darkTheme) Color(0xFF93C7FF) else Color(0xFF2866A0)
        val tag = if (darkTheme) Color(0xFF78DCC8) else Color(0xFF087E70)
        val function = if (darkTheme) Color(0xFF9FC7FF) else Color(0xFF315E9B)
        val property = if (darkTheme) Color(0xFFB6D68B) else Color(0xFF577E2C)

        val builder = buildAnnotatedString {
            append(source)
            val occupied = BooleanArray(source.length)
            fun paint(regex: Regex, color: Color) {
                regex.findAll(source).forEach { match ->
                    val start = match.range.first
                    val end = match.range.last + 1
                    if (start >= 0 && end <= source.length && (start until end).none { occupied[it] }) {
                        addStyle(SpanStyle(color = color), start, end)
                        for (index in start until end) occupied[index] = true
                    }
                }
            }

            val markup = language.equals("HTML", true)
            val css = language.equals("CSS", true)
            if (markup) {
                paint(Regex("""(?s)<!--.*?-->"""), comment)
                paint(Regex("""</?[A-Za-z][A-Za-z0-9:-]*(?:\s[^<>]*?)?/?>"""), tag)
                paint(Regex("""&(?:[A-Za-z]+|#\d+);"""), number)
            } else {
                paint(Regex("""(?m)//[^\n]*|(?s)/\*.*?\*/"""), comment)
                paint(Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'"""), string)
                if (css) {
                    paint(Regex("""(?m)^[ \t]*[.#]?[A-Za-z_][\w-]*(?=\s*[,\{])"""), function)
                    paint(Regex("""\b[a-z-]+(?=\s*:)""", RegexOption.IGNORE_CASE), property)
                    paint(Regex("""#[0-9a-fA-F]{3,8}\b"""), number)
                    paint(Regex("""!important|@(?:media|supports|keyframes|import|font-face)"""), keyword)
                } else {
                    val words = when (language.uppercase()) {
                        "JAVASCRIPT" -> "const|let|var|function|return|if|else|for|while|do|switch|case|break|continue|new|this|class|extends|import|export|from|as|async|await|try|catch|finally|throw|typeof|instanceof|in|of|true|false|null|undefined"
                        "KOTLIN" -> "fun|val|var|class|object|data|sealed|interface|enum|return|if|else|when|for|while|do|break|continue|this|super|import|package|is|as|in|true|false|null|try|catch|finally|throw|suspend|override|private|public|protected|internal"
                        "C", "C++" -> "int|char|float|double|void|short|long|unsigned|signed|const|static|struct|class|enum|namespace|using|std|include|return|if|else|for|while|do|switch|case|break|continue|new|delete|public|private|protected|virtual|auto|true|false|nullptr"
                        else -> "TODO|NOTE"
                    }
                    paint(Regex("""\b(?:$words)\b"""), keyword)
                    paint(Regex("""\b\d+(?:\.\d+)?[fFuUlL]*\b"""), number)
                    paint(Regex("""\b[A-Za-z_][A-Za-z0-9_]*(?=\s*\()"""), function)
                }
            }
        }
        return TransformedText(builder, OffsetMapping.Identity)
    }
}
