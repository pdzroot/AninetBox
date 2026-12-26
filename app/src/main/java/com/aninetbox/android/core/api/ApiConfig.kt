package com.aninetbox.android.core.api

/** Every remote endpoint lives here. */
object ApiConfig {
    /** AniList public GraphQL API: metadata, artwork, trailers and official streaming links. */
    const val BASE_URL = "https://graphql.anilist.co/"
    const val CACHE_TTL_MS = 10 * 60 * 1000L
}
