package com.aninetbox.android.domain.model

enum class ContentType(val label: String) {
    ANIME("Anime"), ANIME_MOVIE("Anime Movie"), MOVIE("Movie"), WEB_SERIES("Web Series"), MY_VIDEO("My Video")
}

data class SubtitleTrack(val label: String, val language: String?, val url: String)
data class VideoSource(
    val name: String,
    val url: String,
    val isHls: Boolean = false,
    val subtitles: List<SubtitleTrack> = emptyList(),
)
data class WatchLink(val site: String, val url: String)
data class SeasonRef(val contentId: String, val label: String, val year: Int?)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val thumbnail: String? = null,
    val sources: List<VideoSource> = emptyList(),
    val externalUrl: String? = null,
)

data class Content(
    val id: String,
    val title: String,
    val type: ContentType,
    val altTitle: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val description: String = "",
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val rating: Int? = null,
    val episodeCount: Int? = null,
    val durationMin: Int? = null,
    val language: String? = null,
    val credit: String? = null,
    val trailerUrl: String? = null,
    val links: List<WatchLink> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val seasons: List<SeasonRef> = emptyList(),
) {
    val isPlayable: Boolean get() = episodes.any { it.sources.isNotEmpty() }
    /** True when the title can be played internally (either direct sources or AninetBox API stream resolution). */
    val canStreamInternally: Boolean get() =
        isPlayable || ((id.startsWith("al-") || id.startsWith("tmdb-movie-") || id.startsWith("tmdb-tv-")) && episodes.isNotEmpty())
}

data class ContentPage(val items: List<Content>, val hasNext: Boolean)

data class HomeFeed(
    val trending: List<Content>,
    val popular: List<Content>,
    val latest: List<Content>,
    val animeMovies: List<Content>,
    val webSeries: List<Content>,
)

enum class Category(val label: String) {
    ALL("All"), ANIME("Anime"), ANIME_MOVIES("Anime Movies"), MOVIES("Movies"), WEB_SERIES("Web Series"), MY_VIDEOS("My Videos")
}

enum class SortBy(val label: String) { POPULAR("Popular"), LATEST("Latest"), AZ("A-Z"), TRENDING("Trending") }

data class Filters(
    val category: Category = Category.ALL,
    val sort: SortBy = SortBy.POPULAR,
    val year: Int? = null,
    val genre: String? = null,
)
