// The MeTube API client: /version, /history, /delete, and file probes.
// Same rules as lib/metube.js of metube-extension: Basic auth and the Cloudflare
// Access service token on every request, and redirects never followed (MeTube's
// API never redirects, so a 3xx is a sign-in page in the way).
package com.costardrouge.metubetv

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

class MeTubeException(val kind: Kind, val detail: String = "") : Exception("$kind $detail") {
    enum class Kind { CONFIG, NETWORK, AUTH, ACCESS, FORBIDDEN, NOT_FOUND, BAD_REQUEST, HTTP, BAD_RESPONSE, METUBE, FILE_MISSING }
}

/** Every header that authenticates a request to MeTube, for the client and for the player. */
fun authHeaders(s: Settings): Map<String, String> {
    val headers = mutableMapOf<String, String>()
    if (s.username.isNotEmpty() || s.password.isNotEmpty()) {
        val token = Base64.encodeToString("${s.username}:${s.password}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        headers["Authorization"] = "Basic $token"
    }
    if (s.accessClientId.isNotBlank() && s.accessClientSecret.isNotBlank()) {
        headers["CF-Access-Client-Id"] = s.accessClientId.trim()
        headers["CF-Access-Client-Secret"] = s.accessClientSecret.trim()
    }
    return headers
}

class MeTubeClient(private val settings: Settings) {

    private class Answer(val status: Int, val body: String)

    private fun call(url: String, method: String = "GET", json: String? = null, range: Boolean = false, readBody: Boolean = true): Answer {
        if (settings.baseUrl.isEmpty()) throw MeTubeException(MeTubeException.Kind.CONFIG)
        val host = runCatching { URL(url).host }.getOrDefault(url)
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw MeTubeException(MeTubeException.Kind.NETWORK, host)
        }
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.requestMethod = method
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            authHeaders(settings).forEach(conn::setRequestProperty)
            if (range) conn.setRequestProperty("Range", "bytes=0-0")
            if (json != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            if (status in 300..399) throw MeTubeException(MeTubeException.Kind.ACCESS, host)
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val body = if (readBody) stream?.bufferedReader()?.use { it.readText() }.orEmpty() else ""
            return Answer(status, body)
        } catch (e: MeTubeException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw MeTubeException(MeTubeException.Kind.NETWORK, host)
        } catch (e: IOException) {
            throw MeTubeException(MeTubeException.Kind.NETWORK, "$host (${e.message})")
        } finally {
            conn.disconnect()
        }
    }

    private fun check(a: Answer, url: String) {
        when (a.status) {
            401 -> throw MeTubeException(MeTubeException.Kind.AUTH)
            403 -> throw MeTubeException(MeTubeException.Kind.FORBIDDEN)
            404 -> throw MeTubeException(MeTubeException.Kind.NOT_FOUND, url)
            400 -> throw MeTubeException(MeTubeException.Kind.BAD_REQUEST, a.body.take(300))
        }
        if (a.status !in 200..299) throw MeTubeException(MeTubeException.Kind.HTTP, a.status.toString())
    }

    private fun api(path: String, method: String = "GET", json: String? = null): JSONObject {
        val url = settings.baseUrl + path
        val a = call(url, method, json)
        check(a, url)
        return try {
            JSONObject(a.body)
        } catch (e: Exception) {
            throw MeTubeException(MeTubeException.Kind.BAD_RESPONSE)
        }
    }

    /** "MeTube x, yt-dlp y". */
    suspend fun version(): Pair<String, String> = withContext(Dispatchers.IO) {
        val v = api("/version")
        v.optString("version", "?") to v.optString("yt-dlp", "?")
    }

    suspend fun history(): List<Download> = withContext(Dispatchers.IO) {
        val url = settings.baseUrl + "/history"
        val a = call(url)
        check(a, url)
        try {
            parseHistory(a.body)
        } catch (e: Exception) {
            throw MeTubeException(MeTubeException.Kind.BAD_RESPONSE)
        }
    }

    /**
     * Whether a file is served: true, false on a 404. One byte is asked for,
     * the rest is never downloaded. Other failures throw.
     */
    suspend fun exists(url: String): Boolean = withContext(Dispatchers.IO) {
        val a = call(url, range = true, readBody = false)
        if (a.status == 404) return@withContext false
        check(a, url)
        true
    }

    /**
     * Remove a finished entry and ask for its files to be deleted. MeTube only
     * erases them with DELETE_FILE_ON_TRASHCAN=ask (or true).
     */
    suspend fun delete(key: String): Unit = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("ids", JSONArray().put(key))
            .put("where", "done")
            .put("delete_files", true)
        val data = api("/delete", "POST", body.toString())
        if (data.optString("status") != "ok") {
            throw MeTubeException(MeTubeException.Kind.METUBE, data.optString("msg"))
        }
    }

    /**
     * Delete a download, looked up again by its key rather than trusted from
     * the screen, then check whether its file is really gone.
     * @return true gone, false still served, null unknown.
     */
    suspend fun deleteAndCheck(key: String): Boolean? {
        val item = history().firstOrNull { it.key == key && (it.state == State.DONE || it.state == State.ERROR) }
            ?: throw MeTubeException(MeTubeException.Kind.NOT_FOUND, key)
        val file = if (item.state == State.DONE) fileUrl(settings.baseUrl, item) else null
        delete(item.key)
        if (file == null) return null
        return try {
            !exists(file)
        } catch (e: MeTubeException) {
            null
        }
    }
}
