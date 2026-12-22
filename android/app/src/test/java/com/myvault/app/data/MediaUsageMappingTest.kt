package com.myvault.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUsageMappingTest {
    private val spaceNames = mapOf("s1" to "Projects", "s2" to "Journal")

    private fun entry(
        id: String,
        title: String,
        spaceId: String = "s1",
        cover: String? = null,
        content: String = "",
    ) =
        EntryEntity(
            id = id,
            spaceId = spaceId,
            title = title,
            content = content,
            coverImagePath = cover,
            pinned = false,
            sortOrder = 0,
            createdAt = 1L,
            updatedAt = 1L,
        )

    @Test
    fun extractMarkdownImageReferencesAlignsWithWebRegex() {
        val md =
            """
            Regular link [not an image](file:///data/images/ignored.png)
            Standard ![Hero](file:///data/images/a.jpg)
            Angle brackets ![Diagram]( <file:///data/images/b.png> )
            Double title ![Chart](file:///data/images/c.webp "Architecture")
            Single title ![Photo](file:///data/images/d.jpg 'Trip photo')
            """.trimIndent()

        val refs = MediaFiles.extractMarkdownImageReferences(md)
        assertEquals(
            setOf(
                "file:///data/images/a.jpg",
                "file:///data/images/b.png",
                "file:///data/images/c.webp",
                "file:///data/images/d.jpg",
            ),
            refs,
        )
    }

    @Test
    fun buildStoredMediaItemMapsUnusedWallpaperCoverAndInline() {
        val uriA = "file:///app/files/images/a.jpg"
        val pathA = "/app/files/images/a.jpg"
        val uriB = "file:///app/files/images/b.png"
        val pathB = "/app/files/images/b.png"
        val uriC = "file:///app/files/images/c.png"
        val pathC = "/app/files/images/c.png"

        val entries =
            listOf(
                entry(id = "e1", title = "Release Plan", spaceId = "s1", cover = uriA, content = "Notes"),
                entry(
                    id = "e2",
                    title = "Architecture",
                    spaceId = "s1",
                    content = "See ![spec]($uriB) and ![also](<$uriA> 'hero')",
                ),
                entry(
                    id = "e3",
                    title = "Daily Log",
                    spaceId = "s2",
                    content = "Reused ![diagram]($pathB)",
                ),
            )

        // a.jpg: cover in e1 + inline in e2 -> Used in 2 entries, sorted alphabetically
        val itemA =
            MediaFiles.buildStoredMediaItem(
                fileName = "a.jpg",
                uriStr = uriA,
                absPath = pathA,
                sizeBytes = 500_000L,
                lastModified = 100L,
                wallpaperUri = null,
                entries = entries,
                spaceNames = spaceNames,
            )
        assertTrue(itemA.inUse)
        assertFalse(itemA.usedAsWallpaper)
        assertEquals("Used in 2 entries", itemA.usageLabel)
        assertEquals(listOf("e2", "e1"), itemA.usages.map { it.entryId })
        assertEquals("Inline", itemA.usages[0].roleLabel)
        assertEquals("Cover", itemA.usages[1].roleLabel)

        // b.png: inline in e2 (uri) + inline in e3 (absPath)
        val itemB =
            MediaFiles.buildStoredMediaItem(
                fileName = "b.png",
                uriStr = uriB,
                absPath = pathB,
                sizeBytes = 250_000L,
                lastModified = 200L,
                wallpaperUri = null,
                entries = entries,
                spaceNames = spaceNames,
            )
        assertTrue(itemB.inUse)
        assertEquals("Used in 2 entries", itemB.usageLabel)
        assertEquals(listOf("Architecture", "Daily Log"), itemB.usages.map { it.entryTitle })
        assertEquals(listOf("Projects", "Journal"), itemB.usages.map { it.spaceName })

        // c.png: unused
        val itemC =
            MediaFiles.buildStoredMediaItem(
                fileName = "c.png",
                uriStr = uriC,
                absPath = pathC,
                sizeBytes = 100_000L,
                lastModified = 300L,
                wallpaperUri = null,
                entries = entries,
                spaceNames = spaceNames,
            )
        assertFalse(itemC.inUse)
        assertEquals("Unused", itemC.usageLabel)
        assertTrue(itemC.usages.isEmpty())
    }

    @Test
    fun buildStoredMediaItemHandlesWallpaperAndCombinedCoverInline() {
        val uri = "file:///app/files/images/hero.jpg"
        val path = "/app/files/images/hero.jpg"

        val wallpaperOnly =
            MediaFiles.buildStoredMediaItem(
                fileName = "hero.jpg",
                uriStr = uri,
                absPath = path,
                sizeBytes = 1_000_000L,
                lastModified = 10L,
                wallpaperUri = uri,
                entries = emptyList(),
                spaceNames = spaceNames,
            )
        assertTrue(wallpaperOnly.inUse)
        assertTrue(wallpaperOnly.usedAsWallpaper)
        assertEquals("Wallpaper", wallpaperOnly.usageLabel)

        val bothEntry =
            entry(
                id = "e9",
                title = "",
                spaceId = "missing",
                cover = uri,
                content = "![inline]($uri)",
            )
        val coverAndInline =
            MediaFiles.buildStoredMediaItem(
                fileName = "hero.jpg",
                uriStr = uri,
                absPath = path,
                sizeBytes = 1_000_000L,
                lastModified = 10L,
                wallpaperUri = null,
                entries = listOf(bothEntry),
                spaceNames = spaceNames,
            )
        assertEquals("Cover & note", coverAndInline.usageLabel)
        assertEquals(1, coverAndInline.usages.size)
        assertEquals("Untitled entry", coverAndInline.usages.first().entryTitle)
        assertEquals("Vault", coverAndInline.usages.first().spaceName)
        assertEquals("Cover & inline", coverAndInline.usages.first().roleLabel)

        val wallpaperAndEntry =
            MediaFiles.buildStoredMediaItem(
                fileName = "hero.jpg",
                uriStr = uri,
                absPath = path,
                sizeBytes = 1_000_000L,
                lastModified = 10L,
                wallpaperUri = uri,
                entries = listOf(bothEntry),
                spaceNames = spaceNames,
            )
        assertEquals("Wallpaper · 1 entry", wallpaperAndEntry.usageLabel)
    }
}
