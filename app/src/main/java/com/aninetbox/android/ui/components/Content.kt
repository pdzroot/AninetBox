package com.aninetbox.android.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aninetbox.android.domain.model.*
import com.aninetbox.android.ui.theme.*
import kotlinx.coroutines.delay

fun Content.subtitle(): String = listOfNotNull(year?.toString(), type.label).joinToString(" · ")

fun Content.ratingText(): String? = rating?.let { "%.1f".format(it / 10f) }

/** Poster with a title fallback when the artwork is missing or broken. */
@Composable
fun Artwork(url: String?, title: String, modifier: Modifier) {
    Box(modifier.background(CardColor), contentAlignment = Alignment.Center) {
        Text(title, color = Muted, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(8.dp))
        if (url != null) AsyncImage(url, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun PremiumPosterCard(
    title: String, poster: String?, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    rating: String? = null, badge: String? = null, progress: Float? = null,
) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).border(1.dp, Color.White.copy(0.08f), RoundedCornerShape(16.dp))) {
            Artwork(poster, title, Modifier.fillMaxSize())
            rating?.let {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(0.65f)).padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Star, null, tint = Color(0xFFFFC857), modifier = Modifier.size(12.dp))
                    Text(" $it", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            badge?.let {
                Text(
                    it, style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape).background(AccentBrush).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            progress?.let {
                LinearProgressIndicator(progress = { it }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = Cyan)
            }
        }
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
        Text(subtitle, maxLines = 1, color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
    }
}

@Composable
fun ContentPoster(content: Content, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    PremiumPosterCard(
        content.title, content.poster, content.subtitle(), { onOpen(content.id) }, modifier,
        rating = content.ratingText(), badge = if (content.isPlayable) "PLAY" else null,
    )
}

@Composable
fun SectionTitle(title: String, onViewAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp, 18.dp).clip(CircleShape).background(AccentBrush))
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
        if (onViewAll != null) TextButton(onClick = onViewAll) { Text("View All") }
        else Spacer(Modifier.height(48.dp))
    }
}

@Composable
fun ContentCarousel(title: String, items: List<Content>, onOpen: (String) -> Unit, onViewAll: (() -> Unit)? = null) {
    if (items.isEmpty()) return
    Column {
        SectionTitle(title, onViewAll)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { ContentPoster(it, onOpen, Modifier.width(124.dp)) }
        }
    }
}

@Composable
fun FeaturedBanner(
    items: List<Content>,
    inList: Set<String>,
    onOpen: (String) -> Unit,
    addTopSpacing: Boolean = true,
    onToggleList: (Content) -> Unit,
) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    val cardShape = RoundedCornerShape(20.dp)
    val badgePurple = Color(0xFF8B5CF6)

    LaunchedEffect(pager.settledPage, items.size) {
        delay(6000)
        pager.animateScrollToPage((pager.settledPage + 1) % items.size)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .then(if (addTopSpacing) Modifier.statusBarsPadding().padding(top = 60.dp) else Modifier.padding(top = 6.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth().height(236.dp),
        ) { page ->
            val item = items[page]
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(cardShape)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape)
                    .clickable { onOpen(item.id) },
            ) {
                Artwork(item.backdrop ?: item.poster, item.title, Modifier.fillMaxSize())
                // Smooth dark gradient for crisp text legibility.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.18f),
                            0.45f to Color.Black.copy(alpha = 0.35f),
                            1.0f to Color(0xFF0E0D1B).copy(alpha = 0.94f),
                        ),
                    ),
                )
                // Top-right rating pill badge.
                item.ratingText()?.let { rating ->
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgePurple)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Star, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Text(rating, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
                // Bottom-left content matching reference screenshot.
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(badgePurple)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Trending", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            item.genres.take(2).joinToString(" • ").ifBlank { null },
                            item.year?.toString(),
                        ).joinToString(" • "),
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item.episodeCount?.takeIf { it > 0 }?.let { eps ->
                            HeroInfoChip(Icons.Rounded.VideoLibrary, "$eps Episodes")
                        }
                        item.durationMin?.takeIf { it > 0 }?.let { min ->
                            HeroInfoChip(Icons.Rounded.Schedule, "$min min")
                        }
                        HeroInfoChip(Icons.Rounded.Tv, item.type.label.uppercase())
                    }
                }
            }
        }
        // Centered pager dots below the rounded card.
        if (items.size > 1) {
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(items.size) { index ->
                    val active = pager.currentPage == index
                    Box(
                        Modifier
                            .height(5.dp)
                            .width(if (active) 20.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (active) badgePurple else Color.White.copy(alpha = 0.30f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroInfoChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(12.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun SeasonSelector(seasons: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(seasons, key = { it.first }) { (key, label) -> CategoryPill(label, key == selected) { onSelect(key) } }
    }
}

@Composable
fun EpisodeCard(episode: Episode, progress: Float?, duration: String?, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass().clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            Artwork(episode.thumbnail, "${episode.number}", Modifier.fillMaxSize())
            progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = Cyan) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(episode.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(
                listOfNotNull("Episode ${episode.number}", duration, if (episode.externalUrl != null) "Opens official site" else null).joinToString(" · "),
                color = Muted, style = MaterialTheme.typography.labelSmall,
            )
        }
        trailing()
    }
}
