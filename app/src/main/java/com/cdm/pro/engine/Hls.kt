package com.cdm.pro.engine

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * پشتیبانی HLS (m3u8) — کاملاً Pure-JVM و بدون وابستگی اندرویدی، تا روی JVM تست شود.
 * پلی‌لیست مستر (کیفیت‌ها) و مدیا (سگمنت‌ها) خوانده می‌شود؛ دانلودر سگمنت‌ها را
 * موازی می‌گیرد، در صورت نیاز AES-128 را رمزگشایی می‌کند و به ترتیب به هم می‌چسباند.
 */

data class HlsVariant(
    val url: String,
    val bandwidth: Long,
    val resolution: String?,
    val codecs: String?,
    /** برچسب نمایشی مثل «720p» یا «2500 kbps». */
    val label: String,
)

data class HlsSegment(
    val url: String,
    val durationSec: Double,
    val keyUrl: String?,
    /** IV به صورت hex؛ اگر در پلی‌لیست نباشد از شمارهٔ توالی سگمنت ساخته می‌شود. */
    val keyIvHex: String?,
    /** بازهٔ بایتی نرمال‌شده به شکل «length@offset» یا null. */
    val byteRange: String?,
)

data class HlsPlaylist(
    val isMaster: Boolean,
    val variants: List<HlsVariant>,
    val segments: List<HlsSegment>,
    val totalDurationSec: Double,
)

object HlsParser {

    private val attrRegex = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

    fun parse(text: String, baseUrl: String): HlsPlaylist {
        val variants = mutableListOf<HlsVariant>()
        val segments = mutableListOf<HlsSegment>()

        var pendingVariant: Map<String, String>? = null
        var pendingDuration: Double? = null
        var pendingByteRange: String? = null
        var lastByteRangeEnd = 0L // برای EXT-X-BYTERANGE بدون offset
        var keyUrl: String? = null
        var keyIvHex: String? = null
        var mediaSequence = 0L
        var initSegment: HlsSegment? = null // EXT-X-MAP (fMP4)

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-STREAM-INF:") -> {
                    pendingVariant = parseAttrs(line.substringAfter(':'))
                }
                line.startsWith("#EXT-X-I-FRAME-STREAM-INF:") -> {
                    // کیفیت‌های I-frame برای دانلود کامل مناسب نیستند؛ نادیده گرفته می‌شوند.
                }
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val attrs = parseAttrs(line.substringAfter(':'))
                    val method = attrs["METHOD"]?.uppercase()
                    if (method == null || method == "NONE") {
                        keyUrl = null
                        keyIvHex = null
                    } else {
                        // فقط AES-128 پشتیبانی می‌شود؛ SAMPLE-AES و غیره هنگام دانلود خطا می‌دهند.
                        keyUrl = attrs["URI"]?.let { resolve(baseUrl, it) }
                        keyIvHex = attrs["IV"]?.removePrefix("0x")?.removePrefix("0X")
                    }
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val attrs = parseAttrs(line.substringAfter(':'))
                    val uri = attrs["URI"]
                    if (uri != null && initSegment == null) {
                        initSegment = HlsSegment(
                            url = resolve(baseUrl, uri),
                            durationSec = 0.0,
                            keyUrl = null,
                            keyIvHex = null,
                            byteRange = attrs["BYTERANGE"]?.let { normalizeByteRange(it, 0L) },
                        )
                    }
                }
                line.startsWith("#EXT-X-BYTERANGE:") -> {
                    val spec = line.substringAfter(':').trim()
                    pendingByteRange = normalizeByteRange(spec, lastByteRangeEnd)
                    val len = spec.substringBefore('@').toLongOrNull() ?: 0L
                    val off = pendingByteRange?.substringAfter('@')?.toLongOrNull() ?: 0L
                    lastByteRangeEnd = off + len
                }
                line.startsWith("#EXTINF:") -> {
                    pendingDuration = line.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                }
                line.startsWith("#") -> {
                    // بقیهٔ تگ‌ها (TARGETDURATION، ENDLIST، DISCONTINUITY و...) برای دانلود لازم نیستند.
                }
                else -> {
                    // خط URI
                    val url = resolve(baseUrl, line)
                    val attrs = pendingVariant
                    if (attrs != null) {
                        val bandwidth = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
                        val resolution = attrs["RESOLUTION"]
                        variants += HlsVariant(
                            url = url,
                            bandwidth = bandwidth,
                            resolution = resolution,
                            codecs = attrs["CODECS"],
                            label = labelFor(bandwidth, resolution),
                        )
                        pendingVariant = null
                    } else if (pendingDuration != null) {
                        val seq = mediaSequence + segments.size
                        segments += HlsSegment(
                            url = url,
                            durationSec = pendingDuration,
                            keyUrl = keyUrl,
                            keyIvHex = if (keyUrl != null) (keyIvHex ?: "%032x".format(seq)) else null,
                            byteRange = pendingByteRange,
                        )
                        pendingDuration = null
                        pendingByteRange = null
                    }
                }
            }
        }

        val allSegments = if (initSegment != null && segments.isNotEmpty()) {
            listOf(initSegment) + segments
        } else {
            segments
        }
        return HlsPlaylist(
            isMaster = variants.isNotEmpty(),
            variants = variants,
            segments = allSegments,
            totalDurationSec = segments.sumOf { it.durationSec },
        )
    }

    private fun labelFor(bandwidth: Long, resolution: String?): String {
        val height = resolution?.substringAfter('x', "")?.toIntOrNull()
            ?: resolution?.substringAfter('X', "")?.toIntOrNull()
        if (height != null && height > 0) return "${height}p"
        if (bandwidth > 0) return "${bandwidth / 1000} kbps"
        return "auto"
    }

    private fun parseAttrs(s: String): Map<String, String> =
        attrRegex.findAll(s).associate { m ->
            m.groupValues[1] to m.groupValues[2].trim().removeSurrounding("\"")
        }

    /** «length[@offset]» را به «length@offset» نرمال می‌کند؛ offset غایب = انتهای بازهٔ قبلی. */
    private fun normalizeByteRange(spec: String, defaultOffset: Long): String? {
        val len = spec.substringBefore('@').trim().toLongOrNull() ?: return null
        val off = spec.substringAfter('@', "").trim().toLongOrNull() ?: defaultOffset
        return "$len@$off"
    }

    fun resolve(baseUrl: String, ref: String): String = try {
        URL(URL(baseUrl), ref).toString()
    } catch (e: Exception) {
        ref
    }
}

