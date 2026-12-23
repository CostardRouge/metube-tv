package com.costardrouge.metubetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private fun video(id: String, ts: Double, state: State = State.DONE, url: String = "https://www.youtube.com/watch?v=$id") =
        Download(
            key = url, id = id, title = id, status = "", state = state, percent = null, speed = null, eta = null,
            filename = if (state == State.DONE) "$id.mp4" else null, folder = null, size = null, quality = null,
            format = null, downloadType = null, timestamp = ts, error = null,
        )

    private val a1 = video("aaaaaaaaaa1", 10.0)
    private val a2 = video("aaaaaaaaaa2", 50.0)
    private val b1 = video("bbbbbbbbbb1", 40.0)
    private val b2 = video("bbbbbbbbbb2", 20.0)
    private val b3 = video("bbbbbbbbbb3", 30.0, State.ERROR)
    private val z1 = video("zzzzzzzzzz1", 99.0)
    private val vimeo = video("v", 60.0, url = "https://www.vimeo.com/123")
    private val live = video("lllllllllll", 70.0, State.ACTIVE)
    private val queued = video("qqqqqqqqqqq", 65.0, State.PENDING)
    private val all = listOf(a1, a2, b1, b2, b3, z1, vimeo, live, queued)
    private val names = mapOf(
        "aaaaaaaaaa1" to "Arte", "aaaaaaaaaa2" to "Arte",
        "bbbbbbbbbb1" to "Blast", "bbbbbbbbbb2" to "Blast", "bbbbbbbbbb3" to "Blast",
        "zzzzzzzzzz1" to "",
    )

    @Test fun groupsByChannelWithOtherLast() {
        val recent = groupByChannel(all, names, "Other", ChannelSort.RECENT)
        assertEquals(listOf("vimeo.com", "Arte", "Blast", "Other"), recent.map { it.name })
        assertEquals(listOf(b1, b3, b2), recent[2].items)
        assertFalse(recent.any { ch -> ch.items.any { it.state == State.ACTIVE || it.state == State.PENDING } })

        assertEquals(listOf("arte", "Blast", "vimeo.com", "Other"),
            groupByChannel(all, names + ("aaaaaaaaaa1" to "arte") + ("aaaaaaaaaa2" to "arte"), "Other", ChannelSort.NAME).map { it.name })
        assertEquals(listOf("Blast", "Arte", "vimeo.com", "Other"), groupByChannel(all, names, "Other", ChannelSort.COUNT).map { it.name })
    }

    @Test fun favouritesAreWhatIsStillThereLastChosenFirst() {
        val chosen = mapOf(a1.key to 5L, b1.key to 9L, b3.key to 7L, "gone" to 8L)
        assertEquals(listOf(b1, a1), favouriteList(all, chosen))
    }

    @Test fun unknownChannelIsOther() {
        assertEquals(listOf("vimeo.com", "Other"), groupByChannel(all, emptyMap(), "Other", ChannelSort.RECENT).map { it.name })
    }

    @Test fun resumeUnwatchedActive() {
        val progress = mapOf(
            a1.key to Progress(position = 1000, duration = 9000, lastPlayed = 5),
            b1.key to Progress(position = 2000, duration = 9000, lastPlayed = 9),
            a2.key to Progress(position = 0, duration = 9000, lastPlayed = 7, watched = true),
            b3.key to Progress(position = 500, lastPlayed = 10),
        )
        assertEquals(listOf(b1, a1), resumeList(all, progress))
        assertEquals(listOf(z1, vimeo, b2), unwatchedList(all, progress))
        assertEquals(listOf(queued, live), activeList(all))
    }

    @Test fun progressRoundTripsAndReadsTheOldFormat() {
        val p = Progress(position = 1234, duration = 5678, lastPlayed = 42, watched = true)
        assertEquals(p, Progress.decode(p.encode()))
        assertEquals(Progress(position = 777), Progress.decode(777L))
        assertEquals(Progress(), Progress.decode(null))
        assertTrue(Progress(position = 1).resumable)
        assertFalse(Progress(position = 1, watched = true).resumable)
        assertEquals(0.5f, Progress(position = 50, duration = 100).fraction)
    }
}
