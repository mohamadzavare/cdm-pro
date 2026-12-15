package com.cdm.pro.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cdm.pro.App
import com.cdm.pro.MainActivity
import com.cdm.pro.R
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.Status
import com.cdm.pro.ui.entityMime
import com.cdm.pro.ui.entityOpenUri
import com.cdm.pro.ui.formatBytes
import com.cdm.pro.ui.formatSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lastStatuses = mapOf<Long, Status>()

    /** Download ids whose progress notification is currently posted. */
    private val postedProgressIds = mutableSetOf<Long>()

    /** Last progress-notification update per download (throttling). */
    private val lastProgressUpdate = mutableMapOf<Long, Pair<Long, Int>>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as App
        scope.launch {
            combine(
                app.db.downloads().observeAll(),
                app.controller.live,
            ) { list, live -> list to live }.collect { (list, live) ->
                updateNotifications(app, list, live)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must post a foreground notification immediately.
        startForeground(SUMMARY_ID, buildSummaryNotification(0, 0))
        val app = applicationContext as App
        val id = intent?.getLongExtra(EXTRA_ID, -1) ?: -1
        when (intent?.action) {
            ACTION_PAUSE -> if (id > 0) app.controller.pause(id)
            ACTION_RESUME -> if (id > 0) app.controller.requestStart(id)
            ACTION_CANCEL -> if (id > 0) app.controller.cancelDownload(id)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        // Never leave a stuck progress/summary notification behind.
        val nm = NotificationManagerCompat.from(this)
        for (id in postedProgressIds) runCatching { nm.cancel(progressNotifId(id)) }
        postedProgressIds.clear()
        runCatching { nm.cancel(SUMMARY_ID) }
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun updateNotifications(
        app: App,
        list: List<DownloadEntity>,
        live: Map<Long, com.cdm.pro.engine.LiveProgress>,
    ) {
        val nm = NotificationManagerCompat.from(this)
        val active = list.filter {
            it.statusEnum == Status.RUNNING || it.statusEnum == Status.QUEUED
        }
        val activeIds = active.map { it.id }.toSet()
        val settings = app.prefs.settings.first()

        // Terminal transitions: always remove the progress notification
        // BEFORE posting any completion/failure notification, so the two
        // never sit side by side (the stuck-at-100% bug).
        for (d in list) {
            val prev = lastStatuses[d.id]
            if (prev != null && prev != d.statusEnum) {
                when (d.statusEnum) {
                    Status.COMPLETED -> {
                        cancelProgress(nm, d.id)
                        if (settings.notifyDone) {
                            notifyDone(d, success = true, sound = settings.notifySound, vibrate = settings.vibrateDone)
                        }
                    }
                    Status.FAILED -> {
                        cancelProgress(nm, d.id)
                        if (settings.notifyDone) {
                            notifyDone(d, success = false, sound = settings.notifySound, vibrate = settings.vibrateDone)
                        }
                    }
                    Status.PAUSED, Status.CANCELLED -> cancelProgress(nm, d.id)
                    else -> Unit
                }
            }
        }
        lastStatuses = list.associate { it.id to it.statusEnum }

        // Remove progress notifications for anything no longer active
        // (covers deleted downloads too, which never appear in the list).
        for (id in postedProgressIds.toList()) {
            if (id !in activeIds) cancelProgress(nm, id)
        }

        if (active.isEmpty()) {
            // All progress notifications are already cancelled above;
            // now remove the foreground summary and stop the service.
            runCatching { nm.cancel(SUMMARY_ID) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val totalSpeed = live.values.sumOf { it.speed }
        startForeground(
            SUMMARY_ID,
            buildSummaryNotification(active.count { it.statusEnum == Status.RUNNING }, totalSpeed),
        )

        val now = System.currentTimeMillis()
        for (d in active) {
            val percent = (d.progress * 100).toInt()
            val last = lastProgressUpdate[d.id]
            // Throttle: update at most once per second, or on percent change.
            if (last != null && now - last.first < 1000 && percent == last.second) continue
            lastProgressUpdate[d.id] = now to percent

            val lp = live[d.id]
            val downloaded = lp?.downloaded ?: d.downloadedBytes
            val speed = lp?.speed ?: 0
            val builder = NotificationCompat.Builder(this, App.CHANNEL_ACTIVE)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(d.fileName)
                .setContentText(
                    if (d.totalBytes > 0) {
                        "$percent% • ${formatBytes(downloaded)} / ${formatBytes(d.totalBytes)} • ${formatSpeed(speed)}"
                    } else {
                        "${formatBytes(downloaded)} • ${formatSpeed(speed)}"
                    }
                )
                .setProgress(1000, (d.progress * 1000).toInt(), d.totalBytes <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setGroup(GROUP_KEY)
                .setContentIntent(openAppIntent())
            // No pause/cancel actions once the file is effectively done.
            if (percent < 100) {
                builder.addAction(
                    if (d.statusEnum == Status.RUNNING) {
                        android.R.drawable.ic_media_pause
                    } else {
                        android.R.drawable.ic_media_play
                    },
                    getString(if (d.statusEnum == Status.RUNNING) R.string.pause else R.string.resume),
                    actionIntent(if (d.statusEnum == Status.RUNNING) ACTION_PAUSE else ACTION_RESUME, d.id),
                )
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    getString(R.string.cancel),
                    actionIntent(ACTION_CANCEL, d.id),
                )
            }
            runCatching { nm.notify(progressNotifId(d.id), builder.build()) }
            postedProgressIds.add(d.id)
        }
    }

    private fun cancelProgress(nm: NotificationManagerCompat, id: Long) {
        runCatching { nm.cancel(progressNotifId(id)) }
        postedProgressIds.remove(id)
        lastProgressUpdate.remove(id)
    }

    private fun notifyDone(d: DownloadEntity, success: Boolean, sound: Boolean, vibrate: Boolean) {
        val channel = if (sound) App.CHANNEL_DONE else App.CHANNEL_DONE_SILENT
        val openIntent = if (success) openFileIntent(d) else null
        val builder = NotificationCompat.Builder(this, channel)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error
            )
            .setContentTitle(getString(if (success) R.string.notif_completed_title else R.string.notif_failed_title))
            .setContentText(d.fileName)
            .setAutoCancel(true)
            .setContentIntent(openIntent ?: openAppIntent())
            .apply { if (vibrate) setVibrate(longArrayOf(0, 200, 100, 200)) }
        if (openIntent != null) {
            builder.addAction(
                android.R.drawable.ic_menu_view,
                getString(R.string.open_file),
                openIntent,
            )
        }
        // Consistent per-download id: re-posting replaces, never duplicates.
        runCatching { NotificationManagerCompat.from(this).notify(doneNotifId(d.id), builder.build()) }
    }

    private fun openFileIntent(d: DownloadEntity): PendingIntent? {
        val uri = runCatching { entityOpenUri(this, d) }.getOrNull() ?: return null
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, entityMime(d))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            this, (d.id * 31 + 7).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildSummaryNotification(runningCount: Int, totalSpeed: Long) =
        NotificationCompat.Builder(this, App.CHANNEL_ACTIVE)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(
                if (runningCount > 0) {
                    getString(R.string.notif_summary, runningCount, formatSpeed(totalSpeed))
                } else {
                    getString(R.string.waiting_wifi)
                }
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(action: String, id: Long): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getService(
            this, (id * 31 + action.hashCode()).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun progressNotifId(id: Long): Int = 2000 + (id % 100000).toInt()
    private fun doneNotifId(id: Long): Int = 502000 + (id % 100000).toInt()

    companion object {
        const val ACTION_PAUSE = "com.cdm.pro.PAUSE"
        const val ACTION_RESUME = "com.cdm.pro.RESUME"
        const val ACTION_CANCEL = "com.cdm.pro.CANCEL"
        const val EXTRA_ID = "download_id"
        private const val SUMMARY_ID = 1000
        private const val GROUP_KEY = "com.cdm.pro.DOWNLOADS"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }
}
