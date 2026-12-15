package com.cdm.pro.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * محاسبهٔ چک‌سام فایل دانلودشده برای اطمینان از سالم‌بودن آن.
 *
 * الگوریتم‌های پشتیبانی‌شده: `MD5` و `SHA-256` (نوشتن `SHA256` هم قبول است).
 * خواندن فایل تکه‌تکه و روی دیسپچر IO انجام می‌شود تا فایل‌های بزرگ
 * حافظه را پر نکنند و رابط کاربری گیر نکند؛ لغو کوروتین هم وسط کار
 * بررسی می‌شود.
 */
object Checksum {

    private const val BUFFER_SIZE = 64 * 1024

    /**
     * چک‌سام [file] را با [algorithm] حساب می‌کند و به صورت هگز با حروف
     * کوچک برمی‌گرداند.
     *
     * @throws IllegalArgumentException اگر الگوریتم پشتیبانی نشود.
     * @throws java.io.IOException اگر فایل خوانده نشود.
     */
    suspend fun compute(file: File, algorithm: String): String =
        withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance(normalize(algorithm))
            val buffer = ByteArray(BUFFER_SIZE)
            FileInputStream(file).use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            digest.digest().toHex()
        }

    /**
     * مقایسهٔ چک‌سام حساب‌شده با مقدار مورد انتظار؛ به بزرگی/کوچکی حروف
     * و فاصله‌های اضافی حساس نیست. مقدار خالی هرگز مطابق نیست.
     */
    fun matches(computed: String, expected: String): Boolean {
        val a = computed.trim().lowercase().replace(" ", "")
        val b = expected.trim().lowercase().replace(" ", "")
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b
    }

    private fun normalize(algorithm: String): String =
        when (algorithm.trim().uppercase().replace("_", "-")) {
            "MD5" -> "MD5"
            "SHA-256", "SHA256" -> "SHA-256"
            else -> throw IllegalArgumentException(
                "الگوریتم چک‌سام پشتیبانی نمی‌شود: $algorithm"
            )
        }

    private fun ByteArray.toHex(): String {
        val hex = "0123456789abcdef"
        val sb = StringBuilder(size * 2)
        for (byte in this) {
            val v = byte.toInt() and 0xFF
            sb.append(hex[v ushr 4])
            sb.append(hex[v and 0x0F])
        }
        return sb.toString()
    }
}
