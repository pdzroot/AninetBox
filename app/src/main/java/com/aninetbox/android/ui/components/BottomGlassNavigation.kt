package com.aninetbox.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aninetbox.android.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** The five destinations, in this fixed order. Labels are for screen readers only and are never drawn. */
enum class Tab(val route: String, val description: String) {
    HOME("home", "Home"), ANIME("anime", "Anime"), SEARCH("search", "Search"), DOWNLOAD("downloads", "Download"), PROFILE("profile", "Profile")
}

@Composable
fun BottomGlassNavigation(selected: Tab, hazeState: HazeState, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .shadow(20.dp, CircleShape)
            .clip(CircleShape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = MaterialTheme.colorScheme.background,
                    tint = HazeTint(Color(0xFF12142A).copy(alpha = 0.72f)),
                    blurRadius = 24.dp,
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .height(66.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            val tint by animateColorAsState(if (active) Color.White else Muted, label = "tint")
            val scale by animateFloatAsState(if (active) 1.12f else 1f, label = "scale")
            val glow by animateFloatAsState(if (active) 1f else 0f, label = "glow")
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Violet.copy(alpha = 0.75f * glow), Blue.copy(alpha = 0.18f * glow))))
                    .selectable(selected = active, role = Role.Tab) { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (tab) {
                        Tab.HOME -> Icons.Rounded.Home
                        Tab.ANIME -> Icons.Rounded.Movie
                        Tab.SEARCH -> Icons.Rounded.Search
                        Tab.DOWNLOAD -> Icons.Rounded.Download
                        Tab.PROFILE -> Icons.Rounded.Person
                    },
                    contentDescription = tab.description, tint = tint, modifier = Modifier.scale(scale),
                )
            }
        }
    }
}
