package com.aninetbox.android.data.download

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

data class DownloadStatus(val id: String, val state: Int, val percent: Float, val bytes: Long) {
    val completed get() = state == Download.STATE_COMPLETED
    val paused get() = state == Download.STATE_STOPPED
    val failed get() = state == Download.STATE_FAILED
}

/** Media3 background downloads. Call from the main thread. */
class DownloadCenter(private val context: Context) {
    private val database = StandaloneDatabaseProvider(context)
    private val cache = SimpleCache(File(context.filesDir, "offline"), NoOpCacheEvictor(), database)
    private val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)

    val manager = DownloadManager(context, database, cache, http, Executors.newFixedThreadPool(3)).apply {
        maxParallelDownloads = 2
    }

    /** Reads downloaded data from the cache and streams everything else. */
    val dataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(http)
        .setCacheWriteDataSinkFactory(null)

    val statuses = flow {
        while (true) {
            val result = LinkedHashMap<String, DownloadStatus>()
            manager.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) cursor.download.let { result[it.request.id] = it.status() }
            }
            manager.currentDownloads.toList().forEach { result[it.request.id] = it.status() }
            emit(result.toMap())
            delay(1000)
        }
    }.flowOn(Dispatchers.Main)

    private fun Download.status() = DownloadStatus(request.id, state, percentDownloaded.coerceAtLeast(0f), bytesDownloaded)

    fun completedMediaItem(id: String): MediaItem? =
        manager.downloadIndex.getDownload(id)?.takeIf { it.state == Download.STATE_COMPLETED }?.request?.toMediaItem()

    /** For HLS/DASH only one rendition is saved, capped at [maxHeight] (0 = best). */
    fun start(id: String, url: String, maxHeight: Int, onError: (String) -> Unit) {
        val helper = DownloadHelper.forMediaItem(context, MediaItem.fromUri(Uri.parse(url)), DefaultRenderersFactory(context), http)
        helper.prepare(object : DownloadHelper.Callback {
            override fun onPrepared(helper: DownloadHelper) {
                val parameters = TrackSelectionParameters.Builder(context)
                    .setMaxVideoSize(Int.MAX_VALUE, if (maxHeight > 0) maxHeight else Int.MAX_VALUE)
                    .setForceHighestSupportedBitrate(true)
                    .build()
                for (period in 0 until helper.periodCount) {
                    helper.clearTrackSelections(period)
                    helper.addTrackSelection(period, parameters)
                }
                val request = helper.getDownloadRequest(id, null)
                DownloadService.sendAddDownload(context, AninetDownloadService::class.java, request, false)
                helper.release()
            }

            override fun onPrepareError(helper: DownloadHelper, e: IOException) {
                helper.release()
                onError("Download failed: this source is unavailable.")
            }
        })
    }

    /** Re-queues a failed download with its original request. */
    fun retry(id: String) {
        val request = manager.downloadIndex.getDownload(id)?.request ?: return
        DownloadService.sendAddDownload(context, AninetDownloadService::class.java, request, false)
    }

    /** Restarts unfinished downloads after the app process was killed. Call while in the foreground. */
    fun resumeService() = DownloadService.start(context, AninetDownloadService::class.java)

    fun pause(id: String) = DownloadService.sendSetStopReason(context, AninetDownloadService::class.java, id, 1, false)
    fun resume(id: String) = DownloadService.sendSetStopReason(context, AninetDownloadService::class.java, id, Download.STOP_REASON_NONE, false)
    fun remove(id: String) = DownloadService.sendRemoveDownload(context, AninetDownloadService::class.java, id, false)
}
