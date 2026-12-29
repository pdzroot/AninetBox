package com.aninetbox.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.R
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.core.database.HistoryEntity
import com.aninetbox.android.core.network.userMessage
import com.aninetbox.android.data.datasource.OpenMovies
import com.aninetbox.android.domain.model.*
import com.aninetbox.android.navigation.Routes
import com.aninetbox.android.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HomeState(
    val loading: Boolean = true,
    val feed: HomeFeed? = null,
    val error: String? = null,
    val recommended: List<Content> = emptyList(),
    val realMovies: List<Content> = emptyList(),
    val realTvShows: List<Content> = emptyList(),
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()
    val history = container.library.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val myList = container.library.myList.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var job: Job? = null

    init {
        viewModelScope.launch {
            container.settings.settings.map { it.titleLanguage }.distinctUntilChanged().collect { load() }
        }
    }

    fun load(force: Boolean = false) {
        if (force) container.content.clearCache()
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val feed = container.content.home()
                _state.update { it.copy(loading = false, feed = feed) }
                // Real live India Trending Movies & TV Shows from AninetBox API.
                val movies = runCatching { container.content.trendingIndia("movie") }.getOrDefault(emptyList())
                val tv = runCatching { container.content.trendingIndia("tv") }.getOrDefault(emptyList())
                _state.update { it.copy(realMovies = movies, realTvShows = tv) }
                // Recommendations are optional: a failure here must not hide the home feed.
                val recommended = runCatching { container.recommendations() }.getOrDefault(emptyList())
                _state.update { it.copy(recommended = recommended) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            }
        }
    }

    fun toggleList(content: Content) = viewModelScope.launch {
        container.library.toggleList(content, myList.value.any { it.contentId == content.id })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpen: (String) -> Unit, onPlay: (String, String) -> Unit, onNavigate: (String) -> Unit,
    onSearch: () -> Unit, onProfile: () -> Unit,
) {
    val container = LocalContainer.current
    val vm = viewModel { HomeViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val myList by vm.myList.collectAsStateWithLifecycle()
    val feed = state.feed
    val films = OpenMovies.all

    Box(Modifier.fillMaxSize()) {
        if (feed == null && state.error != null && !state.loading) {
            // Clean full-screen offline state matching reference screenshot.
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.CloudOff, null, tint = androidx.compose.ui.graphics.Color.White.copy(0.7f), modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    state.error ?: "Something went wrong. Please try again.",
                    color = androidx.compose.ui.graphics.Color.White.copy(0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { vm.load(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color.White,
                        contentColor = androidx.compose.ui.graphics.Color.Black,
                    ),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 10.dp),
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                }
            }
            return@Box
        }
        PullToRefreshBox(isRefreshing = state.loading && feed != null, onRefresh = { vm.load(true) }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalBottomPadding.current)) {
                item {
                    when {
                        feed != null -> {
                            val mixedHero = buildList {
                                feed.trending.firstOrNull()?.let(::add)
                                feed.animeMovies.firstOrNull()?.let(::add)
                                feed.webSeries.firstOrNull()?.let(::add)
                                feed.trending.getOrNull(1)?.let(::add)
                                films.firstOrNull()?.let(::add)
                            }.distinctBy { it.id }
                            FeaturedBanner(mixedHero, myList.map { it.contentId }.toSet(), onOpen) { vm.toggleList(it) }
                        }
                        state.loading -> LoadingSkeleton(Modifier.fillMaxWidth().height(300.dp))
                        else -> FeaturedBanner(films.take(3), myList.map { it.contentId }.toSet(), onOpen) { vm.toggleList(it) }
                    }
                }
                state.error?.let { message -> item { ErrorState(message, { vm.load(true) }) } }
                val watching = history.filter { it.progress < 0.95f }
                if (watching.isNotEmpty()) item {
                    HistoryRow("Continue Watching", watching, { onNavigate(Routes.CONTINUE) }) { onPlay(it.contentId, it.episodeId) }
                }
                if (feed == null && state.loading) items(3) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) { LoadingSkeleton(Modifier.weight(1f).height(180.dp)) }
                    }
                }
                fun browse(category: Category, sort: SortBy): () -> Unit = { onNavigate(Routes.browse(category, sort)) }
                if (state.realMovies.isNotEmpty()) item { ContentCarousel("Popular Movies", state.realMovies, onOpen, browse(Category.MOVIES, SortBy.POPULAR)) }
                if (state.realTvShows.isNotEmpty()) item { ContentCarousel("TV Shows", state.realTvShows, onOpen, browse(Category.MOVIES, SortBy.LATEST)) }
                item { ContentCarousel("Trending Anime", feed?.trending.orEmpty(), onOpen, browse(Category.ALL, SortBy.TRENDING)) }
                item { ContentCarousel("Popular Anime", feed?.popular.orEmpty(), onOpen, browse(Category.ANIME, SortBy.POPULAR)) }
                item { ContentCarousel("Latest Anime", feed?.latest.orEmpty(), onOpen, browse(Category.ALL, SortBy.LATEST)) }
                item { ContentCarousel("Anime Movies", feed?.animeMovies.orEmpty(), onOpen, browse(Category.ANIME_MOVIES, SortBy.POPULAR)) }
                item { ContentCarousel("Web Series", feed?.webSeries.orEmpty(), onOpen, browse(Category.WEB_SERIES, SortBy.POPULAR)) }
                item { ContentCarousel("Recommended for You", state.recommended, onOpen) }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                        0.75f to MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                        1f to androidx.compose.ui.graphics.Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(38.dp))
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
            TopBarIconButton(Icons.Rounded.Search, "Search", onSearch)
            TopBarIconButton(Icons.Rounded.History, "History") { onNavigate(Routes.HISTORY) }
            TopBarIconButton(Icons.Rounded.Settings, "Settings") { onNavigate(Routes.SETTINGS) }
            TopBarIconButton(Icons.Rounded.Person, "Profile", onProfile)
        }
    }
}

@Composable
private fun TopBarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.CircleShape,
        color = androidx.compose.ui.graphics.Color(0xFF1A1B2E).copy(alpha = 0.9f),
        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun HistoryRow(title: String, items: List<HistoryEntity>, onViewAll: () -> Unit, onClick: (HistoryEntity) -> Unit) {
    Column {
        SectionTitle(title, onViewAll)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.contentId }) {
                PremiumPosterCard(it.title, it.poster, it.episodeLabel, { onClick(it) }, Modifier.width(124.dp), progress = it.progress)
            }
        }
    }
}
