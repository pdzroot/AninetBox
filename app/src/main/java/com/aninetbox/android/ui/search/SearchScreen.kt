package com.aninetbox.android.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.core.network.userMessage
import com.aninetbox.android.domain.model.*
import com.aninetbox.android.ui.anime.PosterGrid
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Muted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SearchState(val loading: Boolean = false, val results: List<Content> = emptyList(), val searched: String = "", val error: String? = null)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val container: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    private val retries = MutableStateFlow(0)
    private val _state = MutableStateFlow(SearchState())
    val state = _state.asStateFlow()
    private val _popular = MutableStateFlow<List<Content>>(emptyList())
    val popular = _popular.asStateFlow()
    val history = container.library.searches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            _popular.value = runCatching { container.content.home().trending.take(8) }.getOrDefault(emptyList())
        }
        viewModelScope.launch {
            // collectLatest cancels the previous request as soon as the query changes.
            combine(query.map { it.trim() }.distinctUntilChanged(), retries) { q, _ -> q }.collectLatest { q ->
                if (q.length < 2) {
                    _state.value = SearchState()
                    return@collectLatest
                }
                _state.update { it.copy(loading = true, error = null) }
                delay(400)
                val local = container.content.searchLocal(q)
                try {
                    val remote = container.content.browse(Filters(), 1, search = q).items
                    _state.value = SearchState(results = local + remote, searched = q)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = SearchState(results = local, searched = q, error = e.userMessage())
                }
            }
        }
    }

    fun retry() { retries.value++ }

    fun remember(text: String = query.value) {
        if (text.isNotBlank()) viewModelScope.launch { container.library.addSearch(text.trim()) }
    }
}

@Composable
fun SearchScreen(onOpen: (String) -> Unit) {
    val container = LocalContainer.current
    val vm = viewModel { SearchViewModel(container) }
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val popular by vm.popular.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val openResult: (String) -> Unit = { vm.remember(); onOpen(it) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Search")
        GlassSearchBar(query, { vm.query.value = it }, { vm.remember(); focus.clearFocus() }, Modifier.padding(horizontal = 16.dp))
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 6.dp))
        else Spacer(Modifier.height(16.dp))

        if (query.trim().length < 2) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomPadding.current)) {
                if (history.isNotEmpty()) {
                    SectionTitle("Recent Searches", null)
                    history.forEach { Suggestion(it.query, true) { vm.query.value = it.query } }
                }
                if (popular.isNotEmpty()) {
                    SectionTitle("Popular Searches", null)
                    popular.forEach { Suggestion(it.title, false) { vm.query.value = it.title } }
                }
            }
        } else {
            state.error?.let { ErrorState(it, vm::retry) }
            if (!state.loading && state.error == null && state.results.isEmpty() && state.searched.isNotEmpty()) {
                EmptyState("No results", "Nothing matches \"${state.searched}\".", icon = Icons.Rounded.Search)
            }
            if (state.results.isNotEmpty()) LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                items(state.results.map { it.title }.distinct().take(5)) { CategoryPill(it, false) { vm.query.value = it } }
            }
            PosterGrid(state.results, openResult, loading = state.loading && state.results.isEmpty())
        }
    }
}

@Composable
private fun Suggestion(text: String, recent: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (recent) Icons.Rounded.History else Icons.Rounded.Search, null, tint = Muted)
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
    }
}
