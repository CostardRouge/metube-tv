// What the TV keeps between runs, besides the settings: playback progress,
// favourites, channel names, Home's sort and the speed. All in the app's private storage.
package com.costardrouge.metubetv

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Playback progress, by MeTube key. Forgotten when the download is deleted. */
object Positions {
    private const val FILE = "positions"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context, key: String): Progress = Progress.decode(prefs(c).all[key])

    fun all(c: Context): Map<String, Progress> = prefs(c).all.mapValues { Progress.decode(it.value) }

    fun save(c: Context, key: String, p: Progress) {
        prefs(c).edit().putString(key, p.encode()).apply()
    }

    fun forget(c: Context, key: String) {
        prefs(c).edit().remove(key).apply()
    }
}

/** The favourites, by MeTube key, with when each was chosen. Forgotten when the download is deleted. */
object Favourites {
    private const val FILE = "favourites"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun has(c: Context, key: String): Boolean = prefs(c).contains(key)

    fun all(c: Context): Map<String, Long> =
        prefs(c).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()

    fun set(c: Context, key: String, on: Boolean) {
        prefs(c).edit().apply { if (on) putLong(key, System.currentTimeMillis()) else remove(key) }.apply()
    }
}

/** Channel names by YouTube video ID: /history doesn't carry them, YouTube's oEmbed does. */
object Channels {
    private const val FILE = "channels"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(c: Context): Map<String, String> =
        prefs(c).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    fun save(c: Context, found: Map<String, String>) {
        if (found.isEmpty()) return
        prefs(c).edit().apply { found.forEach { (k, v) -> putString(k, v) } }.apply()
    }

    /**
     * The channel of one video. "" when YouTube says no (private, removed,
     * embedding off): remembered, not asked again. null on a network error:
     * asked again next time.
     */
    fun fetch(videoId: String): String? {
        val watch = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
        val conn = URL("https://www.youtube.com/oembed?format=json&url=$watch").openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        return try {
            when (val code = conn.responseCode) {
                200 -> JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("author_name", "")
                else -> if (code in 400..499) "" else null
            }
        } catch (e: IOException) {
            null
        } catch (e: org.json.JSONException) {
            ""
        } finally {
            conn.disconnect()
        }
    }
}

object UiPrefs {
    private const val FILE = "ui"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun sort(c: Context): ChannelSort =
        runCatching { ChannelSort.valueOf(prefs(c).getString("sort", null)!!) }.getOrDefault(ChannelSort.RECENT)

    fun setSort(c: Context, s: ChannelSort) {
        prefs(c).edit().putString("sort", s.name).apply()
    }

    /** The speed last chosen: every video starts with it. */
    fun speed(c: Context): Float = knownSpeed(prefs(c).getFloat("speed", 1f))

    fun setSpeed(c: Context, speed: Float) {
        prefs(c).edit().putFloat("speed", speed).apply()
    }
}
