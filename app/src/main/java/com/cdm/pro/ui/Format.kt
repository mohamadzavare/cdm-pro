package com.cdm.pro.ui

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val oneDecimal = DecimalFormat("0.#")
private val faDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

/** Convert Latin digits (and the decimal point) to Persian digits. */
fun faNum(value: Any): String {
    val s = value.toString()
    val sb = StringBuilder(s.length)
    for (c in s) {
        sb.append(
            when {
                c in '0'..'9' -> faDigits[c - '0']
                c == '.' -> '٫'
                c == '%' -> '٪'
                else -> c
            }
        )
    }
    return sb.toString()
}

fun faPercent(fraction: Float): String = faNum("${(fraction * 100).toInt()}٪")

/** e.g. ۱۲٫۴ مگابایت */
fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "نامشخص"
    val units = arrayOf("بایت", "کیلوبایت", "مگابایت", "گیگابایت", "ترابایت")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return if (i == 0) "${faNum(bytes)} ${units[i]}"
    else "${faNum(oneDecimal.format(value))} ${units[i]}"
}

/** Short form for stat tiles: ۱٫۲ گیگ */
fun formatBytesShort(bytes: Long): String {
    if (bytes < 0) return "—"
    val units = arrayOf("بایت", "کیلوبایت", "مگ", "گیگ", "ترا")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return if (i == 0) "${faNum(bytes)} ${units[i]}"
    else "${faNum(oneDecimal.format(value))} ${units[i]}"
}

fun formatSpeed(bytesPerSecond: Long): String =
    if (bytesPerSecond <= 0) "۰ بایت/ثانیه" else "${formatBytes(bytesPerSecond)}/ثانیه"

/** Big dashboard number + unit, e.g. ("۱۲٫۴", "مگابایت/ثانیه"). */
fun speedParts(bytesPerSecond: Long): Pair<String, String> {
    if (bytesPerSecond <= 0) return "۰" to "بایت/ثانیه"
    val units = arrayOf("بایت/ثانیه", "کیلوبایت/ثانیه", "مگابایت/ثانیه", "گیگابایت/ثانیه")
    var value = bytesPerSecond.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    val number = if (i == 0) faNum(bytesPerSecond) else faNum(oneDecimal.format(value))
    return number to units[i]
}

fun formatEta(totalBytes: Long, downloaded: Long, speed: Long): String? {
    if (totalBytes <= 0 || speed <= 0) return null
    val remaining = totalBytes - downloaded
    if (remaining <= 0) return "تمام شد"
    return formatDuration(remaining / speed)
}

fun formatDuration(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return when {
        h > 0 -> "${faNum(h)} ساعت و ${faNum(m)} دقیقه"
        m > 0 -> "${faNum(m)} دقیقه و ${faNum(s)} ثانیه"
        else -> "${faNum(s)} ثانیه"
    }
}

fun formatClock(epochMillis: Long): String =
    faNum(SimpleDateFormat("HH:mm", Locale.US).format(Date(epochMillis)))

fun formatDateTime(epochMillis: Long): String =
    faNum(SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(Date(epochMillis)))

fun isToday(epochMillis: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val b = Calendar.getInstance()
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis
