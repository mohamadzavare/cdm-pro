package com.cdm.pro.engine

import android.content.Context
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.Sha1Hash
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.swig.session_handle
import java.io.File
import com.frostwire.jlibtorrent.TorrentInfo as JLibTorrentInfo

/**
 * موتور تورنت روی jlibtorrent ‏1.2.0.18‏ (com.frostwire:jlibtorrent).
 *
 * نکتهٔ مهم: جارِ خالی jlibtorrent فقط کلاس‌های جاواست؛ کتابخانهٔ نیتیو
 * (libjlibtorrent.so برای هر ABI) باید جداگانه به APK اضافه شود، وگرنه
 * [available] ‏false می‌ماند و [lastError] دلیلش را نگه می‌دارد.
 *
 * ماندگاری: API سطح‌بالای این نسخه write_resume_data/read_resume_data را
 * بیرون نمی‌دهد (SaveResumeDataAlert فقط AddTorrentParams می‌دهد که سریالایز
 * نمی‌شود)، پس به‌جای resume-data واقعی این‌ها ذخیره می‌شود:
 *  - وضعیت سشن با SessionManager.saveState()/loadState()
 *  - رجیستری خودمان (مگنت یا فایل .torrent + پوشهٔ ذخیره) در filesDir
 * هنگام شروع دوباره تورنت‌ها اضافه می‌شوند و libtorrent فایل‌های موجود را
 * خودش چک می‌کند؛ یعنی ادامهٔ دانلود کار می‌کند، فقط با یک چک اولیه.
 */
object TorrentEngine {

    data class TorrentState(
        val infoHash: String,
        val name: String,
        /** ۰ تا ۱ */
        val progress: Float,
        val downloaded: Long,
        val total: Long,
        val downloadRate: Long,
        val peers: Int,
        val seeds: Int,
        /** downloading / seeding / finished / paused / checking_files / downloading_metadata / ... */
        val state: String,
        val savePath: String,
    )

    /** بعد از start موفق true می‌شود؛ اگر نیتیو لود نشود false می‌ماند. */
    var available: Boolean = false
        private set

    var lastError: String? = null
        private set

    private var session: SessionManager? = null
    private var stateDir: File? = null

    // infoHash -> (saveDir, magnet یا نام فایل .torrent ذخیره‌شده)
    private val registry = LinkedHashMap<String, Pair<String, String>>()
    private val paused = mutableSetOf<String>()

    @Synchronized
    fun start(context: Context) {
        if (available && session?.isRunning == true) return
        try {
            val dir = File(context.applicationContext.filesDir, "torrent-engine").apply { mkdirs() }
            stateDir = dir
            val manager = SessionManager()
            manager.addListener(resumeListener)
            val stateFile = File(dir, "session.state")
            if (stateFile.isFile && stateFile.length() > 0) {
                runCatching { manager.loadState(stateFile.readBytes()) }
            }
            manager.start()
            session = manager
            available = true
            lastError = null
            restoreRegistry(dir)
        } catch (t: Throwable) {
            // UnsatisfiedLinkError و هر خطای نیتیو دیگر اینجا گرفته می‌شود.
            available = false
            lastError = t.message ?: t.javaClass.simpleName
            session = null
        }
    }

    /** اضافه‌کردن مگنت؛ info-hash (hex) برمی‌گردد. */
    @Synchronized
    fun addMagnet(magnet: String, saveDir: File): String {
        val manager = requireSession()
        val info = TorrentParser.parseMagnet(magnet)
            ?: throw IllegalArgumentException("Invalid magnet link")
        saveDir.mkdirs()
        manager.download(magnet, saveDir)
        registry[info.infoHashHex] = saveDir.absolutePath to magnet
        persistRegistry()
        return info.infoHashHex
    }

    /** اضافه‌کردن فایل .torrent از روی بایت‌ها؛ info-hash (hex) برمی‌گردد. */
    @Synchronized
    fun addTorrentFile(bytes: ByteArray, saveDir: File): String {
        val manager = requireSession()
        val torrentInfo = JLibTorrentInfo(bytes)
        val infoHash = torrentInfo.infoHash().toHex().lowercase()
        saveDir.mkdirs()
        manager.download(torrentInfo, saveDir)
        // بایت‌های .torrent نگه داشته می‌شوند تا بعد از ری‌استارت دوباره اضافه شود.
        val storedName = "$infoHash.torrent"
        stateDir?.let { File(it, storedName).writeBytes(bytes) }
        registry[infoHash] = saveDir.absolutePath to storedName
        persistRegistry()
        return infoHash
    }

