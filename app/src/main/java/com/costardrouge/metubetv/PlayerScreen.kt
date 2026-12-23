// The player's controls, over the video: the title, the timeline, and one row
// of buttons (seek, play, favourite, repeat, speed, subtitles, small window).
// Speed and tracks open in that same row, so there is no second place to look.
package com.costardrouge.metubetv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.delay
import java.text.DecimalFormatSymbols
import java.util.Locale

private const val HIDE_AFTER_MS = 5_000L

enum class PlayerMenu { SPEED, SUBTITLES, AUDIO }

/** What the controls show, held by the activity, which also reads the remote. */
class PlayerUiState {
    var player by mutableStateOf<Player?>(null)
    var controls by mutableStateOf(true)
    var menu by mutableStateOf<PlayerMenu?>(null)
    var favourite by mutableStateOf(false)

    /** Counts the keys pressed: each one puts off hiding the controls. */
    var touched by mutableIntStateOf(0)
}

/** The player's state as the controls draw it. */
private data class Shown(
    val playing: Boolean,
    val buffering: Boolean,
    val duration: Long,
    val speed: Float,
    val repeat: Boolean,
    val tracks: Tracks,
    val textOff: Boolean,
)

private fun read(p: Player) = Shown(
    playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED,
    buffering = p.playbackState == Player.STATE_BUFFERING,
    duration = p.duration.coerceAtLeast(0),
    speed = p.playbackParameters.speed,
    repeat = p.repeatMode == Player.REPEAT_MODE_ONE,
    tracks = p.currentTracks,
    textOff = C.TRACK_TYPE_TEXT in p.trackSelectionParameters.disabledTrackTypes,
)

private class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    title: String,
    onFavourite: () -> Unit,
    onSpeed: (Float) -> Unit,
    onMini: () -> Unit,
) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
        CompositionLocalProvider(LocalContentColor provides OnBackground) {
            Box(Modifier.fillMaxSize()) {
                val player = state.player
                if (player == null) {
                    Spinner(Modifier.align(Alignment.Center))
                } else {
                    Controls(state, player, title, onFavourite, onSpeed, onMini)
                }
            }
        }
    }
}

@Composable
private fun Spinner(modifier: Modifier) {
    CircularProgressIndicator(modifier = modifier.size(48.dp), color = OnBackground, strokeWidth = 4.dp)
}

@Composable
private fun Controls(
    state: PlayerUiState,
    player: Player,
    title: String,
    onFavourite: () -> Unit,
    onSpeed: (Float) -> Unit,
    onMini: () -> Unit,
) {
    var shown by remember(player) { mutableStateOf(read(player)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                shown = read(p)
            }
        }
        player.addListener(listener)
        shown = read(player)
        onDispose { player.removeListener(listener) }
    }

    // Hidden after 5 s without a key while it plays; a paused video keeps them until Back.
    LaunchedEffect(state.controls, state.touched, state.menu, shown.playing) {
        if (state.controls && state.menu == null && shown.playing) {
            delay(HIDE_AFTER_MS)
            state.controls = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (shown.buffering) Spinner(Modifier.align(Alignment.Center))
        AnimatedVisibility(state.controls, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.7f), 1f to Color.Black.copy(alpha = 0.9f)))
                    .padding(start = 48.dp, end = 48.dp, top = 96.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 720.dp))
                Timeline(player, shown.duration, visible = state.controls, enabled = state.menu == null)
                Buttons(state, player, shown, onFavourite, onSpeed, onMini)
            }
        }
    }
}

