package com.myvault.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ColorSanitizeTest {

    @Test
    fun validHexIsReturnedNormalized() {
        assertEquals("#4F46E5", sanitizeHexColor("#4F46E5"))
        assertEquals("#4f46e5", sanitizeHexColor("#4f46e5"))
        assertEquals("#000000", sanitizeHexColor("#000000"))
        assertEquals("#FFFFFF", sanitizeHexColor("#FFFFFF"))
        assertEquals("#6366F1", sanitizeHexColor("#6366F1"))
        assertEquals("#ABCDEF", sanitizeHexColor("#abcdef"))
    }

    @Test
    fun validHexWithSurroundingWhitespaceIsTrimmed() {
        assertEquals("#4F46E5", sanitizeHexColor("  #4F46E5  "))
        assertEquals("#ABCDEF", sanitizeHexColor("\t#ABCDEF\n"))
    }

    @Test
    fun malformedHexFallsBackToDefault() {
        assertEquals("#4F46E5", sanitizeHexColor("not-a-color"))
        assertEquals("#4F46E5", sanitizeHexColor("#GGGGGG"))
        assertEquals("#4F46E5", sanitizeHexColor("#12345"))
        assertEquals("#4F46E5", sanitizeHexColor("#1234567"))
        assertEquals("#4F46E5", sanitizeHexColor("#12345G"))
        assertEquals("#4F46E5", sanitizeHexColor("4F46E5"))
        assertEquals("#4F46E5", sanitizeHexColor(""))
        assertEquals("#4F46E5", sanitizeHexColor("   "))
        assertEquals("#4F46E5", sanitizeHexColor("#4F46E5FF"))
    }

    @Test
    fun nullFallsBackToDefault() {
        assertEquals("#4F46E5", sanitizeHexColor(null))
    }

    @Test
    fun explicitFallbackIsUsedForInvalidInput() {
        assertEquals("#000000", sanitizeHexColor("bad", fallback = "#000000"))
        assertEquals("#000000", sanitizeHexColor(null, fallback = "#000000"))
        assertEquals("#000000", sanitizeHexColor("", fallback = "#000000"))
        assertEquals("#000000", sanitizeHexColor("#GGGGGG", fallback = "#000000"))
    }

    @Test
    fun validHexIgnoresExplicitFallback() {
        assertEquals("#123456", sanitizeHexColor("#123456", fallback = "#000000"))
    }
}
