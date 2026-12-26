package com.aninetbox.android.ui.mylist

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.ui.components.*
import kotlinx.coroutines.launch

@Composable
fun MyListScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val items by container.library.myList.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("My List", onBack)
        if (items.isEmpty()) EmptyState("Your list is empty", "Tap My List on any title to save it.", icon = Icons.Rounded.Bookmark)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPadding.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.contentId }) { item ->
                Column {
                    PremiumPosterCard(item.title, item.poster, item.type, { onOpen(item.contentId) })
                    TextButton(onClick = { scope.launch { container.library.removeFromList(item.contentId) } }) { Text("Remove") }
                }
            }
        }
    }
}
