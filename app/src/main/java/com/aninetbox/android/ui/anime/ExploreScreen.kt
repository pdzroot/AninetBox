package com.aninetbox.android.ui.anime

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.core.network.userMessage
import com.aninetbox.android.domain.model.*
import com.aninetbox.android.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

data class ExploreState(
    val filters: Filters,
    val items: List<Content> = emptyList(),
    val page: Int = 0,
    val hasNext: Boolean = true,
    val loading: Boolean = false,
    val error: String? = null,
)

class ExploreViewModel(private val container: AppContainer, initial: Filters) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState(initial))
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(
                container.settings.settings.map { it.titleLanguage }.distinctUntilChanged(),
                container.content.myVideos,
            ) { language, videos -> language to videos }
                .collect { reload() }
        }
    }

    fun apply(filters: Filters) {
        _state.value = ExploreState(filters)
        loadNext()
    }

    fun reload(force: Boolean = false) {
        if (force) container.content.clearCache()
        apply(_state.value.filters)
    }

    fun loadNext() {
        val current = _state.value
        if (current.page > 0 && (current.loading || !current.hasNext)) return
        job?.cancel()
        _state.value = current.copy(loading = true, error = null)
        job = viewModelScope.launch {
            try {
                val result = container.content.browse(current.filters, current.page + 1)
                _state.update {
                    it.copy(items = (it.items + result.items).distinctBy { c -> c.id }, page = it.page + 1, hasNext = result.hasNext, loading = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            }
        }
    }
}

private val genres = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mecha", "Music", "Mystery",
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    onOpen: (String) -> Unit,
    category: Category = Category.ALL,
    sort: SortBy = SortBy.POPULAR,
    onBack: (() -> Unit)? = null,
    mode: String? = null,
    onSearch: (() -> Unit)? = null,
    onHistory: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onProfile: (() -> Unit)? = null,
) {
    val container = LocalContainer.current
    val vm = viewModel(key = mode ?: "explore") { ExploreViewModel(container, Filters(category, sort)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val filters = state.filters
    val grid = rememberLazyGridState()
    var adding by remember { mutableStateOf(false) }

    val availableCategories = remember(mode) {
        when (mode) {
            "movies" -> listOf(Category.MOVIES, Category.WEB_SERIES, Category.ANIME_MOVIES, Category.MY_VIDEOS)
            "anime" -> listOf(Category.ALL, Category.ANIME, Category.ANIME_MOVIES, Category.WEB_SERIES)
            else -> Category.entries
        }
    }

    val nearEnd by remember {
        derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= grid.layoutInfo.totalItemsCount - 6 }
    }
    // A failed page is retried only from the Retry button, never in a loop.
    LaunchedEffect(nearEnd, state.page) { if (nearEnd && state.page > 0 && state.error == null) vm.loadNext() }

    Column(Modifier.fillMaxSize()) {
        if (onBack == null && onSearch != null && onProfile != null) {
            // Same branded topbar as Home screen.
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.aninetbox.android.R.drawable.ic_launcher_foreground),
                    null,
                    Modifier.size(38.dp),
                )
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
                        append("Aninet")
                        pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = androidx.compose.ui.graphics.Color(0xFFA78BFA), fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
                        append("Box")
                        pop()
                    },
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onSearch,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = androidx.compose.ui.graphics.Color(0xFF1A1B2E).copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(38.dp),
                ) { Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Icon(androidx.compose.material.icons.Icons.Rounded.Search, "Search", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp)) } }
                onHistory?.let { goHistory ->
                    Surface(
                        onClick = goHistory,
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.ui.graphics.Color(0xFF1A1B2E).copy(alpha = 0.9f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.size(38.dp),
                    ) { Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Icon(androidx.compose.material.icons.Icons.Rounded.History, "History", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp)) } }
                }
                onSettings?.let { goSettings ->
                    Surface(
                        onClick = goSettings,
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = androidx.compose.ui.graphics.Color(0xFF1A1B2E).copy(alpha = 0.9f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.size(38.dp),
                    ) { Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Icon(androidx.compose.material.icons.Icons.Rounded.Settings, "Settings", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp)) } }
                }
                Surface(
                    onClick = onProfile,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = androidx.compose.ui.graphics.Color(0xFF1A1B2E).copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(38.dp),
                ) { Box(contentAlignment = androidx.compose.ui.Alignment.Center) { Icon(androidx.compose.material.icons.Icons.Rounded.Person, "Profile", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp)) } }
            }
        } else {
            val headerTitle = when {
                onBack != null -> filters.category.label
                mode == "movies" -> "Movies & TV"
                mode == "anime" -> "Anime"
                else -> "Explore"
            }
            ScreenHeader(headerTitle, onBack) {
                if (filters.category == Category.MY_VIDEOS) IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, "Add video") }
            }
        }
        if (mode != "movies" && mode != "anime") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableCategories) { CategoryPill(it.label, it == filters.category) { vm.apply(filters.copy(category = it)) } }
            }
        }
        if ((mode == "movies" || mode == "anime") && state.items.isNotEmpty()) {
            val heroItems = remember(state.items) { state.items.take(5) }
            FeaturedBanner(heroItems, emptySet(), onOpen, addTopSpacing = false) {}
            Spacer(Modifier.height(6.dp))
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterMenu(filters.sort.label, SortBy.entries.map { it.label to it }) { vm.apply(filters.copy(sort = it)) }
            val thisYear = Calendar.getInstance().get(Calendar.YEAR)
            FilterMenu(filters.year?.toString() ?: "Year", listOf("Any year" to null) + (thisYear downTo 1990).map { it.toString() to it }) {
                vm.apply(filters.copy(year = it))
            }
            FilterMenu(filters.genre ?: "Genre", listOf("Any genre" to null) + genres.map { it to it }) { vm.apply(filters.copy(genre = it)) }
        }
        PullToRefreshBox(isRefreshing = state.loading && state.page == 0 && state.items.isNotEmpty(), onRefresh = { vm.reload(true) }, modifier = Modifier.fillMaxSize()) {
            if (state.items.isEmpty() && !state.loading) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when {
                    state.error != null -> ErrorState(state.error!!, { vm.reload(true) })
                    filters.category == Category.MY_VIDEOS -> EmptyState(
                        "No videos yet", "Add a direct HTTPS video link that you have the right to watch.",
                        action = "Add video", onAction = { adding = true },
                    )
                    else -> EmptyState("Nothing found", "Try another filter.")
                }
            } else PosterGrid(state.items, onOpen, grid, state.loading) {
                if (state.error != null) item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(state.error!!, { vm.loadNext() }) }
            }
        }
    }
    if (adding) AddVideoDialog { adding = false }
}

