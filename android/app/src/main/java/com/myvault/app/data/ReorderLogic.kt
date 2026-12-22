package com.myvault.app.data

/**
 * Pure, bounds-safe list reordering helpers shared by Spaces and Entries UI
 * and covered by JVM unit tests.
 */
object ReorderLogic {
    fun <T> moveItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) {
            return items
        }
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    /**
     * Moves [entryId] by [delta] (-1 up, +1 down) strictly inside its pinned or
     * unpinned group, never crossing the pinned/unpinned boundary.
     * Returns the reordered IDs for that group, or null when already at the boundary.
     */
    fun moveEntryWithinPinGroup(
        entries: List<EntryEntity>,
        entryId: String,
        delta: Int,
    ): List<String>? {
        val target = entries.firstOrNull { it.id == entryId } ?: return null
        val group = entries.filter { it.pinned == target.pinned }
        val index = group.indexOfFirst { it.id == entryId }
        if (index == -1) return null
        val targetIndex = index + delta
        if (targetIndex !in group.indices) return null
        return moveItem(group.map { it.id }, index, targetIndex)
    }

    /**
     * Returns (canMoveUp, canMoveDown) for [entryId] strictly within its
     * pinned or unpinned group.
     */
    fun entryMoveBounds(entries: List<EntryEntity>, entryId: String): Pair<Boolean, Boolean> {
        val target = entries.firstOrNull { it.id == entryId } ?: return false to false
        val group = entries.filter { it.pinned == target.pinned }
        val index = group.indexOfFirst { it.id == entryId }
        if (index == -1) return false to false
        return (index > 0) to (index < group.lastIndex)
    }
}
