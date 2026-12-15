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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext as App
        scope.launch {
            combine(
                app.db.downloads().observeAll(),
                app.controller.live,
            ) { list, live -> list to live }.collect { (list, live) ->
                updateNotifications(app, list, live.mapValues { it.value })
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
        val settings = app.prefs.settings.first()

        // Completion / failure transitions
        if (settings.notifyDone) {
            for (d in list) {
                val prev = lastStatuses[d.id]
                if (prev != null && prev != d.statusEnum) {
                    when (d.statusEnum) {
                        Status.COMPLETED -> notifyDone(d, success = true, sound = settings.notifySound, vibrate = settings.vibrateDone)
                        Status.FAILED -> notifyDone(d, success = false, sound = settings.notifySound, vibrate = settings.vibrateDone)
                        else -> Unit
                    }
                }
            }
        }
        lastStatuses = list.associate { it.id to it.statusEnum }

        if (active.isEmpty()) {
            runCatching { nm.cancel(SUMMARY_ID) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val totalSpeed = live.values.sumOf { it.speed }
        startForeground(SUMMARY_ID, buildSummaryNotification(active.count { it.statusEnum == Status.RUNNING }, totalSpeed))

        val activeIds = active.map { it.id }.toSet()
        for (d in active) {
            val lp = live[d.id]
            val downloaded = lp?.downloaded ?: d.downloadedBytes
            val speed = lp?.speed ?: 0
            val notif = NotificationCompat.Builder(this, App.CHANNEL_ACTIVE)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(d.fileName)
                .setContentText(
                    if (d.totalBytes > 0) {
                        "${(d.progress * 100).toInt()}% • ${formatBytes(downloaded)} / ${formatBytes(d.totalBytes)} • ${formatSpeed(speed)}"
                    } else {
                        "${formatBytes(downloaded)} • ${formatSpeed(speed)}"
                    }
                )
                .setProgress(1000, (d.progress * 1000).toInt(), d.totalBytes <= 0)
                .setOngoing(d.statusEnum == Status.RUNNING)
                .setContentIntent(openAppIntent())
                .addAction(
                    if (d.statusEnum == Status.RUNNING) {
                        android.R.drawable.ic_media_pause
                    } else {
                        android.R.drawable.ic_media_play
                    },
                    getString(if (d.statusEnum == Status.RUNNING) R.string.pause else R.string.resume),
                    actionIntent(if (d.statusEnum == Status.RUNNING) ACTION_PAUSE else ACTION_RESUME, d.id),
                )
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.cancel), actionIntent(ACTION_CANCEL, d.id))
                .build()
            runCatching { nm.notify(notifId(d.id), notif) }
        }
        // Remove notifications for downloads no longer active
        for ((oldId, _) in lastStatuses) {
            if (oldId !in activeIds) runCatching { nm.cancel(notifId(oldId)) }
        }
    }

    private fun notifyDone(d: DownloadEntity, success: Boolean, sound: Boolean, vibrate: Boolean) {
        val channel = if (sound) App.CHANNEL_DONE else App.CHANNEL_DONE_SILENT
        val notif = NotificationCompat.Builder(this, channel)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error
            )
            .setContentTitle(getString(if (success) R.string.notif_completed_title else R.string.notif_failed_title))
            .setContentText(d.fileName)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .apply { if (vibrate) setVibrate(longArrayOf(0, 200, 100, 200)) }
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(notifId(d.id) + 500000, notif) }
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

    private fun notifId(id: Long): Int = 2000 + (id % 100000).toInt()

    companion object {
        const val ACTION_PAUSE = "com.cdm.pro.PAUSE"
        const val ACTION_RESUME = "com.cdm.pro.RESUME"
        const val ACTION_CANCEL = "com.cdm.pro.CANCEL"
        const val EXTRA_ID = "download_id"
        private const val SUMMARY_ID = 1000

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }
}
