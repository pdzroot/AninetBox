package com.aninetbox.android.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Muted
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(onlyUnfinished: Boolean, onPlay: (String, String) -> Unit, onBack: () -> Unit) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val history by container.library.history.collectAsStateWithLifecycle(emptyList())
    val items = if (onlyUnfinished) history.filter { it.progress < 0.95f } else history

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (onlyUnfinished) "Continue Watching" else "Watch History", onBack)
        if (items.isEmpty()) EmptyState("Nothing here yet", "Videos you play appear here.", icon = Icons.Rounded.History)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPadding.current),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.contentId }) { item ->
                Row(
                    Modifier.fillMaxWidth().glass().clickable { onPlay(item.contentId, item.episodeId) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(item.poster, item.title, Modifier.width(60.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.title, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                        Text(item.episodeLabel, color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(
                            "${(item.progress * 100).toInt()}% · " + DateFormat.getDateInstance().format(Date(item.updatedAt)),
                            color = Muted, style = MaterialTheme.typography.labelSmall,
                        )
                        LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    IconButton(onClick = { scope.launch { container.library.removeHistory(item.contentId) } }) {
                        Icon(Icons.Rounded.Close, "Remove from history")
                    }
                }
            }
        }
    }
}
