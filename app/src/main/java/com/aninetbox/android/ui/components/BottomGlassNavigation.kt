package com.aninetbox.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** The five destinations, in this fixed order. Labels are for screen readers only and are never drawn. */
enum class Tab(val route: String, val description: String) {
    HOME("home", "Home"), MOVIES("movies", "Movies & TV"), ANIME("anime", "Anime"), DOWNLOAD("downloads", "Download"), PROFILE("profile", "Profile")
}

private val BarShape = RoundedCornerShape(28.dp)
private val ActivePillShape = RoundedCornerShape(16.dp)
private val BarBackground = Color(0xFF10121E)
private val ActivePillColor = Color(0xFF3E4268)
private val ActiveIconColor = Color(0xFFA0ABFF)
private val InactiveIconColor = Color(0xFF8C92A8)

@Composable
fun BottomGlassNavigation(selected: Tab, hazeState: HazeState, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .shadow(18.dp, BarShape)
            .clip(BarShape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = BarBackground,
                    tint = HazeTint(BarBackground.copy(alpha = 0.88f)),
                    blurRadius = 24.dp,
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.06f), BarShape)
            .height(68.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            val iconTint by animateColorAsState(
                if (active) ActiveIconColor else InactiveIconColor,
                animationSpec = tween(200),
                label = "tint",
            )
            val pillColor by animateColorAsState(
                if (active) ActivePillColor else Color.Transparent,
                animationSpec = tween(200),
                label = "pill",
            )
            Box(
                Modifier
                    .size(50.dp)
                    .clip(ActivePillShape)
                    .background(pillColor)
                    .selectable(selected = active, role = Role.Tab) { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (tab) {
                        Tab.HOME -> Icons.Outlined.Home
                        Tab.MOVIES -> Icons.Outlined.Movie
                        Tab.ANIME -> Icons.Outlined.LiveTv
                        Tab.DOWNLOAD -> Icons.Outlined.FileDownload
                        Tab.PROFILE -> Icons.Outlined.PersonOutline
                    },
                    contentDescription = tab.description,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
