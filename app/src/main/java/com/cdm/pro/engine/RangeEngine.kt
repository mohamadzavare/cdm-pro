package com.cdm.pro.engine

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Pure-JVM multi-part download core (no Android dependencies) so the exact
 * code that ships in the app can be unit-tested against a local Range server.
 */

/** One byte-range slice of a file. [end] is inclusive; -1 = to end of stream. */
data class PartRange(val index: Int, val start: Long, val end: Long) {
    val length: Long get() = if (end >= start && end >= 0) end - start + 1 else -1
}

object RangeEngine {

    /**
     * Split [total] bytes into at most [requestedParts] contiguous ranges.
     * Falls back to a single range when the size is unknown or the server
     * does not support Range requests.
     */
    fun splitParts(total: Long, requestedParts: Int, supportsRange: Boolean): List<PartRange> {
        if (!supportsRange || total <= 0) {
            return listOf(PartRange(0, 0, if (total > 0) total - 1 else -1))
        }
        val count = requestedParts.coerceIn(1, 16).toLong().coerceAtMost(total).toInt().coerceAtLeast(1)
        val chunk = total / count
        return (0 until count).map { i ->
            val start = i * chunk
            val end = if (i == count - 1) total - 1 else start + chunk - 1
            PartRange(i, start, end)
        }
    }

    /**
     * Download (or resume) one [part] into [file] at its absolute offset.
     * [already] bytes of this part are assumed present in the file already.
     * [onBytes] is called with the new downloaded count for this part.
     * Throws IOException on transient failures (caller retries/resumes),
     * FatalHttpException on 4xx.
     */
    suspend fun downloadPart(
        client: OkHttpClient,
        url: String,
        part: PartRange,
        already: Long,
        file: File,
        limiter: RateLimiter? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        onBytes: (Long) -> Unit = {},
    ) {
        var downloaded = already
        if (part.end >= 0 && part.start + downloaded > part.end) return
        val pos = part.start + downloaded
        val rangeHeader = "bytes=$pos-${if (part.end >= 0) part.end else ""}"
        val builder = Request.Builder().url(url).header("Range", rangeHeader).get()
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            when {
                resp.code == 206 || (resp.code == 200 && pos == 0L) -> Unit
                resp.code == 200 && part.start == 0L && downloaded > 0 -> {
                    // Server ignored Range: restart this part from scratch.
                    onBytes(0)
                    downloadPart(client, url, part, 0, file, limiter, extraHeaders, onBytes)
                    return
                }
                resp.code == 416 && part.end >= 0 -> {
                    onBytes(part.length)
                    return
                }
                resp.code in 400..499 -> throw FatalHttpException(resp.code)
                else -> throw IOException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IOException("Empty response body")
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(pos)
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        limiter?.acquire(n)
                        raf.write(buf, 0, n)
                        downloaded += n
                        onBytes(downloaded)
                    }
                }
            }
            if (part.end >= 0 && downloaded < part.length) {
                throw IOException("Connection closed early")
            }
        }
    }

    /** Retry wrapper: transient IOExceptions resume from the last byte. */
    suspend fun downloadPartWithRetry(
        client: OkHttpClient,
        url: String,
        part: PartRange,
        alreadyProvider: () -> Long,
        file: File,
        limiter: RateLimiter? = null,
        maxAttempts: Int = 5,
        onBytes: (Long) -> Unit = {},
    ) {
        var attempts = 0
        while (true) {
            try {
                downloadPart(client, url, part, alreadyProvider(), file, limiter, onBytes = onBytes)
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: FatalHttpException) {
                throw e
            } catch (e: IOException) {
                attempts++
                if (attempts >= maxAttempts) throw e
                delay(1500L * attempts)
            }
        }
    }
}

class FatalHttpException(code: Int) : IOException("HTTP $code")

/** Token-bucket rate limiter; the rate is read live so limits can change mid-download. */
class RateLimiter(private val rateProvider: () -> Long) {
    private val lock = Any()
    private var windowStart = System.currentTimeMillis()
    private var windowBytes = 0L

    suspend fun acquire(n: Int) {
        while (true) {
            val rate = rateProvider()
            if (rate <= 0) return
            val sleepMs = synchronized(lock) {
                val now = System.currentTimeMillis()
                if (now - windowStart >= 1000) {
                    windowStart = now
                    windowBytes = 0
                }
                if (windowBytes + n <= rate || windowBytes == 0L) {
                    windowBytes += n
                    0L
                } else {
                    1000 - (now - windowStart)
                }
            }
            if (sleepMs <= 0) return
            delay(sleepMs.coerceIn(10, 1000))
        }
    }
}
