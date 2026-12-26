package com.ricebaby.video.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineRowPolicyTest {
    @Test
    fun exactFitHasNoExpandButton() {
        val plan = lineRows(6, 2, false, 158, 4) { 50 }
        assertFalse(plan.hasMore)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5)), plan.rows)
    }

    @Test
    fun hiddenSelectionReplacesOnlyTheRequiredTail() {
        val visited = mutableSetOf<Int>()
        val plan = lineRows(128, 99, false, 158, 4) {
            visited.add(it)
            if (it == 99) 104 else 50
        }
        assertTrue(plan.hasMore)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 99)), plan.rows)
        assertEquals((0..6).toSet() + 99, visited)
    }

    @Test
    fun expandedListUsesSourceIndicesWithoutSkippingOrRepeating() {
        val plan = lineRows(27, 20, true, 148, 4) { 70 }
        assertTrue(plan.hasMore)
        assertEquals((0..26).toList(), plan.rows.flatten())
    }

    @Test
    fun narrowAndEmptyListsFit() {
        assertEquals(emptyList<List<Int>>(), lineRows(0, 0, false, 10, 4) { 10 }.rows)
        val plan = lineRows(7, 5, false, 48, 4) { 48 }
        assertEquals(listOf(listOf(0), listOf(5)), plan.rows)
    }
}
