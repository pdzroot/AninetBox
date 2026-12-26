package com.aninetbox.android.ui.details

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.core.network.userMessage
import com.aninetbox.android.domain.model.*
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Cyan
import com.aninetbox.android.ui.theme.Muted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DetailsState(val id: String, val loading: Boolean = true, val content: Content? = null, val error: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModel(private val container: AppContainer, id: String) : ViewModel() {
    private val _state = MutableStateFlow(DetailsState(id))
    val state = _state.asStateFlow()
    val myList = container.library.myList.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val positions = _state.map { it.id }.distinctUntilChanged()
        .flatMapLatest { container.library.positions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var job: Job? = null

    init {
        load(id)
        // Keeps a user-added series current after videos are added or removed.
        if (id.startsWith("own-")) viewModelScope.launch { container.content.myVideos.drop(1).collect { load(_state.value.id) } }
    }

    fun load(id: String) {
        job?.cancel()
        // Season tabs stay on screen while the next season loads.
        _state.update { it.copy(id = id, loading = true, error = null) }
        job = viewModelScope.launch {
            try {
                val content = container.content.details(id)
                _state.value = DetailsState(id, false, content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = DetailsState(id, false, error = e.userMessage())
            }
        }
    }

    fun toggleList(content: Content) = viewModelScope.launch {
        container.library.toggleList(content, myList.value.any { it.contentId == content.id })
    }

    fun download(context: Context, content: Content, episode: Episode) = viewModelScope.launch {
        val url = episode.sources.firstOrNull()?.url ?: return@launch
        val quality = container.settings.current().quality
        container.library.saveDownload(content, episode)
        Toast.makeText(context, "Preparing download…", Toast.LENGTH_SHORT).show()
        container.downloads.start(episode.id, url, quality) { message ->
            container.scope.launch { container.library.deleteDownload(episode.id) }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun deleteVideo(episode: Episode) = viewModelScope.launch {
        val rowId = episode.id.removePrefix("own-video-").toLongOrNull() ?: return@launch
        container.downloads.remove(episode.id)
        container.library.deleteDownload(episode.id)
        container.library.deleteVideo(rowId)
    }
}

@Composable
fun DetailsScreen(id: String, onPlay: (String, String) -> Unit, onWatch: (String, String) -> Unit, onBack: () -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val vm = viewModel { DetailsViewModel(container, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val positions by vm.positions.collectAsStateWithLifecycle()
    val myList by vm.myList.collectAsStateWithLifecycle()
    val content = state.content

    var pending by remember { mutableStateOf<Episode?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The download runs with or without the notification.
        val episode = pending
        if (episode != null && content != null) vm.download(context, content, episode)
    }
    fun download(episode: Episode) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = episode
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else content?.let { vm.download(context, it, episode) }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            content == null && state.loading -> Column {
                LoadingSkeleton(Modifier.fillMaxWidth().height(300.dp))
                repeat(3) { LoadingSkeleton(Modifier.fillMaxWidth().padding(16.dp).height(60.dp)) }
            }
            content == null -> ErrorState(state.error ?: "Title not found.", { vm.load(state.id) }, Modifier.align(Alignment.Center))
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = LocalBottomPadding.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Header(content) }
                item {
                    val resume = positions.filter { it.positionMs < it.durationMs * 0.95 }
                        .firstNotNullOfOrNull { p -> content.episodes.firstOrNull { it.id == p.episodeId } }
                    val next = resume ?: content.episodes.firstOrNull { it.sources.isNotEmpty() }
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when {
                            content.isPlayable && next != null ->
                                GradientPlayButton(if (resume != null) "Resume" else "Play Now", { onPlay(content.id, next.id) }, Modifier.fillMaxWidth())
                            content.links.isNotEmpty() -> {
                                val link = content.links.first()
                                GradientPlayButton("Watch in app · ${link.site}", { onWatch(content.title, link.url) }, Modifier.fillMaxWidth())
                            }
                            content.trailerUrl != null -> GradientPlayButton("Watch Trailer in app", { onWatch("${content.title} · Trailer", content.trailerUrl) }, Modifier.fillMaxWidth())
                            !state.loading -> Text(
                                "No official watch page is listed for this title. AniList provides title information, not video streams.",
                                Modifier.padding(vertical = 8.dp), color = Muted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val saved = myList.any { it.contentId == content.id }
                            GlassButton("My List", { vm.toggleList(content) }, Modifier.weight(1f), if (saved) Icons.Rounded.Check else Icons.Rounded.Add)
                            if (content.isPlayable && next != null) GlassButton("Download", { download(next) }, Modifier.weight(1f), Icons.Rounded.Download)
                            else if (content.trailerUrl != null && content.links.isNotEmpty()) GlassButton("Trailer", { onWatch("${content.title} · Trailer", content.trailerUrl) }, Modifier.weight(1f), Icons.Rounded.SmartDisplay)
                        }
                    }
                }
                item { Text(content.description.ifBlank { "No description available." }, Modifier.padding(horizontal = 16.dp), color = Color.White.copy(0.8f)) }
                content.credit?.let { item { Text(it, Modifier.padding(horizontal = 16.dp), color = Muted, style = MaterialTheme.typography.labelSmall) } }
                if (content.links.isNotEmpty()) item {
                    Column {
                        SectionTitle("Official Streaming · Opens in app", null)
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(content.links, key = { it.url }) { link ->
                                GlassButton(text = link.site, onClick = { onWatch(content.title, link.url) })
                            }
                        }
                    }
                }
                val ownSeasons = content.episodes.map { it.season }.distinct()
                if (content.seasons.isNotEmpty()) {
                    item { SeasonSelector(content.seasons.map { it.contentId to it.label }, state.id) { vm.load(it) } }
                } else if (content.type == ContentType.MY_VIDEO && ownSeasons.size > 1) {
                    item {
                        var season by remember(content.id) { mutableStateOf(ownSeasons.first()) }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SeasonSelector(ownSeasons.map { it.toString() to "Season $it" }, season.toString()) { season = it.toInt() }
                            content.episodes.filter { it.season == season }.forEach { episode ->
                                EpisodeRow(content, episode, positions.firstOrNull { it.episodeId == episode.id }?.let { it.positionMs.toFloat() / it.durationMs }, onPlay, onWatch, ::download) { vm.deleteVideo(episode) }
                            }
                        }
                    }
                }
                if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
                else if (!(content.type == ContentType.MY_VIDEO && ownSeasons.size > 1)) {
                    if (content.episodes.isNotEmpty() && (content.episodes.size > 1 || content.type == ContentType.MY_VIDEO)) {
                        item { SectionTitle("Episodes", null) }
                        items(content.episodes, key = { it.id }) { episode ->
                            EpisodeRow(content, episode, positions.firstOrNull { it.episodeId == episode.id }?.let { it.positionMs.toFloat() / it.durationMs }, onPlay, onWatch, ::download) { vm.deleteVideo(episode) }
                        }
                    } else if (content.episodes.isEmpty()) {
                        item { Text("No official episode links are listed yet.", Modifier.padding(horizontal = 16.dp), color = Muted) }
                    }
                }
            }
        }
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(8.dp).clip(CircleShape).background(Color.Black.copy(0.5f))) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
        }
    }
}

