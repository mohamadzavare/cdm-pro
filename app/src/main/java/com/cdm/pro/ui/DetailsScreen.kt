package com.cdm.pro.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.cdm.pro.data.Category
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.Status
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.net.URI
import kotlinx.coroutines.launch

private fun statusLabel(entity: DownloadEntity): String = when (entity.statusEnum) {
    Status.QUEUED ->
        if ((entity.scheduledAt ?: 0L) > System.currentTimeMillis()) "زمان‌بندی‌شده" else "در صف"
    Status.RUNNING -> "در حال دانلود"
    Status.PAUSED -> "متوقف"
    Status.COMPLETED -> "تکمیل‌شده"
    Status.FAILED -> "ناموفق"
    Status.CANCELLED -> "لغوشده"
}

@Composable
private fun statusColor(entity: DownloadEntity): Color = when (entity.statusEnum) {
    Status.RUNNING -> LocalAccent.current.primary
    Status.COMPLETED -> CdmColors.Success
    Status.FAILED -> CdmColors.Danger
    Status.QUEUED -> CdmColors.Warning
    Status.PAUSED, Status.CANCELLED -> CdmColors.TextSecondary
}

@Composable
private fun StatusChip(entity: DownloadEntity) {
    val color = statusColor(entity)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            statusLabel(entity),
            color = color,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun DetailsHeader(nav: NavController, actions: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", onClick = { nav.popBackStack() })
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("جزئیات دانلود", style = MaterialTheme.typography.headlineSmall)
            Text(
                "وضعیت، سرعت و اطلاعات کامل فایل",
                color = CdmColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        actions()
    }
}

@Composable
fun DetailsScreen(nav: NavController, id: Long) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as com.cdm.pro.App }
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }

    var entity by remember(id) { mutableStateOf<DownloadEntity?>(null) }
    var loaded by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        app.db.downloads().observe(id).collect {
            entity = it
            loaded = true
        }
    }
    val parts by remember(id) { app.db.downloads().observeParts(id) }
        .collectAsState(initial = emptyList())
    val liveMap by app.controller.live.collectAsState()
    val live = liveMap[id]

    var menuOpen by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var deleteFile by remember(id, entity?.status) {
        mutableStateOf(entity?.statusEnum == Status.COMPLETED)
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 110.dp)
    ) {
        if (!loaded) {
            DetailsHeader(nav)
            Spacer(Modifier.height(80.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accent.primary, strokeWidth = 3.dp)
            }
            return@Column
        }

        val e = entity
        if (e == null) {
            DetailsHeader(nav)
            Spacer(Modifier.height(30.dp))
            EmptyState(
                icon = Icons.Filled.CloudOff,
                title = "دانلود پیدا نشد",
                subtitle = "این دانلود حذف شده یا دیگر وجود ندارد",
            )
            SecondaryButton("بازگشت") { nav.popBackStack() }
            return@Column
        }

        val status = e.statusEnum
        val downloaded = live?.downloaded ?: e.downloadedBytes
        val total = live?.total?.takeIf { it > 0 } ?: e.totalBytes
        val fraction = if (total > 0) {
            (downloaded.toFloat() / total).coerceIn(0f, 1f)
        } else if (status == Status.COMPLETED) 1f else 0f
        val speed = if (status == Status.RUNNING) live?.speed ?: 0L else 0L
        val eta = formatEta(total, downloaded, speed)
        val partFractions = live?.partProgress?.takeIf { it.isNotEmpty() }
            ?: parts.map { it.progress }
        val totalParts = if (partFractions.isNotEmpty()) partFractions.size else e.parts
        val doneParts = partFractions.count { it >= 1f }

        fun copyLink() {
            clipboard?.setPrimaryClip(ClipData.newPlainText("link", e.url))
            Toast.makeText(context, "لینک کپی شد", Toast.LENGTH_SHORT).show()
        }

        DetailsHeader(nav) {
            Box {
                CircleIconButton(Icons.Filled.MoreVert, "گزینه‌های بیشتر", onClick = { menuOpen = true })
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = CdmColors.SurfaceRaised,
                ) {
                    DropdownMenuItem(
                        text = { Text("کپی لینک") },
                        leadingIcon = {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = accent.primary)
                        },
                        onClick = {
                            menuOpen = false
                            copyLink()
                        },
                    )
                    if (status == Status.COMPLETED) {
                        DropdownMenuItem(
                            text = { Text("اشتراک‌گذاری فایل") },
                            leadingIcon = {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = accent.primary)
                            },
                            onClick = {
                                menuOpen = false
                                shareFile(context, e)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("حذف دانلود", color = CdmColors.Danger) },
                        leadingIcon = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = CdmColors.Danger)
                        },
                        onClick = {
                            menuOpen = false
                            showDelete = true
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // File identity
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FileTile(e.fileName, e.mimeType, active = status == Status.RUNNING)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                e.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            buildString {
                                append(formatBytes(total))
                                append("  •  ")
                                append(Category.label(e.category))
                                if (e.supportsRange) append("  •  ادامه‌پذیر")
                            },
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(e)
                    SmallChip(Category.label(e.category))
                    if (e.wifiOnly) SmallChip("فقط وای‌فای")
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Progress ring
        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProgressRing(
                    fraction = fraction,
                    centerTop = faPercent(fraction),
                    centerBottom = when (status) {
                        Status.RUNNING -> eta?.let { "مانده: $it" } ?: "در حال دانلود"
                        Status.COMPLETED -> "تکمیل شد"
                        Status.PAUSED -> "متوقف شده"
                        Status.FAILED -> "ناموفق"
                        Status.CANCELLED -> "لغوشده"
                        Status.QUEUED ->
                            if ((e.scheduledAt ?: 0L) > System.currentTimeMillis()) {
                                "شروع ساعت ${formatClock(e.scheduledAt!!)}"
                            } else "در صف انتظار"
                    },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${formatBytes(downloaded)} از ${formatBytes(total)}",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (status == Status.RUNNING) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "سرعت لحظه‌ای: ${formatSpeed(speed)}",
                        color = accent.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }

        // Parallel parts
        SectionTitle(
            "بخش‌های موازی",
            "بخش‌های موازی: ${faNum(doneParts)} از ${faNum(totalParts)}",
        )
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                if (partFractions.isNotEmpty()) {
                    SegmentBars(partFractions)
                } else {
                    ProgressBar(fraction)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when {
                        partFractions.isEmpty() ->
                            "دانلود در ${faNum(e.parts)} بخش موازی انجام می‌شود"
                        doneParts >= totalParts && totalParts > 0 ->
                            "هر ${faNum(totalParts)} بخش کامل شده است"
                        else ->
                            "${faNum(doneParts)} بخش از ${faNum(totalParts)} بخش کامل شده است"
                    },
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Live speed graph
        if (status == Status.RUNNING) {
            SectionTitle("سرعت دانلود", formatSpeed(speed))
            GlassCard(Modifier.fillMaxWidth()) {
                Column {
                    SpeedGraph(live?.history ?: emptyList())
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "سرعت لحظه‌ای: ${formatSpeed(speed)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "زمان باقی‌مانده: ${eta ?: "نامشخص"}",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // Error
        if (status == Status.FAILED && !e.error.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = CdmColors.Danger,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "دانلود ناموفق بود",
                            color = CdmColors.Danger,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            e.error!!,
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // Full info
        SectionTitle("اطلاعات فایل")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                InfoRow("حجم کل", formatBytes(total))
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow("دانلودشده", formatBytes(downloaded))
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow(
                    "باقی‌مانده",
                    if (total > 0) formatBytes((total - downloaded).coerceAtLeast(0)) else "نامشخص",
                )
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow(
                    "سرعت لحظه‌ای",
                    if (status == Status.RUNNING) formatSpeed(speed) else "—",
                )
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow(
                    "زمان باقی‌مانده",
                    when (status) {
                        Status.COMPLETED -> "تمام شد"
                        Status.RUNNING -> eta ?: "نامشخص"
                        else -> "—"
                    },
                )
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow("وضعیت", statusLabel(e))
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow("دسته‌بندی", Category.label(e.category))
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow("تاریخ افزودن", formatDateTime(e.createdAt))
                e.scheduledAt?.let { sched ->
                    HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                    InfoRow(
                        "زمان‌بندی",
                        if (isToday(sched)) {
                            "امروز ساعت ${formatClock(sched)}"
                        } else formatDateTime(sched),
                    )
                }
                e.completedAt?.let { doneAt ->
                    HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                    InfoRow("تاریخ تکمیل", formatDateTime(doneAt))
                }
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                InfoRow(
                    "منبع",
                    runCatching { URI(e.url).host }.getOrNull() ?: "—",
                )
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                // Save location (long path, own line)
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Text(
                        "محل ذخیره",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    SelectionContainer {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                e.finalPath ?: "Download/CDM",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDirection = TextDirection.Ltr,
                                    textAlign = TextAlign.Start,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                // Source link (LTR, selectable, copyable)
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "لینک منبع",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { copyLink() }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = "کپی لینک",
                                tint = accent.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    SelectionContainer {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                e.url,
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDirection = TextDirection.Ltr,
                                    textAlign = TextAlign.Start,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(26.dp))

        // Actions by status
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when (status) {
                Status.RUNNING -> {
                    PrimaryButton("توقف", modifier = Modifier.weight(1f)) {
                        app.controller.pause(id)
                    }
                    SecondaryButton("لغو دانلود", modifier = Modifier.weight(1f)) {
                        app.controller.cancelDownload(id)
                    }
                }
                Status.PAUSED -> {
                    PrimaryButton("ادامه دانلود", modifier = Modifier.weight(1f)) {
                        app.controller.requestStart(id)
                    }
                    SecondaryButton("لغو دانلود", modifier = Modifier.weight(1f)) {
                        app.controller.cancelDownload(id)
                    }
                }
                Status.FAILED -> {
                    PrimaryButton("تلاش دوباره", modifier = Modifier.weight(1f)) {
                        app.controller.requestStart(id)
                    }
                    SecondaryButton("لغو دانلود", modifier = Modifier.weight(1f)) {
                        app.controller.cancelDownload(id)
                    }
                }
                Status.QUEUED -> {
                    PrimaryButton("شروع فوری", modifier = Modifier.weight(1f)) {
                        app.controller.requestStart(id)
                    }
                    SecondaryButton("لغو دانلود", modifier = Modifier.weight(1f)) {
                        app.controller.cancelDownload(id)
                    }
                }
                Status.CANCELLED -> {
                    PrimaryButton("شروع دوباره", modifier = Modifier.weight(1f)) {
                        app.controller.requestStart(id)
                    }
                    SecondaryButton("حذف دانلود", modifier = Modifier.weight(1f)) {
                        showDelete = true
                    }
                }
                Status.COMPLETED -> {
                    PrimaryButton("باز کردن فایل", modifier = Modifier.weight(1f)) {
                        openFile(context, e)
                    }
                    SecondaryButton("اشتراک‌گذاری", modifier = Modifier.weight(1f)) {
                        shareFile(context, e)
                    }
                }
            }
        }

        // Delete confirmation
        if (showDelete) {
            AlertDialog(
                onDismissRequest = { showDelete = false },
                containerColor = CdmColors.Surface,
                icon = {
                    Icon(
                        Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = CdmColors.Danger,
                    )
                },
                title = { Text("حذف دانلود", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column {
                        Text(
                            "«${e.fileName}» از فهرست دانلودها حذف شود؟",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = deleteFile,
                                onCheckedChange = { deleteFile = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = accent.primary,
                                    checkmarkColor = accent.onPrimary,
                                    uncheckedColor = CdmColors.TextSecondary,
                                ),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "فایل دانلودشده هم از گوشی حذف شود",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showDelete = false
                        scope.launch {
                            app.controller.delete(id, deleteFile)
                            nav.popBackStack()
                        }
                    }) {
                        Text("حذف", color = CdmColors.Danger, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDelete = false }) {
                        Text("انصراف", color = CdmColors.TextSecondary)
                    }
                },
            )
        }
    }
}
