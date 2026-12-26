package com.aninetbox.android.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aninetbox.android.LocalContainer
import com.aninetbox.android.data.repository.AppSettings
import com.aninetbox.android.navigation.Routes
import com.aninetbox.android.ui.components.*
import com.aninetbox.android.ui.theme.AccentBrush
import com.aninetbox.android.ui.theme.Muted
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(onNavigate: (String) -> Unit, onDownloads: () -> Unit) {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    var editing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalBottomPadding.current)) {
        ScreenHeader("Profile")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().glass().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(68.dp).clip(CircleShape).background(AccentBrush), contentAlignment = Alignment.Center) {
                    Text(settings.profileName.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(settings.profileName, style = MaterialTheme.typography.titleLarge)
                    Text("Saved on this device", color = Muted, style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, "Edit profile") }
            }
            ProfileMenuCard("Watch History", Icons.Rounded.History) { onNavigate(Routes.HISTORY) }
            ProfileMenuCard("My List", Icons.Rounded.Bookmark) { onNavigate(Routes.MY_LIST) }
            ProfileMenuCard("Continue Watching", Icons.Rounded.PlayCircle) { onNavigate(Routes.CONTINUE) }
            ProfileMenuCard("Downloads", Icons.Rounded.Download, onDownloads)
            ProfileMenuCard("Settings", Icons.Rounded.Settings) { onNavigate(Routes.SETTINGS) }
            ProfileMenuCard("About AninetBox", Icons.Rounded.Info) { onNavigate(Routes.ABOUT) }
        }
    }

    if (editing) {
        var name by remember { mutableStateOf(settings.profileName) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Profile name") },
            text = { OutlinedTextField(name, { name = it.take(30) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch { container.settings.update { it.copy(profileName = name.trim()) } }
                    editing = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
