// Plays one MeTube file with ExoPlayer. The Access token and Basic auth go on
// every media and subtitle request (a header set on the data source), resume
// where it was left, and offer to delete the download when it ends. Back takes
// the controls away first; leaving a video that plays can keep it going in the
// small window on Home (Playback holds the player for both).
package com.costardrouge.metubetv

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// PlayerView's switches and the HTTP data source factory are
// Media3 "unstable" APIs: stable in practice, but may change between versions.
@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    companion object {
        private const val KEY = "key"
        private const val URL = "url"
        private const val TITLE = "title"
        private const val SUBS = "subs"

        private val SHOW_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )

        fun intent(context: Context, settings: Settings, d: Download): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(KEY, d.key)
                .putExtra(URL, fileUrl(settings.baseUrl, d))
                .putExtra(TITLE, d.title)
                .putStringArrayListExtra(SUBS, ArrayList(subtitleUrls(settings.baseUrl, d, settings.langs).map { "${it.first}\t${it.second}" }))
    }

    private lateinit var view: PlayerView
    private val ui = PlayerUiState()
    private var player: Player? = null

    /** The small window has the player now: this screen no longer stops it. */
    private var handedOver = false

    /** The key that brought the controls up: held or released, it must not press the button that gets the focus. */
    private var swallowed = 0
    private val key by lazy { intent.getStringExtra(KEY).orEmpty() }
    private val title by lazy { intent.getStringExtra(TITLE).orEmpty() }
    private val settings by lazy { SettingsStore.load(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = PlayerView(this).apply {
            useController = false
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setBackgroundColor(android.graphics.Color.BLACK)
        }
        ui.favourite = Favourites.has(this, key)
        val controls = ComposeView(this)
        setContentView(FrameLayout(this).apply {
            addView(view)
            addView(controls)
        })
        controls.setContent {
            PlayerScreen(ui, title, onFavourite = ::toggleFavourite, onSpeed = ::setSpeed, onMini = ::toMini)
        }
        onBackPressedDispatcher.addCallback(this) { back() }

        val playing = Playback.player
        if (playing != null && Playback.current?.key == key) {
            // Back from the small window: the same player, without a cut.
            Playback.toFullScreen()
            attach(playing)
        } else {
            // Another video: the one in the small window stops now, not once this one has loaded.
            Playback.close()
            lifecycleScope.launch { start() }
        }
    }

    private suspend fun start() {
        val client = MeTubeClient(settings)
        val url = intent.getStringExtra(URL).orEmpty()
        // A clear message for a 401, an Access redirect or a deleted file,
        // rather than ExoPlayer's generic source error.
        try {
            if (!client.exists(url)) return fail(getString(R.string.err_file_missing))
        } catch (e: Exception) {
            return fail(describeError(this, e))
        }
        // Only the subtitle files that exist: a missing one would stop playback.
        val wanted = intent.getStringArrayListExtra(SUBS).orEmpty().mapNotNull {
            val parts = it.split('\t', limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else null
        }
        val present = coroutineScope {
            wanted.map { (_, u) -> async { runCatching { client.exists(u) }.getOrDefault(false) } }.awaitAll()
        }
        val subtitles = wanted.filterIndexed { i, _ -> present[i] }.map { (lang, u) ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(u))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(lang)
                .build()
        }

        val http = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(authHeaders(settings))
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build()
        val item = MediaItem.Builder()
            .setUri(url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .setSubtitleConfigurations(subtitles)
            .build()
        val saved = Positions.get(this, key)
        p.setMediaItem(item, if (saved.resumable) saved.position else 0)
        p.setPlaybackSpeed(UiPrefs.speed(this))
        p.prepare()
        p.playWhenReady = true
        Playback.start(this, p, Playback.Current(key, title, Intent(intent)))
        attach(p)
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) ended()
        }

        override fun onPlayerError(error: PlaybackException) {
            fail(playError(this@PlayerActivity, error))
        }
    }

    private fun attach(p: Player) {
        player = p
        p.addListener(listener)
        view.player = p
        ui.player = p
    }

    private fun detach() {
        player?.removeListener(listener)
        view.player = null
        player = null
    }

    private fun back() {
        val p = player
        val playing = p != null && p.playWhenReady && p.playerError == null && p.playbackState != Player.STATE_ENDED
        when (backStep(ui.menu != null, p != null && ui.controls, playing, settings.miniOnBack)) {
            BackStep.CLOSE_MENU -> ui.menu = null
            BackStep.HIDE_CONTROLS -> ui.controls = false
            BackStep.MINI -> toMini()
            BackStep.LEAVE -> finish()
        }
    }

    private fun toMini() {
        if (player == null) return
        handedOver = true
        detach()
        Playback.toMini()
        finish()
    }

    private fun toggleFavourite() {
        ui.favourite = !ui.favourite
        Favourites.set(this, key, ui.favourite)
    }

    private fun setSpeed(speed: Float) {
        player?.setPlaybackSpeed(speed)
        UiPrefs.setSpeed(this, speed)
    }

    // Lint takes Activity's public method for androidx's restricted override of it.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (down) ui.touched++
        if (player == null || event.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (Playback.mediaKey(event)) {
            ui.controls = true
            return true
        }
        if (event.keyCode == swallowed) {
            if (down && event.repeatCount > 0) return true
            swallowed = 0
            if (!down) return true
        }
        if (!ui.controls && event.keyCode in SHOW_KEYS) {
            // Only the press: the release of the OK that opened this video lands here too.
            if (down && event.repeatCount == 0) {
                swallowed = event.keyCode
                ui.controls = true
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun fail(message: String) {
        if (isFinishing) return
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun ended() {
        // Playback has marked it watched.
        if (!settings.askDeleteAtEnd) return finish()
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.end_title)
            .setMessage(title)
            .setPositiveButton(R.string.end_delete) { _, _ -> delete() }
            .setNeutralButton(R.string.end_again) { _, _ -> Playback.again() }
            .setNegativeButton(R.string.end_keep) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
        // Keep has the focus: OK never deletes by accident.
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.requestFocus()
    }

    private fun delete() {
        lifecycleScope.launch {
            val text = try {
                val gone = MeTubeClient(settings).deleteAndCheck(key)
                Positions.forget(this@PlayerActivity, key)
                Favourites.set(this@PlayerActivity, key, false)
                getString(if (gone == false) R.string.deleted_kept else R.string.deleted)
            } catch (e: Exception) {
                getString(R.string.delete_failed, describeError(this@PlayerActivity, e))
            }
            Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onStop() {
        super.onStop()
        if (handedOver) return
        player?.let { p ->
            Playback.save()
            p.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        val mine = player ?: return
        detach()
        // Already saved in onStop; and after a delete there is nothing left to save.
        if (Playback.player === mine) Playback.close(save = false)
    }
}
