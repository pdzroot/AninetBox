package com.aninetbox.android.data.repository

import com.aninetbox.android.core.api.*
import com.aninetbox.android.core.database.LibraryDao
import com.aninetbox.android.core.database.MyVideoEntity
import com.aninetbox.android.core.network.AppJson
import com.aninetbox.android.data.datasource.OpenMovies
import com.aninetbox.android.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class ContentRepository(
    private val api: AniListApi,
    private val dao: LibraryDao,
    private val titleLanguage: suspend () -> String,
) {
    private val cache = ConcurrentHashMap<String, Pair<Long, JsonObject>>()
    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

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
            Category.MOVIES -> {
                if (search != null) {
                    val tmdbMovies = runCatching { searchTmdb(search, "movie") }.getOrDefault(emptyList())
                    val combined = (tmdbMovies + localFilter(OpenMovies.all, filters, search)).distinctBy { it.id }
                    return ContentPage(combined, false)
                }
                val indiaMovies = runCatching { trendingIndia("movie") }.getOrDefault(emptyList())
                val indiaTv = runCatching { trendingIndia("tv") }.getOrDefault(emptyList())
                val combined = (indiaMovies + indiaTv + localFilter(OpenMovies.all, filters, null)).distinctBy { it.id }
                return ContentPage(combined, false)
            }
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

    /** Matches in the bundled films, user's own videos, and real TMDB movies/TV shows. */
    suspend fun searchLocal(query: String): List<Content> {
        val local = localFilter(OpenMovies.all + myVideos.first(), Filters(), query)
        val movies = runCatching { searchTmdb(query, "movie") }.getOrDefault(emptyList())
        val tv = runCatching { searchTmdb(query, "tv") }.getOrDefault(emptyList())
        return (movies + tv + local).distinctBy { it.id }
    }

    /** Fetches live India trending movies or TV shows from the AninetBox API. */
    suspend fun trendingIndia(type: String = "all"): List<Content> = withContext(Dispatchers.IO) {
        val url = "${ApiConfig.STREAM_BASE_URL}/api/trending/india?type=$type"
        val request = Request.Builder().url(url).get().build()
        val body = streamClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) return@withContext emptyList()
        val dto = AppJson.decodeFromString(TrendingIndiaResponseDto.serializer(), body)
        val items = dto.results.ifEmpty { dto.data?.results.orEmpty() }
        items.mapNotNull { item ->
            val tmdbId = item.tmdbId ?: item.id.takeIf { it > 0 } ?: return@mapNotNull null
            val isTv = item.type.equals("tv", ignoreCase = true)
            val prefix = if (isTv) "tmdb-tv-" else "tmdb-movie-"
            val cType = if (isTv) ContentType.WEB_SERIES else ContentType.MOVIE
            val id = "$prefix$tmdbId"
            val poster = item.poster
            val backdrop = item.backdrop ?: poster
            Content(
                id = id,
                title = item.title.ifBlank { "Untitled" },
                type = cType,
                poster = poster,
                backdrop = backdrop,
                description = item.overview.orEmpty(),
                year = item.year?.toIntOrNull(),
                rating = item.rating?.let { (it * 10).toInt() },
                episodes = listOf(Episode("$id-1", 1, 1, if (isTv) "Episode 1" else "Full Movie", backdrop ?: poster)),
            )
        }
    }

    /** Searches real TMDB movies or TV shows via the AninetBox API. */
    suspend fun searchTmdb(query: String, type: String): List<Content> = withContext(Dispatchers.IO) {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val url = "${ApiConfig.STREAM_BASE_URL}/api/search?query=$encoded&type=$type"
        val request = Request.Builder().url(url).get().build()
        val body = streamClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            response.body?.string().orEmpty()
        }
        if (body.isBlank()) return@withContext emptyList()
        val dto = AppJson.decodeFromString(TmdbSearchResponseDto.serializer(), body)
        dto.results.map { item ->
            val hdPoster = item.poster?.replace("/w185/", "/w500/")
            val prefix = if (type == "tv") "tmdb-tv-" else "tmdb-movie-"
            val cType = if (type == "tv") ContentType.WEB_SERIES else ContentType.MOVIE
            val id = "$prefix${item.id}"
            Content(
                id = id,
                title = item.title.ifBlank { "Untitled" },
                type = cType,
                poster = hdPoster,
                backdrop = hdPoster,
                year = item.year?.toIntOrNull(),
                episodes = listOf(Episode("$id-1", 1, 1, if (type == "tv") "Episode 1" else "Full Movie", hdPoster)),
            )
        }
    }

    suspend fun details(id: String): Content {
        OpenMovies.all.firstOrNull { it.id == id }?.let { return it }
        if (id.startsWith("own-")) return myVideos.first().firstOrNull { it.id == id } ?: error("This video was removed.")
        if (id.startsWith("tmdb-movie-") || id.startsWith("tmdb-tv-")) {
            val isTv = id.startsWith("tmdb-tv-")
            val tmdbId = id.removePrefix(if (isTv) "tmdb-tv-" else "tmdb-movie-").toIntOrNull()
                ?: error("Unknown TMDB title.")
            val metaUrl = if (isTv) "${ApiConfig.STREAM_BASE_URL}/api/tv/play?tmdb_id=$tmdbId&season=1&episode=1&audio=en"
            else "${ApiConfig.STREAM_BASE_URL}/api/movie/play?tmdb_id=$tmdbId&audio=en"
            val meta = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(metaUrl).get().build()
                    val body = streamClient.newCall(req).execute().use { it.body?.string().orEmpty() }
                    AppJson.decodeFromString(TmdbPlayMetaDto.serializer(), body)
                }.getOrNull()
            }
            val title = meta?.title?.takeIf { it.isNotBlank() } ?: if (isTv) "TV Show #$tmdbId" else "Movie #$tmdbId"
            val poster = meta?.poster
            val backdrop = meta?.backdrop ?: poster
            val tvEpisodes = if (isTv) {
                val realSeasons = meta?.seasons.orEmpty()
                    .filter { it.season_number > 0 && it.episode_count > 0 }
                    .sortedBy { it.season_number }
                if (realSeasons.isNotEmpty()) {
                    realSeasons.flatMap { s ->
                        val epThumb = s.poster_path?.let { "https://image.tmdb.org/t/p/w500$it" } ?: backdrop ?: poster
                        (1..s.episode_count.coerceAtMost(200)).map { ep ->
                            Episode("$id-s${s.season_number}-e$ep", s.season_number, ep, "Episode $ep", epThumb)
                        }
                    }
                } else {
                    listOf(Episode("$id-1", 1, 1, "Episode 1", backdrop ?: poster))
                }
            } else {
                listOf(Episode("$id-1", 1, 1, "Full Movie", backdrop ?: poster))
            }
            return Content(
                id = id,
                title = title,
                type = if (isTv) ContentType.WEB_SERIES else ContentType.MOVIE,
                poster = poster,
                backdrop = backdrop,
                description = meta?.overview.orEmpty(),
                year = meta?.year?.toIntOrNull(),
                episodes = tvEpisodes,
            )
        }
        val mediaId = id.removePrefix("al-").toIntOrNull() ?: error("Unknown title.")
        val data = fetch(Queries.DETAILS, buildJsonObject { put("id", mediaId) })
        val media = data["Media"]?.let { AppJson.decodeFromJsonElement(MediaDto.serializer(), it) } ?: error("Title not found.")
        val seasons = seasonsOf(media)
        val seasonNumber = seasons.indexOfFirst { it.contentId == id }.let { if (it < 0) 1 else it + 1 }
        val numberPattern = Regex("""Episode\s+(\d+)""", RegexOption.IGNORE_CASE)
        val streamingEps = media.streamingEpisodes.orEmpty()
            .filter { it.url?.startsWith("http") == true }
            .mapIndexed { index, dto ->
                val title = dto.title?.takeIf { it.isNotBlank() } ?: "Episode ${index + 1}"
                val number = numberPattern.find(title)?.groupValues?.get(1)?.toIntOrNull() ?: (index + 1)
                Episode("$id-$number-$index", seasonNumber, number, title, dto.thumbnail, externalUrl = dto.url?.https())
            }
            .sortedBy { it.number }
        val fallbackPoster = media.bannerImage ?: media.coverImage?.extraLarge ?: media.coverImage?.large
        val episodes = when {
            streamingEps.isNotEmpty() -> streamingEps
            media.format == "MOVIE" -> listOf(Episode("$id-1", 1, 1, "Full Movie", fallbackPoster))
            (media.episodes ?: 0) > 0 -> (1..media.episodes!!.coerceAtMost(200)).map { n ->
                Episode("$id-$n", seasonNumber, n, "Episode $n", fallbackPoster)
            }
            else -> listOf(Episode("$id-1", seasonNumber, 1, "Episode 1", fallbackPoster))
        }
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
        val allowed = if (root.format == "TV") setOf("TV") else setOf("TV", "TV_SHORT", "ONA")
        if (root.format !in allowed) return emptyList()
        val found = LinkedHashMap<Int, MediaDto>()
        fun walk(node: MediaDto) {
            if (node.format in allowed) found.putIfAbsent(node.id, node)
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

    /** Resolves playable HLS/multi-server streams from the AninetBox API for anime, movies, and TV shows. */
    suspend fun resolveEpisodeSources(contentId: String, episode: Episode, audio: String = "ja"): List<VideoSource> =
        withContext(Dispatchers.IO) {
            val url = when {
                contentId.startsWith("al-") -> {
                    val anilistId = contentId.removePrefix("al-").toIntOrNull()
                        ?: error("Unsupported anime ID for streaming.")
                    "${ApiConfig.STREAM_BASE_URL}/api/anime/play?anilistId=$anilistId&episode=${episode.number}&audio=$audio"
                }
                contentId.startsWith("tmdb-movie-") -> {
                    val tmdbId = contentId.removePrefix("tmdb-movie-").toIntOrNull()
                        ?: error("Unsupported movie ID for streaming.")
                    "${ApiConfig.STREAM_BASE_URL}/api/movie/play?tmdb_id=$tmdbId&audio=$audio"
                }
                contentId.startsWith("tmdb-tv-") -> {
                    val tmdbId = contentId.removePrefix("tmdb-tv-").toIntOrNull()
                        ?: error("Unsupported TV ID for streaming.")
                    "${ApiConfig.STREAM_BASE_URL}/api/tv/play?tmdb_id=$tmdbId&season=${episode.season}&episode=${episode.number}&audio=$audio"
                }
                else -> error("Unsupported title ID for streaming.")
            }
            val request = Request.Builder().url(url).get().build()
            val body = streamClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Stream server returned HTTP ${response.code}.")
                response.body?.string().orEmpty()
            }
            if (body.isBlank()) error("Empty response from stream server.")
            val dto = AppJson.decodeFromString(AnimePlayResponseDto.serializer(), body)
            if (!dto.success) error(dto.error ?: dto.message ?: "No stream available for this episode.")

            val resolved = mutableListOf<VideoSource>()
            val seen = mutableSetOf<String>()

            fun normalizeUrl(raw: String?): String? {
                val u = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                return when {
                    u.startsWith("https://") -> u
                    u.startsWith("http://") -> u.replaceFirst("http://", "https://")
                    u.startsWith("/") -> "${ApiConfig.STREAM_BASE_URL}$u"
                    else -> null
                }
            }

            fun parseSubs(subs: List<StreamSubtitleDto>): List<SubtitleTrack> =
                subs.mapNotNull { s ->
                    val subUrl = normalizeUrl(s.url ?: s.src ?: s.file) ?: return@mapNotNull null
                    SubtitleTrack(
                        label = s.label ?: s.language ?: s.lang ?: "Subtitle",
                        language = s.lang ?: s.language,
                        url = subUrl,
                    )
                }

            fun addSource(name: String, rawUrl: String?, isHls: Boolean, subs: List<StreamSubtitleDto>) {
                val full = normalizeUrl(rawUrl) ?: return
                if (!seen.add(full)) return
                val detectedHls = isHls || full.contains(".m3u8", ignoreCase = true) || full.contains("/api/proxy/m3u8", ignoreCase = true)
                resolved += VideoSource(name, full, detectedHls, parseSubs(subs))
            }

            val servers = (dto.allServers.ifEmpty { dto.sources })
            servers.forEachIndexed { idx, s ->
                val baseName = s.name ?: s.serverName ?: s.server ?: "Server ${idx + 1}"
                val meta = listOfNotNull(s.type?.uppercase(), s.quality).distinct().joinToString(" ")
                val label = if (meta.isNotBlank() && !baseName.contains(meta, ignoreCase = true)) "$baseName · $meta" else baseName
                val chosenUrl = s.videoUrl ?: s.m3u8 ?: s.url ?: s.directUrl
                addSource(label, chosenUrl, s.isHls == true, s.subtitles)
            }

            // Ensure top-level primary stream URL is included if not already present.
            val primary = dto.fullM3u8 ?: dto.streamUrl ?: dto.m3u8 ?: dto.url
            if (primary != null) {
                val primaryName = dto.serverName ?: dto.server ?: "Primary Server"
                addSource(primaryName, primary, true, dto.subtitles)
            }

            resolved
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
