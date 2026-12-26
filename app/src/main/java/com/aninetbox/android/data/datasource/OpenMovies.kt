package com.aninetbox.android.data.datasource

import com.aninetbox.android.domain.model.*

/** Blender Foundation open movies (Creative Commons): free to stream and download. */
object OpenMovies {
    private const val WIKI = "https://upload.wikimedia.org/wikipedia/commons"

    private fun film(
        key: String, title: String, year: Int, minutes: Int, genres: List<String>,
        poster: String, description: String, vararg sources: VideoSource,
    ) = Content(
        id = "open-$key", title = title, type = ContentType.MOVIE, poster = poster, backdrop = poster,
        description = description, year = year, genres = genres, durationMin = minutes,
        credit = "© Blender Foundation · Creative Commons Attribution",
        episodes = listOf(Episode("open-$key-1", 1, 1, title, poster, sources.toList())),
    )

    val all: List<Content> = listOf(
        film(
            "tears", "Tears of Steel", 2012, 12, listOf("Sci-Fi", "Action"),
            "$WIKI/thumb/7/70/Tos-poster.png/500px-Tos-poster.png",
            "A group of warriors and scientists gather in a future Amsterdam to stage an event from the past and save the world from robots.",
            VideoSource("Server 1 (HLS)", "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8"),
        ),
        film(
            "sintel", "Sintel", 2010, 15, listOf("Fantasy", "Adventure"),
            "$WIKI/thumb/8/8f/Sintel_poster.jpg/500px-Sintel_poster.jpg",
            "A lonely young woman searches for the baby dragon she once nursed back to health.",
            VideoSource("Server 1 (MP4)", "https://archive.org/download/Sintel/sintel-2048-surround.mp4"),
        ),
        film(
            "bunny", "Big Buck Bunny", 2008, 10, listOf("Comedy", "Adventure"),
            "$WIKI/thumb/c/c5/Big_buck_bunny_poster_big.jpg/500px-Big_buck_bunny_poster_big.jpg",
            "A gentle giant rabbit takes on three bullying rodents.",
            VideoSource("Server 1 (MP4)", "https://archive.org/download/BigBuckBunny_124/Content/big_buck_bunny_720p_surround.mp4"),
            VideoSource("Server 2 (HLS)", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
        ),
        film(
            "dream", "Elephants Dream", 2006, 11, listOf("Sci-Fi"),
            "$WIKI/thumb/0/0c/ElephantsDreamPoster.jpg/500px-ElephantsDreamPoster.jpg",
            "Two men explore a strange, ever-shifting machine world.",
            VideoSource("Server 1 (MP4)", "https://archive.org/download/ElephantsDream/ed_1024_512kb.mp4"),
        ),
    )
}
