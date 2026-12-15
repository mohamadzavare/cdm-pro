package com.cdm.pro.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cdm.pro.App
import com.cdm.pro.data.Category
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.Status
import com.cdm.pro.data.AppSettings
import com.cdm.pro.engine.LiveProgress
import com.cdm.pro.engine.Probe
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import kotlinx.coroutines.launch

private enum class HomeFilter(val label: String) {
    ALL("همه"), ACTIVE("فعال"), COMPLETED("تمام‌شده"), PAUSED("متوقف")
}

@Composable
fun HomeScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val downloads by app.db.downloads().observeAll().collectAsState(initial = emptyList())
    val live by app.controller.live.collectAsState()
    val accent = LocalAccent.current
    var filter by remember { mutableStateOf(HomeFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    val settings by app.prefs.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    var clipboardLink by remember { mutableStateOf<String?>(null) }
    var clipboardDismissed by remember { mutableStateOf<String?>(null) }
    // Clipboard catcher: checked whenever the app comes to the foreground.
    // Android 10+ only allows clipboard reads while the app is focused.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, settings.clipboardCatcher) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && settings.clipboardCatcher) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val text = runCatching {
                    cm?.primaryClip?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                }.getOrDefault("")
                val link = when {
                    text.trim().startsWith("magnet:") -> text.trim()
                    else -> Probe.extractUrl(text)
                }
                if (link != null && downloads.none { it.url == link }) clipboardLink = link
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val active = downloads.filter { it.isActive }
    val completed = downloads.filter { it.statusEnum == Status.COMPLETED }
    val paused = downloads.filter {
        it.statusEnum == Status.PAUSED || it.statusEnum == Status.FAILED || it.statusEnum == Status.CANCELLED
    }
    val totalSpeed = live.values.sumOf { it.speed }
    val speedHistory = remember(live) { aggregateHistory(live.values.toList()) }
    val peak = speedHistory.maxOrNull()?.toLong() ?: 0L
    val todayBytes = completed.filter { it.completedAt?.let { t -> isToday(t) } == true }
        .sumOf { it.totalBytes.coerceAtLeast(0) }
    val freeSpace = remember {
        runCatching { StatFs(app.downloadsDir().absolutePath).availableBytes }.getOrDefault(-1L)
    }

    val filtered = downloads.filter { d ->
        val byFilter = when (filter) {
            HomeFilter.ALL -> true
            HomeFilter.ACTIVE -> d.isActive
            HomeFilter.COMPLETED -> d.statusEnum == Status.COMPLETED
            HomeFilter.PAUSED -> d in paused
        }
        byFilter && (query.isBlank() || d.fileName.contains(query, ignoreCase = true))
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 180.dp),
        ) {
            item {
                // ---- Header ----
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(accent.gradient),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = accent.onPrimary, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("CDM Pro", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.width(8.dp))
                            SmallChip("نسخه ۳٫۲", filled = true)
                        }
                        Text("دانلود منیجر حرفه‌ای", color = CdmColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    CircleIconButton(Icons.Filled.Search, "جستجو", onClick = { searchOpen = !searchOpen })
                    Spacer(Modifier.width(10.dp))
                    CircleIconButton(Icons.Filled.Notifications, "اعلان‌ها", onClick = { nav.navigate("settings") })
                }

                val clip = clipboardLink
                if (clip != null && clip != clipboardDismissed) {
                    Spacer(Modifier.height(14.dp))
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = accent.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("لینک در حافظه پیدا شد", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Icon(
                                    Icons.Filled.Close, contentDescription = "بستن",
                                    tint = CdmColors.TextSecondary,
                                    modifier = Modifier.clickable { clipboardDismissed = clip },
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                clip, color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row {
                                PrimaryButton("دانلود با CDM", modifier = Modifier.weight(1f)) {
                                    clipboardDismissed = clip
                                    scope.launch {
                                        val id = app.controller.addDownload(
                                            url = clip, fileName = null,
                                            parts = settings.defaultParts, wifiOnly = settings.wifiOnly,
                                        )
                                        app.controller.requestStart(id)
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                SecondaryButton("ویرایش", modifier = Modifier.weight(1f)) {
                                    clipboardDismissed = clip
                                    app.pendingUrl.value = clip
                                    nav.navigate("add")
                                }
                            }
                        }
                    }
                }

                if (searchOpen) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("جستجو در دانلودها…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                Icon(
                                    Icons.Filled.Close, contentDescription = "پاک کردن",
                                    modifier = Modifier.clickable { query = "" },
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent.primary,
                            unfocusedBorderColor = CdmColors.CardBorder,
                            focusedContainerColor = CdmColors.Surface,
                            unfocusedContainerColor = CdmColors.Surface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // ---- Live speed dashboard ----
                Spacer(Modifier.height(18.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(9.dp).clip(CircleShape)
                                    .background(if (totalSpeed > 0) CdmColors.Success else CdmColors.TextSecondary)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (totalSpeed > 0) "سرعت دانلود زنده" else "سرعت دانلود",
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            SmallChip(
                                if (app.controller.isOnWifi()) "اتصال وای‌فای پایدار" else "اینترنت خط"
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val (num, unit) = speedParts(totalSpeed)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(num, fontSize = 46.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                unit,
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(bottom = 9.dp),
                            )
                        }
                        Text(
                            "اوج سرعت: ${formatSpeed(peak)} • ${faNum(active.count { it.statusEnum == Status.RUNNING })} دانلود فعال",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        SpeedGraph(speedHistory)
                    }
                }

                // ---- Stats ----
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    StatTile(
                        "امروز", formatBytesShort(todayBytes), "دانلود شده",
                        Icons.Filled.CloudDownload, Modifier.weight(1f),
                    )
                    StatTile(
                        "تکمیل‌شده", "${faNum(completed.size)} فایل", "از ${faNum(downloads.size)} دانلود",
                        Icons.Filled.CheckCircle, Modifier.weight(1f),
                    )
                    StatTile(
                        "فضای آزاد", formatBytesShort(freeSpace), "حافظه دستگاه",
                        Icons.Filled.Storage, Modifier.weight(1f),
                    )
                }

                // ---- Filters ----
                Spacer(Modifier.height(18.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip("همه ${faNum(downloads.size)}", filter == HomeFilter.ALL) { filter = HomeFilter.ALL }
                    FilterChip("فعال ${faNum(active.size)}", filter == HomeFilter.ACTIVE) { filter = HomeFilter.ACTIVE }
                    FilterChip("تمام‌شده ${faNum(completed.size)}", filter == HomeFilter.COMPLETED) { filter = HomeFilter.COMPLETED }
                    FilterChip("متوقف ${faNum(paused.size)}", filter == HomeFilter.PAUSED) { filter = HomeFilter.PAUSED }
                }

                SectionTitle(
                    when (filter) {
                        HomeFilter.ALL -> "همه دانلودها"
                        HomeFilter.ACTIVE -> "دانلودهای فعال"
                        HomeFilter.COMPLETED -> "دانلودهای تمام‌شده"
                        HomeFilter.PAUSED -> "دانلودهای متوقف"
                    },
                    trailing = "${faNum(filtered.size)} مورد",
                )
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Filled.CloudDownload,
                        if (downloads.isEmpty()) "هنوز دانلودی نداری" else "چیزی اینجا نیست",
                        if (downloads.isEmpty()) "روی دکمه + بزن و یه لینک بچسبون تا اولین دانلودت با سرعت توربو شروع بشه."
                        else "با این فیلتر دانلودی پیدا نشد.",
                    )
                }
            }

            items(filtered, key = { it.id }) { d ->
                DownloadCard(
                    entity = d,
                    live = live[d.id],
                    onClick = { nav.navigate("details/${d.id}") },
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        // ---- FAB ----
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 104.dp)
                .size(62.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(accent.gradient)
                .clickable { nav.navigate("add") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "افزودن دانلود", tint = accent.onPrimary, modifier = Modifier.size(32.dp))
        }
    }
}

private fun aggregateHistory(lives: List<LiveProgress>): List<Float> {
    if (lives.isEmpty()) return emptyList()
    val maxLen = lives.maxOf { it.history.size }
    if (maxLen == 0) return emptyList()
    return (0 until maxLen).map { i ->
        lives.sumOf { lp ->
            val offset = maxLen - lp.history.size
            if (i >= offset) lp.history[i - offset].toDouble() else 0.0
        }.toFloat()
    }
}

@Composable
private fun DownloadCard(entity: DownloadEntity, live: LiveProgress?, onClick: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var deleteFile by remember { mutableStateOf(false) }

    val downloaded = live?.downloaded ?: entity.downloadedBytes
    val fraction = if (entity.totalBytes > 0) {
        (downloaded.toFloat() / entity.totalBytes).coerceIn(0f, 1f)
    } else entity.progress
    val speed = live?.speed ?: 0L
    val eta = formatEta(entity.totalBytes, downloaded, speed)
    val running = entity.statusEnum == Status.RUNNING

    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileTile(entity.fileName, entity.mimeType, active = running)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entity.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        buildString {
                            append(Category.label(entity.category))
                            append(" • ")
                            append(formatBytes(downloaded))
                            if (entity.totalBytes > 0) append(" از ${formatBytes(entity.totalBytes)}")
                        },
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
                when (entity.statusEnum) {
                    Status.COMPLETED -> Icon(
                        Icons.Filled.CheckCircle, contentDescription = "کامل شد",
                        tint = CdmColors.Success, modifier = Modifier.size(26.dp),
                    )
                    Status.FAILED -> Icon(
                        Icons.Filled.ErrorOutline, contentDescription = "ناموفق",
                        tint = CdmColors.Danger, modifier = Modifier.size(26.dp),
                    )
                    else -> Text(
                        faPercent(fraction),
                        color = accent.primary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            val parts = live?.partProgress?.takeIf { it.isNotEmpty() }
            if (parts != null && entity.statusEnum != Status.COMPLETED) {
                SegmentBars(parts)
            } else {
                ProgressBar(if (entity.statusEnum == Status.COMPLETED) 1f else fraction)
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Status / speed line
                val statusText = when (entity.statusEnum) {
                    Status.RUNNING -> buildString {
                        append(formatSpeed(speed))
                        if (eta != null) append(" • $eta مانده")
                        append(" • ${faNum(entity.parts)} بخش موازی")
                    }
                    Status.QUEUED -> when {
                        entity.scheduledAt != null && entity.scheduledAt > System.currentTimeMillis() ->
                            "زمان‌بندی‌شده برای ساعت ${formatClock(entity.scheduledAt)}"
                        entity.wifiOnly && !app.controller.isOnWifi() -> "در انتظار وای‌فای"
                        else -> "در صف دانلود"
                    }
                    Status.PAUSED -> "متوقف • ادامه‌پذیر"
                    Status.COMPLETED -> "کامل شد" + (entity.completedAt?.let { " • ساعت ${formatClock(it)}" } ?: "")
                    Status.FAILED -> "ناموفق" + (entity.error?.let { " • $it" } ?: "")
                    Status.CANCELLED -> "لغوشده"
                }
                if (entity.statusEnum == Status.QUEUED && entity.scheduledAt != null) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                }
                if (entity.wifiOnly && entity.statusEnum == Status.QUEUED) {
                    Icon(
                        if (app.controller.isOnWifi()) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        contentDescription = null, tint = CdmColors.TextSecondary, modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    statusText,
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Primary action
                when (entity.statusEnum) {
                    Status.RUNNING, Status.QUEUED -> CircleIconButton(
                        Icons.Filled.Pause, "توقف",
                        onClick = { app.controller.pause(entity.id) },
                    )
                    Status.PAUSED, Status.FAILED, Status.CANCELLED -> CircleIconButton(
                        Icons.Filled.PlayArrow, "ادامه",
                        onClick = { app.controller.requestStart(entity.id) },
                        filled = true,
                    )
                    Status.COMPLETED -> CircleIconButton(
                        Icons.AutoMirrored.Filled.ArrowForward, "باز کردن",
                        onClick = { openFile(context, entity) },
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box {
                    CircleIconButton(Icons.Filled.MoreVert, "گزینه‌ها", onClick = { menuOpen = true })
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("جزئیات") },
                            onClick = { menuOpen = false; onClick() },
                        )
                        if (entity.statusEnum == Status.COMPLETED) {
                            DropdownMenuItem(
                                text = { Text("باز کردن فایل") },
                                onClick = { menuOpen = false; openFile(context, entity) },
                            )
                            DropdownMenuItem(
                                text = { Text("اشتراک‌گذاری") },
                                onClick = { menuOpen = false; shareFile(context, entity) },
                            )
                        }
                        if (entity.isActive) {
                            DropdownMenuItem(
                                text = { Text("لغو دانلود") },
                                onClick = { menuOpen = false; app.controller.cancelDownload(entity.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("حذف", color = CdmColors.Danger) },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = CdmColors.Danger) },
                            onClick = { menuOpen = false; deleteOpen = true },
                        )
                    }
                }
            }
        }
    }

    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            containerColor = CdmColors.SurfaceRaised,
            title = { Text("دانلود حذف بشه؟") },
            text = {
                Column {
                    Text("«${entity.fileName}» از فهرست حذف بشه؟")
                    if (entity.statusEnum == Status.COMPLETED) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = deleteFile,
                                onCheckedChange = { deleteFile = it },
                                colors = CheckboxDefaults.colors(checkedColor = accent.primary),
                            )
                            Text("فایل دانلودشده هم حذف بشه")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteOpen = false
                    scope.launch { app.controller.delete(entity.id, deleteFile) }
                }) { Text("حذف", color = CdmColors.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) { Text("انصراف") }
            },
        )
    }
}
