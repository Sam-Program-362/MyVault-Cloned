package com.myvault.app.data

/**
 * Tag identity policy:
 * - Display name trims leading and trailing whitespace while preserving original spelling.
 * - Identity key trims leading/trailing whitespace and folds ONLY ASCII 'A'..'Z' to 'a'..'z'.
 *   Non-ASCII characters, accents/diacritics, and internal whitespace are preserved verbatim.
 * - Scope key is "" for Global tags (spaceId == null) and the owning spaceId for Local tags.
 */
object TagIdentity {
    const val GLOBAL_SCOPE_KEY = ""

    fun normalizeDisplayName(raw: String): String = raw.trim()

    fun normalizeKey(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val out = StringBuilder(trimmed.length)
        for (i in 0 until trimmed.length) {
            val ch = trimmed[i]
            out.append(if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch)
        }
        return out.toString()
    }

    fun scopeKey(spaceId: String?): String = spaceId?.trim()?.takeIf { it.isNotEmpty() } ?: GLOBAL_SCOPE_KEY

    /**
     * Returns tags visible within [spaceId]: local tags for that space plus global tags.
     * When both a local tag and a global tag share the same [TagEntity.normalizedKey],
     * the local tag takes precedence for that space.
     */
    fun visibleForSpace(tags: List<TagEntity>, spaceId: String?): List<TagEntity> {
        val localScope = scopeKey(spaceId)
        val localTags =
            if (localScope.isEmpty()) emptyList()
            else tags.filter { it.spaceId == localScope }
        val localKeys = localTags.mapTo(HashSet()) { it.normalizedKey }
        val globalTags = tags.filter { it.spaceId == null && it.normalizedKey !in localKeys }
        return (localTags + globalTags).sortedWith(
            compareBy<TagEntity> { if (it.spaceId != null) 0 else 1 }
                .thenBy { it.normalizedKey }
                .thenBy { it.createdAt }
        )
    }

    /**
     * Resolves an existing tag matching [rawName] inside [spaceId], preferring a local tag
     * over a global tag with the same normalized key.
     */
    fun findBestMatchForSpace(tags: List<TagEntity>, rawName: String, spaceId: String?): TagEntity? {
        val key = normalizeKey(rawName)
        if (key.isEmpty()) return null
        val localScope = scopeKey(spaceId)
        if (localScope.isNotEmpty()) {
            tags.firstOrNull { it.spaceId == localScope && it.normalizedKey == key }?.let { return it }
        }
        return tags.firstOrNull { it.spaceId == null && it.normalizedKey == key }
    }
}
