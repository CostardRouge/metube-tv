// How Home sorts the downloads: by channel, what to resume, what is unwatched.
// Pure Kotlin, unit-tested.
package com.costardrouge.metubetv

import java.net.URI
import java.text.Collator

/** What the TV remembers of one download: where it stopped, its length, when it was last played, whether it was watched. */
data class Progress(
    val position: Long = 0,
    val duration: Long = 0,
    val lastPlayed: Long = 0,
    val watched: Boolean = false,
) {
    val fraction: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val resumable: Boolean get() = position > 0 && !watched

    fun encode(): String = "$position,$duration,$lastPlayed,${if (watched) 1 else 0}"

    companion object {
        /** A stored value: the current "pos,dur,last,watched", or the first version's bare position. */
        fun decode(value: Any?): Progress = when (value) {
            is Long -> Progress(position = value)
            is String -> value.split(',').let { p ->
                Progress(
                    position = p.getOrNull(0)?.toLongOrNull() ?: 0,
                    duration = p.getOrNull(1)?.toLongOrNull() ?: 0,
                    lastPlayed = p.getOrNull(2)?.toLongOrNull() ?: 0,
                    watched = p.getOrNull(3) == "1",
                )
            }
            else -> Progress()
        }
    }
}

enum class ChannelSort {
    RECENT, NAME, COUNT;

    fun next(): ChannelSort = entries[(ordinal + 1) % entries.size]
}

data class Channel(val name: String, val items: List<Download>, val latest: Double)

/** What Home shows: everything as rows, or one list. */
sealed interface Filter {
    data object All : Filter
    data object Resume : Filter
    data object Active : Filter
    data object Unwatched : Filter
    data object Favourites : Filter
    data class ByChannel(val name: String) : Filter
}

fun hostOf(url: String): String? =
    runCatching { URI(url).host }.getOrNull()?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

/** YouTube's channel (from [names], by video ID), the site for other hosts, else [other]. */
fun channelName(d: Download, names: Map<String, String>, other: String): String {
    val id = d.videoId
    if (id != null) return names[id]?.takeIf { it.isNotEmpty() } ?: other
    return hostOf(d.key) ?: other
}

private fun isFinished(d: Download) = d.state == State.DONE || d.state == State.ERROR

/** Finished and failed downloads by channel, each newest first; channels in [sort] order, [other] last. */
fun groupByChannel(downloads: List<Download>, names: Map<String, String>, other: String, sort: ChannelSort): List<Channel> {
    val channels = downloads.filter(::isFinished)
        .groupBy { channelName(it, names, other) }
        .map { (name, items) ->
            val sorted = items.sortedByDescending { it.timestamp }
            Channel(name, sorted, sorted.first().timestamp)
        }
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    val ordered = when (sort) {
        ChannelSort.RECENT -> channels.sortedByDescending { it.latest }
        ChannelSort.NAME -> channels.sortedWith(compareBy(collator) { it.name })
        ChannelSort.COUNT -> channels.sortedWith(compareByDescending<Channel> { it.items.size }.thenByDescending { it.latest })
    }
    val (named, rest) = ordered.partition { it.name != other }
    return named + rest
}

/** Started and not finished, last played first. */
fun resumeList(downloads: List<Download>, progress: Map<String, Progress>): List<Download> =
    downloads.filter { it.state == State.DONE && progress[it.key]?.resumable == true }
        .sortedByDescending { progress[it.key]?.lastPlayed ?: 0 }

/** The favourites still there, last chosen first. */
fun favouriteList(downloads: List<Download>, favourites: Map<String, Long>): List<Download> =
    downloads.filter { it.state == State.DONE && it.key in favourites }
        .sortedByDescending { favourites[it.key] ?: 0 }

/** Never started, newest first. */
fun unwatchedList(downloads: List<Download>, progress: Map<String, Progress>): List<Download> =
    downloads.filter { d -> d.state == State.DONE && progress[d.key].let { it == null || (!it.watched && it.position == 0L) } }
        .sortedByDescending { it.timestamp }

/** Downloading or waiting, oldest first like MeTube's queue. */
fun activeList(downloads: List<Download>): List<Download> =
    downloads.filter { it.state == State.ACTIVE || it.state == State.PENDING }.sortedBy { it.timestamp }
