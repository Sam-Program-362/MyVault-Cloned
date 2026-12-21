package com.myvault.app.ui.editor.markdown

/** AST nodes for native Compose Markdown rendering. */
sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class BulletItem(val depth: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class OrderedItem(val depth: Int, val number: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class TaskItem(val depth: Int, val checked: Boolean, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Blockquote(val children: List<MarkdownBlock>) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
    data class ImageBlock(val alt: String, val url: String) : MarkdownBlock
    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlignment>,
        val rows: List<List<String>>,
    ) : MarkdownBlock
}

enum class TableAlignment { LEFT, CENTER, RIGHT }

sealed interface MarkdownInline {
    data class Text(val text: String) : MarkdownInline
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline
    data class Strikethrough(val children: List<MarkdownInline>) : MarkdownInline
    data class Code(val code: String) : MarkdownInline
    data class Link(val label: String, val url: String) : MarkdownInline
}

private val headingRegex = Regex("""^(#{1,4})\s+(.+)$""")
private val hrRegex = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val fenceOpenRegex = Regex("""^\s*```([a-zA-Z0-9_+-]*)\s*$""")
private val fenceCloseRegex = Regex("""^\s*```\s*$""")
private val taskItemRegex = Regex("""^(\s*)[-*+]\s+\[([ xX])]\s+(.*)$""")
private val bulletItemRegex = Regex("""^(\s*)[-*+]\s+(.*)$""")
private val orderedItemRegex = Regex("""^(\s*)(\d+)\.\s+(.*)$""")
private val standaloneImageRegex = Regex("""^\s*!\[([^]]*)]\(([^)\s]+(?:\s+"[^"]*")?)\)\s*$""")
private val inlineImageExtractRegex = Regex("""!\[([^]]*)]\(([^)]+)\)""")

object MarkdownParser {

    fun parse(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").split("\n")
        return parseBlocks(lines)
    }

    private fun parseBlocks(lines: List<String>): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val listLine = normalizeLeadingTabs(line)
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block
            val fenceMatch = fenceOpenRegex.matchEntire(line)
            if (fenceMatch != null) {
                val lang = fenceMatch.groupValues[1].trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !fenceCloseRegex.matches(lines[i])) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size && fenceCloseRegex.matches(lines[i])) i++
                blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
                continue
            }

            // 2. Blockquote (recursively parses nested quotes, code blocks, rules, lists, images)
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size) {
                    val cur = lines[i]
                    val curTrimmed = cur.trimStart()
                    if (curTrimmed.startsWith(">")) {
                        val stripped = curTrimmed.removePrefix(">")
                        quoteLines.add(if (stripped.startsWith(" ")) stripped.substring(1) else stripped)
                        i++
                    } else {
                        break
                    }
                }
                val children = parseBlocks(quoteLines)
                if (children.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Blockquote(children))
                }
                continue
            }

            // 3. Horizontal rule
            if (hrRegex.matches(line)) {
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            // 4. Heading (#..####)
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 4)
                val text = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, parseInlines(text)))
                i++
                continue
            }

            // 5. GitHub Flavored Markdown pipe table.
            if (i + 1 < lines.size && isTableDelimiter(lines[i + 1]) && line.contains('|')) {
                val headers = splitTableRow(line)
                val delimiterCells = splitTableRow(lines[i + 1])
                if (headers.isNotEmpty() && headers.size == delimiterCells.size && delimiterCells.all(::isTableAlignmentCell)) {
                    val alignments = delimiterCells.map(::tableAlignment)
                    i += 2
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
                        val cells = splitTableRow(lines[i])
                        rows.add((0 until headers.size).map { cells.getOrElse(it) { "" } })
                        i++
                    }
                    blocks.add(MarkdownBlock.Table(headers, alignments, rows))
                    continue
                }
            }

            // 6. Standalone image line
            val imgMatch = standaloneImageRegex.matchEntire(line)
            if (imgMatch != null) {
                val alt = imgMatch.groupValues[1].trim()
                val rawTarget = imgMatch.groupValues[2].trim()
                val url = rawTarget.substringBefore(" \"").trim()
                blocks.add(MarkdownBlock.ImageBlock(alt = alt, url = url))
                i++
                continue
            }

            // 6. Task list item
            val taskMatch = taskItemRegex.matchEntire(listLine)
            if (taskMatch != null) {
                val depth = (taskMatch.groupValues[1].length / 2).coerceIn(0, 4)
                val checked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
                blocks.add(MarkdownBlock.TaskItem(depth, checked, parseInlines(taskMatch.groupValues[3])))
                i++
                continue
            }

            // 7. Bullet list item
            val bulletMatch = bulletItemRegex.matchEntire(listLine)
            if (bulletMatch != null) {
                val depth = (bulletMatch.groupValues[1].length / 2).coerceIn(0, 4)
                blocks.add(MarkdownBlock.BulletItem(depth, parseInlines(bulletMatch.groupValues[2])))
                i++
                continue
            }

            // 8. Ordered list item
            val orderedMatch = orderedItemRegex.matchEntire(listLine)
            if (orderedMatch != null) {
                val depth = (orderedMatch.groupValues[1].length / 2).coerceIn(0, 4)
                val number = orderedMatch.groupValues[2].toIntOrNull() ?: 1
                blocks.add(MarkdownBlock.OrderedItem(depth, number, parseInlines(orderedMatch.groupValues[3])))
                i++
                continue
            }

            // 9. Paragraph (collect consecutive plain lines, splitting out embedded images cleanly)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrimmed = cur.trim()
                if (
                    curTrimmed.isEmpty() ||
                        fenceOpenRegex.matches(cur) ||
                        curTrimmed.startsWith(">") ||
                        hrRegex.matches(cur) ||
                        headingRegex.matches(curTrimmed) ||
                        standaloneImageRegex.matches(cur) ||
                        taskItemRegex.matches(normalizeLeadingTabs(cur)) ||
                        bulletItemRegex.matches(normalizeLeadingTabs(cur)) ||
                        orderedItemRegex.matches(normalizeLeadingTabs(cur)) ||
                        (i + 1 < lines.size && isTableDelimiter(lines[i + 1]) && cur.contains('|'))
                ) {
                    break
                }
                paraLines.add(curTrimmed)
                i++
            }
            val joined = paraLines.joinToString("\n")
            emitParagraphWithExtractedImages(joined, blocks)
        }

        return blocks
    }

    private fun normalizeLeadingTabs(line: String): String {
        val count = line.takeWhile { it == '\t' }.length
        return "  ".repeat(count) + line.drop(count)
    }

    private fun isTableDelimiter(line: String): Boolean =
        line.contains('|') && splitTableRow(line).isNotEmpty() && splitTableRow(line).all(::isTableAlignmentCell)

    private fun isTableAlignmentCell(cell: String): Boolean = cell.matches(Regex(":?-{3,}:?"))

    private fun tableAlignment(cell: String): TableAlignment = when {
        cell.startsWith(":") && cell.endsWith(":") -> TableAlignment.CENTER
        cell.endsWith(":") -> TableAlignment.RIGHT
        else -> TableAlignment.LEFT
    }

    private fun splitTableRow(line: String): List<String> {
        val body = line.trim().removePrefix("|").removeSuffix("|")
        if (body.isBlank()) return emptyList()
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var escaped = false
        body.forEach { ch ->
            when {
                escaped -> { cell.append(ch); escaped = false }
                ch == '\\' -> escaped = true
                ch == '|' -> { cells.add(cell.toString().trim()); cell.clear() }
                else -> cell.append(ch)
            }
        }
        if (escaped) cell.append('\\')
        cells.add(cell.toString().trim())
        return cells
    }

    /**
     * If a paragraph contains an embedded `![alt](url)` image inline with text, split it into clean
     * text paragraphs and framed [MarkdownBlock.ImageBlock] cards so images never clip mid-line.
     */
    private fun emitParagraphWithExtractedImages(text: String, out: MutableList<MarkdownBlock>) {
        var cursor = 0
        for (match in inlineImageExtractRegex.findAll(text)) {
            val before = text.substring(cursor, match.range.first).trim()
            if (before.isNotEmpty()) {
                out.add(MarkdownBlock.Paragraph(parseInlines(before)))
            }
            val alt = match.groupValues[1].trim()
            val url = match.groupValues[2].trim().substringBefore(" \"").trim()
            out.add(MarkdownBlock.ImageBlock(alt = alt, url = url))
            cursor = match.range.last + 1
        }
        val tail = text.substring(cursor).trim()
        if (tail.isNotEmpty()) {
            out.add(MarkdownBlock.Paragraph(parseInlines(tail)))
        }
    }

    fun parseInlines(text: String): List<MarkdownInline> {
        val result = mutableListOf<MarkdownInline>()
        val buf = StringBuilder()
        var i = 0

        fun flush() {
            if (buf.isNotEmpty()) {
                result.add(MarkdownInline.Text(buf.toString()))
                buf.clear()
            }
        }

        while (i < text.length) {
            // Inline code `...`
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end != -1 && end > i + 1) {
                    flush()
                    result.add(MarkdownInline.Code(text.substring(i + 1, end)))
                    i = end + 1
                    continue
                }
            }

            // Bold **...** or __...__
            if (i + 1 < text.length && ((text[i] == '*' && text[i + 1] == '*') || (text[i] == '_' && text[i + 1] == '_'))) {
                val delim = text.substring(i, i + 2)
                val end = text.indexOf(delim, i + 2)
                if (end != -1 && end > i + 2) {
                    flush()
                    result.add(MarkdownInline.Bold(parseInlines(text.substring(i + 2, end))))
                    i = end + 2
                    continue
                }
            }

            // Strikethrough ~~...~~
            if (i + 1 < text.length && text[i] == '~' && text[i + 1] == '~') {
                val end = text.indexOf("~~", i + 2)
                if (end != -1 && end > i + 2) {
                    flush()
                    result.add(MarkdownInline.Strikethrough(parseInlines(text.substring(i + 2, end))))
                    i = end + 2
                    continue
                }
            }

            // Italic *...* or _..._
            if ((text[i] == '*' || text[i] == '_') && (i + 1 < text.length && !text[i + 1].isWhitespace())) {
                val delim = text[i]
                val end = text.indexOf(delim, i + 1)
                if (end != -1 && end > i + 1 && !text[end - 1].isWhitespace()) {
                    flush()
                    result.add(MarkdownInline.Italic(parseInlines(text.substring(i + 1, end))))
                    i = end + 1
                    continue
                }
            }

            // Link [label](url)
            if (text[i] == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        flush()
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        result.add(MarkdownInline.Link(label, url))
                        i = closeParen + 1
                        continue
                    }
                }
            }

            buf.append(text[i])
            i++
        }
        flush()
        return result
    }
}
