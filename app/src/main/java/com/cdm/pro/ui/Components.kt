package com.cdm.pro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent

/** Deep-black glass card with a hairline silver border, like the approved concept. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var m = modifier
        .clip(RoundedCornerShape(22.dp))
        .background(
            Brush.linearGradient(
                listOf(Color(0xFF1A1F29), Color(0xFF10131A), Color(0xFF0C0F14))
            )
        )
        .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(22.dp))
    if (onClick != null) m = m.clickable { onClick() }
    Box(m.padding(16.dp)) { content() }
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun StatTile(label: String, value: String, sub: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    GlassCard(modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = accent.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.titleLarge, fontSize = 20.sp)
            Text(sub, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.gradient else Brush.linearGradient(listOf(CdmColors.SurfaceRaised, CdmColors.SurfaceRaised)))
            .border(1.dp, if (selected) Color.Transparent else CdmColors.CardBorder, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) accent.onPrimary else CdmColors.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun SmallChip(label: String, filled: Boolean = false) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) accent.gradient else Brush.linearGradient(listOf(Color(0xFF1E2531), Color(0xFF1E2531))))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            label,
            color = if (filled) accent.onPrimary else CdmColors.TextPrimary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Live speed graph (Canvas) with a soft fill under the line. */
@Composable
fun SpeedGraph(history: List<Float>, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Canvas(modifier.fillMaxWidth().height(64.dp)) {
        val w = size.width
        val h = size.height
        // grid lines
        for (i in 1..3) {
            val y = h * i / 4f
            drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }
        if (history.size < 2) {
            drawLine(
                accent.primary.copy(alpha = 0.5f),
                Offset(0f, h - 4f), Offset(w, h - 4f),
                strokeWidth = 3f, cap = StrokeCap.Round,
            )
            return@Canvas
        }
        val max = (history.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val stepX = w / (history.size - 1).coerceAtLeast(1)
        val points = history.mapIndexed { i, v ->
            Offset(i * stepX, h - 6f - (v / max) * (h - 16f))
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val cur = points[i]
                val midX = (prev.x + cur.x) / 2f
                cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(accent.primary.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, accent.bright, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        drawCircle(accent.bright, radius = 5f, center = points.last())
        drawCircle(Color.White, radius = 2.2f, center = points.last())
    }
}

/** Parallel-parts segment bars: one bar per part, filled by its progress. */
@Composable
fun SegmentBars(partProgress: List<Float>, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    if (partProgress.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        partProgress.forEach { p ->
            Box(
                Modifier
                    .weight(1f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF28303F))
            ) {
                if (p > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(p.coerceIn(0f, 1f))
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent.gradient)
                    )
                }
            }
        }
    }
}

/** Simple overall progress bar. */
@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Box(
        modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF28303F))
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.gradient)
            )
        }
    }
}

/** Big progress ring for the details screen. */
@Composable
fun ProgressRing(fraction: Float, centerTop: String, centerBottom: String, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Box(modifier.size(168.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(168.dp)) {
            val stroke = 15.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = Color(0xFF28303F),
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (fraction > 0f) {
                drawArc(
                    brush = accent.gradient,
                    startAngle = -90f, sweepAngle = 360f * fraction.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTop, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(centerBottom, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    desc: String?,
    checked: Boolean,
    icon: ImageVector? = null,
    onChange: (Boolean) -> Unit,
) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFF1E2531)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = accent.primary, modifier = Modifier.size(21.dp)) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (desc != null) {
                Text(desc, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = accent.onPrimary,
                checkedTrackColor = accent.primary,
                uncheckedThumbColor = CdmColors.TextSecondary,
                uncheckedTrackColor = Color(0xFF28303F),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CircleIconButton(icon: ImageVector, desc: String, onClick: () -> Unit, filled: Boolean = false) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (filled) accent.gradient else Brush.linearGradient(listOf(Color(0xFF1E2531), Color(0xFF1E2531))))
            .border(1.dp, CdmColors.CardBorder, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = desc,
            tint = if (filled) accent.onPrimary else CdmColors.TextPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (enabled) accent.gradient
                else Brush.linearGradient(listOf(Color(0xFF2A3140), Color(0xFF2A3140)))
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) accent.onPrimary else CdmColors.TextSecondary,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF171C26))
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    val accent = LocalAccent.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(Color(0xFF171C26))
                .border(1.dp, CdmColors.CardBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = accent.primary, modifier = Modifier.size(38.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
