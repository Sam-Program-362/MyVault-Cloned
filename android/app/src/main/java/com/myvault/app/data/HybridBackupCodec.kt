package com.myvault.app.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipBackupData(
    val manifestJson: String,
    val images: Map<String, ByteArray>,
)

/**
 * Pure ZIP/Markdown backup codec shared across Android export/import and unit tests.
 * Enforces strict Zip-Slip path containment and uncompressed size/entry limits.
 */
object HybridBackupCodec {
    const val MANIFEST_ENTRY = "manifest.json"
    const val IMAGES_PREFIX = "images/"
    const val MAX_MANIFEST_BYTES = 64L * 1024 * 1024
    const val MAX_IMAGE_BYTES = 12L * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 256L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 2000

    private val markdownImageReplaceRegex =
        Regex("""(!\[[^\]]*]\(\s*<?)([^)\s>]+)(>?(?:\s+["'][^"']*["'])?\s*\))""")

    private val safeBasenameRegex = Regex("""^[A-Za-z0-9._-]{1,180}$""")

    fun isZipHeader(bytes: ByteArray, length: Int = bytes.size): Boolean {
        if (length < 4) return false
        return bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            ((bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()))
    }

    fun isSafeArchiveImagePath(entryName: String): Boolean {
        if (!entryName.startsWith(IMAGES_PREFIX)) return false
        if (entryName.contains('\\') || entryName.contains('\u0000') || entryName.contains("..")) {
            return false
        }
        val basename = entryName.removePrefix(IMAGES_PREFIX)
        if (basename.isEmpty() || basename.contains('/')) return false
        return safeBasenameRegex.matches(basename)
    }

    fun sanitizeArchiveFileName(rawName: String): String {
        val base =
            rawName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('.')
        return base.take(120).ifBlank { "image.bin" }
    }

    /**
     * Replaces matching Markdown image URLs while preserving alt text, optional `<...>`,
     * optional titles, and surrounding whitespace.
     */
    fun rewriteMarkdownImageReferences(
        content: String,
        replacements: Map<String, String>,
    ): String {
        if (content.isEmpty() || replacements.isEmpty()) return content
        return markdownImageReplaceRegex.replace(content) { match ->
            val target = match.groupValues[2].trim()
            val mapped = replacements[target]
            if (mapped == null) {
                match.value
            } else {
                "${match.groupValues[1]}$mapped${match.groupValues[3]}"
            }
        }
    }

    fun writeZipArchive(
        output: OutputStream,
        manifestJson: String,
        images: Map<String, ByteArray>,
    ) {
        ZipOutputStream(output).use { zip ->
            val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifestBytes)
            zip.closeEntry()

            for ((archivePath, bytes) in images.entries.sortedBy { it.key }) {
                require(isSafeArchiveImagePath(archivePath)) {
                    "Unsafe image path in archive: $archivePath"
                }
                zip.putNextEntry(ZipEntry(archivePath))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    fun readZipArchive(
        input: InputStream,
        maxManifestBytes: Long = MAX_MANIFEST_BYTES,
        maxImageBytes: Long = MAX_IMAGE_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES,
        maxEntries: Int = MAX_ZIP_ENTRIES,
    ): ZipBackupData {
        var manifestJson: String? = null
        val images = LinkedHashMap<String, ByteArray>()
        var totalRead = 0L
        var entryCount = 0

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount += 1
                require(entryCount <= maxEntries) {
                    "Backup archive contains too many files."
                }
                val name = entry.name
                require(
                    !name.startsWith("/") &&
                        !name.startsWith("\\") &&
                        !name.contains("..") &&
                        !name.contains('\\') &&
                        !name.contains('\u0000')
                ) {
                    "Backup archive contains an unsafe file path."
                }

                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }

                when {
                    name == MANIFEST_ENTRY -> {
                        val bytes = readBounded(zip, maxManifestBytes, maxTotalBytes - totalRead)
                        totalRead += bytes.size
                        manifestJson = bytes.toString(Charsets.UTF_8)
                    }
                    isSafeArchiveImagePath(name) -> {
                        val bytes = readBounded(zip, maxImageBytes, maxTotalBytes - totalRead)
                        totalRead += bytes.size
                        if (bytes.isNotEmpty()) {
                            images[name] = bytes
                        }
                    }
                    else -> {
                        // Ignore unexpected non-image metadata entries safely (e.g., __MACOSX) without extracting.
                    }
                }
                zip.closeEntry()
            }
        }

        val resolvedManifest =
            manifestJson ?: error("Backup archive is missing manifest.json.")
        return ZipBackupData(manifestJson = resolvedManifest, images = images)
    }

    private fun readBounded(
        input: InputStream,
        perEntryLimit: Long,
        remainingTotalBudget: Long,
    ): ByteArray {
        val effectiveLimit = minOf(perEntryLimit, remainingTotalBudget).coerceAtLeast(0L)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var readSoFar = 0L
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            readSoFar += count
            require(readSoFar <= effectiveLimit) {
                "Backup archive exceeds the allowed size limit."
            }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}
