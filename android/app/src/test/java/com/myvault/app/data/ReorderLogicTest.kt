package com.myvault.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReorderLogicTest {

    @Test
    fun moveItemSwapsAndPreservesOutOfBoundsSafety() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "a", "c", "d"), ReorderLogic.moveItem(list, 0, 1))
        assertEquals(listOf("a", "b", "d", "c"), ReorderLogic.moveItem(list, 3, 2))
        assertEquals(list, ReorderLogic.moveItem(list, 0, -1))
        assertEquals(list, ReorderLogic.moveItem(list, 3, 4))
        assertEquals(list, ReorderLogic.moveItem(list, 1, 1))
    }

    @Test
    fun moveEntryWithinPinGroupNeverCrossesPinnedBoundary() {
        val entries =
            listOf(
                EntryEntity(id = "p1", spaceId = "s1", title = "Pin 1", pinned = true, sortOrder = 0),
                EntryEntity(id = "p2", spaceId = "s1", title = "Pin 2", pinned = true, sortOrder = 1),
                EntryEntity(id = "u1", spaceId = "s1", title = "Note 1", pinned = false, sortOrder = 0),
                EntryEntity(id = "u2", spaceId = "s1", title = "Note 2", pinned = false, sortOrder = 1),
            )

        assertEquals(listOf("p2", "p1"), ReorderLogic.moveEntryWithinPinGroup(entries, "p1", 1))
        assertNull(ReorderLogic.moveEntryWithinPinGroup(entries, "p2", 1))
        assertNull(ReorderLogic.moveEntryWithinPinGroup(entries, "u1", -1))
        assertEquals(listOf("u2", "u1"), ReorderLogic.moveEntryWithinPinGroup(entries, "u2", -1))

        assertEquals(false to true, ReorderLogic.entryMoveBounds(entries, "p1"))
        assertEquals(true to false, ReorderLogic.entryMoveBounds(entries, "p2"))
        assertEquals(false to true, ReorderLogic.entryMoveBounds(entries, "u1"))
        assertEquals(true to false, ReorderLogic.entryMoveBounds(entries, "u2"))
    }
}
