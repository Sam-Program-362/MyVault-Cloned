package com.myvault.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.BufferedInputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Hybrid backup manager:
 * - Data-only JSON (.json): lightweight, v1/v2 compatible across Android and Web.
 * - Full ZIP (.zip): bundles manifest.json + deduplicated images/ (covers, wallpaper, inline notes).
 * - Unified importer: auto-detects .json vs .zip by magic bytes and restores seamlessly.
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val media: MediaFiles,
) {
    data class Result(
        val spaces: Int,
        val entries: Int,
        val tags: Int,
        val images: Int = 0,
    )

    private val codec = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        explicitNulls = true
        encodeDefaults = true
    }
    private val importer = ExportImportRepository(db.spaceDao(), db.tagDao(), db.entryDao(), settings)

    /** Exports a lightweight, data-only JSON backup (v2 schema, compatible with v1/v2 importers). */
    suspend fun exportJsonTo(uri: Uri): Result =
        withContext(Dispatchers.IO) {
            val text = importer.export()
            val payload = codec.decodeFromString<ExportPayload>(text)
            require(text.length <= MAX_BACKUP_CHARS) {
                "The backup is larger than the 128 MB limit."
            }
            val output =
                context.contentResolver.openOutputStream(uri)
                    ?: error("Could not write the selected backup file.")
            output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
            Result(
                spaces = payload.spaces.size,
                entries = payload.entries.size,
                tags = payload.tags.size,
                images = 0,
            )
        }

    /** Backwards-compatible alias for JSON export. */
    suspend fun exportTo(uri: Uri): Result = exportJsonTo(uri)

    /**
     * Exports a full ZIP backup containing manifest.json plus all referenced local images
     * (covers, wallpaper, and inline Markdown images) deduplicated under images/.
     */
    suspend fun exportZipTo(uri: Uri): Result =
        withContext(Dispatchers.IO) {
            val original = codec.decodeFromString<ExportPayload>(importer.export())
            val archiveImages = LinkedHashMap<String, ByteArray>()
            val refToArchivePath = HashMap<String, String>()
            val usedNames = HashSet<String>()
            var totalImageBytes = 0L

            suspend fun bundleReference(reference: String?): String? {
                if (reference.isNullOrBlank()) return reference
                refToArchivePath[reference]?.let { return it }
                val read = media.readLocalImageForArchive(reference) ?: return reference
                val (rawName, bytes) = read
                totalImageBytes += bytes.size
                require(totalImageBytes <= HybridBackupCodec.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    "The backup exceeds the 256 MB archive limit."
                }
                val baseName = HybridBackupCodec.sanitizeArchiveFileName(rawName)
                var candidate = baseName
                var suffix = 2
                while (!usedNames.add(candidate)) {
                    val stem = baseName.substringBeforeLast('.', baseName)
                    val ext = baseName.substringAfterLast('.', "")
                    candidate = if (ext.isNotEmpty() && ext != baseName) "${stem}_$suffix.$ext" else "${stem}_$suffix"
                    suffix += 1
                }
                val archivePath = "${HybridBackupCodec.IMAGES_PREFIX}$candidate"
                archiveImages[archivePath] = bytes
                refToArchivePath[reference] = archivePath
                return archivePath
            }

            val bundledEntries =
                original.entries.map { entry ->
                    val bundledCover = bundleReference(entry.coverImage)
                    val inlineRefs = MediaFiles.extractMarkdownImageReferences(entry.content)
                    val inlineReplacements = HashMap<String, String>()
                    for (ref in inlineRefs) {
                        val mapped = bundleReference(ref)
                        if (mapped != null && mapped != ref) {
                            inlineReplacements[ref] = mapped
                        }
                    }
                    val bundledContent =
                        HybridBackupCodec.rewriteMarkdownImageReferences(
                            entry.content,
                            inlineReplacements,
                        )
                    entry.copy(coverImage = bundledCover, content = bundledContent)
                }

            val bundledSettings =
                original.settings?.let { s ->
                    s.copy(wallpaperUrl = bundleReference(s.wallpaperUrl))
                }

            val manifestPayload = original.copy(entries = bundledEntries, settings = bundledSettings)
            val manifestJson = codec.encodeToString(manifestPayload)
            require(manifestJson.length <= MAX_BACKUP_CHARS) {
                "The backup manifest is larger than the 128 MB limit."
            }

            val output =
                context.contentResolver.openOutputStream(uri)
                    ?: error("Could not write the selected backup file.")
            output.use { stream ->
                HybridBackupCodec.writeZipArchive(stream, manifestJson, archiveImages)
            }
            Result(
                spaces = manifestPayload.spaces.size,
                entries = manifestPayload.entries.size,
                tags = manifestPayload.tags.size,
                images = archiveImages.size,
            )
        }

    /**
     * Unified importer: inspects magic bytes to handle both .zip archives and .json backups
     * (v1/v2, including legacy embedded base64 images) seamlessly.
     */
    suspend fun importFrom(uri: Uri, applySettings: Boolean): Result =
        withContext(Dispatchers.IO) {
            val rawStream =
                context.contentResolver.openInputStream(uri)
                    ?: error("Could not open the selected backup file.")
            BufferedInputStream(rawStream).use { buffered ->
                buffered.mark(8)
                val header = ByteArray(4)
                val headerLen = buffered.read(header)
                buffered.reset()

                if (HybridBackupCodec.isZipHeader(header, headerLen)) {
                    importZipStream(buffered, applySettings)
                } else {
                    importJsonStream(buffered, applySettings)
                }
            }
        }

    private suspend fun importJsonStream(
        input: BufferedInputStream,
        applySettings: Boolean,
    ): Result {
        val text =
            input.bufferedReader(Charsets.UTF_8).use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count == -1) break
                    require(result.length.toLong() + count <= MAX_BACKUP_CHARS) {
                        "The backup is larger than 128 MB."
                    }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
        val original = codec.decodeFromString<ExportPayload>(text)
        val createdFiles = mutableListOf<File>()
        var transactionStarted = false
        try {
            val entries =
                original.entries.map {
                    it.copy(coverImage = media.restoreReference(it.coverImage, createdFiles))
                }
            val settingsValue =
                if (applySettings)
                    original.settings?.let {
                        it.copy(wallpaperUrl = media.restoreReference(it.wallpaperUrl, createdFiles))
                    }
                else original.settings
            val restored = original.copy(entries = entries, settings = settingsValue)
            transactionStarted = true
            val summary = db.withTransaction {
                importer.import(codec.encodeToString(restored), applySettings)
            }
            return Result(
                spaces = summary.spacesAdded,
                entries = summary.entriesAdded,
                tags = summary.tagsAdded,
                images = createdFiles.size,
            )
        } catch (error: Exception) {
            if (!transactionStarted) createdFiles.forEach { it.delete() }
            throw error
        }
    }

    private suspend fun importZipStream(
        input: BufferedInputStream,
        applySettings: Boolean,
    ): Result {
        val archive = HybridBackupCodec.readZipArchive(input)
        val original = codec.decodeFromString<ExportPayload>(archive.manifestJson)
        val createdFiles = mutableListOf<File>()
        val restoredByArchivePath = HashMap<String, String>()
        var transactionStarted = false
        try {
            suspend fun restoreArchiveOrLegacy(reference: String?): String? {
                if (reference.isNullOrBlank()) return reference
                restoredByArchivePath[reference]?.let { return it }
                val archiveBytes = archive.images[reference]
                if (archiveBytes != null) {
                    val localUri =
                        media.saveRestoredImageBytes(
                            bytes = archiveBytes,
                            hintName = reference.removePrefix(HybridBackupCodec.IMAGES_PREFIX),
                            created = createdFiles,
                        )
                    restoredByArchivePath[reference] = localUri
                    return localUri
                }
                return media.restoreReference(reference, createdFiles)
            }

            val restoredEntries =
                original.entries.map { entry ->
                    val restoredCover = restoreArchiveOrLegacy(entry.coverImage)
                    val inlineRefs = MediaFiles.extractMarkdownImageReferences(entry.content)
                    val replacements = HashMap<String, String>()
                    for (ref in inlineRefs) {
                        val mapped = restoreArchiveOrLegacy(ref)
                        if (mapped != null && mapped != ref) {
                            replacements[ref] = mapped
                        }
                    }
                    val restoredContent =
                        HybridBackupCodec.rewriteMarkdownImageReferences(
                            entry.content,
                            replacements,
                        )
                    entry.copy(coverImage = restoredCover, content = restoredContent)
                }

            val restoredSettings =
                if (applySettings)
                    original.settings?.let { s ->
                        s.copy(wallpaperUrl = restoreArchiveOrLegacy(s.wallpaperUrl))
                    }
                else original.settings

            val restoredPayload =
                original.copy(entries = restoredEntries, settings = restoredSettings)
            transactionStarted = true
            val summary = db.withTransaction {
                importer.import(codec.encodeToString(restoredPayload), applySettings)
            }
            return Result(
                spaces = summary.spacesAdded,
                entries = summary.entriesAdded,
                tags = summary.tagsAdded,
                images = createdFiles.size,
            )
        } catch (error: Exception) {
            if (!transactionStarted) createdFiles.forEach { it.delete() }
            throw error
        }
    }

    companion object {
        private const val MAX_BACKUP_CHARS = 128L * 1024 * 1024
    }
}
