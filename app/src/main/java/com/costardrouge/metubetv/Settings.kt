// Settings, kept in the app's private storage (backups off in the manifest,
// so the Access secret never leaves the TV).
package com.costardrouge.metubetv

import android.content.Context
import android.text.format.Formatter

data class Settings(
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val accessClientId: String = "",
    val accessClientSecret: String = "",
    val subtitleLangs: String = "fr, en",
    val askDeleteAtEnd: Boolean = true,
    /** Back on a video that plays keeps it going in a small window on Home. */
    val miniOnBack: Boolean = true,
) {
    val configured: Boolean get() = baseUrl.isNotEmpty()

    /** Same rule as MeTube's subtitle language codes. */
    val langs: List<String>
        get() = subtitleLangs.split(',', ' ', ';')
            .map { it.trim() }
            .filter { Regex("^[A-Za-z0-9][A-Za-z0-9-]{0,34}$").matches(it) }
            .distinct()

    companion object {
        fun normalizeUrl(url: String): String = url.trim().trimEnd('/')
    }
}

object SettingsStore {
    private const val FILE = "settings"

    fun load(context: Context): Settings {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val d = Settings()
        return Settings(
            baseUrl = p.getString("baseUrl", d.baseUrl)!!,
            username = p.getString("username", d.username)!!,
            password = p.getString("password", d.password)!!,
            accessClientId = p.getString("accessClientId", d.accessClientId)!!,
            accessClientSecret = p.getString("accessClientSecret", d.accessClientSecret)!!,
            subtitleLangs = p.getString("subtitleLangs", d.subtitleLangs)!!,
            askDeleteAtEnd = p.getBoolean("askDeleteAtEnd", d.askDeleteAtEnd),
            miniOnBack = p.getBoolean("miniOnBack", d.miniOnBack),
        )
    }

    fun save(context: Context, s: Settings) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("baseUrl", Settings.normalizeUrl(s.baseUrl))
            .putString("username", s.username)
            .putString("password", s.password)
            .putString("accessClientId", s.accessClientId.trim())
            .putString("accessClientSecret", s.accessClientSecret.trim())
            .putString("subtitleLangs", s.subtitleLangs)
            .putBoolean("askDeleteAtEnd", s.askDeleteAtEnd)
            .putBoolean("miniOnBack", s.miniOnBack)
            .apply()
    }
}

fun describeError(context: Context, e: Throwable): String {
    if (e !is MeTubeException) return e.message ?: e.toString()
    val r = context.resources
    return when (e.kind) {
        MeTubeException.Kind.CONFIG -> r.getString(R.string.err_config)
        MeTubeException.Kind.NETWORK -> r.getString(R.string.err_network, e.detail)
        MeTubeException.Kind.AUTH -> r.getString(R.string.err_auth)
        MeTubeException.Kind.ACCESS -> r.getString(R.string.err_access)
        MeTubeException.Kind.FORBIDDEN -> r.getString(R.string.err_forbidden)
        MeTubeException.Kind.NOT_FOUND -> r.getString(R.string.err_not_found)
        MeTubeException.Kind.BAD_REQUEST -> r.getString(R.string.err_bad_request, e.detail)
        MeTubeException.Kind.HTTP -> r.getString(R.string.err_http, e.detail)
        MeTubeException.Kind.BAD_RESPONSE -> r.getString(R.string.err_bad_response)
        MeTubeException.Kind.METUBE -> e.detail.ifEmpty { r.getString(R.string.err_metube) }
        MeTubeException.Kind.FILE_MISSING -> r.getString(R.string.err_file_missing)
    }
}

private fun formatEta(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s % 60) else "%d:%02d".format(m, s % 60)
}

/** One line under a card: progress for unfinished items, size and quality for the rest. */
fun describeDownload(context: Context, d: Download): String {
    val r = context.resources
    return when (d.state) {
        State.DONE -> listOfNotNull(
            d.size?.let { Formatter.formatShortFileSize(context, it) },
            d.quality?.takeIf { it != "best" }?.let { if (it.all(Char::isDigit)) "${it}p" else it },
            d.format?.takeIf { it != "any" }?.uppercase(),
        ).joinToString(" · ")
        State.ERROR -> r.getString(R.string.failed) + (d.error?.let { " · $it" } ?: "")
        State.PENDING -> r.getString(R.string.progress_pending)
        State.ACTIVE -> when (d.status) {
            "downloading" -> listOfNotNull(
                d.percent?.let { r.getString(R.string.progress_percent, it.toInt()) } ?: r.getString(R.string.progress_downloading),
                d.speed?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it.toLong()) + "/s" },
                d.eta?.let { r.getString(R.string.progress_left, formatEta(it)) },
            ).joinToString(" · ")
            "postprocessing" -> r.getString(R.string.progress_processing)
            "preparing" -> r.getString(R.string.progress_preparing)
            "queued" -> r.getString(R.string.progress_queued)
            "" -> r.getString(R.string.progress_starting)
            else -> d.status.replaceFirstChar { it.uppercase() }
        }
    }
}
