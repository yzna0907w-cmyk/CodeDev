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
    private val darkTheme: Boolean,
    private val keywordOverride: Color? = null,
    private val stringOverride: Color? = null,
    private val commentOverride: Color? = null,
    private val numberOverride: Color? = null
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val comment = commentOverride ?: if (darkTheme) Color(0xFF78958B) else Color(0xFF54776A)
        val string = stringOverride ?: if (darkTheme) Color(0xFFE6B982) else Color(0xFF95601F)
        val keyword = keywordOverride ?: if (darkTheme) Color(0xFFC5A5FF) else Color(0xFF7043A8)
        val number = numberOverride ?: if (darkTheme) Color(0xFF93C7FF) else Color(0xFF2866A0)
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
                paint(Regex("""</?|/?>|[A-Za-z][A-Za-z0-9:-]*(?=\s|/?>)"""), tag)
                paint(Regex("""\b[A-Za-z_:][A-Za-z0-9_:.-]*(?=\s*=)"""), property)
                paint(Regex(""""(?:\\\\.|[^"\\\\])*"|'(?:\\\\.|[^'\\\\])*'"""), string)
                paint(Regex("""&(?:[A-Za-z]+|#\d+);"""), number)
            } else {
                paint(Regex("""(?m)//[^\n]*|(?s)/\*.*?\*/"""), comment)
                if (language.equals("PYTHON", true) || language.equals("SHELL", true) || language.equals("RUBY", true)) {
                    paint(Regex("""(?m)#[^\n]*"""), comment)
                }
                if (language.equals("SQL", true)) paint(Regex("""(?m)--[^\n]*"""), comment)
                paint(Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'"""), string)
                if (css) {
                    paint(Regex("""(?m)^[ \t]*[.#]?[A-Za-z_][\w-]*(?=\s*[,\{])"""), function)
                    paint(Regex("""\b[a-z-]+(?=\s*:)""", RegexOption.IGNORE_CASE), property)
                    paint(Regex("""#[0-9a-fA-F]{3,8}\b"""), number)
                    paint(Regex("""!important|@(?:media|supports|keyframes|import|font-face)"""), keyword)
                } else {
                    val words = when (language.uppercase()) {
                        "JAVASCRIPT", "TYPESCRIPT" -> "const|let|var|function|return|if|else|for|while|do|switch|case|break|continue|new|this|class|extends|import|export|from|as|async|await|try|catch|finally|throw|typeof|instanceof|in|of|true|false|null|undefined|interface|type|enum|implements|private|public|readonly|declare"
                        "KOTLIN" -> "fun|val|var|class|object|data|sealed|interface|enum|return|if|else|when|for|while|do|break|continue|this|super|import|package|is|as|in|true|false|null|try|catch|finally|throw|suspend|override|private|public|protected|internal"
                        "C", "C++", "JAVA" -> "int|char|float|double|void|short|long|unsigned|signed|const|static|struct|class|enum|namespace|using|std|include|return|if|else|for|while|do|switch|case|break|continue|new|delete|public|private|protected|virtual|auto|true|false|nullptr|package|import|extends|implements|interface|final|abstract|throws|try|catch"
                        "PYTHON" -> "def|class|return|if|elif|else|for|while|break|continue|import|from|as|with|try|except|finally|raise|pass|lambda|yield|async|await|and|or|not|in|is|True|False|None|global|nonlocal"
                        "RUST" -> "fn|let|mut|pub|struct|enum|impl|trait|use|mod|crate|self|Self|return|if|else|match|loop|while|for|in|break|continue|async|await|move|where|type|const|static|unsafe|true|false"
                        "GO" -> "package|import|func|var|const|type|struct|interface|map|chan|go|defer|select|return|if|else|for|range|switch|case|break|continue|fallthrough|goto|true|false|nil"
                        "SWIFT" -> "import|func|var|let|class|struct|enum|protocol|extension|return|if|else|guard|for|while|switch|case|break|continue|defer|do|catch|throw|try|async|await|nil|true|false|self|Self"
                        "RUBY" -> "def|class|module|end|if|elsif|else|unless|case|when|while|until|for|in|do|begin|rescue|ensure|return|yield|true|false|nil|self|require"
                        "PHP" -> "function|class|public|private|protected|static|return|if|else|elseif|foreach|as|for|while|do|switch|case|break|continue|new|echo|print|namespace|use|try|catch|finally|throw|true|false|null"
                        "SQL" -> "SELECT|FROM|WHERE|JOIN|LEFT|RIGHT|INNER|OUTER|ON|AS|INSERT|INTO|VALUES|UPDATE|SET|DELETE|CREATE|TABLE|ALTER|DROP|INDEX|PRIMARY|KEY|FOREIGN|REFERENCES|NOT|NULL|AND|OR|ORDER|BY|GROUP|HAVING|LIMIT|DISTINCT|COUNT|SUM|AVG"
                        "JSON" -> "true|false|null"
                        "SHELL" -> "if|then|else|elif|fi|for|while|do|done|case|esac|function|in|export|local|readonly|return|exit"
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