class HlsDownloader(private val client: OkHttpClient) {

    suspend fun fetchPlaylist(url: String): HlsPlaylist = withContext(Dispatchers.IO) {
        val text = getText(url)
        HlsParser.parse(text, url)
    }

    /**
     * دانلود کامل یک استریم HLS به [outFile].
     * اگر [playlistUrl] مستر باشد، [variant] انتخابی (یا بالاترین پهنای باند) گرفته می‌شود.
     * سگمنت‌ها در فایل‌های موقت «<نام>.partN» کنار خروجی ذخیره می‌شوند؛ سگمنتی که
     * فایلش کامل است و نشان «.ok» دارد رد می‌شود (ادامهٔ دانلود). در پایان به ترتیب
     * چسبانده و فایل‌های موقت پاک می‌شوند. خروجی: مجموع بایت فایل نهایی.
     */
    suspend fun download(
        playlistUrl: String,
        variant: HlsVariant?,
        outFile: File,
        parallel: Int = 4,
        isCancelled: () -> Boolean = { false },
        onProgress: (doneSegs: Int, totalSegs: Int, doneBytes: Long) -> Unit = { _, _, _ -> },
    ): Long {
        var playlist = fetchPlaylist(playlistUrl)
        if (playlist.isMaster) {
            val chosen = variant
                ?: playlist.variants.maxByOrNull { it.bandwidth }
                ?: throw IOException("HLS master playlist has no variants")
            playlist = fetchPlaylist(chosen.url)
        }
        val segments = playlist.segments
        if (segments.isEmpty()) throw IOException("HLS playlist has no segments")

        val dir = outFile.absoluteFile.parentFile ?: File(".")
        dir.mkdirs()
        val doneSegs = AtomicInteger(0)
        val doneBytes = AtomicLong(0)
        val keyCache = ConcurrentHashMap<String, ByteArray>()
        val semaphore = Semaphore(parallel.coerceIn(1, 16))

        coroutineScope {
            segments.mapIndexed { index, segment ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        if (isCancelled()) throw CancellationException("HLS download cancelled")
                        val part = partFile(outFile, index)
                        val marker = File(part.path + ".ok")
                        val expected = marker.takeIf { it.isFile }
                            ?.readText()?.trim()?.toLongOrNull()
                        if (part.isFile && part.length() > 0 && expected != null && expected == part.length()) {
                            // سگمنت از اجرای قبلی کامل است.
                            doneBytes.addAndGet(part.length())
                        } else {
                            val bytes = downloadSegmentWithRetry(segment, part, keyCache, isCancelled)
                            marker.writeText(bytes.toString())
                            doneBytes.addAndGet(bytes)
                        }
                        onProgress(doneSegs.incrementAndGet(), segments.size, doneBytes.get())
                    }
                }
            }.awaitAll()
        }

        if (isCancelled()) throw CancellationException("HLS download cancelled")

        // چسباندن به ترتیب و پاک‌کردن موقت‌ها
        var total = 0L
        withContext(Dispatchers.IO) {
            FileOutputStream(outFile).use { out ->
                val buf = ByteArray(64 * 1024)
                for (index in segments.indices) {
                    val part = partFile(outFile, index)
                    part.inputStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                        }
                    }
                }
            }
            for (index in segments.indices) {
                val part = partFile(outFile, index)
                part.delete()
                File(part.path + ".ok").delete()
            }
        }
        return total
    }

    private fun partFile(outFile: File, index: Int): File =
        File(outFile.absoluteFile.parentFile, outFile.name + ".part" + index)

    private suspend fun downloadSegmentWithRetry(
        segment: HlsSegment,
        part: File,
        keyCache: ConcurrentHashMap<String, ByteArray>,
        isCancelled: () -> Boolean,
    ): Long {
        var lastError: IOException? = null
        repeat(3) { attempt ->
            try {
                return downloadSegment(segment, part, keyCache, isCancelled)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                lastError = e
                if (attempt < 2) delay(1000L * (attempt + 1))
            }
        }
        throw lastError ?: IOException("HLS segment failed: ${segment.url}")
    }

    private fun downloadSegment(
        segment: HlsSegment,
        part: File,
        keyCache: ConcurrentHashMap<String, ByteArray>,
        isCancelled: () -> Boolean,
    ): Long {
        val range = segment.byteRange?.let {
            val len = it.substringBefore('@').toLong()
            val off = it.substringAfter('@').toLong()
            off to len
        }
        val builder = Request.Builder().url(segment.url).get()
        if (range != null) {
            builder.header("Range", "bytes=${range.first}-${range.first + range.second - 1}")
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for segment ${segment.url}")
            val body = resp.body ?: throw IOException("Empty segment body: ${segment.url}")
            var input: InputStream = body.byteStream()
            if (range != null && resp.code == 200) {
                // سرور Range را نادیده گرفته؛ خودمان برش می‌زنیم.
                input = LimitedInputStream(input, range.first, range.second)
            }
            if (segment.keyUrl != null) {
                val key = keyCache.getOrPut(segment.keyUrl) { getBytes(segment.keyUrl) }
                if (key.size != 16) throw IOException("HLS AES key must be 16 bytes, got ${key.size}")
                val iv = ivBytes(segment.keyIvHex)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                input = CipherInputStream(input, cipher)
            }
            var written = 0L
            FileOutputStream(part).use { out ->
                val buf = ByteArray(64 * 1024)
                input.use { stream ->
                    while (true) {
                        if (isCancelled()) throw CancellationException("HLS download cancelled")
                        val n = stream.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        written += n
                    }
                }
            }
            if (written == 0L) throw IOException("Empty segment: ${segment.url}")
            return written
        }
    }

    private fun ivBytes(hex: String?): ByteArray {
        val clean = (hex ?: "").removePrefix("0x").removePrefix("0X")
            .filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            .padStart(32, '0').takeLast(32)
        return ByteArray(16) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    private fun getText(url: String): String {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $url")
            return resp.body?.string() ?: throw IOException("Empty playlist: $url")
        }
    }

    private fun getBytes(url: String): ByteArray {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for key $url")
            return resp.body?.bytes() ?: throw IOException("Empty key: $url")
        }
    }

    /** رد کردن [skip] بایت اول و خواندن حداکثر [limit] بایت. */
    private class LimitedInputStream(
        private val inner: InputStream,
        skip: Long,
        private var remaining: Long,
    ) : InputStream() {
        init {
            var left = skip
            val buf = ByteArray(8192)
            while (left > 0) {
                val n = inner.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) break
                left -= n
            }
        }

        override fun read(): Int {
            if (remaining <= 0) return -1
            val b = inner.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0) return -1
            val n = inner.read(b, off, minOf(len.toLong(), remaining).toInt())
            if (n > 0) remaining -= n
            return n
        }

        override fun close() = inner.close()
    }
}
