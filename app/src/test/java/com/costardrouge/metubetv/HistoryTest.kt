package com.costardrouge.metubetv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {
    private val history = """
    {
      "queue": [
        {"id": "aaaaaaaaaaa", "title": "Live one", "url": "https://www.youtube.com/watch?v=aaaaaaaaaaa",
         "status": "downloading", "percent": 42.5, "speed": 1000000, "eta": 75, "timestamp": 2}
      ],
      "pending": [
        ["https://youtu.be/bbbbbbbbbbb", {"id": "bbbbbbbbbbb", "title": "Waiting", "url": "https://youtu.be/bbbbbbbbbbb", "status": "pending", "timestamp": 1}]
      ],
      "done": [
        {"id": "ccccccccccc", "title": "Old", "url": "https://www.youtube.com/watch?v=ccccccccccc", "status": "finished",
         "filename": "Old [ccccccccccc].mp4", "folder": "tv/kids", "size": 123456, "quality": "1080", "format": "mp4", "timestamp": 3},
        {"id": "ddddddddddd", "title": "New song", "url": "https://www.youtube.com/watch?v=ddddddddddd", "status": "finished",
         "filename": "New song.m4a", "download_type": "audio", "format": "m4a", "timestamp": 5},
        {"id": "eeeeeeeeeee", "title": "Broken", "url": "https://www.youtube.com/watch?v=eeeeeeeeeee", "status": "error",
         "msg": "Private video", "timestamp": 4},
        {"id": "fffffffffff", "title": "Subs", "url": "https://www.youtube.com/watch?v=fffffffffff", "status": "finished",
         "filename": "Subs.fr.srt", "download_type": "captions", "timestamp": 6},
        {"id": "prefix.ggggggggggg", "title": "Vimeo", "url": "https://vimeo.com/123", "status": "finished",
         "filename": "Vimeo.mp4", "timestamp": 0, "error": null},
        {"id": "prefix.hhhhhhhhhhh", "title": "Odd", "url": "https://www.youtube.com/watch?feature=x", "status": "finished",
         "filename": "Odd.mp4", "timestamp": -1}
      ]
    }
    """.trimIndent()

    @Test fun parsesEveryBucketAndSkipsCaptions() {
        val all = parseHistory(history)
        assertEquals(listOf("Live one", "Waiting", "Old", "New song", "Broken", "Vimeo", "Odd"), all.map { it.title })
        assertEquals(listOf(State.ACTIVE, State.PENDING, State.DONE, State.DONE, State.ERROR, State.DONE, State.DONE), all.map { it.state })
        assertEquals("Private video", all[4].error)
        assertNull(all[5].error)
    }

    @Test fun sortsUnfinishedFirstThenNewest() {
        val (unfinished, rest) = sortForHome(parseHistory(history))
        assertEquals(listOf("Waiting", "Live one"), unfinished.map { it.title })
        assertEquals(listOf("New song", "Broken", "Old", "Vimeo", "Odd"), rest.map { it.title })
    }

    @Test fun buildsFileAndSubtitleUrls() {
        val all = parseHistory(history)
        val video = all.first { it.title == "Old" }
        assertEquals("https://m.example/download/tv/kids/Old%20%5Bccccccccccc%5D.mp4", fileUrl("https://m.example", video))
        assertEquals(
            listOf("fr" to "https://m.example/download/tv/kids/Old%20%5Bccccccccccc%5D.fr.vtt"),
            subtitleUrls("https://m.example", video, listOf("fr")),
        )
        val audio = all.first { it.title == "New song" }
        assertTrue(audio.isAudio)
        assertEquals("https://m.example/audio_download/New%20song.m4a", fileUrl("https://m.example", audio))
    }

    @Test fun findsVideoIds() {
        val all = parseHistory(history)
        assertEquals("bbbbbbbbbbb", all[1].videoId)
        assertNull(all[5].videoId)
        assertEquals("hhhhhhhhhhh", all[6].videoId)
        assertEquals("aaaaaaaaaaa", youTubeId("https://www.youtube.com/shorts/aaaaaaaaaaa?si=x"))
        assertNull(youTubeId("https://vimeo.com/123"))
    }
}
