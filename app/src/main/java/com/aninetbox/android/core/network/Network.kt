package com.aninetbox.android.core.network

import com.aninetbox.android.core.api.AniListApi
import com.aninetbox.android.core.api.ApiConfig
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

val AppJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

fun createApi(): AniListApi {
    val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    return Retrofit.Builder()
        .baseUrl(ApiConfig.BASE_URL)
        .client(client)
        .addConverterFactory(AppJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(AniListApi::class.java)
}

fun Throwable.userMessage(): String = when (this) {
    is HttpException -> when (code()) {
        404 -> "This title was not found."
        429 -> "Too many requests. Wait a minute and retry."
        else -> "Server error (${code()}). Please retry."
    }
    is SerializationException -> "The server sent an unreadable response."
    is IOException -> "No internet connection."
    else -> message ?: "Something went wrong."
}
