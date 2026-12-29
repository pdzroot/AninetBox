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
    val moreLikeThis = MutableStateFlow<List<Content>>(emptyList())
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
                val related = runCatching {
                    when {
                        id.startsWith("tmdb-movie-") -> container.content.trendingIndia("movie").shuffled()
                        id.startsWith("tmdb-tv-") -> container.content.trendingIndia("tv").shuffled()
                        else -> container.recommendations()
                    }.filter { it.id != id }.take(12)
                }.getOrDefault(emptyList())
                moreLikeThis.value = related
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
    val moreLikeThis by vm.moreLikeThis.collectAsStateWithLifecycle()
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
            else -> {
                val resume = positions.filter { it.positionMs < it.durationMs * 0.95 }
                    .firstNotNullOfOrNull { p -> content.episodes.firstOrNull { it.id == p.episodeId } }
                val next = resume ?: content.episodes.firstOrNull { it.sources.isNotEmpty() } ?: content.episodes.firstOrNull()
                val saved = myList.any { it.contentId == content.id }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = LocalBottomPadding.current + 64.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item { Header(content) }
                    item {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                content.title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                color = Color.White,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                content.ratingText()?.let { r ->
                                    Row(
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFFFC857))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Rounded.Star, null, tint = Color.Black, modifier = Modifier.size(13.dp))
                                        Text(r, color = Color.Black, style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                                    }
                                }
                                Text(content.type.label, color = Color.White.copy(0.85f), style = MaterialTheme.typography.labelLarge)
                                content.year?.let { Text("$it", color = Color.White.copy(0.85f), style = MaterialTheme.typography.labelLarge) }
                                content.episodeCount?.let { Text("$it EP", color = Muted, style = MaterialTheme.typography.labelLarge) }
                            }
                            if (content.genres.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(content.genres.take(4)) { g ->
                                        Box(
                                            Modifier
                                                .clip(CircleShape)
                                                .background(Color(0xFF1E2030))
                                                .padding(horizontal = 12.dp, vertical = 5.dp),
                                        ) {
                                            Text(g, color = Color.White.copy(0.9f), style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Storyline", style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Color.White)
                            Text(content.description.ifBlank { "No description available." }, color = Color.White.copy(0.78f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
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
                    if (content.trailerUrl != null) item {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            GlassButton("Watch Trailer", { onWatch("${content.title} · Trailer", content.trailerUrl) }, icon = Icons.Rounded.SmartDisplay)
                        }
                    }
                    if (moreLikeThis.isNotEmpty()) item {
                        Column {
                            SectionTitle("More Like This", null)
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(moreLikeThis, key = { it.id }) { related ->
                                    ContentPoster(related, { vm.load(it) }, Modifier.width(116.dp))
                                }
                            }
                        }
                    }
                    if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
                }

                // Top-right Bookmark (My List) button floating over backdrop.
                IconButton(
                    onClick = { vm.toggleList(content) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(0.5f)),
                ) {
                    Icon(
                        if (saved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkBorder,
                        "My List",
                        tint = Color.White,
                    )
                }

                // Floating bottom-right crisp white Watch pill button (Pic #3 exact match).
                if (content.canStreamInternally && next != null) {
                    ExtendedFloatingActionButton(
                        onClick = { onPlay(content.id, next.id) },
                        containerColor = Color.White,
                        contentColor = Color.Black,
                        shape = RoundedCornerShape(16.dp),
                        icon = { Icon(Icons.Rounded.PlayArrow, null) },
                        text = {
                            Text(
                                if (resume != null) "Resume" else "Watch",
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = LocalBottomPadding.current + 12.dp),
                    )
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
        if (episode.sources.isNotEmpty() || content.id.startsWith("al-")) onPlay(content.id, episode.id)
        else episode.externalUrl?.let { onWatch("${content.title} · ${episode.title}", it) }
            ?: Toast.makeText(context, "No stream is available for this episode.", Toast.LENGTH_SHORT).show()
    }) {
        if (episode.sources.isNotEmpty()) IconButton(onClick = { onDownload(episode) }) { Icon(Icons.Rounded.Download, "Download") }
        if (content.type == ContentType.MY_VIDEO) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Remove video") }
    }
}

@Composable
private fun Header(content: Content) {
    Box(Modifier.fillMaxWidth().height(340.dp)) {
        Artwork(content.backdrop, content.title, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(0.35f),
                    0.55f to Color.Transparent,
                    1f to MaterialTheme.colorScheme.background,
                ),
            ),
        )
        Artwork(
            content.poster,
            content.title,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp)
                .width(108.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp)),
        )
    }
}
