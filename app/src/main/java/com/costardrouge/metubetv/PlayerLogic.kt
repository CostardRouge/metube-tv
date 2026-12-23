// What the player decides, apart from Android: where Back leads, the speeds,
// how far a held key seeks. Pure Kotlin, unit-tested.
package com.costardrouge.metubetv

val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** A stored speed, or normal when it isn't one of [SPEEDS]. */
fun knownSpeed(value: Float): Float = SPEEDS.firstOrNull { it == value } ?: 1f

/** "1×", "1.25×", with the decimal sign of the language. */
fun speedLabel(speed: Float, decimalSign: Char): String =
    speed.toString().removeSuffix(".0").replace('.', decimalSign) + "×"

enum class BackStep { CLOSE_MENU, HIDE_CONTROLS, MINI, LEAVE }

/**
 * Back takes away what is on top first: the menu, then the controls (a paused picture can be looked at bare), and only
 * then leaves the video, which goes on in the small window if it was playing and the setting says so.
 */
fun backStep(menu: Boolean, controls: Boolean, playing: Boolean, miniOnBack: Boolean): BackStep = when {
    menu -> BackStep.CLOSE_MENU
    controls -> BackStep.HIDE_CONTROLS
    playing && miniOnBack -> BackStep.MINI
    else -> BackStep.LEAVE
}

const val SEEK_MS = 10_000L

/** One press on the timeline moves 10 s; a key held down goes faster and faster. */
fun seekStep(repeatCount: Int): Long = when {
    repeatCount < 8 -> SEEK_MS
    repeatCount < 24 -> 3 * SEEK_MS
    else -> 6 * SEEK_MS
}

/** [position] moved by [delta], inside the video; an unknown [duration] (0) only stops at the start. */
fun seekTarget(position: Long, delta: Long, duration: Long): Long =
    (position + delta).coerceAtLeast(0).let { if (duration > 0) it.coerceAtMost(duration) else it }

/** What to remember when a video stops. Near the end counts as watched; under 5 s is not a start worth resuming. */
fun progressAt(position: Long, duration: Long, before: Progress, now: Long): Progress? {
    val finished = duration > 0 && position >= duration * 95 / 100
    val started = position > 5_000
    if (!finished && !started && before == Progress()) return null
    return Progress(
        position = if (finished || !started) 0 else position,
        duration = duration,
        lastPlayed = now,
        watched = finished || (before.watched && !started),
    )
}

fun formatTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
