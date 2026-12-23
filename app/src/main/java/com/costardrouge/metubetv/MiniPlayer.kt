// The small window on Home: the video goes on while another one is looked for.
// OK opens it full screen again, Back closes it.
package com.costardrouge.metubetv

import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun MiniPlayer(modifier: Modifier, onFocusChange: (Boolean) -> Unit, onOpen: () -> Unit) {
    val title = remember { Playback.current?.title.orEmpty() }
    var focused by remember { mutableStateOf(false) }
    val player = remember { Playback.player }
    var playing by remember { mutableStateOf(player?.playWhenReady == true) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    // The video sits over the button, not inside it: a Surface draws its content in a layer
    // of its own, where a SurfaceView's opening shows the layer behind instead of the video.
    Box(modifier.width(272.dp)) {
        Surface(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                focused = it.hasFocus
                onFocusChange(it.hasFocus)
            },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF1F1F23), contentColor = OnBackground,
                focusedContainerColor = Color(0xFF1F1F23), focusedContentColor = OnBackground,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)), shape = RoundedCornerShape(6.dp)),
                focusedBorder = Border(BorderStroke(3.dp, OnBackground), shape = RoundedCornerShape(6.dp)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Column(Modifier.fillMaxWidth().padding(4.dp)) {
                Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Text(
                    if (focused) stringResource(R.string.mini_hint) else title,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                )
            }
        }
        // zIndex: a focused Surface raises itself and would cover the video.
        Box(Modifier.zIndex(1f).padding(4.dp).fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        isFocusable = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        this.player = player
                    }
                },
                modifier = Modifier.fillMaxSize(),
                // Awake while it plays; a paused window lets the screensaver come.
                update = { it.keepScreenOn = playing },
                onRelease = { it.player = null },
            )
            if (!playing) {
                Box(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(8.dp)) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = stringResource(R.string.pause), modifier = Modifier.size(24.dp), tint = OnBackground)
                }
            }
        }
    }
}
