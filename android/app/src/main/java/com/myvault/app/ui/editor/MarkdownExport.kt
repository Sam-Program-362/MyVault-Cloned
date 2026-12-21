package com.myvault.app.ui.editor

private val invalidFilenameChars = Regex("[/\\\\:*?\"<>|\\p{Cc}\\p{Cf}]")
private val windowsReservedName = Regex("(?i)^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])$")

/** Returns a safe suggested document name, always with exactly one .md suffix. */
fun sanitizeMarkdownFilename(title: String): String {
    var base = title.replace(invalidFilenameChars, "").trim().trim('.', ' ')
    while (base.endsWith(".md", ignoreCase = true)) base = base.dropLast(3).trim().trim('.', ' ')
    if (base.isBlank()) base = "Untitled Entry"
    if (windowsReservedName.matches(base.substringBefore('.'))) base = "_$base"
    base = truncateCodePoints(base, 76).trim().trim('.', ' ').ifBlank { "Untitled Entry" }
    if (windowsReservedName.matches(base.substringBefore('.'))) base = "_$base"
    return "$base.md"
}

private fun truncateCodePoints(value: String, maxCodePoints: Int): String {
    val count = value.codePointCount(0, value.length)
    if (count <= maxCodePoints) return value
    return value.substring(0, value.offsetByCodePoints(0, maxCodePoints))
}