@Composable
private fun EpisodeRow(
    content: Content, episode: Episode, progress: Float?,
    onPlay: (String, String) -> Unit, onWatch: (String, String) -> Unit,
    onDownload: (Episode) -> Unit, onDelete: () -> Unit,
) {
    val context = LocalContext.current
    EpisodeCard(episode, progress, content.durationMin?.let { "$it min" }, {
        if (episode.sources.isNotEmpty()) onPlay(content.id, episode.id)
        else episode.externalUrl?.let { onWatch("${content.title} · ${episode.title}", it) }
            ?: Toast.makeText(context, "No official watch page is available for this episode.", Toast.LENGTH_SHORT).show()
    }) {
        if (episode.sources.isNotEmpty()) IconButton(onClick = { onDownload(episode) }) { Icon(Icons.Rounded.Download, "Download") }
        if (content.type == ContentType.MY_VIDEO) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Remove video") }
    }
}

@Composable
private fun Header(content: Content) {
    Box(Modifier.fillMaxWidth().height(400.dp)) {
        Artwork(content.backdrop, content.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(0.3f), 1f to MaterialTheme.colorScheme.background)))
        Row(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Artwork(content.poster, content.title, Modifier.width(112.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.padding(start = 14.dp)) {
                Text(content.title, style = MaterialTheme.typography.headlineMedium, maxLines = 3)
                content.altTitle?.let { Text(it, color = Muted, maxLines = 1) }
                Text(
                    listOfNotNull(
                        content.year?.toString(), content.type.label, content.ratingText()?.let { "★ $it" },
                        content.episodeCount?.let { "$it episodes" },
                        content.seasons.size.takeIf { it > 0 }?.let { "$it seasons" },
                        content.language,
                    ).joinToString(" · "),
                    color = Cyan, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp),
                )
                Text(content.genres.take(4).joinToString(" • "), color = Color.White.copy(0.7f), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
