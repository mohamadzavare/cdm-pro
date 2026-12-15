package com.cdm.pro.engine

import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest

/**
 * خواندن فایل .torrent و لینک مگنت — Pure-JVM (بدون اندروید و بدون کتابخانهٔ خارجی).
 * پارسِر bencode بازهٔ خام هر مقدار را نگه می‌دارد تا info-hash از روی بایت‌های
 * اصلی دیکشنری info حساب شود (نه از بازسازی آن).
 */

data class TorrentInfo(
    val name: String,
    val totalSize: Long,
    /** مسیر نسبی هر فایل (با نام پوشهٔ ریشه در حالت چندفایلی) و اندازه‌اش. */
    val files: List<Pair<String, Long>>,
    val infoHashHex: String,
    val trackers: List<String>,
    val pieceLength: Long,
)

data class MagnetInfo(
    val infoHashHex: String,
    val displayName: String?,
    val trackers: List<String>,
)

object TorrentParser {

    fun parse(bytes: ByteArray): TorrentInfo {
        val root = BencodeReader(bytes).readValue()
        val dict = root.value as? Map<*, *> ?: throw IOException("Torrent root is not a dictionary")
        val infoNode = dict["info"] as? BNode ?: throw IOException("Torrent has no info dictionary")
        val info = infoNode.value as? Map<*, *> ?: throw IOException("Torrent info is not a dictionary")

        val infoHash = sha1Hex(bytes.copyOfRange(infoNode.start, infoNode.end))
        val name = info.string("name.utf-8") ?: info.string("name") ?: "torrent"
        val pieceLength = info.long("piece length") ?: 0L

        val filesNode = (info["files"] as? BNode)?.value as? List<*>
        val files: List<Pair<String, Long>>
        if (filesNode != null) {
            files = filesNode.mapNotNull { entry ->
                val fileDict = (entry as? BNode)?.value as? Map<*, *> ?: return@mapNotNull null
                val length = fileDict.long("length") ?: 0L
                val pathParts = ((fileDict["path.utf-8"] as? BNode)?.value as? List<*>)
                    ?: ((fileDict["path"] as? BNode)?.value as? List<*>)
                val rel = pathParts?.mapNotNull { (it as? BNode)?.value as? ByteArray }
                    ?.joinToString("/") { String(it, Charsets.UTF_8) }
                    ?: return@mapNotNull null
                "$name/$rel" to length
            }
        } else {
            files = listOf(name to (info.long("length") ?: 0L))
        }

        val trackers = linkedSetOf<String>()
        dict.string("announce")?.let { trackers += it }
        val tiers = (dict["announce-list"] as? BNode)?.value as? List<*>
        tiers?.forEach { tier ->
            when (val v = (tier as? BNode)?.value) {
                is List<*> -> v.forEach { item ->
                    ((item as? BNode)?.value as? ByteArray)?.let { trackers += String(it, Charsets.UTF_8) }
                }
                is ByteArray -> trackers += String(v, Charsets.UTF_8)
            }
        }

        return TorrentInfo(
            name = name,
            totalSize = files.sumOf { it.second },
            files = files,
            infoHashHex = infoHash,
            trackers = trackers.toList(),
            pieceLength = pieceLength,
        )
    }

    /** لینک magnet:?xt=urn:btih:... — هش hex چهل‌تایی یا base32 سی‌ودوتایی. */
    fun parseMagnet(uri: String): MagnetInfo? {
        val trimmed = uri.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) return null
        var infoHash: String? = null
        var displayName: String? = null
        val trackers = mutableListOf<String>()
        for (pair in trimmed.substringAfter('?').split('&')) {
            if (pair.isEmpty()) continue
            val key = pair.substringBefore('=')
            val value = decode(pair.substringAfter('=', ""))
            when (key) {
                "xt" -> {
                    val hash = value.removePrefix("urn:btih:").removePrefix("URN:BTIH:")
                    infoHash = when {
                        hash.length == 40 && hash.all { it.isHexDigit() } -> hash.lowercase()
                        hash.length == 32 -> base32ToHex(hash)
                        else -> infoHash
                    }
                }
                "dn" -> displayName = value.ifBlank { null }
                "tr" -> if (value.isNotBlank()) trackers += value
            }
        }
        val hash = infoHash ?: return null
        return MagnetInfo(hash, displayName, trackers)
    }

    private fun decode(s: String): String =
        runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun Char.isHexDigit(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun base32ToHex(s: String): String? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        var buffer = 0
        var bits = 0
        val out = StringBuilder()
        for (c in s.uppercase()) {
            val v = alphabet.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.append("%02x".format((buffer shr bits) and 0xFF))
            }
        }
        return out.toString().takeIf { it.length == 40 }
    }

    private fun sha1Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun Map<*, *>.string(key: String): String? =
        ((this[key] as? BNode)?.value as? ByteArray)?.let { String(it, Charsets.UTF_8) }

    private fun Map<*, *>.long(key: String): Long? =
        (this[key] as? BNode)?.value as? Long

    /** مقدار bencode همراه با بازهٔ خامش در بایت‌های اصلی [start, end). */
    private class BNode(val value: Any, val start: Int, val end: Int)

    private class BencodeReader(private val bytes: ByteArray) {
        private var pos = 0

        fun readValue(): BNode {
            if (pos >= bytes.size) throw IOException("Unexpected end of torrent data")
            val start = pos
            return when (val c = bytes[pos].toInt().toChar()) {
                'i' -> {
                    pos++
                    val endMark = indexOf('e', pos)
                    val num = String(bytes, pos, endMark - pos, Charsets.US_ASCII).toLongOrNull()
                        ?: throw IOException("Bad bencode integer at $start")
                    pos = endMark + 1
                    BNode(num, start, pos)
                }
                'l' -> {
                    pos++
                    val list = mutableListOf<BNode>()
                    while (peek() != 'e') list += readValue()
                    pos++ // 'e'
                    BNode(list, start, pos)
                }
                'd' -> {
                    pos++
                    val map = LinkedHashMap<String, BNode>()
                    while (peek() != 'e') {
                        val keyNode = readValue()
                        val key = (keyNode.value as? ByteArray)?.let { String(it, Charsets.UTF_8) }
                            ?: throw IOException("Bencode dictionary key is not a string at ${keyNode.start}")
                        map[key] = readValue()
                    }
                    pos++ // 'e'
                    BNode(map, start, pos)
                }
                in '0'..'9' -> {
                    val colon = indexOf(':', pos)
                    val len = String(bytes, pos, colon - pos, Charsets.US_ASCII).toIntOrNull()
                        ?: throw IOException("Bad bencode string length at $start")
                    val dataStart = colon + 1
                    if (len < 0 || dataStart + len > bytes.size) {
                        throw IOException("Bencode string overruns data at $start")
                    }
                    pos = dataStart + len
                    BNode(bytes.copyOfRange(dataStart, pos), start, pos)
                }
                else -> throw IOException("Bad bencode token '$c' at $start")
            }
        }

        private fun peek(): Char {
            if (pos >= bytes.size) throw IOException("Unexpected end of torrent data")
            return bytes[pos].toInt().toChar()
        }

        private fun indexOf(target: Char, from: Int): Int {
            var i = from
            while (i < bytes.size) {
                if (bytes[i].toInt().toChar() == target) return i
                i++
            }
            throw IOException("Missing '$target' in torrent data")
        }
    }
}