@Composable
private fun Timeline(player: Player, duration: Long, visible: Boolean, enabled: Boolean) {
    var position by remember(player) { mutableLongStateOf(player.currentPosition) }
    // Where the keys have moved to; the video only follows once they rest, not at every press.
    var target by remember(player) { mutableStateOf<Long?>(null) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(player, visible) {
        while (visible) {
            position = player.currentPosition
            delay(250)
        }
    }
    LaunchedEffect(target) {
        val to = target ?: return@LaunchedEffect
        delay(400)
        player.seekTo(to)
        position = to
        target = null
    }

    val at = target ?: position
    val label = stringResource(R.string.timeline)
    val time = stringResource(R.string.resume_at, formatTime(at), formatTime(duration))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(at), style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 56.dp))
        Box(
            Modifier
                .weight(1f)
                .height(24.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = time
                }
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { e ->
                    val down = e.type == KeyEventType.KeyDown
                    when (e.key) {
                        Key.DirectionLeft, Key.DirectionRight -> {
                            if (down) {
                                val step = seekStep(e.nativeKeyEvent.repeatCount)
                                target = seekTarget(target ?: player.currentPosition, if (e.key == Key.DirectionLeft) -step else step, duration)
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (down && e.nativeKeyEvent.repeatCount == 0) Playback.toggle(player)
                            true
                        }
                        else -> false
                    }
                }
                // Not while a menu is open: the focus would fall here when the button that opened it goes away.
                .focusable(enabled),
            contentAlignment = Alignment.CenterStart,
        ) {
            val fraction = if (duration > 0) (at.toFloat() / duration).coerceIn(0f, 1f) else 0f
            val thick = if (focused) 8.dp else 4.dp
            Box(Modifier.fillMaxWidth().height(thick).background(Color.White.copy(alpha = 0.3f), CircleShape))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (fraction > 0f) Box(Modifier.weight(fraction).height(thick).background(Accent, CircleShape))
                if (focused) Box(Modifier.size(18.dp).background(OnBackground, CircleShape))
                if (fraction < 1f) Spacer(Modifier.weight(1f - fraction))
            }
        }
        Text(formatTime(duration), style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun Buttons(
    state: PlayerUiState,
    player: Player,
    shown: Shown,
    onFavourite: () -> Unit,
    onSpeed: (Float) -> Unit,
    onMini: () -> Unit,
) {
    val play = remember { FocusRequester() }
    val menuButtons = remember { PlayerMenu.entries.associateWith { FocusRequester() } }
    var lastMenu by remember { mutableStateOf<PlayerMenu?>(null) }
    val decimalSign = remember { DecimalFormatSymbols.getInstance().decimalSeparator }

    // Play has the focus when the controls come up; a closed menu gives it back to its button.
    LaunchedEffect(state.controls, state.menu) {
        if (!state.controls) {
            lastMenu = null
        } else if (state.menu == null) {
            val back = lastMenu
            lastMenu = null
            (back?.let { menuButtons.getValue(it) } ?: play).take()
        } else {
            lastMenu = state.menu
        }
    }

    val texts = shown.tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
    val audios = shown.tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }

    Box(Modifier.fillMaxWidth().height(44.dp)) {
        when (state.menu) {
            PlayerMenu.SPEED -> Choices(stringResource(R.string.speed), SPEEDS.map { s ->
                Choice(speedLabel(s, decimalSign), s == shown.speed) { onSpeed(s) }
            }) { state.menu = null }

            PlayerMenu.SUBTITLES -> {
                val none = shown.textOff || texts.none { it.isSelected }
                Choices(stringResource(R.string.subtitles),
                    listOf(Choice(stringResource(R.string.off), none) { chooseText(player, null) }) +
                        texts.mapIndexed { i, g -> Choice(trackLabel(g, i), !none && g.isSelected) { chooseText(player, g) } },
                ) { state.menu = null }
            }

            PlayerMenu.AUDIO -> Choices(stringResource(R.string.audio), audios.mapIndexed { i, g ->
                Choice(trackLabel(g, i), g.isSelected) { chooseAudio(player, g) }
            }) { state.menu = null }

            null -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ControlButton(painterResource(R.drawable.ic_rewind), stringResource(R.string.rewind)) { Playback.seekBy(player, -SEEK_MS) }
                ControlButton(
                    if (shown.playing) painterResource(R.drawable.ic_pause) else rememberVectorPainter(Icons.Filled.PlayArrow),
                    stringResource(if (shown.playing) R.string.pause else R.string.play),
                    Modifier.focusRequester(play),
                ) { Playback.toggle(player) }
                ControlButton(painterResource(R.drawable.ic_forward), stringResource(R.string.forward)) { Playback.seekBy(player, SEEK_MS) }
                Spacer(Modifier.weight(1f))
                ControlButton(
                    rememberVectorPainter(if (state.favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder),
                    stringResource(R.string.favourite), text = stringResource(R.string.favourite), on = state.favourite, onClick = onFavourite,
                )
                ControlButton(
                    painterResource(R.drawable.ic_repeat), stringResource(R.string.repeat), text = stringResource(R.string.repeat), on = shown.repeat,
                ) { player.repeatMode = if (shown.repeat) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE }
                ControlButton(
                    null, stringResource(R.string.speed), Modifier.focusRequester(menuButtons.getValue(PlayerMenu.SPEED)),
                    text = speedLabel(shown.speed, decimalSign),
                ) { state.menu = PlayerMenu.SPEED }
                if (texts.isNotEmpty()) {
                    ControlButton(painterResource(R.drawable.ic_subtitles), stringResource(R.string.subtitles),
                        Modifier.focusRequester(menuButtons.getValue(PlayerMenu.SUBTITLES))) { state.menu = PlayerMenu.SUBTITLES }
                }
                if (audios.size > 1) {
                    ControlButton(painterResource(R.drawable.ic_audio), stringResource(R.string.audio),
                        Modifier.focusRequester(menuButtons.getValue(PlayerMenu.AUDIO))) { state.menu = PlayerMenu.AUDIO }
                }
                ControlButton(painterResource(R.drawable.ic_mini), stringResource(R.string.mini), onClick = onMini)
            }
        }
    }
}

