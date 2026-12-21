package com.myvault.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorPickerTest {

    @Test
    fun hexToHsvAndBackRoundTrips() {
        val samples =
            listOf(
                "#4F46E5",
                "#6366F1",
                "#FFFFFF",
                "#000000",
                "#FF0000",
                "#00FF00",
                "#0000FF",
                "#EC4899",
                "#047857",
                "#B45309",
                "#7C3AED",
                "#111827",
                "#0EA5E9",
            )
        for (hex in samples) {
            val hsv = hexToHsv(hex)
            assertEquals(
                "Round-trip failed for $hex",
                hex,
                hsvToHex(hsv[0], hsv[1], hsv[2]),
            )
        }
    }

    @Test
    fun sanitizedHexDrivesConversions() {
        // Malformed input is sanitized before conversion, so it never throws and
        // resolves to the default accent.
        val hsv = hexToHsv("not-a-color")
        assertEquals("#4F46E5", hsvToHex(hsv[0], hsv[1], hsv[2]))
    }

    @Test
    fun singleEmojiIsAccepted() {
        assertTrue(isSingleGraphemeEmoji("📁")) // folder
        assertTrue(isSingleGraphemeEmoji("😀")) // grinning face
        assertTrue(isSingleGraphemeEmoji("⭐")) // star
        assertTrue(isSingleGraphemeEmoji("🛠️")) // hammer & wrench + variation selector
        assertTrue(isSingleGraphemeEmoji("👍🏽")) // thumbs up + skin tone
    }

    @Test
    fun zwjFamilyEmojiCountsAsOneGrapheme() {
        // Family emoji is a multi-codepoint ZWJ sequence but one grapheme cluster.
        assertTrue(isSingleGraphemeEmoji("👨‍👩‍👧‍👦"))
        // Woman technologist: woman + ZWJ + computer.
        assertTrue(isSingleGraphemeEmoji("👩‍💻"))
    }

    @Test
    fun asciiIsRejected() {
        assertFalse(isSingleGraphemeEmoji("a"))
        assertFalse(isSingleGraphemeEmoji("Z"))
        assertFalse(isSingleGraphemeEmoji("9"))
        assertFalse(isSingleGraphemeEmoji(" "))
    }

    @Test
    fun multipleEmojisAreRejected() {
        assertFalse(isSingleGraphemeEmoji("📁📝"))
        assertFalse(isSingleGraphemeEmoji("🎉🎊"))
        assertFalse(isSingleGraphemeEmoji("😀😀"))
    }

    @Test
    fun emptyInputIsRejected() {
        assertFalse(isSingleGraphemeEmoji(""))
    }
}
