package com.aninetbox.android.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.BuildConfig
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.data.repository.AppSettings
import com.aninetbox.android.navigation.Routes
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Cyan
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var confirmClear by remember { mutableStateOf<String?>(null) }
    fun set(change: (AppSettings) -> AppSettings) { scope.launch { container.settings.update(change) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomPadding.current)) {
        ScreenHeader("Settings", onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Group("Appearance")
            Choice("App theme", listOf("Deep navy" to false, "AMOLED black" to true), s.amoled) { v -> set { it.copy(amoled = v) } }
            Choice("Title language", listOf("English" to "english", "Romaji" to "romaji", "Japanese" to "native"), s.titleLanguage) { v ->
                set { it.copy(titleLanguage = v) }
            }
            Group("Player")
            Choice("Default video quality", listOf("Auto" to 0, "1080p" to 1080, "720p" to 720, "480p" to 480), s.quality) { v -> set { it.copy(quality = v) } }
            Toggle("Auto next episode", s.autoNext) { v -> set { it.copy(autoNext = v) } }
            Choice("Playback speed", listOf(0.75f, 1f, 1.25f, 1.5f, 2f).map { "${it}x" to it }, s.speed) { v -> set { it.copy(speed = v) } }
            Toggle("Show subtitles", s.subtitles) { v -> set { it.copy(subtitles = v) } }
            Choice("Preferred subtitle language", listOf("English" to "en", "Hindi" to "hi", "Japanese" to "ja"), s.subtitleLanguage) { v ->
                set { it.copy(subtitleLanguage = v) }
            }
            Group("Privacy")
            ActionRow("Clear search history") { confirmClear = "search" }
            ActionRow("Clear watch history") { confirmClear = "watch" }
            ActionRow("Privacy policy and About") { onNavigate(Routes.ABOUT) }
            Text("Version ${BuildConfig.VERSION_NAME}", Modifier.padding(8.dp))
        }
    }

    confirmClear?.let { what ->
        AlertDialog(
            onDismissRequest = { confirmClear = null },
            title = { Text("Clear $what history?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (what == "search") container.library.clearSearches() else container.library.clearHistory()
                        Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                    }
                    confirmClear = null
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomPadding.current)) {
        ScreenHeader("About", onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Info("AninetBox ${BuildConfig.VERSION_NAME}", "Discover anime and watch free movies and your own videos.")
            Info("Content sources", "Anime information, artwork and official streaming links come from AniList. Free movies are Blender Foundation open films under Creative Commons Attribution. AninetBox does not host videos.")
            Info("Privacy policy", "AninetBox has no accounts, ads or analytics. History, My List, searches and downloads stay on this device. Search terms and title requests are sent to AniList; images and videos are loaded from their hosts, which see your IP address.")
        }
    }
}

@Composable
private fun Info(title: String, body: String) {
    Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(body)
    }
}

@Composable
private fun Group(title: String) = Text(title, color = Cyan, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun ActionRow(title: String, onClick: () -> Unit) {
    Text(title, Modifier.fillMaxWidth().glass().clickable(onClick = onClick).padding(18.dp))
}

@Composable
private fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().glass().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun <T> Choice(title: String, options: List<Pair<String, T>>, current: T, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().glass().clickable { open = true }.padding(18.dp)) {
            Text(title, Modifier.weight(1f))
            Text(options.firstOrNull { it.second == current }?.first.orEmpty(), color = Cyan)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (label, value) -> DropdownMenuItem({ Text(label) }, { open = false; onPick(value) }) }
        }
    }
}
