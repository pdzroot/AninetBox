package com.aninetbox.android.core.api

import android.util.Base64

/** Every remote endpoint lives here. */
object ApiConfig {
    /** AniList public GraphQL API: metadata, artwork, trailers and official streaming links. */
    const val BASE_URL = "https://graphql.anilist.co/"

    /** AninetBox streaming API endpoint (decoded at runtime). */
    val STREAM_BASE_URL: String
        get() = String(
            Base64.decode("aHR0cHM6Ly9hbmluZXRib3hhcGkudXAucmFpbHdheS5hcHA=", Base64.DEFAULT),
            Charsets.UTF_8,
        ).trim()

    const val CACHE_TTL_MS = 10 * 60 * 1000L
}
