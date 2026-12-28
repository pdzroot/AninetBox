package com.aninetbox.android.core.api

import kotlinx.serialization.Serializable

@Serializable
data class StreamAudioTrackDto(
    val id: String? = null,
    val name: String? = null,
    val label: String? = null,
    val lang: String? = null,
)

@Serializable
data class StreamSubtitleDto(
    val url: String? = null,
    val src: String? = null,
    val file: String? = null,
    val lang: String? = null,
    val label: String? = null,
    val language: String? = null,
)

@Serializable
data class StreamServerDto(
    val id: String? = null,
    val server: String? = null,
    val name: String? = null,
    val serverName: String? = null,
    val type: String? = null,
    val audio: String? = null,
    val videoUrl: String? = null,
    val m3u8: String? = null,
    val directUrl: String? = null,
    val url: String? = null,
    val quality: String? = null,
    val isHls: Boolean? = null,
    val audioTracks: List<StreamAudioTrackDto> = emptyList(),
    val subtitles: List<StreamSubtitleDto> = emptyList(),
    val hasDub: Boolean? = null,
)

@Serializable
data class AnimePlayResponseDto(
    val success: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val title: String? = null,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val episode: Int? = null,
    val audio: String? = null,
    val hasDub: Boolean? = null,
    val server: String? = null,
    val serverName: String? = null,
    val streamUrl: String? = null,
    val url: String? = null,
    val m3u8: String? = null,
    val fullM3u8: String? = null,
    val m3u8Endpoint: String? = null,
    val fullM3u8Endpoint: String? = null,
    val audioTracks: List<StreamAudioTrackDto> = emptyList(),
    val subtitles: List<StreamSubtitleDto> = emptyList(),
    val allServers: List<StreamServerDto> = emptyList(),
    val sources: List<StreamServerDto> = emptyList(),
)

@Serializable
data class TmdbSearchItemDto(
    val id: Int,
    val title: String = "",
    val poster: String? = null,
    val year: String? = null,
)

@Serializable
data class TmdbSearchResponseDto(
    val success: Boolean = false,
    val results: List<TmdbSearchItemDto> = emptyList(),
)

@Serializable
data class TmdbSeasonDto(
    val season_number: Int = 1,
    val name: String? = null,
    val episode_count: Int = 0,
    val poster_path: String? = null,
)

@Serializable
data class TmdbPlayMetaDto(
    val success: Boolean = false,
    val title: String? = null,
    val year: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val overview: String? = null,
    val seasons: List<TmdbSeasonDto> = emptyList(),
)

@Serializable
data class TrendingIndiaItemDto(
    val id: Int = 0,
    val tmdbId: Int? = null,
    val type: String = "movie",
    val title: String = "",
    val overview: String? = null,
    val year: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val rating: Double? = null,
)

@Serializable
data class TrendingIndiaDataDto(
    val results: List<TrendingIndiaItemDto> = emptyList(),
)

@Serializable
data class TrendingIndiaResponseDto(
    val success: Boolean = false,
    val results: List<TrendingIndiaItemDto> = emptyList(),
    val data: TrendingIndiaDataDto? = null,
)
