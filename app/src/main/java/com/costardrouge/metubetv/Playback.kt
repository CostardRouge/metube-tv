// The video being played, kept apart from the screens: the same ExoPlayer goes
// from the full screen to the small window on Home and back without a cut.
// There is no service: it stops as soon as the app is no longer on screen.
package com.costardrouge.metubetv

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

// Only the application's context is kept, and the player goes with close().
@SuppressLint("StaticFieldLeak")
object Playback {
    /** The video as the full screen was asked to play it. */
    class Current(val key: String, val title: String, val intent: android.content.Intent)

    private lateinit var app: Context
    var player: Player? = null
        private set
    var current: Current? = null
        private set

    /** Whether the video is in the small window on Home. */
    var mini by mutableStateOf(false)
        private set

    /** Played to its end once: it is watched, and a loop's later rounds leave no position to resume. */
    private var finished = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state != Player.STATE_ENDED) return
            markWatched()
            if (mini) close()
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) markWatched()
        }

        override fun onPlayerError(error: PlaybackException) {
            // The full screen has its own message, with a button.
            if (!mini) return
            Toast.makeText(app, playError(app, error), Toast.LENGTH_LONG).show()
            close()
        }
    }

    /** Takes over a new player; what was playing before is saved and released. */
    fun start(context: Context, player: Player, current: Current) {
        close()
        app = context.applicationContext
        this.player = player
        this.current = current
        finished = false
        player.addListener(listener)
    }

    fun toMini() {
        save()
        mini = player != null
    }

    fun toFullScreen() {
        mini = false
    }

    /** From the start again: a new viewing, so where it stops counts again. */
    fun again() {
        finished = false
        player?.seekTo(0)
        player?.play()
    }

    /** Remembers where the video is. */
    fun save() {
        val p = player ?: return
        val key = current?.key ?: return
        if (finished) return
        val before = Positions.get(app, key)
        progressAt(p.currentPosition, p.duration.coerceAtLeast(0), before, System.currentTimeMillis())
            ?.let { Positions.save(app, key, it) }
    }

    private fun markWatched() {
        val key = current?.key ?: return
        finished = true
        Positions.save(app, key, Progress(0, player?.duration?.coerceAtLeast(0) ?: 0, System.currentTimeMillis(), watched = true))
    }

    fun close(save: Boolean = true) {
        val p = player ?: return
        if (save) save()
        player = null
        current = null
        mini = false
        p.removeListener(listener)
        p.release()
    }

    /** The remote's media keys. Returns whether [event] was one, press and release alike. */
    fun mediaKey(event: KeyEvent): Boolean {
        val p = player ?: return false
        val action: () -> Unit = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> { { toggle(p) } }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { { p.play() } }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { { p.pause() } }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { { seekBy(p, -SEEK_MS) } }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { { seekBy(p, SEEK_MS) } }
            else -> return false
        }
        val seeks = event.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND || event.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        if (event.action == KeyEvent.ACTION_DOWN && (event.repeatCount == 0 || seeks)) action()
        return true
    }

    fun toggle(p: Player) {
        if (p.playWhenReady) p.pause() else p.play()
    }

    fun seekBy(p: Player, delta: Long) {
        p.seekTo(seekTarget(p.currentPosition, delta, p.duration.coerceAtLeast(0)))
    }
}

/** Stops the small window's video when the whole app leaves the screen (Home, another app, standby). */
class App : Application(), Application.ActivityLifecycleCallbacks {
    private var started = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        started++
    }

    override fun onActivityStopped(activity: Activity) {
        started--
        if (started == 0 && !activity.isChangingConfigurations && Playback.mini) Playback.close()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

fun playError(context: Context, error: PlaybackException): String =
    context.getString(R.string.play_error, "${error.errorCodeName} ${error.cause?.message.orEmpty()}".trim())
