// MeTube's /history, read into Downloads. Pure Kotlin + org.json, unit-tested.
// Mirrors lib/history.js of metube-extension.
package com.costardrouge.metubetv

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

enum class State { DONE, ACTIVE, PENDING, ERROR }

data class Download(
    /** MeTube's key for the entry: the URL it was sent. /delete takes it. */
    val key: String,
    val id: String,
    val title: String,
    val status: String,
    val state: State,
    val percent: Double?,
    val speed: Double?,
    val eta: Double?,
    val filename: String?,
    val folder: String?,
    val size: Long?,
    val quality: String?,
    val format: String?,
    val downloadType: String?,
    val timestamp: Double,
    val error: String?,
) {
    val isAudio: Boolean
        get() = if (!downloadType.isNullOrEmpty()) downloadType == "audio"
        else quality == "audio" || (format?.lowercase() in AUDIO_FORMATS)

    /** The YouTube video ID, from the URL or from yt-dlp's ID. */
    val videoId: String?
        get() {
            if (!isYouTube(key)) return null
            // yt-dlp's ID, possibly behind MeTube's custom name prefix ("prefix.ID").
            return youTubeId(key) ?: id.takeIf { VIDEO_ID.matches(it) } ?: id.substringAfterLast('.', "").takeIf { VIDEO_ID.matches(it) }
        }

    /** 480×360, the 16:9 picture letterboxed: crop it. Every video has one. */
    val thumbnailUrl: String?
        get() = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

    /** 320×180, no letterbox: light enough for rows of cards. */
    val smallThumbnailUrl: String?
        get() = videoId?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }

    /** 1280×720 for the hero; missing on some videos (404), then [thumbnailUrl]. */
    val largeThumbnailUrl: String?
        get() = videoId?.let { "https://i.ytimg.com/vi/$it/maxresdefault.jpg" }

    companion object {
        private val AUDIO_FORMATS = setOf("m4a", "mp3", "opus", "wav", "flac", "aac", "ogg")
    }
}

private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
private val YOUTUBE_ID = Regex("(?:[?&]v=|youtu\\.be/|/shorts/|/live/|/embed/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])")

private fun isYouTube(url: String): Boolean = Regex("^https?://([a-z0-9-]+\\.)*(youtube\\.com|youtu\\.be)(/|$)").containsMatchIn(url)

fun youTubeId(url: String): String? {
    if (!isYouTube(url)) return null
    return YOUTUBE_ID.find(url)?.groupValues?.get(1)
}

// Caption-only and thumbnail-only downloads can't be played.
private val UNPLAYABLE_TYPES = setOf("captions", "thumbnail")

/** Every playable entry of a /history answer: queue, pending, done. */
fun parseHistory(json: String): List<Download> {
    val root = JSONObject(json)
    val out = mutableListOf<Download>()
    for (bucket in listOf("queue", "pending", "done")) {
        for (obj in items(root.opt(bucket))) {
            if (obj.str("download_type") in UNPLAYABLE_TYPES) continue
            obj.toDownload(bucket)?.let(out::add)
        }
    }
    return out
}

/** Buckets are lists of items; older MeTube sent [key, item] pairs or objects keyed by URL. */
private fun items(bucket: Any?): List<JSONObject> = when (bucket) {
    is JSONArray -> (0 until bucket.length()).mapNotNull { i ->
        when (val entry = bucket.opt(i)) {
            is JSONObject -> entry
            is JSONArray -> if (entry.length() == 2) entry.optJSONObject(1) else null
            else -> null
        }
    }
    is JSONObject -> bucket.keys().asSequence().mapNotNull { bucket.optJSONObject(it) }.toList()
    else -> emptyList()
}

private fun JSONObject.str(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

private fun JSONObject.num(name: String): Double? =
    if (!has(name) || isNull(name)) null else optDouble(name).takeIf { it.isFinite() }

private fun JSONObject.toDownload(bucket: String): Download? {
    val key = str("url") ?: return null
    val status = str("status") ?: ""
    val filename = str("filename")
    val state = when {
        status == "error" -> State.ERROR
        status == "finished" || bucket == "done" -> if (filename == null) State.ERROR else State.DONE
        // "pending" = added with auto_start off: waits for Start in MeTube's UI.
        bucket == "pending" || status == "pending" -> State.PENDING
        else -> State.ACTIVE
    }
    return Download(
        key = key,
        id = str("id") ?: "",
        title = str("title") ?: key,
        status = status,
        state = state,
        percent = num("percent")?.coerceIn(0.0, 100.0),
        speed = num("speed"),
        eta = num("eta"),
        filename = filename,
        folder = str("folder"),
        size = num("size")?.toLong(),
        quality = str("quality"),
        format = str("format"),
        downloadType = str("download_type"),
        timestamp = num("timestamp") ?: 0.0,
        error = str("msg") ?: str("error"),
    )
}

/** In progress first (oldest first, like MeTube's queue), then the rest newest first. */
fun sortForHome(downloads: List<Download>): Pair<List<Download>, List<Download>> {
    val (unfinished, rest) = downloads.partition { it.state == State.ACTIVE || it.state == State.PENDING }
    return unfinished.sortedBy { it.timestamp } to rest.sortedByDescending { it.timestamp }
}

private fun segments(path: String?): List<String> =
    path.orEmpty().split('/').filter { it.isNotEmpty() && it != "." && it != ".." }

private fun encode(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

private fun filePath(d: Download, filename: String): String {
    // Same rule as MeTube's UI: audio downloads live under audio_download/.
    val root = if (d.isAudio) "audio_download" else "download"
    return (listOf(root) + segments(d.folder) + segments(filename)).joinToString("/") { encode(it) }
}

/** {base}/download/{folder/}{filename}, each segment URL-encoded. */
fun fileUrl(baseUrl: String, d: Download): String = "$baseUrl/${filePath(d, d.filename.orEmpty())}"

/** yt-dlp writes subtitles as "<file without extension>.<lang>.vtt" next to the media. */
fun subtitleUrls(baseUrl: String, d: Download, langs: List<String>): List<Pair<String, String>> {
    val stem = d.filename.orEmpty().replace(Regex("\\.[^./]+$"), "")
    if (stem.isEmpty()) return emptyList()
    return langs.map { it to "$baseUrl/${filePath(d, "$stem.$it.vtt")}" }
}
