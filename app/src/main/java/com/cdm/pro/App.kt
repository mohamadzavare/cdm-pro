package com.cdm.pro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Environment
import com.cdm.pro.data.AppDatabase
import com.cdm.pro.data.Prefs
import com.cdm.pro.engine.DownloadController
import com.cdm.pro.service.DownloadService
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class App : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var prefs: Prefs
        private set
    @Volatile lateinit var httpClient: OkHttpClient
        private set
    lateinit var controller: DownloadController
        private set

    /** A URL handed to the app via a share intent, consumed by the Add screen. */
    val pendingUrl = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val pendingTorrentUri = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = AppDatabase.create(this)
        prefs = Prefs(this)
        httpClient = buildHttpClient(null)
        controller = DownloadController(this)
        // Apply saved proxy (if any) to the download engine.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            rebuildHttpClient()
        }
        controller.onDownloadActive = { DownloadService.start(this) }
        createNotificationChannels()
        controller.recoverOnStart()
    }

    private fun buildHttpClient(proxy: com.cdm.pro.engine.ProxyConfig?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .build()
                chain.proceed(req)
            }
        if (proxy != null && proxy.enabled) {
            com.cdm.pro.engine.ProxySupport.apply(builder, proxy)
        }
        return builder.build()
    }

    /** Rebuild the HTTP client from saved proxy settings. */
    suspend fun rebuildHttpClient() {
        val s = prefs.settings.first()
        httpClient = buildHttpClient(
            com.cdm.pro.engine.ProxyConfig(
                s.proxyType, s.proxyHost, s.proxyPort, s.proxyUser, s.proxyPass,
            )
        )
    }

    /** App-private Download/CDM folder; finished files are also exported to public Download/CDM. */
    fun downloadsDir(): File {
        val base = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(filesDir, "downloads")
        val dir = File(base, "CDM")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ACTIVE, getString(R.string.channel_downloading), NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, getString(R.string.channel_completed), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val silent = NotificationChannel(
            CHANNEL_DONE_SILENT,
            getString(R.string.channel_completed),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        silent.setSound(null, null)
        silent.enableVibration(false)
        nm.createNotificationChannel(silent)
    }

    companion object {
        const val CHANNEL_ACTIVE = "dl_active"
        const val CHANNEL_DONE = "dl_done"
        const val CHANNEL_DONE_SILENT = "dl_done_silent"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        lateinit var instance: App
            private set
    }
}
