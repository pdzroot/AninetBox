package com.aninetbox.android.ui.settings

import android.content.Intent
import android.net.Uri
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
import com.aninetbox.android.core.network.AppJson
import com.aninetbox.android.data.repository.AppSettings
import com.aninetbox.android.navigation.Routes
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.Cyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

@Composable
fun SettingsScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var confirmClear by remember { mutableStateOf<String?>(null) }
    val prefs = remember { context.getSharedPreferences("aninetbox_prefs", android.content.Context.MODE_PRIVATE) }
    var adultMode by remember { mutableStateOf(prefs.getBoolean("adult_mode", false)) }
    var autoUpdate by remember { mutableStateOf(true) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<Pair<String, String>?>(null) } // tag to apkUrl
    fun set(change: (AppSettings) -> AppSettings) { scope.launch { container.settings.update(change) } }

    fun checkForUpdates(silentIfLatest: Boolean = false) {
        if (checkingUpdate) return
        checkingUpdate = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url("https://api.github.com/repos/pdzroot/AninetBox/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .build()
                    val body = OkHttpClient().newCall(req).execute().use { it.body?.string().orEmpty() }
                    val json = AppJson.parseToJsonElement(body).jsonObject
                    val tag = json["tag_name"]?.jsonPrimitive?.content.orEmpty()
                    val assets = json["assets"]?.jsonArray.orEmpty()
                    val apkUrl = assets.firstOrNull()?.jsonObject?.get("browser_download_url")?.jsonPrimitive?.content
                        ?: json["html_url"]?.jsonPrimitive?.content.orEmpty()
                    tag to apkUrl
                }.getOrNull()
            }
            checkingUpdate = false
            if (result == null || result.first.isBlank()) {
                if (!silentIfLatest) Toast.makeText(context, "Could not check for updates.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val latestClean = result.first.removePrefix("v")
            if (latestClean != BuildConfig.VERSION_NAME && latestClean.isNotBlank()) {
                updateInfo = result
                // Post a real system notification for the available update when permitted.
                runCatching {
                    val nm = context.getSystemService(android.app.NotificationManager::class.java)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        nm.createNotificationChannel(
                            android.app.NotificationChannel("updates", "App Updates", android.app.NotificationManager.IMPORTANCE_DEFAULT),
                        )
                    }
                    val openIntent = android.app.PendingIntent.getActivity(
                        context, 0, Intent(Intent.ACTION_VIEW, Uri.parse(result.second)),
                        android.app.PendingIntent.FLAG_IMMUTABLE,
                    )
                    val notif = androidx.core.app.NotificationCompat.Builder(context, "updates")
                        .setSmallIcon(com.aninetbox.android.R.drawable.ic_download)
                        .setContentTitle("AninetBox Update Available (${result.first})")
                        .setContentText("Tap to download and install the latest version.")
                        .setContentIntent(openIntent)
                        .setAutoCancel(true)
                        .build()
                    nm.notify(2001, notif)
                }
            } else if (!silentIfLatest) {
                Toast.makeText(context, "You are on the latest version (${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(autoUpdate) {
        if (autoUpdate) checkForUpdates(silentIfLatest = true)
    }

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
            Group("Content")
            Toggle("Adult mode (18+)", adultMode) { enabled ->
                adultMode = enabled
                prefs.edit().putBoolean("adult_mode", enabled).apply()
            }
            Group("Updates")
            Toggle("Auto update", autoUpdate) { autoUpdate = it }
            ActionRow(if (checkingUpdate) "Checking for updates..." else "Check for updates") { checkForUpdates(silentIfLatest = false) }
            Group("Privacy")
            ActionRow("Clear search history") { confirmClear = "search" }
            ActionRow("Clear watch history") { confirmClear = "watch" }
            ActionRow("Privacy policy and About") { onNavigate(Routes.ABOUT) }
            Text("Version ${BuildConfig.VERSION_NAME}", Modifier.padding(8.dp))
        }
    }

    updateInfo?.let { (tag, url) ->
        AlertDialog(
            onDismissRequest = { updateInfo = null },
            title = { Text("Update Available ($tag)") },
            text = { Text("A new version of AninetBox is ready. Current version: ${BuildConfig.VERSION_NAME}.") },
            confirmButton = {
                TextButton(onClick = {
                    updateInfo = null
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }) { Text("Download & Install") }
            },
            dismissButton = { TextButton(onClick = { updateInfo = null }) { Text("Later") } },
        )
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
