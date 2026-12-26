package com.aninetbox.android.core.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.POST

interface AniListApi {
    @POST(".")
    suspend fun query(@Body body: GraphQlRequest): GraphQlResponse
}

@Serializable data class GraphQlRequest(val query: String, val variables: JsonObject)
@Serializable data class GraphQlResponse(val data: JsonObject? = null, val errors: List<GraphQlError>? = null)
@Serializable data class GraphQlError(val message: String? = null)

@Serializable data class PageDto(val pageInfo: PageInfoDto? = null, val media: List<MediaDto> = emptyList())
@Serializable data class PageInfoDto(val hasNextPage: Boolean? = null)
@Serializable data class TitleDto(val romaji: String? = null, val english: String? = null, val native: String? = null)
@Serializable data class CoverDto(val extraLarge: String? = null, val large: String? = null)
@Serializable data class DateDto(val year: Int? = null, val month: Int? = null)
@Serializable data class TrailerDto(val id: String? = null, val site: String? = null)
@Serializable data class LinkDto(val site: String? = null, val url: String? = null, val type: String? = null)
@Serializable data class StreamingEpisodeDto(val title: String? = null, val thumbnail: String? = null, val url: String? = null)
@Serializable data class RelationsDto(val edges: List<RelationEdgeDto> = emptyList())
@Serializable data class RelationEdgeDto(val relationType: String? = null, val node: MediaDto? = null)

@Serializable
data class MediaDto(
    val id: Int,
    val type: String? = null,
    val title: TitleDto? = null,
    val coverImage: CoverDto? = null,
    val bannerImage: String? = null,
    val description: String? = null,
    val seasonYear: Int? = null,
    val startDate: DateDto? = null,
    val genres: List<String>? = null,
    val averageScore: Int? = null,
    val format: String? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val trailer: TrailerDto? = null,
    val externalLinks: List<LinkDto>? = null,
    val streamingEpisodes: List<StreamingEpisodeDto>? = null,
    val relations: RelationsDto? = null,
)

object Queries {
    private const val CARD = """
fragment F on Media {
  id title { romaji english native } coverImage { extraLarge large } bannerImage
  description(asHtml: false) seasonYear startDate { year month } genres averageScore format episodes duration
}"""

    val HOME = """
query(${'$'}season: MediaSeason, ${'$'}year: Int) {
  trending: Page(perPage: 15) { media(type: ANIME, sort: TRENDING_DESC, isAdult: false) { ...F } }
  popular: Page(perPage: 15) { media(type: ANIME, format: TV, sort: POPULARITY_DESC, isAdult: false) { ...F } }
  latest: Page(perPage: 15) { media(type: ANIME, season: ${'$'}season, seasonYear: ${'$'}year, sort: START_DATE_DESC, status_in: [RELEASING, FINISHED], isAdult: false) { ...F } }
  movies: Page(perPage: 15) { media(type: ANIME, format: MOVIE, sort: POPULARITY_DESC, isAdult: false) { ...F } }
  web: Page(perPage: 15) { media(type: ANIME, format: ONA, sort: POPULARITY_DESC, isAdult: false) { ...F } }
}
$CARD"""

    val BROWSE = """
query(${'$'}page: Int, ${'$'}formats: [MediaFormat], ${'$'}sort: [MediaSort], ${'$'}year: Int, ${'$'}genre: String, ${'$'}genres: [String], ${'$'}search: String) {
  Page(page: ${'$'}page, perPage: 24) {
    pageInfo { hasNextPage }
    media(type: ANIME, isAdult: false, format_in: ${'$'}formats, sort: ${'$'}sort, seasonYear: ${'$'}year, genre: ${'$'}genre, genre_in: ${'$'}genres, search: ${'$'}search) { ...F }
  }
}
$CARD"""

    val DETAILS = """
query(${'$'}id: Int) {
  Media(id: ${'$'}id, type: ANIME) {
    ...F
    trailer { id site }
    externalLinks { site url type }
    streamingEpisodes { title thumbnail url }
    relations { edges { relationType node { ...R relations { edges { relationType node { ...R relations { edges { relationType node { ...R } } } } } } } } }
  }
}
fragment R on Media { id type format startDate { year month } }
$CARD"""
}
