package com.myvault.app.ui.editor.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle

private data class SyntaxColors(
    val plain: Color,
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val function: Color,
    val decoratorOrType: Color,
)

private val lightSyntaxColors =
    SyntaxColors(
        plain = Color(0xFF24292F),
        keyword = Color(0xFFCF222E),
        string = Color(0xFF0A3069),
        comment = Color(0xFF6E7781),
        number = Color(0xFF0550AE),
        function = Color(0xFF8250DF),
        decoratorOrType = Color(0xFF953800),
    )

private val darkSyntaxColors =
    SyntaxColors(
        plain = Color(0xFFE6E5DF),
        keyword = Color(0xFFFF7B72),
        string = Color(0xFFA5D6FF),
        comment = Color(0xFF7D8590),
        number = Color(0xFF79C0FF),
        function = Color(0xFFD2A8FF),
        decoratorOrType = Color(0xFFFFA657),
    )

private val commentRegex = Regex("""(?m)(#[^\n]*|//[^\n]*|/\*[\s\S]*?\*/)""")
private val stringRegex = Regex("""(\"\"\"[\s\S]*?\"\"\"|'''[\s\S]*?'''|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`(?:\\.|[^`\\])*`)""")
private val decoratorRegex = Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
private val keywordRegex =
    Regex(
        """\b(?:def|for|in|if|else|elif|return|import|from|as|class|fun|val|var|const|let|function|async|await|true|false|null|None|True|False|try|catch|except|finally|while|do|break|continue|export|default|package|public|private|internal|override|sealed|data|object|interface|when|switch|case|new|this|self|super|yield|with|lambda|pass|raise|throw|typeof|instanceof)\b"""
    )
private val functionCallRegex = Regex("""\b([a-zA-Z_][a-zA-Z0-9_]*)(?=\s*\()""")
private val numberRegex = Regex("""\b(?:0x[0-9a-fA-F]+|\d+(?:\.\d+)?)\b""")
private val typeRegex = Regex("""\b[A-Z][a-zA-Z0-9_]*\b""")

object SyntaxHighlighter {

    fun highlight(code: String, language: String, darkTheme: Boolean): AnnotatedString {
        val colors = if (darkTheme) darkSyntaxColors else lightSyntaxColors
        val lang = language.lowercase().trim()
        val isPlainText = lang.isEmpty() || lang == "text" || lang == "txt" || lang == "plain"

        if (isPlainText) {
            return buildAnnotatedString {
                pushStyle(SpanStyle(color = colors.plain))
                append(code)
                pop()
            }
        }

        val occupied = BooleanArray(code.length)
        val spans = mutableListOf<Triple<Int, Int, SpanStyle>>()

        fun collect(regex: Regex, style: SpanStyle, groupIndex: Int = 0) {
            for (match in regex.findAll(code)) {
                val group = match.groups[groupIndex] ?: continue
                val start = group.range.first
                val end = group.range.last + 1
                if (start < 0 || end > code.length || start >= end) continue
                var overlaps = false
                for (pos in start until end) {
                    if (occupied[pos]) {
                        overlaps = true
                        break
                    }
                }
                if (!overlaps) {
                    for (pos in start until end) occupied[pos] = true
                    spans.add(Triple(start, end, style))
                }
            }
        }

        // Strict single-pass priority order so strings/comments never get miscolored.
        collect(commentRegex, SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic))
        collect(stringRegex, SpanStyle(color = colors.string))
        collect(decoratorRegex, SpanStyle(color = colors.decoratorOrType))
        collect(keywordRegex, SpanStyle(color = colors.keyword))
        collect(functionCallRegex, SpanStyle(color = colors.function), groupIndex = 1)
        collect(numberRegex, SpanStyle(color = colors.number))
        collect(typeRegex, SpanStyle(color = colors.decoratorOrType))

        return buildAnnotatedString {
            pushStyle(SpanStyle(color = colors.plain))
            append(code)
            pop()
            for ((start, end, style) in spans) {
                addStyle(style, start, end)
            }
        }
    }
}
