// Home: a rail of filters and channels on the left, the focused video on top,
// one row per channel below. Focusing a channel in the rail scrolls to its row,
// OK on it opens that channel alone. A video left while it plays goes on in a
// small window in the corner.
package com.costardrouge.metubetv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Accent = Color(0xFFFF4E45)
val Background = Color(0xFF0F0F10)
val OnBackground = Color(0xFFEDEDED)
val Muted = Color(0xFFA0A0A6)
private val Placeholder = Color(0xFF26262A)
private val RailBackground = Color(0xF5161619)
private val CardShape = RoundedCornerShape(10.dp)
private val AvatarColors = listOf(
    Color(0xFFE5484D), Color(0xFFF76B15), Color(0xFFFFB224), Color(0xFF46A758),
    Color(0xFF12A594), Color(0xFF0090FF), Color(0xFF6E56CF), Color(0xFFD6409F),
)

private val RailCollapsed = 72.dp
private val RailExpanded = 290.dp
private val HeroHeight = 212.dp
private val CardWidth = 196.dp

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp),
            colors = SurfaceDefaults.colors(containerColor = Background, contentColor = OnBackground),
        ) { content() }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { HomeScreen() } }
    }

    // Play and pause on the remote reach the small window wherever the focus is.
    // (Lint takes Activity's public method for androidx's restricted override of it.)
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        (Playback.mini && Playback.mediaKey(event)) || super.dispatchKeyEvent(event)
}

private val fullLine: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

/** One row of Home: Resume, Downloading, or a channel. */
data class Shelf(val key: String, val title: String, val items: List<Download>)

/** Where focus was in the content, so coming back from the rail lands there (or on the row just jumped to). */
private class FocusMemory {
    var lastRow: String? = null
    var jumpRow: String? = null
}

/** Keeps the focused row near the top, under the hero, instead of scrolling as little as possible. */
@OptIn(ExperimentalFoundationApi::class)
private class PivotSpec(private val lead: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - lead
}

