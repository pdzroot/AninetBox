package com.aninetbox.android.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.aninetbox.android.domain.model.Category
import com.aninetbox.android.domain.model.SortBy
import com.aninetbox.android.ui.anime.ExploreScreen
import com.aninetbox.android.ui.components.BottomGlassNavigation
import com.aninetbox.android.ui.components.LocalBottomPadding
import com.aninetbox.android.ui.components.Tab
import com.aninetbox.android.ui.details.DetailsScreen
import com.aninetbox.android.ui.downloads.DownloadsScreen
import com.aninetbox.android.ui.history.HistoryScreen
import com.aninetbox.android.ui.home.HomeScreen
import com.aninetbox.android.ui.mylist.MyListScreen
import com.aninetbox.android.ui.player.PlayerScreen
import com.aninetbox.android.ui.profile.ProfileScreen
import com.aninetbox.android.ui.search.SearchScreen
import com.aninetbox.android.ui.settings.AboutScreen
import com.aninetbox.android.ui.settings.SettingsScreen
import com.aninetbox.android.ui.watch.OfficialWatchScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

object Routes {
    const val SEARCH = "search"
    const val HISTORY = "history"
    const val CONTINUE = "continue"
    const val MY_LIST = "mylist"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    fun details(id: String) = "details/${Uri.encode(id)}"
    fun player(contentId: String, episodeId: String) = "player/${Uri.encode(contentId)}/${Uri.encode(episodeId)}"
    fun officialWatch(title: String, url: String) = "official-watch?title=${Uri.encode(title)}&url=${Uri.encode(url)}"
    fun browse(category: Category, sort: SortBy) = "browse/${category.name}/${sort.name}"
}

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var selected by rememberSaveable { mutableStateOf(Tab.HOME) }
    LaunchedEffect(route) { Tab.entries.firstOrNull { it.route == route }?.let { selected = it } }

    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("aninetbox_prefs", android.content.Context.MODE_PRIVATE) }
    var showNotice by remember { mutableStateOf(!prefs.getBoolean("accepted_notice", false)) }
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) {}

    val hazeState = remember { HazeState() }
    val fullscreen = route?.startsWith("player") == true || route?.startsWith("official-watch") == true
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp

    fun selectTab(tab: Tab) {
        if (tab == selected && route != tab.route && nav.popBackStack(tab.route, false)) return
        selected = tab
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val open: (String) -> Unit = { nav.navigate(Routes.details(it)) }
    val play: (String, String) -> Unit = { content, episode -> nav.navigate(Routes.player(content, episode)) }
    val go: (String) -> Unit = { nav.navigate(it) }
    val back: () -> Unit = { nav.popBackStack() }

    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBottomPadding provides bottom) {
                NavHost(
                    nav, startDestination = Tab.HOME.route,
                    modifier = Modifier.fillMaxSize().hazeSource(hazeState),
                    enterTransition = { fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.97f) },
                    exitTransition = { fadeOut(tween(180)) },
                ) {
                    composable(Tab.HOME.route) { HomeScreen(open, play, go, { go(Routes.SEARCH) }, { selectTab(Tab.PROFILE) }) }
                    composable(Tab.MOVIES.route) {
                        ExploreScreen(
                            onOpen = open,
                            category = Category.MOVIES,
                            mode = "movies",
                            onSearch = { go(Routes.SEARCH) },
                            onHistory = { go(Routes.HISTORY) },
                            onSettings = { go(Routes.SETTINGS) },
                            onProfile = { selectTab(Tab.PROFILE) },
                        )
                    }
                    composable(Tab.ANIME.route) {
                        ExploreScreen(
                            onOpen = open,
                            category = Category.ANIME,
                            mode = "anime",
                            onSearch = { go(Routes.SEARCH) },
                            onHistory = { go(Routes.HISTORY) },
                            onSettings = { go(Routes.SETTINGS) },
                            onProfile = { selectTab(Tab.PROFILE) },
                        )
                    }
                    composable(Tab.DOWNLOAD.route) { DownloadsScreen(play) }
                    composable(Tab.PROFILE.route) { ProfileScreen(go, { selectTab(Tab.DOWNLOAD) }) }
                    composable(Routes.SEARCH) { SearchScreen(open) }
                    composable(Routes.HISTORY) { HistoryScreen(false, play, back) }
                    composable(Routes.CONTINUE) { HistoryScreen(true, play, back) }
                    composable(Routes.MY_LIST) { MyListScreen(open, back) }
                    composable(Routes.SETTINGS) { SettingsScreen(back, go) }
                    composable(Routes.ABOUT) { AboutScreen(back) }
                    composable("browse/{category}/{sort}") {
                        val category = Category.valueOf(it.arguments?.getString("category") ?: Category.ALL.name)
                        val sort = SortBy.valueOf(it.arguments?.getString("sort") ?: SortBy.POPULAR.name)
                        ExploreScreen(open, category, sort, back)
                    }
                    composable("details/{id}") {
                        DetailsScreen(it.arguments?.getString("id").orEmpty(), play, { title, url ->
                            nav.navigate(Routes.officialWatch(title, url))
                        }, back)
                    }
                    composable(
                        "official-watch?title={title}&url={url}",
                        arguments = listOf(
                            navArgument("title") { type = NavType.StringType },
                            navArgument("url") { type = NavType.StringType },
                        ),
                    ) {
                        OfficialWatchScreen(
                            it.arguments?.getString("title").orEmpty(),
                            it.arguments?.getString("url").orEmpty(),
                            back,
                        )
                    }
                    composable("player/{contentId}/{episodeId}") {
                        PlayerScreen(
                            it.arguments?.getString("contentId").orEmpty(),
                            it.arguments?.getString("episodeId").orEmpty(),
                            onBack = back,
                            onOpenDownloads = { nav.navigate(Tab.DOWNLOAD.route) },
                        )
                    }
                }
            }
            if (!fullscreen) BottomGlassNavigation(selected, hazeState, ::selectTab, Modifier.align(Alignment.BottomCenter))
            if (showNotice) {
                androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(androidx.compose.ui.graphics.Color(0xFF14151C))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Color(0xFF262730)),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                Icons.Rounded.Gavel,
                                null,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        androidx.compose.material3.Text(
                            "Responsible Use",
                            style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        )
                        androidx.compose.material3.Text(
                            "AninetBox helps you discover and play media from third-party services. AninetBox does not store third-party video files on its servers.",
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(androidx.compose.ui.graphics.Color(0xFF1E1F28))
                                .padding(14.dp),
                        ) {
                            androidx.compose.material3.Text(
                                "Use AninetBox only in accordance with applicable law and any terms that apply to you. AninetBox responds to valid copyright complaints and may disable identified content or access paths when appropriate.",
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                        androidx.compose.material3.Button(
                            onClick = {
                                prefs.edit().putBoolean("accepted_notice", true).apply()
                                showNotice = false
                                if (android.os.Build.VERSION.SDK_INT >= 33) {
                                    notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = androidx.compose.ui.graphics.Color.White,
                                contentColor = androidx.compose.ui.graphics.Color.Black,
                            ),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            androidx.compose.material3.Text("I Understand", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                        androidx.compose.material3.TextButton(
                            onClick = {
                                prefs.edit().putBoolean("accepted_notice", true).apply()
                                showNotice = false
                                nav.navigate(Routes.ABOUT)
                            },
                        ) {
                            androidx.compose.material3.Text("View Terms of Service", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f))
                        }
                    }
                }
            }
        }
    }
}
