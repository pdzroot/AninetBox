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
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
            // Top 16:9 actual video playback surface.
            videoSurface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))

            // Details, action pills, Servers, Audio, Seasons, and 2-column episode grid below player.
            val isMovie = contentId.startsWith("tmdb-movie-") || contentId.startsWith("open-")
            val episodes = state.episodes
            val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
            var activeSeason by remember(seasons) { mutableStateOf(state.seasonNumber.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1) }
            val seasonEpisodes = remember(episodes, activeSeason) {
                if (seasons.size > 1) episodes.filter { it.season == activeSeason } else episodes
            }
            val activeChunk = seasonEpisodes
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
                                if (isMovie) "Movie" else "S${state.seasonNumber} E${state.episodeNumber}",
                                color = Muted,
                                style = MaterialTheme.typography.labelLarge,
                            )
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

                // Servers row above Audio: Auto + real API servers.
                if (state.servers.isNotEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                Text("Servers:", color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                            item {
                                val autoSelected = state.manualServer == null
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (autoSelected) Color.White else Color(0xFF1F2233))
                                        .clickable { vm.selectServer(null) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        "Auto",
                                        color = if (autoSelected) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            items(state.servers.size) { index ->
                                val active = state.manualServer == index
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (active) Color.White else Color(0xFF1F2233))
                                        .clickable { vm.selectServer(index) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        state.servers[index],
                                        color = if (active) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                }

                // Real Audio Language selector row synced with ExoPlayer's actual active audio track.
                if (contentId.startsWith("al-") || contentId.startsWith("tmdb-tv-") || contentId.startsWith("tmdb-movie-")) {
                    item {
                        val languages = listOf(
                            "ja" to "Sub (JA)",
                            "en" to "Dub (EN)",
                            "hi" to "Hindi",
                            "ta" to "Tamil",
                            "te" to "Telugu",
                        )
                        val realTrackLabel = state.audio.firstOrNull { it.selected }?.label.orEmpty()
                        val effectiveCode = when {
                            realTrackLabel.contains("hindi", ignoreCase = true) -> "hi"
                            realTrackLabel.contains("english", ignoreCase = true) -> "en"
                            realTrackLabel.contains("tamil", ignoreCase = true) -> "ta"
                            realTrackLabel.contains("telugu", ignoreCase = true) -> "te"
                            realTrackLabel.contains("japanese", ignoreCase = true) -> "ja"
                            else -> state.selectedAudio
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                Text("Audio:", color = Muted, style = MaterialTheme.typography.labelMedium)
                            }
                            items(languages, key = { it.first }) { (code, label) ->
                                val selected = effectiveCode == code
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

                // Real AniList Season selector row below Audio.
                if (!isMovie && state.seasons.size > 1) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(state.seasons, key = { it.contentId }) { s ->
                                val selected = s.contentId == state.activeSeasonId
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color(0xFF1D1F2E))
                                        .clickable { vm.selectSeason(s.contentId) }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        s.label,
                                        color = if (selected) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                } else if (!isMovie && seasons.size > 1) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(seasons) { s ->
                                val selected = s == activeSeason
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color(0xFF1D1F2E))
                                        .clickable { activeSeason = s }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        "Season $s",
                                        color = if (selected) Color.Black else Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Movie Player: "More Movies" 3-column poster grid below Servers.
                if (isMovie && state.moreMovies.isNotEmpty()) {
                    item {
                        Text(
                            "More Movies",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    val movieRows = state.moreMovies.chunked(3)
                    items(movieRows) { rowItems ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { movie ->
                                ContentPoster(movie, { movieId ->
                                    val firstEp = movie.episodes.firstOrNull()?.id ?: "$movieId-1"
                                    vm.playOther(movieId, firstEp)
                                }, Modifier.weight(1f))
                            }
                            repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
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
        val isMovieDialog = contentId.startsWith("tmdb-movie-") || contentId.startsWith("open-")
        var dlAudio by remember { mutableStateOf(state.selectedAudio) }
        var dlQuality by remember { mutableStateOf(720) }
        val audioOpts = listOf("ja" to "Sub (JA)", "en" to "Dub (EN)", "hi" to "Hindi", "ta" to "Tamil", "te" to "Telugu")
        val realHeights = state.video.map { it.height }.filter { it > 0 }.distinct().sortedDescending()
        val qualityOpts = if (realHeights.isNotEmpty()) {
            realHeights.map { h -> h to "${h}p" }
        } else {
            listOf(1080 to "1080p · Full HD", 720 to "720p · HD", 480 to "480p · SD", 360 to "360p · SD")
        }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showDownloadDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF141522))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header with title + close button.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Download Options",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showDownloadDialog = false }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(0.8f), modifier = Modifier.size(20.dp))
                    }
                }
                // Content preview card.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1D1F30))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Artwork(state.episodes.firstOrNull { it.id == state.currentEpisodeId }?.thumbnail, state.title, Modifier.width(56.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(state.title.ifBlank { "Video" }, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (isMovieDialog) "Movie" else "Season ${state.seasonNumber} · Episode ${state.episodeNumber}", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                // Language selector.
                Text("LANGUAGE", color = Muted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(audioOpts, key = { it.first }) { (code, label) ->
                        val selected = dlAudio == code
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Color(0xFF1D1F30))
                                .clickable { dlAudio = code }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(label, color = if (selected) Color.Black else Color.White, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
                // Quality selector.
                Text("AVAILABLE QUALITIES", color = Muted, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    qualityOpts.forEach { (q, label) ->
                        val selected = dlQuality == q
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Violet.copy(alpha = 0.22f) else Color(0xFF1D1F30))
                                .then(if (selected) Modifier.border(1.dp, Violet, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable { dlQuality = q }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = Violet, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                // Primary download button.
                Button(
                    onClick = {
                        showDownloadDialog = false
                        vm.downloadCurrent(context, dlAudio, dlQuality)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download Now", fontWeight = FontWeight.Bold)
                }
            }
        }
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
    var popover by remember { mutableStateOf(PopoverPage.NONE) }
    var muted by remember { mutableStateOf(false) }
    var subSize by remember { mutableStateOf("M") }
    var subBg by remember { mutableStateOf("None") }
    var subColorIdx by remember { mutableStateOf(0) }
    var volumeBoost by remember { mutableStateOf(100) }
    var autoSkipIntro by remember { mutableStateOf(false) }
    var autoSkipOutro by remember { mutableStateOf(false) }
    val paddingModifier = if (landscape) Modifier.safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp) else Modifier.padding(horizontal = 10.dp, vertical = 8.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(if (state.error == null) Color.Black.copy(0.28f) else Color.Transparent)
            .then(paddingModifier),
    ) {
        // Subtle top-left back button for navigation.
        Control(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = { popover = PopoverPage.NONE; onBack() })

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

        // Inline Glass Popover Menus (all sub-pages stay inside the player box — no giant AlertDialog).
        if (popover != PopoverPage.NONE) {
            val activeServerIdx = state.manualServer ?: 0
            val activeServerName = state.servers.getOrNull(activeServerIdx) ?: "Auto"
            val subStatus = if (state.text.any { it.selected }) "On" else "Off"
            val realAudioLabel = state.audio.firstOrNull { it.selected }?.label
                ?: when (state.selectedAudio) {
                    "hi" -> "Hindi"
                    "en" -> "English"
                    "ta" -> "Tamil"
                    "te" -> "Telugu"
                    else -> "Japanese"
                }
            val subServers = state.servers.mapIndexed { i, n -> i to n }.filter { !it.second.contains("DUB", ignoreCase = true) }
            val dubServers = state.servers.mapIndexed { i, n -> i to n }.filter { it.second.contains("DUB", ignoreCase = true) }

            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 58.dp)
                    .width(if (landscape) 310.dp else 268.dp)
                    .heightIn(max = if (landscape) 260.dp else 190.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E0F18).copy(alpha = 0.95f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(vertical = 6.dp),
            ) {
                when (popover) {
                    PopoverPage.MAIN -> {
                        SettingsMenuRow(Icons.Rounded.Dns, "Server Route", activeServerName) { popover = PopoverPage.SERVER_ROUTE }
                        SettingsMenuRow(Icons.Rounded.Headset, "Audio & Subtitles", "$realAudioLabel · $subStatus") { popover = PopoverPage.AUDIO_SUBS }
                        SettingsMenuRow(Icons.Rounded.HighQuality, "Quality", "Auto") { popover = PopoverPage.QUALITY }
                        SettingsMenuRow(Icons.Rounded.Tune, "Preferences", "${state.speed}x · $volumeBoost%") { popover = PopoverPage.PREFERENCES }
                    }
                    PopoverPage.SERVER_ROUTE -> {
                        PopoverHeader("Server Route") { popover = PopoverPage.MAIN }
                        SettingsMenuRow(Icons.Rounded.Subtitles, "Sub", "${subServers.size} servers") { popover = PopoverPage.SUB_SERVERS }
                        SettingsMenuRow(Icons.Rounded.RecordVoiceOver, "Dub", "${dubServers.size} servers") { popover = PopoverPage.DUB_SERVERS }
                    }
                    PopoverPage.SUB_SERVERS, PopoverPage.DUB_SERVERS -> {
                        val isDub = popover == PopoverPage.DUB_SERVERS
                        val list = if (isDub) dubServers else subServers
                        PopoverHeader(if (isDub) "Dub Servers" else "Sub Servers") { popover = PopoverPage.SERVER_ROUTE }
                        LazyColumn(Modifier.fillMaxWidth()) {
                            items(list) { (idx, name) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.selectServer(idx); popover = PopoverPage.NONE }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (idx == activeServerIdx) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (isDub) "Dub" else "Sub", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    PopoverPage.AUDIO_SUBS -> {
                        PopoverHeader("Audio & Subtitles") { popover = PopoverPage.MAIN }
                        val langs = listOf("en" to "English", "ja" to "Japanese", "hi" to "Hindi", "ta" to "Tamil", "te" to "Telugu")
                        Row(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 10.dp)) {
                            LazyColumn(Modifier.weight(1f)) {
                                item { Text("AUDIO", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp)) }
                                items(langs) { (code, label) ->
                                    val selected = state.selectedAudio == code
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                            .clickable { vm.selectAudio(code); popover = PopoverPage.NONE }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (selected) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(4.dp)) }
                                        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.1f)))
                            LazyColumn(Modifier.weight(1f).padding(start = 6.dp)) {
                                item { Text("SUBTITLES", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp)) }
                                item {
                                    val offSelected = state.text.none { it.selected }
                                    Text(
                                        "Off",
                                        color = if (offSelected) Color.White else Muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.fillMaxWidth().clickable { vm.subtitlesOff(); popover = PopoverPage.NONE }.padding(8.dp),
                                    )
                                }
                                items(state.text) { track ->
                                    Text(
                                        track.label,
                                        color = if (track.selected) Color.White else Muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.fillMaxWidth().clickable { vm.selectTrack(track); popover = PopoverPage.NONE }.padding(8.dp),
                                    )
                                }
                            }
                        }
                        SettingsMenuRow(Icons.Rounded.Settings, "Subtitle style...", "") { popover = PopoverPage.SUBTITLE_STYLE }
                    }
                    PopoverPage.SUBTITLE_STYLE -> {
                        PopoverHeader("Subtitle Style") { popover = PopoverPage.AUDIO_SUBS }
                        val colors = listOf(Color.White, Color(0xFFFFC857), Color(0xFF38BDF8), Color(0xFF4ADE80), Color(0xFFF472B6))
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(0.6f)).padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Sample Subtitles", color = colors[subColorIdx], style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("S", "M", "L", "XL").forEach { sz ->
                                    Box(
                                        Modifier.weight(1f).clip(CircleShape).background(if (subSize == sz) Color.White.copy(0.24f) else Color(0xFF1F2233)).clickable { subSize = sz }.padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(sz, color = Color.White, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                colors.forEachIndexed { idx, c ->
                                    Box(
                                        Modifier.size(22.dp).clip(CircleShape).background(c)
                                            .then(if (subColorIdx == idx) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                                            .clickable { subColorIdx = idx },
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("None", "Blur", "Solid").forEach { bg ->
                                    Box(
                                        Modifier.weight(1f).clip(CircleShape).background(if (subBg == bg) Color.White.copy(0.24f) else Color(0xFF1F2233)).clickable { subBg = bg }.padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(bg, color = Color.White, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                    PopoverPage.QUALITY -> {
                        PopoverHeader("Quality") { popover = PopoverPage.MAIN }
                        LazyColumn {
                            item {
                                Row(
                                    Modifier.fillMaxWidth().clickable { vm.autoQuality(); popover = PopoverPage.NONE }.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Auto", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            items(state.video.sortedByDescending { it.height }) { track ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { vm.selectTrack(track); popover = PopoverPage.NONE }.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (track.selected) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(6.dp)) }
                                    Text(track.label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    PopoverPage.PREFERENCES -> {
                        PopoverHeader("Preferences") { popover = PopoverPage.MAIN }
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Playback Speed", color = Muted, style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)) { s ->
                                    val active = state.speed == s
                                    Box(
                                        Modifier.clip(CircleShape).background(if (active) Color.White else Color(0xFF1F2233)).clickable { vm.setSpeed(s) }.padding(horizontal = 9.dp, vertical = 4.dp),
                                    ) { Text("${s}x", color = if (active) Color.Black else Color.White, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            Text("Volume Boost", color = Muted, style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(listOf(100, 125, 150, 175, 200)) { v ->
                                    val active = volumeBoost == v
                                    Box(
                                        Modifier.clip(CircleShape).background(if (active) Color.White else Color(0xFF1F2233)).clickable { volumeBoost = v }.padding(horizontal = 9.dp, vertical = 4.dp),
                                    ) { Text("$v%", color = if (active) Color.Black else Color.White, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto Skip Intro", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                Switch(checked = autoSkipIntro, onCheckedChange = { autoSkipIntro = it }, modifier = Modifier.height(24.dp))
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto Skip Outro", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                Switch(checked = autoSkipOutro, onCheckedChange = { autoSkipOutro = it }, modifier = Modifier.height(24.dp))
                            }
                        }
                    }
                    PopoverPage.NONE -> Unit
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
                    Control(Icons.Rounded.ClosedCaption, "Subtitles") {
                        popover = if (popover == PopoverPage.AUDIO_SUBS) PopoverPage.NONE else PopoverPage.AUDIO_SUBS
                    }
                    Control(Icons.Rounded.Settings, "Settings") {
                        popover = if (popover == PopoverPage.NONE) PopoverPage.MAIN else PopoverPage.NONE
                    }
                    Control(if (landscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Fullscreen") {
                        popover = PopoverPage.NONE; onRotate()
                    }
                }
            }
        }
    }
}

@Composable
private fun PopoverHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.ChevronLeft, "Back", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Text(title, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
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
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.weight(1f))
        Text(
            value,
            color = Muted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 110.dp),
        )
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
