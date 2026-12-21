package com.myvault.app.ui.editor

import androidx.compose.ui.text.input.TextFieldValue
import java.util.ArrayDeque

/** Bounded, word-aware undo/redo history for the editor's Compose text value. */
class EditorUndoHistory(initial: TextFieldValue, private val maxSnapshots: Int = 100) {
    private val undo = ArrayDeque<TextFieldValue>()
    private val redo = ArrayDeque<TextFieldValue>()
    private var current = initial
    private var lastChangeAt = 0L

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()
    val value: TextFieldValue get() = current

    fun record(next: TextFieldValue, force: Boolean = false, nowMillis: Long = System.currentTimeMillis()) {
        if (next.text == current.text) {
            current = next
            return
        }
        if (force || lastChangeAt == 0L || nowMillis - lastChangeAt >= COALESCE_MILLIS || crossesWordBoundary(current.text, next.text)) {
            push(undo, current)
        }
        current = next
        redo.clear()
        lastChangeAt = nowMillis
    }

    fun undo(): TextFieldValue? {
        if (undo.isEmpty()) return null
        push(redo, current)
        current = undo.removeLast().copy(composition = null)
        lastChangeAt = 0L
        return current
    }

    fun redo(): TextFieldValue? {
        if (redo.isEmpty()) return null
        push(undo, current)
        current = redo.removeLast().copy(composition = null)
        lastChangeAt = 0L
        return current
    }

    private fun push(stack: ArrayDeque<TextFieldValue>, value: TextFieldValue) {
        stack.addLast(value)
        while (stack.size > maxSnapshots.coerceAtLeast(1)) stack.removeFirst()
    }

    private fun crossesWordBoundary(before: String, after: String): Boolean {
        var prefix = 0
        while (prefix < before.length && prefix < after.length && before[prefix] == after[prefix]) prefix++
        var suffix = 0
        while (suffix < before.length - prefix && suffix < after.length - prefix &&
            before[before.lastIndex - suffix] == after[after.lastIndex - suffix]) suffix++
        val removed = before.substring(prefix, before.length - suffix)
        val added = after.substring(prefix, after.length - suffix)
        val changed = removed + added
        return changed.any { it.isWhitespace() || !it.isLetterOrDigit() && it != '_' }
    }

    private companion object { const val COALESCE_MILLIS = 500L }
}
