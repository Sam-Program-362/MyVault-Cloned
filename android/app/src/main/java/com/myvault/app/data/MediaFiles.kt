package com.myvault.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.MimeTypeMap
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MediaUsageRef(
    val entryId: String,
    val entryTitle: String,
    val spaceName: String,
    val isCover: Boolean,
    val isInline: Boolean,
) {
    val roleLabel: String
        get() =
            when {
                isCover && isInline -> "Cover & inline"
                isCover -> "Cover"
                else -> "Inline"
            }
}

data class StoredMediaItem(
    val fileName: String,
    val uri: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val inUse: Boolean,
    val usageLabel: String,
    val usedAsWallpaper: Boolean = false,
    val usages: List<MediaUsageRef> = emptyList(),
)

/** Selected images are copied immediately; document-picker grants need not survive a reboot. */
class MediaFiles(private val context: Context) {
    companion object {
        private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

        private val markdownImageRegex =
            Regex("""!\[[^\]]*]\(\s*<?([^)\s>]+)>?(?:\s+["'][^"']*["'])?\s*\)""")

        fun extractMarkdownImageReferences(content: String): Set<String> =
            markdownImageRegex
                .findAll(content)
                .map { it.groupValues[1].trim() }
                .filter { it.isNotEmpty() }
                .toSet()

        fun buildStoredMediaItem(
            fileName: String,
            uriStr: String,
            absPath: String,
            sizeBytes: Long,
            lastModified: Long,
            wallpaperUri: String?,
            entries: List<EntryEntity>,
            spaceNames: Map<String, String>,
            precomputedInlineRefs: Map<String, Set<String>>? = null,
        ): StoredMediaItem {
            val usedAsWallpaper =
                !wallpaperUri.isNullOrBlank() && (wallpaperUri == uriStr || wallpaperUri == absPath)
            val usages =
                entries
                    .mapNotNull { entry ->
                        val isCover =
                            entry.coverImagePath == uriStr || entry.coverImagePath == absPath
                        val inlineRefs =
                            precomputedInlineRefs?.get(entry.id)
                                ?: extractMarkdownImageReferences(entry.content)
                        val isInline = inlineRefs.any { it == uriStr || it == absPath }
                        if (!isCover && !isInline) {
                            null
                        } else {
                            MediaUsageRef(
                                entryId = entry.id,
                                entryTitle = entry.title.ifBlank { "Untitled entry" },
                                spaceName = spaceNames[entry.spaceId]?.ifBlank { null } ?: "Vault",
                                isCover = isCover,
                                isInline = isInline,
                            )
                        }
                    }
                    .sortedWith(
                        compareBy<MediaUsageRef> { it.entryTitle.lowercase() }
                            .thenBy { it.entryId }
                    )
            val inUse = usedAsWallpaper || usages.isNotEmpty()
            val label =
                when {
                    !inUse -> "Unused"
                    usedAsWallpaper && usages.isEmpty() -> "Wallpaper"
                    usedAsWallpaper ->
                        "Wallpaper · ${usages.size} ${if (usages.size == 1) "entry" else "entries"}"
                    usages.size == 1 -> {
                        val single = usages.first()
                        when {
                            single.isCover && single.isInline -> "Cover & note"
                            single.isCover -> "Cover"
                            else -> "In note"
                        }
                    }
                    else -> "Used in ${usages.size} entries"
                }
            return StoredMediaItem(
                fileName = fileName,
                uri = uriStr,
                sizeBytes = sizeBytes,
                lastModified = lastModified,
                inUse = inUse,
                usageLabel = label,
                usedAsWallpaper = usedAsWallpaper,
                usages = usages,
            )
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(java.util.Locale.US, "%.1f MB", mb)
        }

        /** Coil 2 does not decode data URIs itself. Older imported settings can still contain one. */
        fun displayModel(reference: String?): Any? {
            if (reference == null || !reference.startsWith("data:image/", ignoreCase = true)) return reference
            return runCatching { decodeDataImage(reference).second }.getOrNull()
        }

        private fun decodeDataImage(reference: String): Pair<String, ByteArray> {
            val comma = reference.indexOf(',')
            require(comma > 5) { "The backup contains an invalid image." }
            val metadata = reference.substring(5, comma)
            val mime = metadata.substringBefore(';').lowercase()
            require(mime.startsWith("image/") && metadata.split(';').any { it.equals("base64", true) }) {
                "Only base64 image data can be restored."
            }
            val encoded = reference.substring(comma + 1)
            require(encoded.length <= (MAX_IMAGE_BYTES.toLong() * 4 / 3 + 16)) {
                "An image exceeds the 12 MB limit."
            }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            require(bytes.isNotEmpty() && bytes.size <= MAX_IMAGE_BYTES) {
                "An image exceeds the 12 MB limit or is empty."
            }
            return mime to bytes
        }
    }

