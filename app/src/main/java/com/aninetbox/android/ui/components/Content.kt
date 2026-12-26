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
fun FeaturedBanner(items: List<Content>, inList: Set<String>, onOpen: (String) -> Unit, onToggleList: (Content) -> Unit) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    LaunchedEffect(pager.settledPage, items.size) {
        delay(6000)
        pager.animateScrollToPage((pager.settledPage + 1) % items.size)
    }
    HorizontalPager(pager, Modifier.fillMaxWidth().height(500.dp)) { page ->
        val item = items[page]
        Box(Modifier.fillMaxSize().clickable { onOpen(item.id) }) {
            // Portrait artwork fills a tall banner better than AniList's very wide banner image.
            Artwork(item.poster ?: item.backdrop, item.title, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(0.55f), 0.3f to Color.Transparent, 1f to MaterialTheme.colorScheme.background)))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                Text(item.title, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(item.year?.toString(), item.genres.take(2).joinToString(", ").ifBlank { null }, item.ratingText()?.let { "★ $it" }).joinToString("  •  "),
                    color = Cyan, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 6.dp),
                )
                Text(item.description, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White.copy(0.75f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientPlayButton(if (item.isPlayable) "Play Now" else "View Details", { onOpen(item.id) })
                    val saved = item.id in inList
                    GlassButton("My List", { onToggleList(item) }, icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add)
                }
            }
        }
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
