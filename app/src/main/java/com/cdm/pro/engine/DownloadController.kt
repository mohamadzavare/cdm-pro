package com.cdm.pro.engine

import android.content.ContentValues
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.cdm.pro.App
import com.cdm.pro.data.Category
import com.cdm.pro.data.DownloadDao
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.PartEntity
import com.cdm.pro.data.Status
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLongArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

data class LiveProgress(
    val downloaded: Long = 0,
    val total: Long = -1,
    val speed: Long = 0,
    val history: List<Float> = emptyList(),
    /** per-part progress 0f..1f for the segment bars */
    val partProgress: List<Float> = emptyList(),
)

class DownloadController(private val app: App) {
    private val dao: DownloadDao get() = app.db.downloads()
    private val client: OkHttpClient get() = app.httpClient
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val jobs = ConcurrentHashMap<Long, Job>()
    private val tasks = ConcurrentHashMap<Long, DownloadTask>()

    private val _live = MutableStateFlow<Map<Long, LiveProgress>>(emptyMap())
    val live: StateFlow<Map<Long, LiveProgress>> = _live

    /** Called whenever a download becomes active, so the foreground service can start. */
    var onDownloadActive: (() -> Unit)? = null

    fun isRunning(id: Long): Boolean = jobs.containsKey(id)

    suspend fun addDownload(
        url: String,
        fileName: String?,
        parts: Int,
        speedLimit: Long = 0,
        probe: ProbeResult? = null,
        scheduledAt: Long? = null,
        wifiOnly: Boolean = false,
        kind: String? = null,
        torrentBytes: ByteArray? = null,
    ): Long {
        val settings = app.prefs.settings.first()
        val detectedKind = kind ?: when {
            url.startsWith("magnet:") || torrentBytes != null -> "torrent"
            url.substringBefore('?').endsWith(".m3u8", true) -> "hls"
            url.substringBefore('?').endsWith(".torrent", true) -> "torrent"
            else -> "http"
        }
        var name = Probe.sanitize(
            fileName ?: probe?.fileName ?: when (detectedKind) {
                "torrent" -> TorrentParser.parseMagnet(url)?.displayName ?: "تورنت"
                "hls" -> Probe.fileNameFromUrl(url).removeSuffix(".m3u8").removeSuffix(".M3U8") + ".ts"
                else -> Probe.fileNameFromUrl(url)
            }
        )
        if (detectedKind == "hls" && !name.endsWith(".ts", true) && !name.endsWith(".mp4", true)) {
            name = name.substringBeforeLast('.', name) + ".ts"
        }
        val entity = DownloadEntity(
            url = url,
            fileName = name,
            mimeType = probe?.mimeType,
            totalBytes = probe?.totalBytes ?: -1,
            supportsRange = probe?.supportsRange ?: false,
            parts = settings.effectiveParts(parts),
            speedLimit = speedLimit,
            scheduledAt = scheduledAt,
            wifiOnly = wifiOnly,
            status = Status.QUEUED.name,
            kind = detectedKind,
            infoHash = if (detectedKind == "torrent") {
                torrentBytes?.let { runCatching { TorrentParser.parse(it).infoHashHex }.getOrNull() }
                    ?: TorrentParser.parseMagnet(url)?.infoHashHex
            } else null,
            category = if (detectedKind == "hls") Category.VIDEO else Category.of(name, probe?.mimeType),
        )
        val id = dao.insert(entity)
        val temp = File(app.downloadsDir(), "dl_$id.part")
        dao.update(entity.copy(id = id, tempPath = temp.absolutePath))
        if (torrentBytes != null) {
            withContext(Dispatchers.IO) {
                File(app.downloadsDir(), "dl_$id.torrent").writeBytes(torrentBytes)
            }
        }
        return id
    }

