package com.myvault.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagIdentityTest {

    @Test
    fun normalizeKeyTrimsAndFoldsAsciiOnly() {
        assertEquals("android", TagIdentity.normalizeKey("  Android  "))
        assertEquals("ui/ux", TagIdentity.normalizeKey("\tUI/UX\n"))
        assertEquals("my   tag", TagIdentity.normalizeKey("  My   Tag  "))
    }

    @Test
    fun normalizeKeyPreservesNonAsciiUppercaseAndAccents() {
        // Non-ASCII uppercase letters and diacritics must remain untouched.
        assertEquals("café", TagIdentity.normalizeKey("Café"))
        assertEquals("cafÉ", TagIdentity.normalizeKey("CAFÉ"))
        assertNotEquals(TagIdentity.normalizeKey("Café"), TagIdentity.normalizeKey("CAFÉ"))
        assertEquals("Über", TagIdentity.normalizeKey("  Über "))
        assertEquals("Ωmega", TagIdentity.normalizeKey("ΩMEGA"))
    }

    @Test
    fun normalizeDisplayNamePreservesOriginalSpelling() {
        assertEquals("MyVault Dev", TagIdentity.normalizeDisplayName("  MyVault Dev  "))
    }

    @Test
    fun localTagTakesPrecedenceOverGlobalTagInSameSpace() {
        val globalWork = TagEntity(id = "g1", name = "Work", spaceId = null, createdAt = 1L)
        val localWork = TagEntity(id = "l1", name = "WORK", spaceId = "space-1", createdAt = 2L)
        val otherLocal = TagEntity(id = "l2", name = "Private", spaceId = "space-2", createdAt = 3L)
        val globalIdeas = TagEntity(id = "g2", name = "Ideas", spaceId = null, createdAt = 4L)
        val all = listOf(globalWork, localWork, otherLocal, globalIdeas)

        val inSpace1 = TagIdentity.visibleForSpace(all, "space-1")
        assertEquals(listOf("l1", "g2"), inSpace1.map { it.id })

        val bestInSpace1 = TagIdentity.findBestMatchForSpace(all, "  work ", "space-1")
        assertEquals("l1", bestInSpace1?.id)

        val bestInSpace2 = TagIdentity.findBestMatchForSpace(all, "work", "space-2")
        assertEquals("g1", bestInSpace2?.id)

        assertNull(TagIdentity.findBestMatchForSpace(all, "   ", "space-1"))
    }
}
