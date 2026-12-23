package com.costardrouge.metubetv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer

/**
 * For a dialog opened by holding OK: tells the end of that hold from a new press. The dialog takes the focus while OK
 * is still down, and tv-material's buttons click on any release, so letting go would press the focused button.
 */
class HeldKeyGate {
    private var pressedHere = false

    /** Whether to swallow this OK event: true until OK goes down anew (repeat 0) with the dialog open. */
    fun blocks(down: Boolean, repeatCount: Int): Boolean {
        if (down && repeatCount == 0) pressedHere = true
        return !pressedHere
    }
}

/**
 * A pin that may be released after its item is gone. Compose 1.7's focusRestorer keeps the pin of the last focused
 * item and releases it when the focus comes back; if the item was disposed meanwhile (a refresh, a deleted video), the
 * list has already dropped the pin and throws "Release should only be called once", which closes the app.
 */
class SafePins(private val list: PinnableContainer) : PinnableContainer {
    override fun pin(): PinnableContainer.PinnedHandle {
        var handle: PinnableContainer.PinnedHandle? = list.pin()
        return PinnableContainer.PinnedHandle {
            val held = handle
            handle = null
            try {
                held?.release()
            } catch (e: IllegalStateException) {
                // Already dropped with its item: nothing left to release.
            }
        }
    }
}

/** Wraps the content of a lazy list's item so that what is inside pins it through [SafePins]. */
@Composable
fun SafelyPinned(content: @Composable () -> Unit) {
    val list = LocalPinnableContainer.current
    val safe = remember(list) { list?.let(::SafePins) }
    CompositionLocalProvider(LocalPinnableContainer provides safe, content = content)
}
