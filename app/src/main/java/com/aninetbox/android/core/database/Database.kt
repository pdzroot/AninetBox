package com.aninetbox.android.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val contentId: String,
    val episodeId: String,
    val title: String,
    val poster: String?,
    val episodeLabel: String,
    val genres: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Entity(tableName = "positions")
data class PositionEntity(@PrimaryKey val episodeId: String, val contentId: String, val positionMs: Long, val durationMs: Long)

@Entity(tableName = "my_list")
data class MyListEntity(@PrimaryKey val contentId: String, val title: String, val poster: String?, val type: String, val addedAt: Long)

@Entity(tableName = "searches")
data class SearchEntity(@PrimaryKey val query: String, val updatedAt: Long)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val episodeId: String,
    val contentId: String,
    val title: String,
    val episodeLabel: String,
    val poster: String?,
    val createdAt: Long,
)

@Entity(tableName = "my_videos")
data class MyVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val season: Int,
    val episode: Int,
    val url: String,
    val poster: String?,
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM history ORDER BY updatedAt DESC") fun history(): Flow<List<HistoryEntity>>
    @Upsert suspend fun saveHistory(item: HistoryEntity)
    @Query("DELETE FROM history WHERE contentId = :id") suspend fun deleteHistory(id: String)
    @Query("DELETE FROM history") suspend fun clearHistory()

    @Query("SELECT * FROM positions WHERE contentId = :contentId") fun positions(contentId: String): Flow<List<PositionEntity>>
    @Query("SELECT * FROM positions WHERE episodeId = :episodeId") suspend fun position(episodeId: String): PositionEntity?
    @Upsert suspend fun savePosition(item: PositionEntity)
    @Query("DELETE FROM positions WHERE contentId = :id") suspend fun deletePositions(id: String)
    @Query("DELETE FROM positions") suspend fun clearPositions()

    @Query("SELECT * FROM my_list ORDER BY addedAt DESC") fun myList(): Flow<List<MyListEntity>>
    @Upsert suspend fun addToList(item: MyListEntity)
    @Query("DELETE FROM my_list WHERE contentId = :id") suspend fun removeFromList(id: String)

    @Query("SELECT * FROM searches ORDER BY updatedAt DESC LIMIT 12") fun searches(): Flow<List<SearchEntity>>
    @Upsert suspend fun saveSearch(item: SearchEntity)
    @Query("DELETE FROM searches") suspend fun clearSearches()

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC") fun downloads(): Flow<List<DownloadEntity>>
    @Upsert suspend fun saveDownload(item: DownloadEntity)
    @Query("DELETE FROM downloads WHERE episodeId = :id") suspend fun deleteDownload(id: String)

    @Query("SELECT * FROM my_videos ORDER BY title, season, episode") fun myVideos(): Flow<List<MyVideoEntity>>
    @Insert suspend fun addVideo(item: MyVideoEntity)
    @Query("DELETE FROM my_videos WHERE id = :id") suspend fun deleteVideo(id: Long)
}

@Database(
    entities = [HistoryEntity::class, PositionEntity::class, MyListEntity::class, SearchEntity::class, DownloadEntity::class, MyVideoEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LibraryDao
}
