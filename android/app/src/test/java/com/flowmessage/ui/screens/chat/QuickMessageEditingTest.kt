package com.flowmessage.ui.screens.chat

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.flowmessage.data.model.QuickMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class QuickMessageEditingTest {
    private val messages = listOf(QuickMessage("1", "idcam", "First line\nSecond line"))

    @Test
    fun expandsCompleteShortcutAtCursorWithoutReplacingSurroundingText() {
        val value = TextFieldValue("before IDCAM after", TextRange(12))
        val (expanded, _) = requireNotNull(expandQuickMessage(value, messages))

        assertEquals("before First line\nSecond line  after", expanded.text)
        assertEquals(TextRange("before First line\nSecond line ".length), expanded.selection)
    }

    @Test
    fun skipsPartialTokensUrlsSelectionsAndComposingText() {
        listOf(
            TextFieldValue("hello_idcam", TextRange(11)),
            TextFieldValue("https://example.com/idcam", TextRange(25)),
            TextFieldValue("idcam@example.com", TextRange(17)),
            TextFieldValue("idcams", TextRange(5)),
            TextFieldValue("idcam", TextRange(0, 5)),
            TextFieldValue("idcam", TextRange(5), TextRange(0, 5))
        ).forEach { value -> assertNull(expandQuickMessage(value, messages)) }
    }

    @Test
    fun undoKeepsSubsequentEditsOutsideTheExpansion() {
        val (expanded, replacement) = requireNotNull(
            expandQuickMessage(TextFieldValue("idcam", TextRange(5)), messages)
        )
        val prefixed = "Before " + expanded.text
        val edited = prefixed + "after"
        val updated = replacement.afterEdit(expanded.text, prefixed)?.afterEdit(prefixed, edited)
        assertNotNull(updated)
        val undone = updated?.undo(TextFieldValue(edited, TextRange(edited.length)))

        assertEquals("Before idcam after", undone?.text)
        assertEquals(TextRange("Before idcam after".length), undone?.selection)
        assertNull(replacement.afterEdit(expanded.text, expanded.text.replace("First", "Changed")))
    }

    @Test
    fun insertsAtCursorAndReplacesOnlyAnExplicitSelection() {
        val inserted = insertQuickMessage(TextFieldValue("onetwo", TextRange(3)), "middle")
        assertEquals("one middle two", inserted.text)
        assertEquals(TextRange(11), inserted.selection)

        val replaced = insertQuickMessage(TextFieldValue("one mid two", TextRange(7, 4)), "next")
        assertEquals("one next two", replaced.text)
        assertEquals(TextRange(8), replaced.selection)
    }
}