/** One pill: an icon, a text, or both. [on] is null for a plain button, else whether what it switches is on. */
@Composable
private fun ControlButton(
    icon: Painter?,
    label: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    on: Boolean? = null,
    onClick: () -> Unit,
) {
    val onOff = on?.let { stringResource(if (it) R.string.on else R.string.off) }
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp).semantics {
            contentDescription = label
            // For the speed, the text is the state: "1×".
            (onOff ?: text)?.let { stateDescription = it }
        },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (on == true) Accent.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.12f),
            contentColor = OnBackground,
            focusedContainerColor = OnBackground,
            focusedContentColor = Background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(
            Modifier.fillMaxHeight().widthIn(min = 44.dp).padding(horizontal = if (text == null) 10.dp else 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = if (on == true) Accent else LocalContentColor.current, modifier = Modifier.size(22.dp))
            if (icon != null && text != null) Spacer(Modifier.width(8.dp))
            if (text != null) Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** A menu, in the place of the buttons: what is chosen has the focus, OK chooses and closes. */
@Composable
private fun Choices(title: String, choices: List<Choice>, onDone: () -> Unit) {
    val current = choices.indexOfFirst { it.selected }.coerceAtLeast(0)
    val requester = remember { FocusRequester() }
    // Where the focus starts: it must not move when choosing changes what is selected.
    val first = remember { current }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Muted)
        Spacer(Modifier.width(20.dp))
        // All composed at once, unlike a lazy row: the focus needs the chosen one right away.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            choices.forEachIndexed { i, choice ->
                ControlButton(null, choice.label, if (i == first) Modifier.focusRequester(requester) else Modifier, text = choice.label, on = choice.selected) {
                    choice.pick()
                    onDone()
                }
            }
        }
    }
    LaunchedEffect(Unit) { requester.take() }
}

/** Asks for the focus, again on the next frames while what should get it isn't there yet. */
private suspend fun FocusRequester.take() {
    repeat(10) {
        if (runCatching { requestFocus() }.isSuccess) return
        withFrameNanos { }
    }
}

private fun trackLabel(g: Tracks.Group, index: Int): String {
    val format = g.getTrackFormat(0)
    val language = format.language?.takeIf { it != C.LANGUAGE_UNDETERMINED }
        ?.let { Locale.forLanguageTag(it).displayName }?.replaceFirstChar { it.uppercase() }
    return format.label ?: language ?: "${index + 1}"
}

private fun chooseText(player: Player, g: Tracks.Group?) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, g == null)
        .apply { if (g != null) setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)) }
        .build()
}

private fun chooseAudio(player: Player, g: Tracks.Group) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0))
        .build()
}
