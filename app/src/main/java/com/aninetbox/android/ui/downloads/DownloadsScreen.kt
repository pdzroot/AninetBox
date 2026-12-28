package com.aninetbox.android.ui.downloads

import android.os.StatFs
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.core.database.DownloadEntity
import com.aninetbox.android.data.download.DownloadStatus
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Muted
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(onPlay: (String, String) -> Unit) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val items by container.library.downloads.collectAsStateWithLifecycle(emptyList())
    val statuses by remember { container.downloads.statuses }.collectAsStateWithLifecycle(emptyMap())
    val (done, active) = items.partition { statuses[it.episodeId]?.completed == true }

    LaunchedEffect(Unit) { container.downloads.resumeService() }

    fun delete(item: DownloadEntity) {
        container.downloads.remove(item.episodeId)
        scope.launch { container.library.deleteDownload(item.episodeId) }
    }

    val context = LocalContext.current
    val availableSpace = remember {
        runCatching {
            val stat = StatFs(context.filesDir.path)
            Formatter.formatFileSize(context, stat.availableBlocksLong * stat.blockSizeLong)
        }.getOrNull()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Downloads")
        availableSpace?.let { space ->
            Text(
                "$space available on this device",
                color = Muted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 16.dp, bottom = 10.dp),
            )
        }
        if (items.isEmpty()) {
            EmptyState(
                "No downloads", "Download movies, anime, or TV episodes to watch offline.",
                icon = Icons.Rounded.Download,
            )
        } else LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomPadding.current),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (active.isNotEmpty()) item {
                Text("In Progress  ${active.size}", style = MaterialTheme.typography.titleMedium)
            }
            items(active, key = { it.episodeId }) { item ->
                val status = statuses[item.episodeId]
                var menuOpen by remember { mutableStateOf(false) }
                DownloadCard(item, status) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, "Options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (status != null) {
                                if (status.paused || status.failed) {
                                    DropdownMenuItem(
                                        text = { Text(if (status.failed) "Retry" else "Resume") },
                                        onClick = {
                                            menuOpen = false
                                            if (status.failed) container.downloads.retry(item.episodeId) else container.downloads.resume(item.episodeId)
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Pause") },
                                        onClick = { menuOpen = false; container.downloads.pause(item.episodeId) },
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text("Cancel") },
                                onClick = { menuOpen = false; delete(item) },
                            )
                        }
                    }
                }
            }
            if (done.isNotEmpty()) item {
                Text("Downloaded  ${done.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
            }
            items(done, key = { it.episodeId }) { item ->
                DownloadCard(item, statuses[item.episodeId]) {
                    IconButton(onClick = { onPlay(item.contentId, item.episodeId) }) { Icon(Icons.Rounded.PlayCircle, "Play offline") }
                    IconButton(onClick = { delete(item) }) { Icon(Icons.Rounded.Delete, "Delete") }
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(item: DownloadEntity, status: DownloadStatus?, actions: @Composable RowScope.() -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().glass().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(item.poster, item.title, Modifier.width(60.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(item.episodeLabel, color = Muted, style = MaterialTheme.typography.labelSmall)
            val size = Formatter.formatShortFileSize(context, status?.bytes ?: 0)
            val text = when {
                status == null -> "Preparing…"
                status.completed -> size
                status.failed -> "Failed · tap resume to retry"
                status.paused -> "Paused · ${status.percent.toInt()}%"
                else -> "${status.percent.toInt()}% · $size"
            }
            Text(text, style = MaterialTheme.typography.labelSmall)
            if (status != null && !status.completed) {
                LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        actions()
    }
}