    @Synchronized
    fun pause(infoHash: String) {
        val handle = find(infoHash) ?: return
        runCatching {
            handle.pause()
            if (handle.needSaveResumeData()) handle.saveResumeData()
        }
        paused += infoHash.lowercase()
        saveSessionState()
    }

    @Synchronized
    fun resume(infoHash: String) {
        val handle = find(infoHash) ?: return
        runCatching { handle.resume() }
        paused -= infoHash.lowercase()
    }

    @Synchronized
    fun remove(infoHash: String, deleteFiles: Boolean) {
        val manager = session ?: return
        val hash = infoHash.lowercase()
        val handle = find(hash)
        if (handle != null) {
            runCatching {
                if (deleteFiles) {
                    manager.remove(handle, session_handle.delete_files)
                } else {
                    manager.remove(handle)
                }
            }
        }
        registry.remove(hash)?.let { (_, payload) ->
            if (payload.endsWith(".torrent")) stateDir?.let { File(it, payload).delete() }
        }
        paused -= hash
        persistRegistry()
        saveSessionState()
    }

    fun state(infoHash: String): TorrentState? {
        val hash = infoHash.lowercase()
        val handle = find(hash) ?: return null
        return runCatching { toState(hash, handle) }.getOrNull()
    }

    fun allStates(): List<TorrentState> =
        registry.keys.mapNotNull { state(it) }

    // ---------- داخلی ----------

    private fun requireSession(): SessionManager {
        val manager = session
        if (!available || manager == null) {
            throw IllegalStateException(lastError ?: "Torrent engine is not started")
        }
        if (!manager.isRunning) manager.start()
        return manager
    }

    private fun find(infoHash: String): TorrentHandle? {
        val manager = session ?: return null
        return runCatching {
            manager.find(Sha1Hash(infoHash.lowercase()))?.takeIf { it.isValid }
        }.getOrNull()
    }

    private fun toState(infoHash: String, handle: TorrentHandle): TorrentState {
        val status = handle.status()
        val stateName = if (infoHash in paused) {
            "paused"
        } else {
            status.state().name.lowercase()
        }
        return TorrentState(
            infoHash = infoHash,
            name = status.name()?.ifBlank { null } ?: handle.name() ?: "",
            progress = status.progress(),
            downloaded = status.totalDone(),
            total = if (status.totalWanted() > 0) status.totalWanted() else status.total(),
            downloadRate = status.downloadRate().toLong(),
            peers = status.numPeers(),
            seeds = status.numSeeds(),
            state = stateName,
            savePath = handle.savePath() ?: registry[infoHash]?.first ?: "",
        )
    }

    private val resumeListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.SAVE_RESUME_DATA.swig(),
            AlertType.TORRENT_FINISHED.swig(),
            AlertType.METADATA_RECEIVED.swig(),
        )

        override fun alert(alert: Alert<*>) {
            // AddTorrentParams این نسخه سریالایز نمی‌شود؛ وضعیت سشن ذخیره می‌شود
            // و رجیستری خودمان برای اضافه‌کردن دوباره کافی است (توضیح بالای فایل).
            saveSessionState()
        }
    }

    @Synchronized
    private fun saveSessionState() {
        val manager = session ?: return
        val dir = stateDir ?: return
        runCatching {
            val bytes = manager.saveState()
            if (bytes != null && bytes.isNotEmpty()) {
                File(dir, "session.state").writeBytes(bytes)
            }
        }
    }

    private fun registryFile(): File? = stateDir?.let { File(it, "registry.tsv") }

    @Synchronized
    private fun persistRegistry() {
        val file = registryFile() ?: return
        runCatching {
            file.writeText(
                registry.entries.joinToString("\n") { (hash, v) ->
                    "$hash\t${v.first}\t${v.second}"
                }
            )
        }
    }

    private fun restoreRegistry(dir: File) {
        val file = File(dir, "registry.tsv")
        if (!file.isFile) return
        val manager = session ?: return
        file.readLines().forEach { line ->
            val parts = line.split("\t", limit = 3)
            if (parts.size < 3) return@forEach
            val (hash, savePath, payload) = parts
            registry[hash] = savePath to payload
            runCatching {
                val saveDir = File(savePath).apply { mkdirs() }
                if (payload.startsWith("magnet:")) {
                    manager.download(payload, saveDir)
                } else {
                    val torrentFile = File(dir, payload)
                    if (torrentFile.isFile) {
                        manager.download(JLibTorrentInfo(torrentFile.readBytes()), saveDir)
                    }
                }
            }.onFailure { lastError = it.message }
        }
    }
}
