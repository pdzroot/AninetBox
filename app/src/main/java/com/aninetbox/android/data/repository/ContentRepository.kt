package com.aninetbox.android.data.repository

import com.aninetbox.android.core.api.*
import com.aninetbox.android.core.database.LibraryDao
import com.aninetbox.android.core.database.MyVideoEntity
import com.aninetbox.android.core.network.AppJson
import com.aninetbox.android.data.datasource.OpenMovies
import com.aninetbox.android.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.*
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

class ContentRepository(
    private val api: AniListApi,
    private val dao: LibraryDao,
    private val titleLanguage: suspend () -> String,
) {
    private val cache = ConcurrentHashMap<String, Pair<Long, JsonObject>>()

    val myVideos: Flow<List<Content>> = dao.myVideos().map { groupVideos(it) }

    fun clearCache() = cache.clear()

    private suspend fun fetch(query: String, variables: JsonObject): JsonObject {
        val key = query + variables
        cache[key]?.let { (time, data) -> if (System.currentTimeMillis() - time < ApiConfig.CACHE_TTL_MS) return data }
        val response = api.query(GraphQlRequest(query, variables))
        val data = response.data ?: error(response.errors?.firstOrNull()?.message ?: "Empty response")
        cache[key] = System.currentTimeMillis() to data
        return data
    }

    private fun JsonObject.page(name: String): PageDto =
        this[name]?.let { AppJson.decodeFromJsonElement(PageDto.serializer(), it) } ?: PageDto()

    suspend fun home(): HomeFeed {
        val now = Calendar.getInstance()
        val season = listOf("WINTER", "SPRING", "SUMMER", "FALL")[now.get(Calendar.MONTH) / 3]
        val data = fetch(Queries.HOME, buildJsonObject { put("season", season); put("year", now.get(Calendar.YEAR)) })
        val lang = titleLanguage()
        fun list(name: String) = data.page(name).media.map { it.toContent(lang) }
        return HomeFeed(list("trending"), list("popular"), list("latest"), list("movies"), list("web"))
    }

    suspend fun browse(filters: Filters, page: Int, search: String? = null, genres: List<String>? = null): ContentPage {
        when (filters.category) {
            Category.MOVIES -> return ContentPage(localFilter(OpenMovies.all, filters, search), false)
            Category.MY_VIDEOS -> return ContentPage(localFilter(myVideos.first(), filters, search), false)
            else -> Unit
        }
        val formats = when (filters.category) {
            Category.ANIME -> listOf("TV", "TV_SHORT")
            Category.ANIME_MOVIES -> listOf("MOVIE")
            Category.WEB_SERIES -> listOf("ONA")
            else -> null
        }
        val sort = when (filters.sort) {
            SortBy.POPULAR -> "POPULARITY_DESC"
            SortBy.LATEST -> "START_DATE_DESC"
            SortBy.AZ -> "TITLE_ROMAJI"
            SortBy.TRENDING -> "TRENDING_DESC"
        }
        // AniList treats an explicit null as a filter value, so unset variables are omitted.
        val variables = buildJsonObject {
            put("page", page)
            put("sort", buildJsonArray { add(if (search != null) "SEARCH_MATCH" else sort) })
            formats?.let { list -> put("formats", buildJsonArray { list.forEach { add(it) } }) }
            filters.year?.let { put("year", it) }
            filters.genre?.let { put("genre", it) }
            genres?.let { list -> put("genres", buildJsonArray { list.forEach { add(it) } }) }
            search?.let { put("search", it) }
        }
        val result = fetch(Queries.BROWSE, variables).page("Page")
        val lang = titleLanguage()
        return ContentPage(result.media.map { it.toContent(lang) }, result.pageInfo?.hasNextPage == true)
    }

    /** Matches in the bundled films and the user's own videos; works offline. */
    suspend fun searchLocal(query: String): List<Content> = localFilter(OpenMovies.all + myVideos.first(), Filters(), query)

    suspend fun details(id: String): Content {
        OpenMovies.all.firstOrNull { it.id == id }?.let { return it }
        if (id.startsWith("own-")) return myVideos.first().firstOrNull { it.id == id } ?: error("This video was removed.")
        val mediaId = id.removePrefix("al-").toIntOrNull() ?: error("Unknown title.")
        val data = fetch(Queries.DETAILS, buildJsonObject { put("id", mediaId) })
        val media = data["Media"]?.let { AppJson.decodeFromJsonElement(MediaDto.serializer(), it) } ?: error("Title not found.")
        val seasons = seasonsOf(media)
        val seasonNumber = seasons.indexOfFirst { it.contentId == id }.let { if (it < 0) 1 else it + 1 }
        val numberPattern = Regex("""Episode\s+(\d+)""", RegexOption.IGNORE_CASE)
        val episodes = media.streamingEpisodes.orEmpty()
            .filter { it.url?.startsWith("http") == true }
            .mapIndexed { index, dto ->
                val title = dto.title?.takeIf { it.isNotBlank() } ?: "Episode ${index + 1}"
                val number = numberPattern.find(title)?.groupValues?.get(1)?.toIntOrNull() ?: (index + 1)
                Episode("$id-$number-$index", seasonNumber, number, title, dto.thumbnail, externalUrl = dto.url?.https())
            }
            .sortedBy { it.number }
        return media.toContent(titleLanguage()).copy(
            trailerUrl = media.trailer?.takeIf { it.site == "youtube" && it.id != null }?.let { "https://www.youtube.com/watch?v=${it.id}" },
            // These are official provider pages, not direct video streams. The UI opens
            // them in the app's WebView; they must never be passed to Media3 as sources.
            links = media.externalLinks.orEmpty()
                .filter { it.type == "STREAMING" && it.site != null && it.url?.startsWith("http") == true }
                .map { WatchLink(it.site!!, it.url!!.https()) }
                .distinctBy { it.url },
            episodes = episodes,
            seasons = seasons,
        )
    }

    /** AniList stores each season as its own entry, linked by PREQUEL and SEQUEL relations. */
    private fun seasonsOf(root: MediaDto): List<SeasonRef> {
        val series = setOf("TV", "TV_SHORT", "ONA")
        if (root.format !in series) return emptyList()
        val found = LinkedHashMap<Int, MediaDto>()
        fun walk(node: MediaDto) {
            if (node.format in series) found.putIfAbsent(node.id, node)
            node.relations?.edges.orEmpty()
                .filter { it.relationType == "PREQUEL" || it.relationType == "SEQUEL" }
                .mapNotNull { it.node }
                .forEach(::walk)
        }
        walk(root)
        if (found.size < 2) return emptyList()
        return found.values
            .sortedBy { (it.startDate?.year ?: 9999) * 100 + (it.startDate?.month ?: 0) }
            .mapIndexed { i, m -> SeasonRef("al-${m.id}", "Season ${i + 1}", m.startDate?.year) }
    }

    private fun localFilter(items: List<Content>, filters: Filters, search: String?): List<Content> {
        val result = items.filter {
            (search == null || it.title.contains(search, ignoreCase = true)) &&
                (filters.year == null || it.year == filters.year) &&
                (filters.genre == null || filters.genre in it.genres)
        }
        return when (filters.sort) {
            SortBy.AZ -> result.sortedBy { it.title.lowercase() }
            SortBy.LATEST -> result.sortedByDescending { it.year ?: 0 }
            else -> result
        }
    }

    private fun groupVideos(rows: List<MyVideoEntity>): List<Content> =
        rows.groupBy { it.title.trim().lowercase() }.map { (key, videos) ->
            val id = "own-" + key.hashCode().toUInt().toString(16)
            val poster = videos.firstNotNullOfOrNull { it.poster }
            Content(
                id = id, title = videos.first().title, type = ContentType.MY_VIDEO, poster = poster, backdrop = poster,
                description = "Added by you.", episodeCount = videos.size,
                episodes = videos.sortedWith(compareBy({ it.season }, { it.episode })).map {
                    Episode("own-video-${it.id}", it.season, it.episode, "Episode ${it.episode}", poster, listOf(VideoSource("Server 1", it.url)))
                },
            )
        }

    private fun String.https() = replaceFirst("http://", "https://")

    private fun MediaDto.toContent(language: String): Content {
        val t = title
        val main = when (language) {
            "romaji" -> t?.romaji ?: t?.english
            "native" -> t?.native ?: t?.romaji
            else -> t?.english ?: t?.romaji
        } ?: t?.native ?: "Untitled"
        val poster = coverImage?.extraLarge ?: coverImage?.large
        return Content(
            id = "al-$id",
            title = main,
            altTitle = listOfNotNull(t?.romaji, t?.english, t?.native).firstOrNull { it != main },
            type = when (format) {
                "MOVIE" -> ContentType.ANIME_MOVIE
                "ONA" -> ContentType.WEB_SERIES
                else -> ContentType.ANIME
            },
            poster = poster,
            backdrop = bannerImage ?: poster,
            description = description.orEmpty().replace(Regex("<[^>]*>"), "").trim(),
            year = seasonYear ?: startDate?.year,
            genres = genres.orEmpty(),
            rating = averageScore,
            episodeCount = episodes,
            durationMin = duration,
        )
    }
}
