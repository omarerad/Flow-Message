package com.flowmessage.ui.components

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemSelectionTest {
    @Test
    fun partialDeletionLeavesOnlyFailedItemsSelected() = runBlocking {
        val selection = ItemSelection()
        selection.selectAll(listOf("deleted", "error", "retained"))

        val summary = selection.delete(selection.ids.value.toList()) { id ->
            when (id) {
                "deleted" -> true
                "error" -> error("Synthetic failure")
                else -> false
            }
        }

        assertEquals(setOf("error", "retained"), selection.ids.value)
        assertEquals("1 of 3 items deleted. You can retry the remaining selection.", summary)
    }
}