private fun countLabel(context: Context, n: Int) = context.resources.getQuantityString(R.plurals.videos, n, n)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(SettingsStore.load(context)) }
    var downloads by remember { mutableStateOf<List<Download>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<Download?>(null) }
    var progress by remember { mutableStateOf(Positions.all(context)) }
    var names by remember { mutableStateOf(Channels.load(context)) }
    var sort by remember { mutableStateOf(UiPrefs.sort(context)) }
    var filter by remember { mutableStateOf<Filter>(Filter.All) }
    var focused by remember { mutableStateOf<Download?>(null) }
    var railFocused by remember { mutableStateOf(false) }
    var contentFocused by remember { mutableStateOf(false) }
    var miniFocused by remember { mutableStateOf(false) }
    var favourites by remember { mutableStateOf(Favourites.all(context)) }
    val mini = Playback.mini

    // Read /history while the screen is in front: every 2 s while something
    // downloads, every 10 s otherwise. Progress is re-read on each return.
    LaunchedEffect(lifecycleOwner, refresh) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            settings = SettingsStore.load(context)
            progress = Positions.all(context)
            favourites = Favourites.all(context)
            while (settings.configured) {
                try {
                    downloads = MeTubeClient(settings).history()
                    error = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = describeError(context, e)
                }
                delay(if (downloads.orEmpty().any { it.state == State.ACTIVE }) 2_000 else 10_000)
            }
        }
    }

    // Channel names of new videos, 8 at a time; the rest come from the cache.
    val ids = remember(downloads) { downloads.orEmpty().mapNotNull { it.videoId }.distinct() }
    LaunchedEffect(ids) {
        for (chunk in ids.filter { it !in names }.chunked(8)) {
            val found = withContext(Dispatchers.IO) {
                chunk.map { id -> async { id to Channels.fetch(id) } }.awaitAll()
                    .mapNotNull { (id, name) -> name?.let { id to it } }.toMap()
                    .also { Channels.save(context, it) }
            }
            names = names + found
        }
    }

    val all = downloads.orEmpty()
    val other = stringResource(R.string.other_channel)
    val resumeTitle = stringResource(R.string.nav_resume)
    val activeTitle = stringResource(R.string.section_downloading)
    val channels = remember(all, names, sort, other) { groupByChannel(all, names, other, sort) }
    val active = remember(all) { activeList(all) }
    val resume = remember(all, progress) { resumeList(all, progress) }
    val unwatched = remember(all, progress) { unwatchedList(all, progress) }
    val liked = remember(all, favourites) { favouriteList(all, favourites) }
    val ready = remember(all) { all.count { it.state == State.DONE } }
    val favouritesTitle = stringResource(R.string.nav_favourites)
    val shelves = remember(channels, active, resume, liked, resumeTitle, activeTitle, favouritesTitle) {
        buildList {
            if (resume.isNotEmpty()) add(Shelf("resume", resumeTitle, resume))
            if (liked.isNotEmpty()) add(Shelf("favourites", favouritesTitle, liked))
            if (active.isNotEmpty()) add(Shelf("active", activeTitle, active))
            channels.forEach { add(Shelf("c:${it.name}", it.name, it.items)) }
        }
    }

    val navTitles = mapOf(
        Filter.All to stringResource(R.string.nav_all),
        Filter.Resume to resumeTitle,
        Filter.Active to activeTitle,
        Filter.Unwatched to stringResource(R.string.nav_unwatched),
        Filter.Favourites to favouritesTitle,
    )
    val counts = mapOf(Filter.All to ready, Filter.Resume to resume.size, Filter.Active to active.size, Filter.Unwatched to unwatched.size, Filter.Favourites to liked.size)
    val gridItems = when (val f = filter) {
        Filter.All -> emptyList()
        Filter.Resume -> resume
        Filter.Active -> active
        Filter.Unwatched -> unwatched
        Filter.Favourites -> liked
        is Filter.ByChannel -> channels.firstOrNull { it.name == f.name }?.items.orEmpty()
    }
    val gridTitle = (filter as? Filter.ByChannel)?.name ?: navTitles[filter].orEmpty()

    val memory = remember { FocusMemory() }
    val rowRequesters = remember { HashMap<String, FocusRequester>() }
    fun rowRequester(key: String) = rowRequesters.getOrPut(key) { FocusRequester() }
    val gridRequester = remember { FocusRequester() }
    val navRequesters = remember { listOf(Filter.All, Filter.Resume, Filter.Active, Filter.Unwatched, Filter.Favourites).associateWith { FocusRequester() } }
    val settingsRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    fun enterContent(): Boolean = runCatching {
        if (filter == Filter.All) {
            val key = memory.jumpRow
                ?: memory.lastRow?.takeIf { k -> shelves.any { it.key == k } }
                ?: shelves.firstOrNull()?.key
                ?: return false
            rowRequester(key).requestFocus()
        } else {
            gridRequester.requestFocus()
        }
    }.isSuccess

    fun choose(f: Filter) {
        filter = f
        focused = null
        memory.jumpRow = null
        scope.launch {
            delay(80)
            enterContent()
        }
    }

    var focusedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(shelves.isNotEmpty(), settings.configured) {
        delay(100)
        if (!settings.configured) runCatching { settingsRequester.requestFocus() }
        else if (!focusedOnce && shelves.isNotEmpty()) focusedOnce = enterContent()
    }

    // The small window is gone (closed, or its video ended): what it saved, and the focus if it had it.
    val miniRequester = remember { FocusRequester() }
    LaunchedEffect(mini) {
        if (mini) return@LaunchedEffect
        progress = Positions.all(context)
        miniFocused = false
        delay(50)
        if (focusedOnce && !contentFocused && !railFocused) enterContent()
    }

    // Back: to the small window if there is one, and a second time closes it. Without it:
    // from a list to the rows, from the rows to the rail, from the rail out.
    BackHandler(enabled = mini || filter != Filter.All || !railFocused) {
        when {
            mini && miniFocused -> {
                enterContent()
                Playback.close()
            }
            mini -> runCatching { miniRequester.requestFocus() }
            filter != Filter.All -> choose(Filter.All)
            else -> runCatching { navRequesters.getValue(Filter.All).requestFocus() }
        }
    }

    val open: (Download) -> Unit = { d ->
        when (d.state) {
            State.DONE -> context.startActivity(PlayerActivity.intent(context, settings, d))
            else -> Toast.makeText(context, describeDownload(context, d), Toast.LENGTH_LONG).show()
        }
    }
    val askDelete: (Download) -> Unit = { d -> if (d.state == State.DONE || d.state == State.ERROR) toDelete = d }

    val density = LocalDensity.current
    val defaultSpec = LocalBringIntoViewSpec.current
    val pivot = remember(density) { PivotSpec(with(density) { 44.dp.toPx() }) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = RailCollapsed).onFocusChanged { contentFocused = it.hasFocus }) {
            val hero = focused ?: if (filter == Filter.All) shelves.firstOrNull()?.items?.firstOrNull() else gridItems.firstOrNull()
            Hero(
                d = hero,
                channel = hero?.let { channelName(it, names, other) },
                progress = hero?.let { progress[it.key] },
                message = when {
                    !settings.configured -> stringResource(R.string.not_configured)
                    downloads?.isEmpty() == true -> stringResource(R.string.empty)
                    else -> null
                },
                error = error,
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides pivot) {
                if (filter == Filter.All) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(shelves, key = { it.key }) { shelf ->
                            SafelyPinned {
                                ShelfRow(
                                    shelf, rowRequester(shelf.key), progress, favourites.keys, defaultSpec,
                                    onFocus = { d ->
                                        focused = d
                                        memory.lastRow = shelf.key
                                        memory.jumpRow = null
                                    },
                                    onClick = open,
                                    onLongClick = askDelete,
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxSize().focusRequester(gridRequester).focusRestorer(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 160.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        item(span = fullLine) { ShelfTitle(gridTitle, gridItems.size) }
                        if (gridItems.isEmpty()) {
                            item(span = fullLine) { Text(stringResource(R.string.empty_filter), color = Muted) }
                        }
                        items(gridItems.size, key = { gridItems[it].key }) { i ->
                            SafelyPinned {
                                VideoCard(gridItems[i], progress[gridItems[i].key], gridItems[i].key in favourites, Modifier, onFocus = { focused = it }, onClick = open, onLongClick = askDelete)
                            }
                        }
                    }
                }
            }
        }

        Rail(
            expanded = railFocused,
            onFocusChange = { railFocused = it },
            filter = filter,
            navTitles = navTitles,
            counts = counts,
            navRequesters = navRequesters,
            settingsRequester = settingsRequester,
            channels = channels,
            sort = sort,
            onChoose = ::choose,
            onChannelFocus = { ch ->
                if (filter == Filter.All) {
                    val key = "c:${ch.name}"
                    val index = shelves.indexOfFirst { it.key == key }
                    if (index >= 0) {
                        memory.jumpRow = key
                        focused = ch.items.firstOrNull()
                        scope.launch { listState.animateScrollToItem(index) }
                    }
                }
            },
            onSort = {
                sort = sort.next()
                UiPrefs.setSort(context, sort)
            },
            onSettings = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
            onRight = ::enterContent,
        )

        if (mini) {
            MiniPlayer(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .focusRequester(miniRequester)
                    // Any way out leads back to the videos, never to a card that happens to be near.
                    .onPreviewKeyEvent {
                        val away = it.key == Key.DirectionLeft || it.key == Key.DirectionUp
                        val stuck = it.key == Key.DirectionRight || it.key == Key.DirectionDown
                        if (away && it.type == KeyEventType.KeyDown) enterContent()
                        away || stuck
                    },
                onFocusChange = { miniFocused = it },
                onOpen = {
                    Playback.current?.let {
                        // The window goes with its focus, which would fall on the rail and open it on the way back.
                        enterContent()
                        context.startActivity(it.intent)
                    }
                },
            )
        }
    }

    toDelete?.let { d ->
        ConfirmDelete(
            d,
            onDismiss = { toDelete = null },
            onConfirm = {
                toDelete = null
                focused = null
                if (Playback.current?.key == d.key) Playback.close(save = false)
                scope.launch {
                    val text = try {
                        val gone = MeTubeClient(settings).deleteAndCheck(d.key)
                        Positions.forget(context, d.key)
                        progress = Positions.all(context)
                        Favourites.set(context, d.key, false)
                        favourites = Favourites.all(context)
                        resources.getString(if (gone == false) R.string.deleted_kept else R.string.deleted)
                    } catch (e: Exception) {
                        resources.getString(R.string.delete_failed, describeError(context, e))
                    }
                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                    refresh++
                }
            },
        )
    }
}

