package com.myvault.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class HybridBackupCodecTest {

    @Test
    fun isZipHeaderDetectsZipAndRejectsJson() {
        assertTrue(HybridBackupCodec.isZipHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertTrue(HybridBackupCodec.isZipHeader(byteArrayOf(0x50, 0x4B, 0x05, 0x06)))
        assertFalse(HybridBackupCodec.isZipHeader("{\"version\":2}".toByteArray()))
        assertFalse(HybridBackupCodec.isZipHeader(byteArrayOf(0x50, 0x4B)))
    }

    @Test
    fun isSafeArchiveImagePathBlocksTraversalAndNestedPaths() {
        assertTrue(HybridBackupCodec.isSafeArchiveImagePath("images/hero-01.jpg"))
        assertTrue(HybridBackupCodec.isSafeArchiveImagePath("images/diagram_v2.png"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("images/../secret.txt"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("images/sub/file.png"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("/images/file.png"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("images\\file.png"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("manifest.json"))
        assertFalse(HybridBackupCodec.isSafeArchiveImagePath("images/"))
    }

    @Test
    fun rewriteMarkdownImageReferencesPreservesFormattingAndNonMatches() {
        val input =
            """
            Link [stay](file:///app/images/a.jpg)
            Cover ![Hero](file:///app/images/a.jpg)
            Diagram ![Arch]( <file:///app/images/b.png> "System" )
            External ![Web](https://example.com/pic.png 'keep')
            """.trimIndent()

        val rewritten =
            HybridBackupCodec.rewriteMarkdownImageReferences(
                input,
                mapOf(
                    "file:///app/images/a.jpg" to "images/a.jpg",
                    "file:///app/images/b.png" to "images/b.png",
                ),
            )

        val expected =
            """
            Link [stay](file:///app/images/a.jpg)
            Cover ![Hero](images/a.jpg)
            Diagram ![Arch]( <images/b.png> "System" )
            External ![Web](https://example.com/pic.png 'keep')
            """.trimIndent()

        assertEquals(expected, rewritten)
    }

    @Test
    fun zipRoundTripPreservesManifestAndImagesAndIgnoresMetadata() {
        val manifest = """{"version":2,"spaces":[],"tags":[],"entries":[]}"""
        val imgA = byteArrayOf(1, 2, 3, 4, 5)
        val imgB = byteArrayOf(9, 8, 7, 6)

        val out = ByteArrayOutputStream()
        HybridBackupCodec.writeZipArchive(
            out,
            manifest,
            mapOf("images/a.jpg" to imgA, "images/b.png" to imgB),
        )
        val raw = out.toByteArray()
        assertTrue(HybridBackupCodec.isZipHeader(raw))

        val parsed = HybridBackupCodec.readZipArchive(ByteArrayInputStream(raw))
        assertEquals(manifest, parsed.manifestJson)
        assertEquals(setOf("images/a.jpg", "images/b.png"), parsed.images.keys)
        assertArrayEquals(imgA, parsed.images["images/a.jpg"])
        assertArrayEquals(imgB, parsed.images["images/b.png"])
    }

    @Test
    fun readZipArchiveBlocksZipSlipAndSizeLimitsAndMissingManifest() {
        // 1. Zip-Slip traversal
        val slipBytes =
            ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zip ->
                    zip.putNextEntry(ZipEntry("../evil.txt"))
                    zip.write("boom".toByteArray())
                    zip.closeEntry()
                }
            }.toByteArray()
        try {
            HybridBackupCodec.readZipArchive(ByteArrayInputStream(slipBytes))
            fail("Expected Zip-Slip to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("unsafe", ignoreCase = true))
        }

        // 2. Per-image size bomb
        val bombBytes =
            ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zip ->
                    zip.putNextEntry(ZipEntry("manifest.json"))
                    zip.write("{}".toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("images/huge.jpg"))
                    zip.write(ByteArray(2048))
                    zip.closeEntry()
                }
            }.toByteArray()
        try {
            HybridBackupCodec.readZipArchive(
                ByteArrayInputStream(bombBytes),
                maxImageBytes = 512L,
            )
            fail("Expected oversized image to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("limit", ignoreCase = true))
        }

        // 3. Missing manifest.json
        val noManifestBytes =
            ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zip ->
                    zip.putNextEntry(ZipEntry("images/orphan.jpg"))
                    zip.write(byteArrayOf(1, 2, 3))
                    zip.closeEntry()
                }
            }.toByteArray()
        try {
            HybridBackupCodec.readZipArchive(ByteArrayInputStream(noManifestBytes))
            fail("Expected missing manifest.json to fail")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("manifest.json"))
        }

        // 4. Ignores benign metadata like __MACOSX cleanly
        val macosBytes =
            ByteArrayOutputStream().apply {
                ZipOutputStream(this).use { zip ->
                    zip.putNextEntry(ZipEntry("__MACOSX/._manifest.json"))
                    zip.write("junk".toByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("manifest.json"))
                    zip.write("""{"version":2}""".toByteArray())
                    zip.closeEntry()
                }
            }.toByteArray()
        val parsed = HybridBackupCodec.readZipArchive(ByteArrayInputStream(macosBytes))
        assertEquals("""{"version":2}""", parsed.manifestJson)
        assertTrue(parsed.images.isEmpty())
    }
}
