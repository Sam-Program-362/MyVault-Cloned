package com.myvault.app.ui.editor.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableLayoutGeometryTest {

    @Test
    fun `content-aware column widths keep short columns tidy and give wide columns room`() {
        val headers = listOf("Layer", "Technology", "Role")
        val rows =
            listOf(
                listOf("Framework", "[e.g. Next.js + TypeScript]", "[Role]"),
                listOf("Database", "[e.g. Prisma + PostgreSQL]", "[Role]"),
            )

        val widths = computeTableColumnWidthsDp(headers, rows)
        assertEquals(3, widths.size)
        assertTrue("Layer column should stay compact (>=104dp, <=130dp)", widths[0] in 104f..130f)
        assertTrue("Technology column should expand for wider content", widths[1] >= 190f)
        assertTrue("Role column should stay compact", widths[2] in 104f..120f)
    }

    @Test
    fun `column widths clamp extreme long text safely at 224dp`() {
        val headers = listOf("Col", "Long")
        val rows = listOf(listOf("OK", "a".repeat(200)))
        val widths = computeTableColumnWidthsDp(headers, rows)
        assertEquals(104f, widths[0], 0.01f)
        assertEquals(224f, widths[1], 0.01f)
    }
}