@Composable
private fun ShelfTitle(title: String, count: Int) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 520.dp))
        Text("  " + countLabel(context, count), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ShelfRow(
    shelf: Shelf,
    requester: FocusRequester,
    progress: Map<String, Progress>,
    favourites: Set<String>,
    rowSpec: BringIntoViewSpec,
    onFocus: (Download) -> Unit,
    onClick: (Download) -> Unit,
    onLongClick: (Download) -> Unit,
) {
    Column {
        Box(Modifier.padding(start = 24.dp)) { ShelfTitle(shelf.title, shelf.items.size) }
        // The rows scroll sideways the platform's way; only the column pivots.
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) {
            LazyRow(
                modifier = Modifier.focusRequester(requester).focusRestorer(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(shelf.items, key = { it.key }) { d ->
                    SafelyPinned { VideoCard(d, progress[d.key], d.key in favourites, Modifier.width(CardWidth), onFocus, onClick, onLongClick) }
                }
            }
        }
    }
}

@Composable
fun VideoCard(
    d: Download,
    progress: Progress?,
    favourite: Boolean,
    modifier: Modifier,
    onFocus: (Download) -> Unit,
    onClick: (Download) -> Unit,
    onLongClick: (Download) -> Unit,
) {
    val context = LocalContext.current
    Column(modifier) {
        Card(
            onClick = { onClick(d) },
            onLongClick = { onLongClick(d) },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).onFocusChanged { if (it.hasFocus) onFocus(d) },
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(2.dp, OnBackground), shape = CardShape)),
            colors = CardDefaults.colors(containerColor = Placeholder),
        ) {
            Box(Modifier.fillMaxSize()) {
                val thumb = d.smallThumbnailUrl
                if (thumb != null) {
                    // Decoded at the card's size, no crossfade: cheap to scroll.
                    val request = remember(thumb) {
                        ImageRequest.Builder(context).data(thumb).size(320, 180).crossfade(false).build()
                    }
                    AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Text(if (d.isAudio) "♪" else hostOf(d.key) ?: "▶", style = MaterialTheme.typography.titleMedium, color = Muted,
                        modifier = Modifier.align(Alignment.Center))
                }
                when (d.state) {
                    State.ACTIVE, State.PENDING -> {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                        Text(d.percent?.let { stringResource(R.string.progress_percent, it.toInt()) } ?: "…",
                            style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Center))
                        d.percent?.let { p -> Bar((p / 100).toFloat(), Modifier.align(Alignment.BottomStart)) }
                    }
                    State.ERROR -> {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
                        Text("!", style = MaterialTheme.typography.displaySmall, color = Accent, modifier = Modifier.align(Alignment.Center))
                    }
                    State.DONE -> when {
                        progress?.watched == true -> Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(2.dp),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OnBackground, modifier = Modifier.size(18.dp))
                        }
                        progress?.resumable == true && progress.duration > 0 ->
                            Bar(progress.fraction, Modifier.align(Alignment.BottomStart))
                    }
                }
                if (favourite) {
                    Box(Modifier.align(Alignment.TopStart).padding(6.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(4.dp)) {
                        Icon(Icons.Filled.Favorite, contentDescription = stringResource(R.string.favourite), tint = Accent, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        Text(d.title, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp))
    }
}

/** A thin progress bar over a dimmed track. */
@Composable
private fun Bar(fraction: Float, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.3f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Accent))
    }
}

