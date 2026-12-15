package com.cdm.pro.engine

import java.net.URLDecoder
import okhttp3.OkHttpClient
import okhttp3.Request

data class ProbeResult(
    val totalBytes: Long = -1,
    val supportsRange: Boolean = false,
    val fileName: String = "download.bin",
    val mimeType: String? = null,
)

object Probe {
    fun probe(client: OkHttpClient, url: String): ProbeResult {
        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=0-0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val mime = resp.header("Content-Type")?.substringBefore(";")?.trim()
            val fileName = fileNameFromHeaders(resp.header("Content-Disposition"))
                ?: fileNameFromUrl(url)
            return if (resp.code == 206) {
                val range = resp.header("Content-Range") // e.g. "bytes 0-0/12345"
                val total = range?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                ProbeResult(total, true, sanitize(fileName), mime)
            } else {
                val total = resp.body?.contentLength() ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                ProbeResult(total, false, sanitize(fileName), mime)
            }
        }
    }

    fun fileNameFromHeaders(contentDisposition: String?): String? {
        if (contentDisposition == null) return null
        // filename*=UTF-8''name%20x
        val star = Regex("""filename\*\s*=\s*[^']*''([^;]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.get(1)
        if (star != null) return runCatching { URLDecoder.decode(star, "UTF-8") }.getOrDefault(star)
        val plain = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.get(1)
        return plain?.trim()
    }

    fun fileNameFromUrl(url: String): String {
        val noQuery = url.substringBefore('?').substringBefore('#')
        val last = noQuery.substringAfterLast('/').ifBlank { "download.bin" }
        return runCatching { URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
    }

    fun sanitize(name: String): String {
        var n = name.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").trim().trim('.')
        if (n.isBlank()) n = "download.bin"
        if (n.length > 120) {
            val ext = n.substringAfterLast('.', "")
            n = if (ext.isNotBlank() && ext.length < 10) {
                n.take(120 - ext.length - 1) + "." + ext
            } else n.take(120)
        }
        return n
    }

    fun isProbablyUrl(text: String): Boolean {
        val t = text.trim()
        return (t.startsWith("http://") || t.startsWith("https://")) && !t.contains(' ') && t.contains('.')
    }

    fun extractUrl(text: String): String? =
        Regex("""https?://[^\s"'<>]+""").find(text)?.value?.trimEnd('.', ',', ')')
}