@Composable
fun PosterGrid(
    items: List<Content>,
    onOpen: (String) -> Unit,
    state: LazyGridState = rememberLazyGridState(),
    loading: Boolean = false,
    footer: LazyGridScope.() -> Unit = {},
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = LocalBottomPadding.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(items, key = { it.id }) { ContentPoster(it, onOpen) }
        if (loading) items(6) { LoadingSkeleton(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) }
        footer()
    }
}

@Composable
private fun <T> FilterMenu(label: String, options: List<Pair<String, T>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassButton(label, { open = true })
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 360.dp)) {
            options.forEach { (text, value) -> DropdownMenuItem({ Text(text) }, { open = false; onPick(value) }) }
        }
    }
}

@Composable
private fun AddVideoDialog(onDismiss: () -> Unit) {
    val container = LocalContainer.current
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var poster by remember { mutableStateOf("") }
    var season by remember { mutableStateOf("1") }
    var episode by remember { mutableStateOf("1") }
    val valid = title.isNotBlank() && url.trim().startsWith("https://") && (season.toIntOrNull() ?: 0) > 0 && (episode.toIntOrNull() ?: 0) > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add your video") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("Video URL (https, mp4 / m3u8)") }, singleLine = true)
                OutlinedTextField(poster, { poster = it }, label = { Text("Poster URL (optional)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(season, { season = it }, label = { Text("Season") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(episode, { episode = it }, label = { Text("Episode") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Only add videos you own or are licensed to use.", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                container.scope.launch {
                    container.library.addVideo(title.trim(), season.toInt(), episode.toInt(), url.trim(), poster.trim().takeIf { it.startsWith("https://") })
                }
                onDismiss()
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
