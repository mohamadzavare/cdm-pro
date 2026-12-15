package com.cdm.pro.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.cdm.pro.MainActivity
import com.cdm.pro.R
import java.text.DecimalFormat

/**
 * ویجت صفحهٔ اصلی CDM Pro: سرعت لحظه‌ای، تعداد دانلود فعال و پیشرفت کلی.
 *
 * به‌روزرسانی خودکار دوره‌ای ندارد (`updatePeriodMillis=0`)؛ سرویس دانلود
 * باید هنگام تغییر سرعت/پیشرفت [update] را صدا بزند. آخرین مقادیر در
 * SharedPreferences نگه داشته می‌شوند تا بازسازی ویجت توسط سیستم
 * (مثلاً بعد از ری‌استارت لانچر) صفر نشان ندهد.
 *
 * برای فعال‌شدن، گیرنده باید در مانیفست ثبت شود:
 * `<receiver android:name=".widget.CdmWidgetProvider" android:exported="true">`
 * با اکشن `android.appwidget.action.APPWIDGET_UPDATE` و متادیتای
 * `android.appwidget.provider` به `@xml/cdm_widget_info`.
 */
class CdmWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val speedBps = prefs.getLong(KEY_SPEED, 0L)
        val activeCount = prefs.getInt(KEY_ACTIVE, 0)
        val progressPercent = prefs.getInt(KEY_PROGRESS, 0)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(
                id,
                buildViews(context, speedBps, activeCount, progressPercent),
            )
        }
    }

    companion object {
        private const val PREFS = "cdm_widget"
        private const val KEY_SPEED = "speed_bps"
        private const val KEY_ACTIVE = "active_count"
        private const val KEY_PROGRESS = "progress_percent"

        /**
         * همهٔ نمونه‌های ویجت روی صفحهٔ اصلی را با مقادیر تازه به‌روز می‌کند.
         * اگر ویجتی نصب نباشد، بی‌صدا برمی‌گردد.
         */
        fun update(
            context: Context,
            speedBps: Long,
            activeCount: Int,
            progressPercent: Int,
        ) {
            val progress = progressPercent.coerceIn(0, 100)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(KEY_SPEED, speedBps)
                .putInt(KEY_ACTIVE, activeCount)
                .putInt(KEY_PROGRESS, progress)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, CdmWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val views = buildViews(context, speedBps, activeCount, progress)
            for (id in ids) manager.updateAppWidget(id, views)
        }

        private fun buildViews(
            context: Context,
            speedBps: Long,
            activeCount: Int,
            progressPercent: Int,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_cdm)
            views.setTextViewText(R.id.widget_speed, formatSpeedFa(speedBps))
            views.setTextViewText(
                R.id.widget_active,
                if (activeCount > 0) "دانلود فعال: ${faDigits(activeCount)}"
                else "دانلود فعالی نیست",
            )
            views.setTextViewText(
                R.id.widget_percent,
                "${faDigits(progressPercent.coerceIn(0, 100))}٪",
            )
            views.setProgressBar(
                R.id.widget_progress,
                100,
                progressPercent.coerceIn(0, 100),
                false,
            )

            val openApp = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                0,
                openApp,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            return views
        }
    }
}

private val faDigitChars = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

/** رقم‌های لاتین (و نقطهٔ اعشار و درصد) را فارسی می‌کند. */
private fun faDigits(value: Any): String {
    val s = value.toString()
    val sb = StringBuilder(s.length)
    for (c in s) {
        sb.append(
            when {
                c in '0'..'9' -> faDigitChars[c - '0']
                c == '.' -> '٫'
                c == '%' -> '٪'
                else -> c
            }
        )
    }
    return sb.toString()
}

/** سرعت به شکل «۱۲٫۴ مگابایت/ثانیه» با رقم فارسی. */
private fun formatSpeedFa(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0) return "۰ بایت/ثانیه"
    val units = arrayOf("بایت/ثانیه", "کیلوبایت/ثانیه", "مگابایت/ثانیه", "گیگابایت/ثانیه")
    var value = bytesPerSecond.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    val number = if (i == 0) faDigits(bytesPerSecond)
    else faDigits(DecimalFormat("0.#").format(value))
    return "$number ${units[i]}"
}