    private val imageDir: File
        get() = File(context.filesDir, "images").also { it.mkdirs() }

    suspend fun copySelected(uri: Uri): String =
        withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(uri)
            require(mime == null || mime.startsWith("image/") || mime == "application/octet-stream") {
                "Choose an image file."
            }
            val file = newFile(mime)
            try {
                val input =
                    context.contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected image.")
                input.use { source -> file.outputStream().use { target -> copyLimited(source, target) } }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image format is not supported." }
                Uri.fromFile(file).toString()
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }

    /** Embed readable local files in the JSON, preserving nonlocal URLs and paths unchanged. */
    suspend fun portableReference(reference: String?): String? =
        withContext(Dispatchers.IO) {
            if (reference.isNullOrBlank() || reference.startsWith("data:", ignoreCase = true))
                return@withContext reference
            val uri = Uri.parse(reference)
            val canonicalRoot = imageDir.canonicalFile.path
            val localUri =
                when (uri.scheme?.lowercase()) {
                    "content" -> uri
                    "file" -> {
                        val file = uri.path?.let(::File)?.canonicalFile
                        if (file != null && file.path.startsWith(canonicalRoot + File.separator) && file.isFile) {
                            Uri.fromFile(file)
                        } else {
                            null
                        }
                    }
                    null -> {
                        if (reference.startsWith("/")) {
                            val file = File(reference).canonicalFile
                            if (file.path.startsWith(canonicalRoot + File.separator) && file.isFile) {
                                Uri.fromFile(file)
                            } else {
                                null
                            }
                        } else {
                            null
                        }
                    }
                    else -> null
                } ?: return@withContext reference
            val input =
                context.contentResolver.openInputStream(localUri)
                    ?: error("A saved image is no longer readable. Re-select it before exporting.")
            val bytes = input.use { readLimited(it) }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                error("A saved image is corrupted or unsupported. Re-select it before exporting.")
            }
            val mime =
                bounds.outMimeType
                    ?: context.contentResolver.getType(localUri)
                    ?: MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(
                            localUri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
                        )
                    ?: error("A saved image has an unsupported format. Re-select it before exporting.")
            if (!mime.startsWith("image/")) {
                error("A saved image has an unsupported format. Re-select it before exporting.")
            }
            "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
        }

    /** Convert embedded data to app-private files for Coil and for use without URI permissions. */
    suspend fun restoreReference(reference: String?, created: MutableList<File>): String? =
        withContext(Dispatchers.IO) {
            if (reference.isNullOrBlank() || !reference.startsWith("data:", ignoreCase = true))
                return@withContext reference
            val (mime, bytes) = decodeDataImage(reference)
            val file = newFile(mime)
            try {
                file.writeBytes(bytes)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                    "The backup contains an unsupported image."
                }
                created.add(file)
                Uri.fromFile(file).toString()
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }

    /**
     * Reads a local image stored inside private app storage for bundling in a ZIP backup.
     * Returns null for non-local URLs, missing files, or invalid images without throwing.
     */
    suspend fun readLocalImageForArchive(reference: String?): Pair<String, ByteArray>? =
        withContext(Dispatchers.IO) {
            if (reference.isNullOrBlank()) return@withContext null
            if (reference.startsWith("data:", ignoreCase = true)) {
                return@withContext runCatching {
                    val (mime, bytes) = decodeDataImage(reference)
                    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "img"
                    "${UUID.randomUUID()}.$ext" to bytes
                }.getOrNull()
            }
            val uri = Uri.parse(reference)
            val canonicalRoot = imageDir.canonicalFile.path
            val localFile: File? =
                when (uri.scheme?.lowercase()) {
                    "file" -> uri.path?.let(::File)?.canonicalFile
                    null -> if (reference.startsWith("/")) File(reference).canonicalFile else null
                    else -> null
                }
            if (localFile == null || !localFile.path.startsWith(canonicalRoot + File.separator) || !localFile.isFile) {
                return@withContext null
            }
            runCatching {
                val bytes = localFile.inputStream().use { readLimited(it) }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                localFile.name to bytes
            }.getOrNull()
        }

    /**
     * Validates and writes raw image bytes restored from a ZIP backup into app-private storage.
     */
    suspend fun saveRestoredImageBytes(
        bytes: ByteArray,
        hintName: String,
        created: MutableList<File>,
    ): String =
        withContext(Dispatchers.IO) {
            require(bytes.isNotEmpty() && bytes.size <= MAX_IMAGE_BYTES) {
                "An image exceeds the 12 MB limit or is empty."
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "The backup contains an unsupported image."
            }
            val mime =
                bounds.outMimeType
                    ?: MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(hintName.substringAfterLast('.', "").lowercase())
                    ?: "image/jpeg"
            require(mime.startsWith("image/")) {
                "The backup contains an unsupported image."
            }
            val file = newFile(mime)
            try {
                file.writeBytes(bytes)
                created.add(file)
                Uri.fromFile(file).toString()
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }

    suspend fun listStoredMedia(
        wallpaperUri: String?,
        entries: List<EntryEntity>,
        spaceNames: Map<String, String>,
    ): List<StoredMediaItem> =
        withContext(Dispatchers.IO) {
            val files = imageDir.listFiles()?.filter { it.isFile } ?: emptyList()
            val precomputedInlineRefs =
                entries.associate { entry ->
                    entry.id to extractMarkdownImageReferences(entry.content)
                }
            files
                .map { file ->
                    buildStoredMediaItem(
                        fileName = file.name,
                        uriStr = Uri.fromFile(file).toString(),
                        absPath = file.absolutePath,
                        sizeBytes = file.length(),
                        lastModified = file.lastModified(),
                        wallpaperUri = wallpaperUri,
                        entries = entries,
                        spaceNames = spaceNames,
                        precomputedInlineRefs = precomputedInlineRefs,
                    )
                }
                .sortedWith(compareBy<StoredMediaItem> { it.inUse }.thenByDescending { it.lastModified })
        }

    suspend fun deleteStoredFile(fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            require(!fileName.contains("/") && !fileName.contains("\\") && !fileName.contains("..")) {
                "Invalid file name."
            }
            val target = File(imageDir, fileName)
            if (target.isFile) target.delete() else false
        }

    suspend fun deleteUnusedFiles(referencedUris: Set<String>): Pair<Int, Long> =
        withContext(Dispatchers.IO) {
            val files = imageDir.listFiles()?.filter { it.isFile } ?: emptyList()
            var count = 0
            var bytes = 0L
            for (file in files) {
                val uriStr = Uri.fromFile(file).toString()
                val absPath = file.absolutePath
                if (referencedUris.none { it == uriStr || it == absPath }) {
                    val size = file.length()
                    if (file.delete()) {
                        count += 1
                        bytes += size
                    }
                }
            }
            count to bytes
        }

    private fun newFile(mime: String?): File {
        val extension =
            mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it.lowercase()) } ?: "img"
        return File(imageDir, "${UUID.randomUUID()}.$extension")
    }

    private fun readLimited(input: InputStream): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        copyLimited(input, output)
        return output.toByteArray()
    }

    private fun copyLimited(input: InputStream, output: java.io.OutputStream) {
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            total += count
            require(total <= MAX_IMAGE_BYTES) { "Images must be 12 MB or smaller." }
            output.write(buffer, 0, count)
        }
        require(total > 0) { "The image is empty." }
    }
}
