package com.aninetbox.android.core

import android.content.Context
import androidx.room.Room
import com.aninetbox.android.core.database.AppDatabase
import com.aninetbox.android.core.network.createApi
import com.aninetbox.android.data.download.DownloadCenter
import com.aninetbox.android.data.repository.ContentRepository
import com.aninetbox.android.data.repository.LibraryRepository
import com.aninetbox.android.data.repository.SettingsRepository
import com.aninetbox.android.domain.usecase.RecommendationsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Lightweight dependency injection: one instance of everything. */
class AppContainer(context: Context) {
    private val database = Room.databaseBuilder(context, AppDatabase::class.java, "aninetbox.db").build()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsRepository(context)
    val library = LibraryRepository(database.dao())
    val content = ContentRepository(createApi(), database.dao()) { settings.current().titleLanguage }
    val recommendations = RecommendationsUseCase(content, library)
    val downloads by lazy { DownloadCenter(context) }
}
