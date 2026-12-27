package com.aninetbox.android.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.AccentBrush
import com.aninetbox.android.ui.theme.Violet
import kotlinx.coroutines.delay

private data class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)
private enum class Menu(val title: String) { SPEED("Playback speed"), QUALITY("Quality"), AUDIO("Audio"), SUBTITLES("Subtitles"), SERVER("Server") }

@Composable
fun PlayerScreen(contentId: String, episodeId: String, onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val view = LocalView.current
    val vm = viewModel { PlayerViewModel(context.applicationContext, container, contentId, episodeId) }
    val state by vm.state.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var landscape by remember { mutableStateOf(false) }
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

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls },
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
        if (state.buffering) Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(Modifier.size(64.dp), color = Violet)
            Text(state.statusText, color = Color.White.copy(0.85f), style = MaterialTheme.typography.bodyMedium)
        }
        state.error?.let {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.85f)), contentAlignment = Alignment.Center) { ErrorState(it, vm::retry) }
        }
        AnimatedVisibility(controls || state.error != null, enter = fadeIn(), exit = fadeOut()) {
            PlayerControls(state, vm, landscape, onBack, { landscape = !landscape }) { menu = it }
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
            Menu.SERVER -> listOf(Choice("Auto", state.manualServer == null) { vm.selectServer(null) }) +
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
private fun PlayerControls(
    state: PlayerUiState, vm: PlayerViewModel, landscape: Boolean,
    onBack: () -> Unit, onRotate: () -> Unit, onMenu: (Menu) -> Unit,
) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxSize().background(if (state.error == null) Color.Black.copy(0.4f) else Color.Transparent).safeDrawingPadding().padding(12.dp)) {
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Control(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text(state.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(state.label, color = Color.White.copy(0.7f), style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Control(Icons.Rounded.Speed, "Speed") { onMenu(Menu.SPEED) }
                // Menus appear only for choices the stream really offers.
                if (state.video.size > 1) Control(Icons.Rounded.HighQuality, "Quality") { onMenu(Menu.QUALITY) }
                if (state.audio.size > 1) Control(Icons.Rounded.Audiotrack, "Audio") { onMenu(Menu.AUDIO) }
                if (state.text.isNotEmpty()) Control(Icons.Rounded.ClosedCaption, "Subtitles") { onMenu(Menu.SUBTITLES) }
                if (state.servers.size > 1) Control(Icons.Rounded.Dns, "Server") { onMenu(Menu.SERVER) }
                Control(if (landscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Rotate", onClick = onRotate)
            }
        }
        if (state.error == null) Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Control(Icons.Rounded.SkipPrevious, "Previous episode", enabled = state.hasPrevious) { vm.previous() }
            Control(Icons.Rounded.Replay10, "Back 10 seconds") { vm.rewind() }
            Box(Modifier.size(68.dp).clip(CircleShape).background(AccentBrush).clickable { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Control(Icons.Rounded.Forward10, "Forward 10 seconds") { vm.forward() }
            Control(Icons.Rounded.SkipNext, "Next episode", enabled = state.hasNext) { vm.next() }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            val duration = state.duration.coerceAtLeast(1)
            Slider(
                value = scrub ?: (state.position.toFloat() / duration).coerceIn(0f, 1f),
                onValueChange = { scrub = it },
                onValueChangeFinished = { scrub?.let { vm.seekTo((it * duration).toLong()) }; scrub = null },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(scrub?.let { (it * duration).toLong() } ?: state.position), color = Color.White, modifier = Modifier.weight(1f))
                Text(formatTime(state.duration), color = Color.White)
            }
        }
    }
}

@Composable
private fun Control(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(icon, description, tint = if (enabled) Color.White else Color.White.copy(0.3f))
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
