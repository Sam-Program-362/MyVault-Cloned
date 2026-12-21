package com.myvault.app.ui.editor.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesNestedBlockquoteWithCodeAndHorizontalRule() {
        val md =
            """
            # Title

            - First item with `Example.js`
              - Nested bullet

            > Intro text
            > ---
            > ```python
            > def hello():
            >     print("hi")
            > ```
            > File name: `Example.js`
            """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertTrue(blocks[1] is MarkdownBlock.BulletItem)
        assertEquals(0, (blocks[1] as MarkdownBlock.BulletItem).depth)
        assertTrue(blocks[2] is MarkdownBlock.BulletItem)
        assertEquals(1, (blocks[2] as MarkdownBlock.BulletItem).depth)

        val quote = blocks[3] as MarkdownBlock.Blockquote
        assertEquals(4, quote.children.size)
        assertTrue(quote.children[0] is MarkdownBlock.Paragraph)
        assertTrue(quote.children[1] is MarkdownBlock.HorizontalRule)
        val code = quote.children[2] as MarkdownBlock.CodeBlock
        assertEquals("python", code.language)
        assertTrue(code.code.contains("def hello():"))
        assertTrue(quote.children[3] is MarkdownBlock.Paragraph)
    }

    @Test
    fun parsesGfmTableWithColumnAlignmentAndRows() {
        val blocks = MarkdownParser.parse(
            "| Name | Count | Note |\n| :--- | ---: | :---: |\n| alpha | 12 | inline code |\n| beta | 3 | ok |",
        )
        val table = blocks.single() as MarkdownBlock.Table
        assertEquals(listOf("Name", "Count", "Note"), table.headers)
        assertEquals(listOf(TableAlignment.LEFT, TableAlignment.RIGHT, TableAlignment.CENTER), table.alignments)
        assertEquals(listOf(listOf("alpha", "12", "inline code"), listOf("beta", "3", "ok")), table.rows)
    }

    @Test
    fun normalizesLeadingTabsWhenMeasuringListNesting() {
        val blocks = MarkdownParser.parse("- one\n\t- two\n\t\t- three\n10. ten\n100. hundred")
        val items = blocks.filterIsInstance<MarkdownBlock.BulletItem>()
        assertEquals(listOf(0, 1, 2), items.map { it.depth })
        val ordered = blocks.filterIsInstance<MarkdownBlock.OrderedItem>()
        assertEquals(listOf(10, 100), ordered.map { it.number })
    }

    @Test
    fun extractsInlineImagesIntoDedicatedImageBlocks() {
        val md = "Reading Mode: ![Screenshot 1](local_img.jpg) trailing note"
        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Paragraph)
        val img = blocks[1] as MarkdownBlock.ImageBlock
        assertEquals("Screenshot 1", img.alt)
        assertEquals("local_img.jpg", img.url)
        assertTrue(blocks[2] is MarkdownBlock.Paragraph)
    }
}
