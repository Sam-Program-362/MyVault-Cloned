package com.myvault.app.ui.editor.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineCodePillGeometryTest {

    @Test
    fun `line 0 and subsequent lines with extra line-height leading produce identical pill height`() {
        // Simulate 3x density: fontSize = 15sp (45px), lineHeight = 24sp (72px), code = 13sp (39px)
        val codePx = 39f
        val vOutsetPx = 5.4f

        val (top0, bottom0) =
            computeInlineCodePillVerticalBounds(
                lineBaseline = 42f,
                lineTop = 0f,
                lineBottom = 56f,
                codeFontSizePx = codePx,
                vOutsetPx = vOutsetPx,
            )

        // Line 1 starts at y = 56f with 16px+ top leading above glyphs before baseline at 114f
        val (top1, bottom1) =
            computeInlineCodePillVerticalBounds(
                lineBaseline = 114f,
                lineTop = 56f,
                lineBottom = 128f,
                codeFontSizePx = codePx,
                vOutsetPx = vOutsetPx,
            )

        assertEquals(bottom0 - top0, bottom1 - top1, 0.01f)
        assertEquals(42f - top0, 114f - top1, 0.01f)
        assertTrue("Line 1 pill top ($top1) must stay well below line 0 pill bottom ($bottom0)", top1 > bottom0 + 10f)
    }

    @Test
    fun `inline code font size scales proportionally for body, tables, and headings`() {
        assertEquals(13.0f, computeInlineCodeFontSizeSp(15f), 0.1f)
        assertEquals(11.5f, computeInlineCodeFontSizeSp(13f), 0.1f)
        assertTrue(computeInlineCodeFontSizeSp(24f) in 20f..21f)
        assertTrue(computeInlineCodeFontSizeSp(20f) in 17f..18f)
        assertEquals(13f, computeInlineCodeFontSizeSp(0f), 0.01f)
        assertEquals(13f, computeInlineCodeFontSizeSp(Float.NaN), 0.01f)
    }
}
