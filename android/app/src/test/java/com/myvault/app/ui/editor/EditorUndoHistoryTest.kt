package com.myvault.app.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorUndoHistoryTest {
    @Test fun coalescesTypingAndRestoresWithoutComposition() {
        val history = EditorUndoHistory(TextFieldValue(""))
        history.record(TextFieldValue("h", TextRange(1)), nowMillis = 1000)
        history.record(TextFieldValue("he", TextRange(2)), nowMillis = 1100)
        history.record(TextFieldValue("hello", TextRange(5)), nowMillis = 1200)
        assertEquals("", history.undo()?.text)
        assertNull(history.value.composition)
        assertEquals("hello", history.redo()?.text)
    }

    @Test fun boundariesAndForcedEditsAreUndoable() {
        val history = EditorUndoHistory(TextFieldValue("word"))
        history.record(TextFieldValue("word "), nowMillis = 1000)
        history.record(TextFieldValue("word replacement"), force = true, nowMillis = 1100)
        assertEquals("word ", history.undo()?.text)
        assertEquals("word", history.undo()?.text)
        assertTrue(history.canRedo)
    }

    @Test fun keepsAtMostOneHundredSnapshots() {
        val history = EditorUndoHistory(TextFieldValue("0"))
        repeat(150) { i -> history.record(TextFieldValue("${i + 1}"), force = true, nowMillis = i.toLong()) }
        repeat(100) { assertTrue(history.undo() != null) }
        assertNull(history.undo())
    }
}
