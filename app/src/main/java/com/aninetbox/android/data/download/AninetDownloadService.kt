package com.aninetbox.android.data.download

import android.app.Notification
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import com.aninetbox.android.AninetBoxApp
import com.aninetbox.android.R

class AninetDownloadService : DownloadService(
    1, DownloadService.DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, "downloads", R.string.download_channel, 0,
) {
    override fun getDownloadManager(): DownloadManager = (application as AninetBoxApp).container.downloads.manager

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        DownloadNotificationHelper(this, "downloads")
            .buildProgressNotification(this, R.drawable.ic_download, null, null, downloads, notMetRequirements)
}