    /** Batch import: many links at once, deduped against existing + within list. */
    suspend fun addBatch(urls: List<String>, parts: Int, wifiOnly: Boolean): Pair<Int, Int> {
        val existing = dao.observeAll().first().map { it.url }.toSet()
        val unique = urls.map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("magnet:") }
            .distinct()
        var added = 0
        for (u in unique) {
            if (u in existing) continue
            val id = addDownload(u, null, parts, wifiOnly = wifiOnly)
            requestStart(id)
            added++
        }
        return added to (unique.size - added)
    }

    /**
     * Link refresh: replace a dead/expired URL. Downloaded parts are kept
     * when the new file size matches the old total (or old total unknown).
     * Returns true when parts were kept.
     */
    suspend fun refreshUrl(id: Long, newUrl: String): Boolean {
        val e = dao.get(id) ?: return false
        pause(id)
        delay(300)
        val probe = withContext(Dispatchers.IO) {
            runCatching { Probe.probe(client, newUrl) }.getOrNull()
        }
        val keep = probe == null || e.totalBytes <= 0 ||
            probe.totalBytes <= 0 || probe.totalBytes == e.totalBytes
        if (!keep) {
            dao.deleteParts(id)
            withContext(Dispatchers.IO) { runCatching { File(e.tempPath).delete() } }
        }
        dao.update(
            e.copy(
                url = newUrl,
                status = Status.QUEUED.name,
                error = null,
                totalBytes = if (keep) e.totalBytes else (probe?.totalBytes ?: -1),
                downloadedBytes = if (keep) e.downloadedBytes else 0,
                supportsRange = probe?.supportsRange ?: e.supportsRange,
            )
        )
        requestStart(id)
        return keep
    }

    /** Start now, ignoring schedule/night window (explicit user action). */
    fun requestStart(id: Long) {
        scope.launch { startInternal(id, ignoreSchedule = true) }
    }

    private suspend fun startInternal(id: Long, ignoreSchedule: Boolean = false) {
        if (jobs.containsKey(id)) return
        val entity = dao.get(id) ?: return
        if (entity.statusEnum == Status.COMPLETED) return
        val settings = app.prefs.settings.first()
        if (jobs.size >= settings.maxSimultaneous) {
            if (entity.statusEnum != Status.QUEUED) dao.update(entity.copy(status = Status.QUEUED.name, error = null))
            return
        }
        if ((settings.wifiOnly || entity.wifiOnly) && !isOnWifi()) {
            if (entity.statusEnum != Status.QUEUED) dao.update(entity.copy(status = Status.QUEUED.name, error = null))
            return
        }
        if (!ignoreSchedule) {
            val now = System.currentTimeMillis()
            if (entity.scheduledAt != null && entity.scheduledAt > now) return
            if (settings.nightSchedule && !insideNightWindow(settings.nightStartHour, settings.nightEndHour)) return
        }
        val task = DownloadTask(app, dao, client, id) { progress ->
            _live.value = _live.value + (id to progress)
            runCatching {
                val lives = _live.value.values
                val totalSpeed = lives.sumOf { it.speed }
                val pct = if (progress.total > 0)
                    (progress.downloaded * 100 / progress.total).toInt() else 0
                com.cdm.pro.widget.CdmWidgetProvider.update(
                    app, totalSpeed, jobs.size.coerceAtLeast(1), pct,
                )
            }
        }
        tasks[id] = task
        onDownloadActive?.invoke()
        val job = scope.launch {
            try {
                task.run()
            } finally {
                jobs.remove(id)
                tasks.remove(id)
                startNext()
            }
        }
        jobs[id] = job
    }

    fun startNext() {
        scope.launch {
            val settings = app.prefs.settings.first()
            val free = settings.maxSimultaneous - jobs.size
            if (free <= 0) return@launch
            dao.queued().take(free * 2).forEach { startInternal(it.id) }
        }
    }

    fun pause(id: Long) {
        scope.launch {
            dao.get(id)?.takeIf { it.kind == "torrent" }?.infoHash?.let {
                runCatching { TorrentEngine.pause(it) }
            }
        }
        tasks[id]?.pauseRequested = true
        jobs[id]?.cancel()
        if (!jobs.containsKey(id)) {
            scope.launch {
                val e = dao.get(id) ?: return@launch
                if (e.statusEnum == Status.RUNNING || e.statusEnum == Status.QUEUED) {
                    dao.update(e.copy(status = Status.PAUSED.name))
                }
            }
        }
    }

    fun cancelDownload(id: Long) {
        tasks[id]?.cancelRequested = true
        jobs[id]?.cancel()
        if (!jobs.containsKey(id)) {
            scope.launch {
                val e = dao.get(id) ?: return@launch
                if (e.statusEnum != Status.COMPLETED) dao.update(e.copy(status = Status.CANCELLED.name))
            }
        }
    }

    suspend fun delete(id: Long, withFile: Boolean) {
        tasks[id]?.suppressStatus = true
        jobs[id]?.cancel()
        jobs.remove(id)
        tasks.remove(id)
        val e = dao.get(id) ?: return
        withContext(Dispatchers.IO) {
            runCatching { File(e.tempPath).delete() }
            if (withFile || e.statusEnum != Status.COMPLETED) {
                e.finalPath?.let { runCatching { File(it).delete() } }
                e.publicUri?.let { uri ->
                    runCatching { app.contentResolver.delete(android.net.Uri.parse(uri), null, null) }
                }
            }
        }
        dao.deleteParts(id)
        dao.delete(id)
        _live.value = _live.value - id
    }

    /**
     * On app start: anything left RUNNING by a process death becomes QUEUED
     * and resumes (when auto-resume is on). A light scheduler loop also
     * wakes queued downloads when their scheduled time / night window /
     * Wi-Fi condition becomes true.
     */
    fun recoverOnStart() {
        scope.launch {
            val settings = app.prefs.settings.first()
            dao.observeAll().first()
                .filter { it.statusEnum == Status.RUNNING }
                .forEach { dao.update(it.copy(status = Status.QUEUED.name)) }
            if (settings.autoResume) startNext()
        }
        scope.launch {
            while (true) {
                delay(30_000)
                val settings = app.prefs.settings.first()
                if (settings.autoResume && dao.queued().isNotEmpty()) startNext()
            }
        }
    }

    fun isOnWifi(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun insideNightWindow(startHour: Int, endHour: Int): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) hour in startHour until endHour
        else hour >= startHour || hour < endHour
    }
}

