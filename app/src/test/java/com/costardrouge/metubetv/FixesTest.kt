package com.costardrouge.metubetv

import androidx.compose.ui.layout.PinnableContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixesTest {
    @Test
    fun theEndOfTheHoldThatOpenedTheDialogPressesNothing() {
        val gate = HeldKeyGate()
        assertTrue(gate.blocks(down = true, repeatCount = 7))
        assertTrue(gate.blocks(down = true, repeatCount = 8))
        assertTrue(gate.blocks(down = false, repeatCount = 0))
    }

    @Test
    fun aNewPressGoesThrough() {
        val gate = HeldKeyGate()
        gate.blocks(down = false, repeatCount = 0)
        assertFalse(gate.blocks(down = true, repeatCount = 0))
        assertFalse(gate.blocks(down = false, repeatCount = 0))
    }

    /** As Compose's own: throws when released more often than pinned, and drops its pins when disposed. */
    private class Item : PinnableContainer, PinnableContainer.PinnedHandle {
        var pins = 0
        override fun pin() = also { pins++ }
        override fun release() {
            check(pins > 0) { "Release should only be called once" }
            pins--
        }
    }

    @Test
    fun aPinIsReleasedOnce() {
        val item = Item()
        val safe = SafePins(item)
        val first = safe.pin()
        safe.pin()
        first.release()
        first.release()
        assertEquals(1, item.pins)
    }

    @Test
    fun aPinReleasedAfterItsItemIsGoneDoesNotThrow() {
        val item = Item()
        val pin = SafePins(item).pin()
        item.release()   // the item was disposed
        pin.release()
        assertEquals(0, item.pins)
    }
}
