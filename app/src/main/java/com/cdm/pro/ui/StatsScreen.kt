package com.cdm.pro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cdm.pro.App
import com.cdm.pro.data.Category
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.Status
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.util.Calendar

private data class DayBucket(
    val dayStart: Long,
    val weekdayLabel: String,
    val bytes: Long,
    val count: Int,
    val isToday: Boolean,
)

private fun statSize(e: DownloadEntity): Long =
    if (e.totalBytes > 0) e.totalBytes else e.downloadedBytes

/** Persian weekday name for a Calendar.DAY_OF_WEEK value. */
private fun persianWeekday(dayOfWeek: Int): String = when (dayOfWeek) {
    Calendar.SATURDAY -> "شنبه"
    Calendar.SUNDAY -> "یکشنبه"
    Calendar.MONDAY -> "دوشنبه"
    Calendar.TUESDAY -> "سه‌شنبه"
    Calendar.WEDNESDAY -> "چهارشنبه"
    Calendar.THURSDAY -> "پنجشنبه"
    else -> "جمعه"
}

@Composable
fun StatsScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val accent = LocalAccent.current

    val all by app.db.downloads().observeAll().collectAsState(initial = emptyList())
    val completed = remember(all) { all.filter { it.statusEnum == Status.COMPLETED } }

    // Last 7 days, oldest first; in RTL the oldest bar sits at the right,
    // today at the left, so time flows right-to-left.
    val week = remember(completed) {
        val todayStart = startOfToday()
        (6 downTo 0).map { daysAgo ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val start = cal.timeInMillis
            val end = start + 24L * 60 * 60 * 1000
            val items = completed.filter { e ->
                val ts = e.completedAt ?: e.createdAt
                ts in start until end
            }
            DayBucket(
                dayStart = start,
                weekdayLabel = persianWeekday(cal.get(Calendar.DAY_OF_WEEK)),
                bytes = items.sumOf { statSize(it) },
                count = items.size,
                isToday = daysAgo == 0,
            )
        }
    }

    val weekBytes = week.sumOf { it.bytes }
    val weekCount = week.sumOf { it.count }
    val todayBucket = week.last()
    val allTimeBytes = remember(completed) { completed.sumOf { statSize(it) } }

    // Rough average speed from created->completed spans of this week's files.
    val avgSpeed = remember(completed, week) {
        val weekStart = week.first().dayStart
        var sizeSum = 0L
        var durationMs = 0L
        completed.forEach { e ->
            val done = e.completedAt ?: return@forEach
            if (done >= weekStart && done > e.createdAt && statSize(e) > 0) {
                sizeSum += statSize(e)
                durationMs += done - e.createdAt
            }
        }
        if (durationMs > 0) sizeSum * 1000 / durationMs else 0L
    }

    val byCategory = remember(completed) {
        Category.all.mapNotNull { key ->
            val items = completed.filter { it.category == key }
            if (items.isEmpty()) null
            else Triple(key, items.size, items.sumOf { statSize(it) })
        }.sortedByDescending { it.third }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 110.dp)
    ) {
        Text("آمار دانلود", style = MaterialTheme.typography.headlineMedium)
        Text(
            "خلاصهٔ دانلودهای تمام‌شده",
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )

        if (completed.isEmpty()) {
            Spacer(Modifier.height(24.dp))
            EmptyState(
                icon = Icons.Filled.BarChart,
                title = "هنوز آماری نیست",
                subtitle = "بعد از تمام شدن اولین دانلود، آمار اینجا نمایش داده می‌شود",
            )
            return@Column
        }

        SectionTitle("۷ روز گذشته", trailing = "${faNum(weekCount)} فایل")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "مجموع دانلود هفته",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            formatBytes(weekBytes),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    SmallChip("${faNum(weekCount)} فایل", filled = true)
                }
                Spacer(Modifier.height(16.dp))

                // Values above the bars (RTL row: oldest at right, today at left).
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Text(
                            if (day.bytes > 0) formatBytesShort(day.bytes) else "—",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            color = if (day.isToday) accent.bright else CdmColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                val maxBytes = (week.maxOfOrNull { it.bytes } ?: 0L).coerceAtLeast(1L)
                val bright = accent.bright
                val primary = accent.primary
                val deep = accent.deep
                Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                    val slot = size.width / week.size
                    val barWidth = slot * 0.52f
                    // Horizontal grid lines.
                    for (i in 0..3) {
                        val y = size.height * i / 3f
                        drawLine(
                            Color.White.copy(alpha = 0.06f),
                            Offset(0f, y), Offset(size.width, y),
                            strokeWidth = 1f,
                        )
                    }
                    week.forEachIndexed { index, day ->
                        // Oldest at the right edge (RTL time flow).
                        val centerX = size.width - slot * (index + 0.5f)
                        val fraction = day.bytes.toFloat() / maxBytes
                        val barHeight = if (day.bytes > 0) {
                            (fraction * (size.height - 10f)).coerceAtLeast(10f)
                        } else {
                            4f
                        }
                        val top = size.height - barHeight
                        val brush = if (day.isToday) {
                            Brush.verticalGradient(listOf(bright, primary, deep))
                        } else {
                            Brush.verticalGradient(
                                listOf(
                                    primary.copy(alpha = 0.55f),
                                    deep.copy(alpha = 0.35f),
                                )
                            )
                        }
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(centerX - barWidth / 2f, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2.6f, barWidth / 2.6f),
                        )
                        if (day.isToday && day.bytes > 0) {
                            drawCircle(
                                color = bright,
                                radius = 4f,
                                center = Offset(centerX, top - 1f),
                            )
                        }
                    }
                    // Baseline.
                    drawLine(
                        Color.White.copy(alpha = 0.14f),
                        Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f),
                        strokeWidth = 1.5f,
                    )
                }
                Spacer(Modifier.height(8.dp))

                // Weekday labels under the bars.
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Text(
                            if (day.isToday) "امروز" else day.weekdayLabel,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            color = if (day.isToday) accent.bright else CdmColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow("میانگین روزانه", formatBytes(weekBytes / 7))
                if (avgSpeed > 0) {
                    InfoRow("سرعت میانگین تقریبی", formatSpeed(avgSpeed))
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = "امروز",
                value = formatBytesShort(todayBucket.bytes),
                sub = "${faNum(todayBucket.count)} فایل",
                icon = Icons.Filled.Today,
                modifier = Modifier.weight(1f),
            )
            StatTile(
                label = "همهٔ زمان‌ها",
                value = formatBytesShort(allTimeBytes),
                sub = "${faNum(completed.size)} فایل",
                icon = Icons.Filled.Storage,
                modifier = Modifier.weight(1f),
            )
        }

        SectionTitle("دسته‌بندی‌ها", trailing = formatBytes(allTimeBytes))
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                byCategory.forEachIndexed { index, (key, count, bytes) ->
                    if (index > 0) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.5f))
                        Spacer(Modifier.height(14.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(Color(0xFF1E2531))
                                .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                categoryIcon(key),
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    Category.label(key),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${faNum(count)} فایل",
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    formatBytes(bytes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            ProgressBar(
                                if (allTimeBytes > 0) bytes.toFloat() / allTimeBytes else 0f
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            faPercent(if (allTimeBytes > 0) bytes.toFloat() / allTimeBytes else 0f),
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