class DownloadTask(
    private val app: App,
    private val dao: DownloadDao,
    private val client: OkHttpClient,
    private val downloadId: Long,
    private val onProgress: (LiveProgress) -> Unit,
) {
    @Volatile var pauseRequested = false
    @Volatile var cancelRequested = false
    @Volatile var suppressStatus = false

    private lateinit var partProgress: AtomicLongArray
    @Volatile private var cachedGlobalLimit: Long = 0
    @Volatile private var lastLimitCheck: Long = 0

    suspend fun run() {
        var entity = dao.get(downloadId) ?: return
        try {
            when (entity.kind) {
                "hls" -> { runHls(entity); return }
                "torrent" -> { runTorrent(entity); return }
            }
            if (entity.totalBytes <= 0) {
                val probe = withContext(Dispatchers.IO) { Probe.probe(client, entity.url) }
                entity = entity.copy(
                    totalBytes = probe.totalBytes,
                    supportsRange = probe.supportsRange,
                    mimeType = entity.mimeType ?: probe.mimeType,
                    fileName = if (entity.fileName.isBlank() || entity.fileName == "download.bin") {
                        probe.fileName
                    } else entity.fileName,
                    category = Category.of(
                        if (entity.fileName.isBlank()) probe.fileName else entity.fileName,
                        entity.mimeType ?: probe.mimeType,
                    ),
                )
                dao.update(entity)
            }

            var parts = dao.parts(downloadId)
            if (parts.isEmpty()) {
                parts = RangeEngine.splitParts(entity.totalBytes, entity.parts, entity.supportsRange)
                    .map { PartEntity(downloadId, it.index, it.start, it.end, 0) }
                dao.insertParts(parts)
            }
            partProgress = AtomicLongArray(parts.size)
            parts.forEachIndexed { i, p -> partProgress.set(i, p.downloaded) }

            val tempFile = File(entity.tempPath)
            tempFile.parentFile?.mkdirs()
            if (entity.supportsRange && entity.totalBytes > 0) {
                withContext(Dispatchers.IO) {
                    RandomAccessFile(tempFile, "rw").use { it.setLength(entity.totalBytes) }
                }
            }

            dao.update(entity.copy(status = Status.RUNNING.name, error = null, scheduledAt = null))
            entity = dao.get(downloadId) ?: entity

            val limiter = RateLimiter {
                val now = System.currentTimeMillis()
                if (now - lastLimitCheck > 1000) {
                    lastLimitCheck = now
                    cachedGlobalLimit = runCatching {
                        kotlinx.coroutines.runBlocking { app.prefs.settings.first().globalSpeedLimit }
                    }.getOrDefault(cachedGlobalLimit)
                }
                listOf(entity.speedLimit, cachedGlobalLimit).filter { it > 0 }.minOrNull() ?: 0L
            }

            coroutineScope {
                val ticker = async { progressTicker(entity, parts) }
                try {
                    parts.mapIndexed { index, part ->
                        async(Dispatchers.IO) {
                            RangeEngine.downloadPartWithRetry(
                                client = client,
                                url = entity.url,
                                part = PartRange(part.partIndex, part.start, part.end),
                                alreadyProvider = { partProgress.get(index) },
                                file = tempFile,
                                limiter = limiter,
                                onBytes = { partProgress.set(index, it) },
                            )
                        }
                    }.forEach { it.await() }
                } finally {
                    ticker.cancel()
                }
            }

            flushProgress()
            val downloaded = partProgressSum()
            if (entity.totalBytes > 0 && downloaded < entity.totalBytes) {
                throw IOException("Incomplete download: $downloaded of ${entity.totalBytes}")
            }
            finalizeDownload(entity, tempFile, downloaded)
        } catch (ce: CancellationException) {
            flushQuietly()
            if (!suppressStatus) {
                val st = if (cancelRequested) Status.CANCELLED else Status.PAUSED
                dao.get(downloadId)?.let { dao.update(it.copy(status = st.name)) }
            }
            throw ce
        } catch (e: Exception) {
            flushQuietly()
            if (!suppressStatus) {
                dao.get(downloadId)?.let {
                    dao.update(
                        it.copy(
                            status = Status.FAILED.name,
                            error = (e.message ?: e.javaClass.simpleName).take(200),
                        )
                    )
                }
            }
        }
    }

    private suspend fun runHls(entity: DownloadEntity) {
        dao.update(entity.copy(status = Status.RUNNING.name, error = null, scheduledAt = null))
        val outTemp = File(entity.tempPath)
        outTemp.parentFile?.mkdirs()
        var lastBytes = 0L
        var lastTime = System.currentTimeMillis()
        var speed = 0L
        val history = ArrayDeque<Float>()
        val total = HlsDownloader(client).download(
            playlistUrl = entity.url,
            variant = null,
            outFile = outTemp,
            parallel = entity.parts.coerceIn(1, 8),
            isCancelled = { pauseRequested || cancelRequested },
        ) { doneSegs, totalSegs, doneBytes ->
            val now = System.currentTimeMillis()
            val dt = (now - lastTime).coerceAtLeast(1)
            val inst = (doneBytes - lastBytes) * 1000 / dt
            speed = if (speed == 0L) inst else (speed * 0.6 + inst * 0.4).toLong()
            lastBytes = doneBytes; lastTime = now
            history.addLast(speed.toFloat())
            while (history.size > 90) history.removeFirst()
            val estTotal = if (doneSegs > 0) doneBytes * totalSegs / doneSegs else -1
            onProgress(
                LiveProgress(
                    doneBytes, estTotal, speed, history.toList(),
                    listOf(if (totalSegs > 0) doneSegs.toFloat() / totalSegs else 0f),
                )
            )
            kotlinx.coroutines.runBlocking {
                dao.get(downloadId)?.let {
                    dao.update(it.copy(downloadedBytes = doneBytes, totalBytes = estTotal))
                }
            }
        }
        val fresh = dao.get(downloadId) ?: entity
        finalizeDownload(fresh.copy(totalBytes = total), outTemp, total)
    }

    private suspend fun runTorrent(entity: DownloadEntity) {
        dao.update(entity.copy(status = Status.RUNNING.name, error = null, scheduledAt = null))
        TorrentEngine.start(app)
        if (!TorrentEngine.available) {
            throw IOException(TorrentEngine.lastError ?: "موتور تورنت در دسترس نیست")
        }
        val saveDir = File(app.downloadsDir(), "torrent_${entity.id}").apply { mkdirs() }
        val torrentFile = File(app.downloadsDir(), "dl_${entity.id}.torrent")
        val hash = when {
            entity.url.startsWith("magnet:") -> TorrentEngine.addMagnet(entity.url, saveDir)
            torrentFile.isFile -> TorrentEngine.addTorrentFile(torrentFile.readBytes(), saveDir)
            else -> {
                // .torrent link over http: fetch bytes first.
                val bytes = withContext(Dispatchers.IO) {
                    client.newCall(okhttp3.Request.Builder().url(entity.url).build())
                        .execute().use { it.body?.bytes() ?: throw IOException("empty torrent") }
                }
                torrentFile.writeBytes(bytes)
                TorrentEngine.addTorrentFile(bytes, saveDir)
            }
        }
        dao.get(downloadId)?.let { dao.update(it.copy(infoHash = hash)) }
        val history = ArrayDeque<Float>()
        while (true) {
            if (pauseRequested || cancelRequested) {
                runCatching { TorrentEngine.pause(hash) }
                throw CancellationException("torrent paused")
            }
            val st = TorrentEngine.state(hash)
            if (st != null) {
                history.addLast(st.downloadRate.toFloat())
                while (history.size > 90) history.removeFirst()
                onProgress(
                    LiveProgress(st.downloaded, st.total, st.downloadRate, history.toList(),
                        listOf(st.progress))
                )
                dao.get(downloadId)?.let {
                    dao.update(
                        it.copy(
                            downloadedBytes = st.downloaded,
                            totalBytes = if (st.total > 0) st.total else it.totalBytes,
                            peers = st.peers, seeds = st.seeds,
                            fileName = if (st.name.isNotBlank() && it.fileName == "تورنت") st.name else it.fileName,
                        )
                    )
                }
                if (st.progress >= 1f || st.state.contains("seeding", true) ||
                    st.state.contains("finished", true)
                ) {
                    val fresh = dao.get(downloadId) ?: entity
                    val downloadedFile = File(st.savePath).takeIf { it.exists() }
                        ?: saveDir.listFiles()?.maxByOrNull { it.length() }
                    dao.update(
                        fresh.copy(
                            status = Status.COMPLETED.name,
                            downloadedBytes = st.total.coerceAtLeast(st.downloaded),
                            totalBytes = if (st.total > 0) st.total else fresh.totalBytes,
                            finalPath = downloadedFile?.absolutePath,
                            completedAt = System.currentTimeMillis(),
                            error = null,
                        )
                    )
                    onProgress(LiveProgress(st.downloaded, st.total, 0, emptyList()))
                    return
                }
            }
            delay(1000)
        }
    }

    private suspend fun progressTicker(entity: DownloadEntity, parts: List<PartEntity>) {
        var lastBytes = partProgressSum()
        var lastTime = System.currentTimeMillis()
        var speed = 0L
        val history = ArrayDeque<Float>()
        var tick = 0
        while (true) {
            delay(500)
            val now = System.currentTimeMillis()
            val bytes = partProgressSum()
            val dt = (now - lastTime).coerceAtLeast(1)
            val inst = (bytes - lastBytes) * 1000 / dt
            speed = if (speed == 0L) inst else (speed * 0.6 + inst * 0.4).toLong()
            lastBytes = bytes
            lastTime = now
            tick++
            if (tick % 2 == 0) {
                history.addLast(speed.toFloat())
                while (history.size > 90) history.removeFirst()
            }
            val partFractions = parts.mapIndexed { i, p ->
                if (p.length > 0) (partProgress.get(i).toFloat() / p.length).coerceIn(0f, 1f) else 0f
            }
            onProgress(LiveProgress(bytes, entity.totalBytes, speed, history.toList(), partFractions))
            dao.get(downloadId)?.let { dao.update(it.copy(downloadedBytes = bytes)) }
            if (tick % 4 == 0) persistParts()
        }
    }

    private fun partProgressSum(): Long {
        if (!::partProgress.isInitialized) return 0
        var s = 0L
        for (i in 0 until partProgress.length()) s += partProgress.get(i)
        return s
    }

    private suspend fun persistParts() {
        if (!::partProgress.isInitialized) return
        val parts = dao.parts(downloadId)
        parts.forEachIndexed { i, p ->
            val v = partProgress.get(i)
            if (v != p.downloaded) dao.updatePart(p.copy(downloaded = v))
        }
    }

    private suspend fun flushProgress() {
        persistParts()
        dao.get(downloadId)?.let { dao.update(it.copy(downloadedBytes = partProgressSum())) }
    }

    private suspend fun flushQuietly() {
        runCatching { persistParts() }
        runCatching {
            if (::partProgress.isInitialized) {
                dao.get(downloadId)?.let { dao.update(it.copy(downloadedBytes = partProgressSum())) }
            }
        }
    }

    private suspend fun finalizeDownload(entity: DownloadEntity, tempFile: File, downloaded: Long) {
        val settings = app.prefs.settings.first()
        val baseDir = app.downloadsDir()
        val dir = if (settings.autoCategorize) {
            File(baseDir, Category.folder(entity.category)).apply { mkdirs() }
        } else baseDir
        val finalFile = uniqueFile(dir, entity.fileName)
        withContext(Dispatchers.IO) {
            if (tempFile.absolutePath != finalFile.absolutePath) {
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
            }
        }
        val mime = entity.mimeType ?: mimeFromName(finalFile.name)
        val publicUri = withContext(Dispatchers.IO) {
            runCatching {
                exportToPublicDownloads(
                    finalFile, mime,
                    if (settings.autoCategorize) Category.folder(entity.category) else null,
                )
            }.getOrNull()
        }
        dao.update(
            entity.copy(
                status = Status.COMPLETED.name,
                downloadedBytes = if (entity.totalBytes > 0) entity.totalBytes else downloaded,
                finalPath = finalFile.absolutePath,
                publicUri = publicUri,
                completedAt = System.currentTimeMillis(),
                error = null,
            )
        )
        onProgress(LiveProgress(downloaded, entity.totalBytes, 0, emptyList()))
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var i = 1
        while (f.exists()) {
            f = File(dir, if (ext.isBlank()) "$base ($i)" else "$base ($i).$ext")
            i++
        }
        return f
    }

    private fun mimeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun exportToPublicDownloads(file: File, mime: String, subFolder: String?): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val resolver = app.contentResolver
        val relative = buildString {
            append(Environment.DIRECTORY_DOWNLOADS)
            append("/CDM")
            if (subFolder != null) append("/").append(subFolder)
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, relative)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: return null
        val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return uri.toString()
    }
}
