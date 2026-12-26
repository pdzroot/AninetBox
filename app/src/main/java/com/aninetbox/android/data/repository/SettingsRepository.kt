package com.aninetbox.android.data.repository

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class AppSettings(
    val amoled: Boolean = false,
    val titleLanguage: String = "english",
    val quality: Int = 0,
    val autoNext: Boolean = true,
    val speed: Float = 1f,
    val subtitles: Boolean = true,
    val subtitleLanguage: String = "en",
    val profileName: String = "Guest",
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val amoled = booleanPreferencesKey("amoled")
        val titleLanguage = stringPreferencesKey("title_language")
        val quality = intPreferencesKey("quality")
        val autoNext = booleanPreferencesKey("auto_next")
        val speed = floatPreferencesKey("speed")
        val subtitles = booleanPreferencesKey("subtitles")
        val subtitleLanguage = stringPreferencesKey("subtitle_language")
        val profileName = stringPreferencesKey("profile_name")
    }

    val settings = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            amoled = p[Keys.amoled] ?: d.amoled,
            titleLanguage = p[Keys.titleLanguage] ?: d.titleLanguage,
            quality = p[Keys.quality] ?: d.quality,
            autoNext = p[Keys.autoNext] ?: d.autoNext,
            speed = p[Keys.speed] ?: d.speed,
            subtitles = p[Keys.subtitles] ?: d.subtitles,
            subtitleLanguage = p[Keys.subtitleLanguage] ?: d.subtitleLanguage,
            profileName = p[Keys.profileName] ?: d.profileName,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val d = AppSettings()
            val old = AppSettings(
                p[Keys.amoled] ?: d.amoled, p[Keys.titleLanguage] ?: d.titleLanguage, p[Keys.quality] ?: d.quality,
                p[Keys.autoNext] ?: d.autoNext, p[Keys.speed] ?: d.speed, p[Keys.subtitles] ?: d.subtitles,
                p[Keys.subtitleLanguage] ?: d.subtitleLanguage, p[Keys.profileName] ?: d.profileName,
            )
            val new = change(old)
            p[Keys.amoled] = new.amoled
            p[Keys.titleLanguage] = new.titleLanguage
            p[Keys.quality] = new.quality
            p[Keys.autoNext] = new.autoNext
            p[Keys.speed] = new.speed
            p[Keys.subtitles] = new.subtitles
            p[Keys.subtitleLanguage] = new.subtitleLanguage
            p[Keys.profileName] = new.profileName
        }
    }
}
