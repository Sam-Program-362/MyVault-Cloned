package com.myvault.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownExportTest {
    @Test fun stripsUnsafeCharactersAndAvoidsDuplicateExtension() {
        assertEquals("Project notes.md", sanitizeMarkdownFilename(".Project/ notes?.md.."))
        assertEquals("Untitled Entry.md", sanitizeMarkdownFilename("...   "))
    }

    @Test fun handlesReservedNamesAndTruncatesSafely() {
        assertEquals("_CON.md", sanitizeMarkdownFilename("CON"))
        assertEquals("_LPT9.md", sanitizeMarkdownFilename("LPT9.md"))
        assertEquals("Notes.md", sanitizeMarkdownFilename("Notes.md.md"))
        val long = sanitizeMarkdownFilename("😀".repeat(100))
        assertEquals(".md", long.takeLast(3))
        assert(long.codePointCount(0, long.length) <= 79)
    }
}