/** The focused video, large: channel, title, when it came, what it is, where it stopped. */
@Composable
private fun Hero(d: Download?, channel: String?, progress: Progress?, message: String?, error: String?) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(HeroHeight)) {
        if (d != null) HeroImage(d, Modifier.align(Alignment.TopEnd))
        Column(
            Modifier.padding(start = 24.dp, top = 28.dp, end = 24.dp).widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (d == null) {
                Text("MeTube", style = MaterialTheme.typography.headlineMedium)
                message?.let { Text(it, color = Muted) }
            } else {
                channel?.let {
                    Text(it.uppercase(), style = MaterialTheme.typography.labelLarge, color = Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(d.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val added = if (d.state == State.DONE && d.timestamp > 0) {
                    val ms = (d.timestamp / 1_000_000).toLong()
                    stringResource(R.string.added, DateUtils.getRelativeTimeSpanString(ms, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                } else null
                Text(listOfNotNull(added, describeDownload(context, d).takeIf { it.isNotEmpty() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (d.state == State.DONE && progress != null) {
                    when {
                        progress.resumable && progress.duration > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(140.dp)) { Bar(progress.fraction, Modifier) }
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.resume_at, formatTime(progress.position), formatTime(progress.duration)),
                                style = MaterialTheme.typography.bodySmall, color = OnBackground)
                        }
                        progress.watched -> Text(stringResource(R.string.watched), style = MaterialTheme.typography.bodySmall, color = OnBackground)
                    }
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Accent, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun HeroImage(d: Download, modifier: Modifier) {
    val context = LocalContext.current
    // Waits for the focus to rest before loading: no large decode for every card skimmed past.
    var shown by remember { mutableStateOf(d) }
    LaunchedEffect(d.key) {
        delay(180)
        shown = d
    }
    Box(modifier.fillMaxHeight().aspectRatio(16f / 9f)) {
        val large = shown.largeThumbnailUrl
        if (large != null) {
            var fallback by remember(shown.key) { mutableStateOf(false) }
            val url = if (fallback) shown.thumbnailUrl else large
            val request = remember(url) { ImageRequest.Builder(context).data(url).size(800, 450).crossfade(200).build() }
            AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), onError = { fallback = true })
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Background, 0.55f to Background.copy(alpha = 0f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Background)))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Rail(
    expanded: Boolean,
    onFocusChange: (Boolean) -> Unit,
    filter: Filter,
    navTitles: Map<Filter, String>,
    counts: Map<Filter, Int>,
    navRequesters: Map<Filter, FocusRequester>,
    settingsRequester: FocusRequester,
    channels: List<Channel>,
    sort: ChannelSort,
    onChoose: (Filter) -> Unit,
    onChannelFocus: (Channel) -> Unit,
    onSort: () -> Unit,
    onSettings: () -> Unit,
    onRight: () -> Boolean,
) {
    val width by animateDpAsState(if (expanded) RailExpanded else RailCollapsed, label = "rail")
    val icons = mapOf(
        Filter.All to Icons.Filled.Home,
        Filter.Resume to Icons.Filled.PlayArrow,
        Filter.Active to Icons.Filled.Refresh,
        Filter.Unwatched to Icons.Filled.Star,
        Filter.Favourites to Icons.Filled.Favorite,
    )
    Column(
        Modifier
            .fillMaxHeight()
            .width(width)
            .background(if (expanded) RailBackground else Background)
            .onFocusChanged { onFocusChange(it.hasFocus) }
            // Entering the rail always lands on the list being shown (Tout for a channel).
            .focusProperties { enter = { navRequesters[filter] ?: navRequesters.getValue(Filter.All) } }
            .focusGroup()
            .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && it.key == Key.DirectionRight && onRight() }
            .padding(vertical = 20.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.height(40.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).background(Accent, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            if (expanded) {
                Spacer(Modifier.width(12.dp))
                Text("MeTube", style = MaterialTheme.typography.titleMedium)
            }
        }
        for ((f, requester) in navRequesters) {
            // No favourites, no line for them: the channels need the room.
            if (f == Filter.Favourites && filter != f && (counts[f] ?: 0) == 0) continue
            RailItem(
                icon = { RailIcon(icons.getValue(f)) },
                label = navTitles[f].orEmpty(),
                trailing = counts[f]?.takeIf { it > 0 }?.toString(),
                selected = filter == f,
                expanded = expanded,
                onClick = { onChoose(f) },
                modifier = Modifier.focusRequester(requester),
            )
        }
        Spacer(Modifier.height(8.dp))
        val sortLabel = stringResource(
            when (sort) {
                ChannelSort.RECENT -> R.string.sort_recent
                ChannelSort.NAME -> R.string.sort_name
                ChannelSort.COUNT -> R.string.sort_count
            },
        )
        RailItem(
            icon = { RailIcon(Icons.AutoMirrored.Filled.List) },
            label = stringResource(R.string.channels),
            trailing = sortLabel,
            selected = false,
            expanded = expanded,
            onClick = onSort,
        )
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(channels, key = { it.name }) { ch ->
                RailItem(
                    icon = { Avatar(ch.name) },
                    label = ch.name,
                    trailing = ch.items.size.toString(),
                    selected = filter == Filter.ByChannel(ch.name),
                    expanded = expanded,
                    onClick = { onChoose(Filter.ByChannel(ch.name)) },
                    onFocused = { onChannelFocus(ch) },
                )
            }
        }
        RailItem(
            icon = { RailIcon(Icons.Filled.Settings) },
            label = stringResource(R.string.settings),
            trailing = null,
            selected = false,
            expanded = expanded,
            onClick = onSettings,
            modifier = Modifier.focusRequester(settingsRequester),
        )
    }
}

@Composable
private fun RailIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
}

@Composable
private fun Avatar(name: String) {
    val color = AvatarColors[(name.hashCode() and 0x7fffffff) % AvatarColors.size]
    Box(Modifier.size(24.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?", style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
private fun RailItem(
    icon: @Composable () -> Unit,
    label: String,
    trailing: String?,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(44.dp).onFocusChanged { if (it.hasFocus) onFocused() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent,
            contentColor = if (selected) OnBackground else Muted,
            focusedContainerColor = OnBackground,
            focusedContentColor = Background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
            if (expanded) {
                Spacer(Modifier.width(14.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                trailing?.let {
                    Spacer(Modifier.width(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun ConfirmDelete(d: Download, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val cancel = remember { FocusRequester() }
    val gate = remember { HeldKeyGate() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            // OK is still held when this opens: its release must not press Cancel.
            modifier = Modifier.onPreviewKeyEvent {
                (it.key == Key.DirectionCenter || it.key == Key.Enter || it.key == Key.NumPadEnter) &&
                    gate.blocks(it.type == KeyEventType.KeyDown, it.nativeKeyEvent.repeatCount)
            },
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = Color(0xFF1F1F23), contentColor = OnBackground),
        ) {
            Column(Modifier.padding(28.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.delete_title), style = MaterialTheme.typography.headlineSmall)
                Text(d.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(describeDownload(context, d), color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                    // Cancel has the focus: OK never deletes by accident.
                    Button(onClick = onDismiss, modifier = Modifier.focusRequester(cancel)) { Text(stringResource(R.string.cancel)) }
                    OutlinedButton(onClick = onConfirm) { Text(stringResource(R.string.delete_confirm)) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(50)
        runCatching { cancel.requestFocus() }
    }
}
