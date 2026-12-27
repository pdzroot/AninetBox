package com.aninetbox.android.ui.player

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.PlayerView
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.domain.model.Episode
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.AccentBrush
import com.aninetbox.android.ui.theme.Muted
import com.aninetbox.android.ui.theme.Violet
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay

private enum class PopoverPage {
    NONE, MAIN, SERVER_ROUTE, SUB_SERVERS, DUB_SERVERS, AUDIO_SUBS, SUBTITLE_STYLE, QUALITY, PREFERENCES
}
private data class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)
private enum class Menu(val title: String) { SPEED("Playback speed"), QUALITY("Quality"), AUDIO("Audio"), SUBTITLES("Subtitles"), SERVER("Server") }

@Composable
fun PlayerScreen(
    contentId: String,
    episodeId: String,
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit = {},
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val view = LocalView.current
    val vm = viewModel { PlayerViewModel(context.applicationContext, container, contentId, episodeId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val myList by container.library.myList.collectAsStateWithLifecycle(initialValue = emptyList())
    val inList = myList.any { it.contentId == contentId }
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }
    var selectedRange by remember { mutableStateOf(0) }
    var gridMode by remember { mutableStateOf(true) }
    val activity = context as? Activity

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            val window = activity?.window
            val insets = window?.let { WindowCompat.getInsetsController(it, view) }
            insets?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(landscape) {
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        if (landscape) {
            insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets?.hide(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            insets?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.pause() }
    LaunchedEffect(controls, state.playing, menu) {
        if (controls && state.playing && menu == null) { delay(4000); controls = false }
    }

    var isHolding2x by remember { mutableStateOf(false) }

    val videoSurface: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            boxModifier
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controls = !controls },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) vm.rewind() else vm.forward()
                        },
                        onLongPress = {
                            isHolding2x = true
                            vm.player.setPlaybackSpeed(2f)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isHolding2x) {
                                isHolding2x = false
                                vm.player.setPlaybackSpeed(state.speed)
                            }
                        },
                    )
                },
        ) {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        player = vm.player
                    }
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            if (isHolding2x) {
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("2x", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            if (state.buffering) Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(Modifier.size(48.dp), color = Color.White, strokeWidth = 3.dp)
                Text(state.statusText, color = Color.White.copy(0.85f), style = MaterialTheme.typography.labelMedium)
            }
            state.error?.let {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(0.85f)), contentAlignment = Alignment.Center) {
                    ErrorState(it, vm::retry)
                }
            }
            AnimatedVisibility(controls || state.error != null, enter = fadeIn(), exit = fadeOut()) {
                PlayerControls(
                    state = state,
                    vm = vm,
                    landscape = landscape,
                    onBack = if (landscape) ({ landscape = false }) else onBack,
                    onRotate = { landscape = !landscape },
                    onMenu = { menu = it },
                )
            }
        }
    }

    if (landscape) {
        videoSurface(Modifier.fillMaxSize())
    } else {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            // Top 16:9 actual video playback surface.
            videoSurface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))

            // Details, action pills, range chips, and 2-column episode grid below player.
            val isMovie = contentId.startsWith("tmdb-movie-") || contentId.startsWith("open-")
            val episodes = state.episodes
            val chunkSize = 50
            val chunks = remember(episodes) { episodes.chunked(chunkSize) }
            val activeChunk = chunks.getOrNull(selectedRange.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))).orEmpty()
            val rows = remember(activeChunk) { activeChunk.chunked(2) }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Title & rating/year/season metadata.
                item {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            state.title.ifBlank { "Loading..." },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            state.rating?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Star, null, tint = Color(0xFFFFC857), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(r, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            state.year?.let { y ->
                                Text("$y", color = Muted, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(
                                "S${state.seasonNumber} E${state.episodeNumber}",
                                color = Muted,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Icon-only Previous / Play-Pause / Next on LEFT + Skip Intro (+85s) on RIGHT (episodic content only).
                if (!isMovie) item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left: Icon-only Previous / Play-Pause / Next.
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F2233))
                                .clickable(enabled = state.hasPrevious) { vm.previous() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                "Previous",
                                tint = if (state.hasPrevious) Color.White else Color.White.copy(0.3f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(AccentBrush)
                                .clickable { vm.togglePlay() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (state.playing) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F2233))
                                .clickable(enabled = state.hasNext) { vm.next() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                "Next",
                                tint = if (state.hasNext) Color.White else Color.White.copy(0.3f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        // Right: Skip Intro (+85s) button.
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF1F2233))
                                .clickable { vm.skipIntro() }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.FastForward, "Skip Intro", tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Skip", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // Horizontal scrollable action pills row.
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            ActionPill(
                                text = if (inList) "In My List" else "My List",
                                icon = if (inList) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkBorder,
                            ) { vm.toggleList() }
                        }
                        item {
                            ActionPill(text = "Download", icon = Icons.Rounded.Download) {
                                showDownloadDialog = true
                            }
                        }
                        item {
                            ActionPill(text = "Share", icon = Icons.Rounded.Share) {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Watching ${state.title} (${state.label}) on AninetBox!")
                                }
                                context.startActivity(Intent.createChooser(send, "Share"))
                            }
                        }
                        item {
                            ActionPill(text = "View Downloads", icon = Icons.Rounded.DownloadDone) {
                                onOpenDownloads()
                            }
                        }
                    }
                }

                // Movie Player: clean "Servers :" pill row matching reference screenshot (no extra warning text or fake comments).
                if (isMovie && state.servers.isNotEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                Text("Servers :", color = Color.White, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            }
                            items(state.servers.size) { index ->
                                val active = (state.manualServer ?: 0) == index
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (active) Color.White else Color(0xFF1F2233))
                                        .clickable { vm.selectServer(index) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        state.servers[index],
                                        color = if (active) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                    }
                }

                // Real Audio Language selector row below action pills (only for AninetBox API anime).
                if (contentId.startsWith("al-")) {
                    item {
                        val languages = listOf(
                            "ja" to "Sub (JA)",
                            "en" to "Dub (EN)",
                            "hi" to "Hindi",
                            "ta" to "Tamil",
                            "te" to "Telugu",
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                Text("Audio:", color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                            items(languages, key = { it.first }) { (code, label) ->
                                val selected = state.selectedAudio == code
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Violet else Color(0xFF1D1F2E))
                                        .clickable { vm.selectAudio(code) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        label,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }

                // Range chips (e.g. 1-50, 51-63) when anime has more than 50 episodes.
                if (chunks.size > 1) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(chunks.size) { index ->
                                val start = index * chunkSize + 1
                                val end = (start + chunks[index].size - 1)
                                val selected = index == selectedRange
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color(0xFF1D1F2E))
                                        .clickable { selectedRange = index }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        "$start–$end",
                                        color = if (selected) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Episodes count header with working Grid / List toggle (hidden for single movies).
                if (!isMovie && episodes.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Episodes (${episodes.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { gridMode = !gridMode }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (gridMode) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                    if (gridMode) "Switch to list" else "Switch to grid",
                                    tint = Color.White.copy(0.85f),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    if (gridMode) {
                        // 2-column thumbnail grid.
                        items(rows) { pair ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { ep ->
                                    EpisodeGridTile(
                                        episode = ep,
                                        isCurrent = ep.id == state.currentEpisodeId,
                                        modifier = Modifier.weight(1f),
                                        onClick = { vm.playEpisode(ep.id) },
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        // Compact numbered EP grid (4 columns) — clean EP boxes.
                        val epChunks = activeChunk.chunked(4)
                        items(epChunks) { group ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                group.forEach { ep ->
                                    val isCurrent = ep.id == state.currentEpisodeId
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isCurrent) Violet else Color(0xFF1F2233))
                                            .then(if (isCurrent) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier)
                                            .clickable { vm.playEpisode(ep.id) }
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "EP ${ep.number}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                                repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDownloadDialog) {
        var dlAudio by remember { mutableStateOf(state.selectedAudio) }
        var dlQuality by remember { mutableStateOf(720) }
        val audioOpts = listOf("ja" to "Sub (JA)", "en" to "Dub (EN)", "hi" to "Hindi", "ta" to "Tamil", "te" to "Telugu")
        val qualityOpts = listOf(
            360 to "360p · ~90 MB",
            480 to "480p · ~160 MB",
            720 to "720p · ~280 MB",
            1080 to "1080p · ~520 MB",
        )
        AlertDialog(
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("Download Episode ${state.episodeNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Audio Language", style = MaterialTheme.typography.labelLarge, color = Muted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(audioOpts, key = { it.first }) { (code, label) ->
                            val selected = dlAudio == code
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Violet else Color(0xFF23263A))
                                    .clickable { dlAudio = code }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Text("Quality & Estimated Size", style = MaterialTheme.typography.labelLarge, color = Muted)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        qualityOpts.forEach { (q, label) ->
                            val selected = dlQuality == q
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Violet.copy(alpha = 0.25f) else Color(0xFF1F2233))
                                    .clickable { dlQuality = q }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, Modifier.weight(1f), color = Color.White)
                                if (selected) Icon(Icons.Rounded.Check, null, tint = Violet, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadDialog = false
                    vm.downloadCurrent(context)
                }) { Text("Download Now") }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadDialog = false }) { Text("Cancel") }
            },
        )
    }

    menu?.let { current ->
        val choices = when (current) {
            Menu.SPEED -> listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { s -> Choice("${s}x", s == state.speed) { vm.setSpeed(s) } }
            Menu.QUALITY -> listOf(Choice("Auto", false) { vm.autoQuality() }) +
                state.video.sortedByDescending { it.height }.map { t -> Choice(t.label, t.selected) { vm.selectTrack(t) } }
            Menu.AUDIO -> state.audio.map { t -> Choice(t.label, t.selected) { vm.selectTrack(t) } }
            Menu.SUBTITLES -> listOf(Choice("Off", state.text.none { it.selected }) { vm.subtitlesOff() }) +
                state.text.map { t -> Choice(t.label, t.selected) { vm.selectTrack(t) } }
            Menu.SERVER -> listOf(Choice("Auto Select", state.manualServer == null) { vm.selectServer(null) }) +
                state.servers.mapIndexed { i, name -> Choice(name, state.manualServer == i) { vm.selectServer(i) } }
        }
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(current.title) },
            text = {
                LazyColumn {
                    items(choices) { choice ->
                        Row(
                            Modifier.fillMaxWidth().clickable { choice.pick(); menu = null }.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(choice.label, Modifier.weight(1f))
                            if (choice.selected) Icon(Icons.Rounded.Check, null, tint = Violet)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ActionPill(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color(0xFF1F2233))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun EpisodeGridTile(episode: Episode, isCurrent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(shape)
            .then(if (isCurrent) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        Artwork(episode.thumbnail, "EP ${episode.number}", Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(0.25f), 1f to Color.Black.copy(0.82f)),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(
                "Episode : ${episode.number}",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                episode.title,
                color = Color.White.copy(0.75f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlayerControls(
    state: PlayerUiState, vm: PlayerViewModel, landscape: Boolean,
    onBack: () -> Unit, onRotate: () -> Unit, onMenu: (Menu) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var scrub by remember { mutableStateOf<Float?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    val paddingModifier = if (landscape) Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp) else Modifier.padding(horizontal = 10.dp, vertical = 8.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(if (state.error == null) Color.Black.copy(0.28f) else Color.Transparent)
            .then(paddingModifier),
    ) {
        // Subtle top-left back button for navigation.
        Control(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = { showSettings = false; onBack() })

        // Center translucent glass Prev · Play/Pause · Next controls matching reference screenshot.
        if (state.error == null && !state.buffering) {
            Row(
                Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (landscape) 24.dp else 16.dp),
            ) {
                Box(
                    Modifier
                        .size(if (landscape) 46.dp else 40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable(enabled = state.hasPrevious) { vm.previous() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        "Previous",
                        tint = if (state.hasPrevious) Color.White else Color.White.copy(0.3f),
                        modifier = Modifier.size(if (landscape) 26.dp else 22.dp),
                    )
                }
                Box(
                    Modifier
                        .size(if (landscape) 64.dp else 54.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Play or pause",
                        tint = Color.White,
                        modifier = Modifier.size(if (landscape) 34.dp else 28.dp),
                    )
                }
                Box(
                    Modifier
                        .size(if (landscape) 46.dp else 40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable(enabled = state.hasNext) { vm.next() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        "Next",
                        tint = if (state.hasNext) Color.White else Color.White.copy(0.3f),
                        modifier = Modifier.size(if (landscape) 26.dp else 22.dp),
                    )
                }
            }
        }

        // Settings Popover Menu matching reference screenshot.
        if (showSettings) {
            val activeServerName = state.servers.getOrNull(state.manualServer ?: 0) ?: "Auto"
            val subStatus = if (state.text.any { it.selected }) "On" else "Off"
            val realAudioLabel = state.audio.firstOrNull { it.selected }?.label
                ?: when (state.selectedAudio) {
                    "hi" -> "Hindi"
                    "en" -> "English"
                    "ta" -> "Tamil"
                    "te" -> "Telugu"
                    else -> "Japanese"
                }
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 58.dp)
                    .width(if (landscape) 300.dp else 260.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E0F18).copy(alpha = 0.94f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp),
            ) {
                SettingsMenuRow(Icons.Rounded.Dns, "Server Route", activeServerName) {
                    showSettings = false; onMenu(Menu.SERVER)
                }
                SettingsMenuRow(Icons.Rounded.Headset, "Audio & Subtitles", "$realAudioLabel · $subStatus") {
                    showSettings = false; onMenu(Menu.AUDIO)
                }
                SettingsMenuRow(Icons.Rounded.HighQuality, "Quality", "Auto") {
                    showSettings = false; onMenu(Menu.QUALITY)
                }
                SettingsMenuRow(Icons.Rounded.Tune, "Preferences", "${state.speed}x") {
                    showSettings = false; onMenu(Menu.SPEED)
                }
            }
        }

        // Bottom timeline + two floating glass pills matching reference screenshot.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            val duration = state.duration.coerceAtLeast(1)
            val progress = scrub ?: (state.position.toFloat() / duration).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxWidth().height(22.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)),
                )
                Box(
                    Modifier.fillMaxWidth(progress).height(3.dp).clip(CircleShape).background(Color.White),
                )
                Slider(
                    value = progress,
                    onValueChange = { scrub = it },
                    onValueChangeFinished = { scrub?.let { vm.seekTo((it * duration).toLong()) }; scrub = null },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left floating glass pill: Play · -10s · +10s · Volume · 0:00 / 0:00
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Control(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause") { vm.togglePlay() }
                    Control(Icons.Rounded.Replay10, "Back 10s") { vm.rewind() }
                    Control(Icons.Rounded.Forward10, "Forward 10s") { vm.forward() }
                    Control(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, "Mute") {
                        muted = !muted
                        vm.player.volume = if (muted) 0f else 1f
                    }
                    Text(
                        "${formatTime(scrub?.let { (it * duration).toLong() } ?: state.position)} / ${formatTime(state.duration)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
                // Right floating glass pill: PiP · CC · Settings · Fullscreen
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && activity != null) {
                        Control(Icons.Rounded.PictureInPictureAlt, "PiP") {
                            runCatching {
                                val params = android.app.PictureInPictureParams.Builder()
                                    .setAspectRatio(android.util.Rational(16, 9))
                                    .build()
                                activity.enterPictureInPictureMode(params)
                            }
                        }
                    }
                    Control(Icons.Rounded.ClosedCaption, "Subtitles") { showSettings = false; onMenu(Menu.SUBTITLES) }
                    Control(Icons.Rounded.Settings, "Settings") { showSettings = !showSettings }
                    Control(if (landscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Fullscreen") {
                        showSettings = false; onRotate()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
        Text(value, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun Control(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(icon, description, tint = if (enabled) Color.White else Color.White.copy(0.3f), modifier = Modifier.size(22.dp))
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
