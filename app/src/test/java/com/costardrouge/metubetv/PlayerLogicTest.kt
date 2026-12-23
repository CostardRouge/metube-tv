package com.costardrouge.metubetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerLogicTest {
    @Test fun backTakesAwayWhatIsOnTopFirst() {
        assertEquals(BackStep.CLOSE_MENU, backStep(menu = true, controls = true, playing = true, miniOnBack = true))
        // Paused with the controls up: Back leaves the bare picture, not the video.
        assertEquals(BackStep.HIDE_CONTROLS, backStep(menu = false, controls = true, playing = false, miniOnBack = true))
        assertEquals(BackStep.HIDE_CONTROLS, backStep(menu = false, controls = true, playing = true, miniOnBack = true))
    }

    @Test fun backKeepsAPlayingVideoOnlyWhenAsked() {
        assertEquals(BackStep.MINI, backStep(menu = false, controls = false, playing = true, miniOnBack = true))
        assertEquals(BackStep.LEAVE, backStep(menu = false, controls = false, playing = true, miniOnBack = false))
        assertEquals(BackStep.LEAVE, backStep(menu = false, controls = false, playing = false, miniOnBack = true))
    }

    @Test fun speedsAreKnownAndReadWell() {
        assertEquals(1.25f, knownSpeed(1.25f))
        assertEquals(1f, knownSpeed(3f))
        assertEquals(listOf("0,75×", "1×", "1,25×", "1,5×", "1,75×", "2×"), SPEEDS.map { speedLabel(it, ',') })
    }

    @Test fun seekingStaysInsideTheVideo() {
        assertEquals(0, seekTarget(4_000, -SEEK_MS, 60_000))
        assertEquals(60_000, seekTarget(55_000, SEEK_MS, 60_000))
        assertEquals(65_000, seekTarget(55_000, SEEK_MS, 0))
        assertEquals(listOf(10_000L, 30_000L, 60_000L), listOf(0, 8, 24).map(::seekStep))
    }

    @Test fun remembersOnlyWhatIsWorthResuming() {
        assertNull(progressAt(3_000, 100_000, Progress(), 9))
        assertEquals(Progress(50_000, 100_000, 9), progressAt(50_000, 100_000, Progress(), 9))
        assertEquals(Progress(0, 100_000, 9, watched = true), progressAt(96_000, 100_000, Progress(), 9))
        // Opened again and left at once: still watched. Watched again halfway: to resume.
        assertEquals(Progress(0, 100_000, 9, watched = true), progressAt(1_000, 100_000, Progress(watched = true), 9))
        assertEquals(Progress(50_000, 100_000, 9), progressAt(50_000, 100_000, Progress(watched = true), 9))
    }

    @Test fun formatsTimes() {
        assertEquals("0:05", formatTime(5_400))
        assertEquals("1:02:03", formatTime(3_723_000))
    }
}
