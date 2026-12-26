package com.aninetbox.android.data.repository

import com.aninetbox.android.core.database.*
import com.aninetbox.android.domain.model.Content
import com.aninetbox.android.domain.model.Episode

class LibraryRepository(private val dao: LibraryDao) {
    val history = dao.history()
    val myList = dao.myList()
    val searches = dao.searches()
    val downloads = dao.downloads()

    fun positions(contentId: String) = dao.positions(contentId)
    suspend fun position(episodeId: String) = dao.position(episodeId)

    suspend fun toggleList(content: Content, inList: Boolean) {
        if (inList) dao.removeFromList(content.id)
        else dao.addToList(MyListEntity(content.id, content.title, content.poster, content.type.label, System.currentTimeMillis()))
    }

    suspend fun removeFromList(id: String) = dao.removeFromList(id)

    suspend fun saveProgress(content: Content, episode: Episode, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        dao.savePosition(PositionEntity(episode.id, content.id, positionMs, durationMs))
        dao.saveHistory(
            HistoryEntity(
                content.id, episode.id, content.title, content.poster, episodeLabel(content, episode),
                content.genres.joinToString(","), positionMs, durationMs, System.currentTimeMillis(),
            )
        )
    }

    suspend fun removeHistory(contentId: String) {
        dao.deleteHistory(contentId)
        dao.deletePositions(contentId)
    }

    suspend fun clearHistory() {
        dao.clearHistory()
        dao.clearPositions()
    }

    suspend fun addSearch(query: String) = dao.saveSearch(SearchEntity(query, System.currentTimeMillis()))
    suspend fun clearSearches() = dao.clearSearches()

    suspend fun saveDownload(content: Content, episode: Episode) = dao.saveDownload(
        DownloadEntity(episode.id, content.id, content.title, episodeLabel(content, episode), content.poster, System.currentTimeMillis())
    )

    suspend fun deleteDownload(episodeId: String) = dao.deleteDownload(episodeId)

    suspend fun addVideo(title: String, season: Int, episode: Int, url: String, poster: String?) =
        dao.addVideo(MyVideoEntity(title = title, season = season, episode = episode, url = url, poster = poster))

    suspend fun deleteVideo(rowId: Long) = dao.deleteVideo(rowId)

    fun episodeLabel(content: Content, episode: Episode): String =
        if (content.episodes.size <= 1) content.type.label else "Season ${episode.season} · Episode ${episode.number}"
}
