package com.myvault.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilesTest {

    @Test
    fun extractsMarkdownImageReferencesFromContent() {
        val md =
            """
            # Notes
            ![Cover](file:///data/user/0/com.myvault.app/files/images/a.jpg)
            Some text ![Diagram](file:///data/user/0/com.myvault.app/files/images/b.png "caption")
            """.trimIndent()
        val refs = MediaFiles.extractMarkdownImageReferences(md)
        assertEquals(2, refs.size)
        assertTrue(refs.contains("file:///data/user/0/com.myvault.app/files/images/a.jpg"))
        assertTrue(refs.contains("file:///data/user/0/com.myvault.app/files/images/b.png"))
    }

    @Test
    fun formatsFileSizesCleanly() {
        assertEquals("0 B", MediaFiles.formatFileSize(0))
        assertEquals("512 B", MediaFiles.formatFileSize(512))
        assertEquals("2.0 KB", MediaFiles.formatFileSize(2048))
        assertEquals("1.5 MB", MediaFiles.formatFileSize(1572864))
    }
}
