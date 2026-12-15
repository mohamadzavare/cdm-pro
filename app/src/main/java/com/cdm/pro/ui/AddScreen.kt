package com.cdm.pro.ui

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.cdm.pro.data.AppSettings
import com.cdm.pro.data.Category
import com.cdm.pro.engine.Probe
import com.cdm.pro.engine.ProbeResult
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PART_OPTIONS = listOf(1, 2, 4, 8, 16)
private const val FALLBACK_SPEED = 5L * 1024 * 1024 // 5 MB/s estimate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddScreen(nav: NavController) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as com.cdm.pro.App }
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsState(initial = AppSettings())
    val liveMap by app.controller.live.collectAsState()
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }

    var url by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var nameTouched by remember { mutableStateOf(false) }
    var probe by remember { mutableStateOf<ProbeResult?>(null) }
    var probing by remember { mutableStateOf(false) }
    var probeError by remember { mutableStateOf<String?>(null) }
    var parts by remember { mutableIntStateOf(8) }
    var partsTouched by remember { mutableStateOf(false) }
    var scheduleEnabled by remember { mutableStateOf(false) }
    var scheduledAt by remember { mutableStateOf<Long?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }
    var wifiOnlyChoice by remember { mutableStateOf<Boolean?>(null) }
    var adding by remember { mutableStateOf(false) }
    var clipboardDismissed by remember { mutableStateOf(false) }
    var torrentBytes by remember { mutableStateOf<ByteArray?>(null) }
    var torrentInfoText by remember { mutableStateOf<String?>(null) }
    val txtPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                }.getOrNull()
            }
            if (!text.isNullOrBlank()) {
                url = text.lines().map { it.trim() }
                    .filter { Probe.isProbablyUrl(it) || it.startsWith("magnet:") }
                    .joinToString("\n")
                Toast.makeText(context, "لینک‌ها از فایل خوانده شد", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "لینکی در فایل پیدا نشد", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val torrentPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes != null) {
                runCatching {
                    val info = com.cdm.pro.engine.TorrentParser.parse(bytes)
                    torrentBytes = bytes
                    fileName = info.name
                    nameTouched = true
                    torrentInfoText =
                        "تورنت • ${formatBytes(info.totalSize)} • ${faNum(info.files.size)} فایل"
                    url = "magnet:?xt=urn:btih:" + info.infoHashHex
                }.onFailure {
                    Toast.makeText(context, "فایل تورنت معتبر نیست", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val wifiOnly = wifiOnlyChoice ?: settings.wifiOnly
    val trimmedUrl = url.trim()
    val batchUrls = remember(url) {
        url.lines().map { it.trim() }
            .filter { Probe.isProbablyUrl(it) || it.startsWith("magnet:") }
    }
    val isMagnet = trimmedUrl.startsWith("magnet:")
    val isHls = trimmedUrl.substringBefore('?').endsWith(".m3u8", true)
    val urlValid = Probe.isProbablyUrl(trimmedUrl) || isMagnet || batchUrls.size > 1
    var hlsVariants by remember { mutableStateOf<List<com.cdm.pro.engine.HlsVariant>>(emptyList()) }
    var hlsVariantUrl by remember { mutableStateOf<String?>(null) }

    // A link shared into the app (or handed over from the browser tab).
    LaunchedEffect(Unit) {
        app.pendingTorrentUri.collect { pending ->
            if (!pending.isNullOrBlank()) {
                app.pendingTorrentUri.value = null
                runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(android.net.Uri.parse(pending))
                            ?.use { it.readBytes() }
                    }
                    if (bytes != null) {
                        torrentBytes = bytes
                        val info = com.cdm.pro.engine.TorrentParser.parse(bytes)
                        fileName = info.name
                        torrentInfoText = "تورنت • ${formatBytes(info.totalSize)} • ${faNum(info.files.size)} فایل"
                        url = "magnet:?xt=urn:btih:" + info.infoHashHex
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        app.pendingUrl.collect { pending ->
            if (!pending.isNullOrBlank()) {
                url = pending
                app.pendingUrl.value = null
            }
        }
    }

    // Default parallel parts from settings, snapped to an offered chip.
    LaunchedEffect(settings.defaultParts, settings.turbo) {
        if (!partsTouched) {
            val effective = settings.effectiveParts(settings.defaultParts)
            parts = PART_OPTIONS.lastOrNull { it <= effective } ?: 1
        }
        if (!settings.turbo && parts > 8) parts = 8
    }

    // Debounced probe of the entered link.
    LaunchedEffect(url) {
        val target = url.trim()
        if (!Probe.isProbablyUrl(target)) {
            probing = false
            if (target.isBlank()) {
                probe = null
                probeError = null
                if (!nameTouched) fileName = ""
            }
            return@LaunchedEffect
        }
        if (target.startsWith("magnet:")) {
            probing = false
            val info = com.cdm.pro.engine.TorrentParser.parseMagnet(target)
            if (!nameTouched) fileName = info?.displayName ?: "تورنت"
            torrentInfoText = "لینک مگنت • اطلاعات فایل بعد از اتصال به همتاها مشخص می‌شود"
            return@LaunchedEffect
        }
        delay(600)
        probing = true
        probeError = null
        try {
            if (target.substringBefore('?').endsWith(".m3u8", true)) {
                val playlist = com.cdm.pro.engine.HlsDownloader(app.httpClient).fetchPlaylist(target)
                if (url.trim() != target) return@LaunchedEffect
                probing = false
                hlsVariants = playlist.variants
                if (!nameTouched) {
                    fileName = Probe.fileNameFromUrl(target)
                        .removeSuffix(".m3u8").removeSuffix(".M3U8") + ".ts"
                }
                probe = ProbeResult(-1, false, fileName, "video/MP2T")
                return@LaunchedEffect
            }
            val result = withContext(Dispatchers.IO) { Probe.probe(app.httpClient, target) }
            if (url.trim() != target) return@LaunchedEffect
            probing = false
            probe = result
            if (!nameTouched) fileName = result.fileName
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (url.trim() != target) return@LaunchedEffect
            probing = false
            probe = null
            probeError = e.message ?: e.javaClass.simpleName
            if (!nameTouched) fileName = Probe.sanitize(Probe.fileNameFromUrl(target))
        }
    }

    val clipboardUrl = remember {
        runCatching {
            val clip = clipboard?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                Probe.extractUrl(clip.getItemAt(0).coerceToText(context)?.toString().orEmpty())
            } else null
        }.getOrNull()
    }

    fun pasteFromClipboard() {
        val text = runCatching {
            val clip = clipboard?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            } else ""
        }.getOrDefault("")
        val extracted = Probe.extractUrl(text)
        if (extracted != null) {
            url = extracted
        } else if (text.isNotBlank()) {
            url = text.trim()
        } else {
            Toast.makeText(context, "حافظه خالی است", Toast.LENGTH_SHORT).show()
        }
    }

    fun submit(startNow: Boolean) {
        if (adding || !urlValid) return
        adding = true
        scope.launch {
            try {
                if (batchUrls.size > 1) {
                    val (added, skipped) = app.controller.addBatch(batchUrls, parts, wifiOnly)
                    Toast.makeText(
                        context,
                        "${faNum(added)} لینک به صف اضافه شد" +
                            if (skipped > 0) " • ${faNum(skipped)} تکراری رد شد" else "",
                        Toast.LENGTH_LONG,
                    ).show()
                    if (!nav.popBackStack("home", false)) nav.navigate("home") { launchSingleTop = true }
                    return@launch
                }
                val sched = if (scheduleEnabled) scheduledAt else null
                val id = app.controller.addDownload(
                    url = hlsVariantUrl ?: trimmedUrl,
                    fileName = fileName.trim().ifBlank { null },
                    parts = parts,
                    speedLimit = 0,
                    probe = probe,
                    scheduledAt = sched,
                    wifiOnly = wifiOnly,
                    torrentBytes = torrentBytes,
                )
                // A future schedule is honoured even on the primary button;
                // requestStart() would ignore it, so only start when due.
                if (startNow && (sched == null || sched <= System.currentTimeMillis())) {
                    app.controller.requestStart(id)
                }
                if (startNow) {
                    nav.navigate("details/$id") {
                        popUpTo("add") { inclusive = true }
                    }
                } else {
                    Toast.makeText(context, "به صف دانلود اضافه شد", Toast.LENGTH_SHORT).show()
                    if (!nav.popBackStack("home", false)) {
                        nav.navigate("home") { launchSingleTop = true }
                    }
                }
            } catch (e: Exception) {
                adding = false
                Toast.makeText(context, "افزودن دانلود ناموفق بود", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 110.dp)
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", onClick = { nav.popBackStack() })
            Spacer(Modifier.width(14.dp))
            Column {
                Text("افزودن دانلود", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "لینک فایل را وارد کنید تا اطلاعاتش دریافت شود",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Clipboard link banner
        if (url.isBlank() && clipboardUrl != null && !clipboardDismissed) {
            GlassCard(Modifier.fillMaxWidth(), onClick = { url = clipboardUrl }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accent.gradient),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = null,
                            tint = accent.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("لینک در حافظه پیدا شد", style = MaterialTheme.typography.titleSmall)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                clipboardUrl,
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    IconButton(onClick = { clipboardDismissed = true }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "بستن",
                            tint = CdmColors.TextSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // URL field (LTR)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        "لینک فایل، مگنت یا چند لینک…",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Link, contentDescription = null, tint = accent.primary)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (url.isNotEmpty()) {
                            IconButton(onClick = { url = "" }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "پاک کردن",
                                    tint = CdmColors.TextSecondary,
                                )
                            }
                        }
                        IconButton(onClick = { pasteFromClipboard() }) {
                            Icon(
                                Icons.Filled.ContentPaste,
                                contentDescription = "چسباندن از حافظه",
                                tint = accent.primary,
                            )
                        }
                    }
                },
                singleLine = false,
                minLines = 1,
                maxLines = 5,
                isError = url.isNotBlank() && !urlValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    textDirection = TextDirection.Ltr,
                    textAlign = TextAlign.Start,
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = CdmColors.TextPrimary,
                    unfocusedTextColor = CdmColors.TextPrimary,
                    focusedContainerColor = Color(0xFF141922),
                    unfocusedContainerColor = Color(0xFF141922),
                    focusedBorderColor = accent.primary,
                    unfocusedBorderColor = CdmColors.CardBorder,
                    errorBorderColor = CdmColors.Danger,
                    errorContainerColor = Color(0xFF141922),
                    cursorColor = accent.bright,
                ),
            )
        }
        if (url.isNotBlank() && !urlValid) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = CdmColors.Danger,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "لینک معتبر نیست؛ لینک http، مگنت یا چند لینک در خط‌های جدا وارد کن",
                    color = CdmColors.Danger,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Probe result / loading / failure
        if (urlValid) {
            Spacer(Modifier.height(16.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                when {
                    probing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = accent.primary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("در حال دریافت اطلاعات فایل…", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "حجم و نام فایل از سرور خوانده می‌شود",
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    probe != null -> {
                        val p = probe!!
                        val category = Category.of(fileName.ifBlank { p.fileName }, p.mimeType)
                        val aggregateSpeed = liveMap.values.sumOf { it.speed }
                        val etaSpeed = if (aggregateSpeed > 0) aggregateSpeed else FALLBACK_SPEED
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FileTile(fileName.ifBlank { p.fileName }, p.mimeType, active = true)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "نام فایل",
                                        color = CdmColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        OutlinedTextField(
                                            value = fileName,
                                            onValueChange = {
                                                fileName = it
                                                nameTouched = true
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            placeholder = {
                                                Text(p.fileName, color = CdmColors.TextSecondary)
                                            },
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                textDirection = TextDirection.Ltr,
                                                textAlign = TextAlign.Start,
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = CdmColors.TextPrimary,
                                                unfocusedTextColor = CdmColors.TextPrimary,
                                                focusedContainerColor = Color(0xFF141922),
                                                unfocusedContainerColor = Color(0xFF141922),
                                                focusedBorderColor = accent.primary,
                                                unfocusedBorderColor = CdmColors.CardBorder,
                                                cursorColor = accent.bright,
                                            ),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallChip(Category.label(category), filled = true)
                                SmallChip(
                                    if (p.totalBytes > 0) formatBytes(p.totalBytes) else "حجم نامشخص"
                                )
                                SmallChip(
                                    if (p.supportsRange) "ادامه‌پذیر" else "ادامه‌پذیر نیست",
                                    filled = p.supportsRange,
                                )
                            }
                            if (!p.supportsRange) {
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = CdmColors.Warning,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "سرور از دانلود چندبخشی پشتیبانی نمی‌کند؛ دانلود تک‌بخشی انجام می‌شود و با قطع شدن، از ابتدا شروع می‌شود",
                                        color = CdmColors.Warning,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            InfoRow("حجم فایل", formatBytes(p.totalBytes))
                            HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                            InfoRow(
                                "نوع فایل",
                                p.mimeType ?: Category.label(category),
                            )
                            HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                            InfoRow(
                                "زمان تقریبی دانلود",
                                if (p.totalBytes > 0) {
                                    val eta = formatDuration(p.totalBytes / etaSpeed)
                                    if (aggregateSpeed > 0) "$eta با سرعت فعلی" else "$eta (تخمینی)"
                                } else "نامشخص",
                            )
                            HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = accent.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "محل ذخیره",
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    if (settings.autoCategorize) {
                                        "${settings.saveFolder}/${Category.folder(category)}"
                                    } else settings.saveFolder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    probeError != null -> Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FileTile(fileName.ifBlank { "download.bin" }, null)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        fileName.ifBlank { Probe.fileNameFromUrl(trimmedUrl) },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Text(
                                    "حجم فایل نامشخص",
                                    color = CdmColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = CdmColors.Warning,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "اطلاعات فایل از سرور دریافت نشد ($probeError)؛ باز هم می‌توانید دانلود را شروع کنید",
                                color = CdmColors.Warning,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "لینک آماده است",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }

        // Batch / torrent import + HLS quality + torrent info
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                SecondaryButton("وارد کردن فایل لینک‌ها") { txtPicker.launch("text/plain") }
            }
            Box(Modifier.weight(1f)) {
                SecondaryButton("باز کردن فایل تورنت") { torrentPicker.launch("*/*") }
            }
        }
        if (batchUrls.size > 1) {
            Spacer(Modifier.height(10.dp))
            Text(
                "${faNum(batchUrls.size)} لینک شناسایی شد؛ همه با هم به صف می‌روند و تکراری‌ها رد می‌شوند",
                color = accent.primary, style = MaterialTheme.typography.bodyMedium,
            )
        }
        torrentInfoText?.let { info ->
            if (isMagnet) {
                Spacer(Modifier.height(10.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(info, style = MaterialTheme.typography.bodyMedium)
                    if (fileName.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(fileName, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        if (isHls && hlsVariants.isNotEmpty()) {
            SectionTitle("کیفیت ویدیو", "یکی را انتخاب کن؛ پیش‌فرض بالاترین کیفیت است")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                hlsVariants.forEach { v ->
                    FilterChip(
                        label = v.label,
                        selected = hlsVariantUrl == v.url,
                        onClick = { hlsVariantUrl = v.url },
                    )
                }
            }
        }

        // Parallel parts
        SectionTitle("بخش‌های موازی", "سرعت بیشتر با بخش‌های بیشتر")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PART_OPTIONS.forEach { option ->
                val locked = option == 16 && !settings.turbo
                Box(Modifier.alpha(if (locked) 0.45f else 1f)) {
                    FilterChip(
                        label = if (option == 16 && !settings.turbo) {
                            "${faNum(option)} توربو"
                        } else faNum(option),
                        selected = parts == option,
                        onClick = {
                            if (!locked) {
                                parts = option
                                partsTouched = true
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Bolt,
                contentDescription = null,
                tint = if (settings.turbo) accent.primary else CdmColors.TextSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (settings.turbo) {
                    "دانلود در ${faNum(parts)} بخش موازی انجام می‌شود؛ حالت توربو فعال است"
                } else {
                    "حالت توربو خاموش است و حداکثر ${faNum(8)} بخش فعال می‌شود؛ برای ${faNum(16)} بخش، توربو را از تنظیمات روشن کنید"
                },
                color = CdmColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Schedule + Wi-Fi options
        SectionTitle("گزینه‌های دانلود")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                ToggleRow(
                    title = "زمان‌بندی شروع",
                    desc = if (scheduleEnabled && scheduledAt != null) {
                        val at = scheduledAt!!
                        if (isToday(at)) "امروز ساعت ${formatClock(at)} شروع می‌شود"
                        else "فردا ساعت ${formatClock(at)} شروع می‌شود"
                    } else "دانلود در ساعت مشخصی شروع شود",
                    checked = scheduleEnabled,
                    icon = Icons.Filled.Schedule,
                ) { enabled ->
                    scheduleEnabled = enabled
                    if (enabled && scheduledAt == null) showTimePicker = true
                    if (!enabled) scheduledAt = null
                }
                if (scheduleEnabled && scheduledAt != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF141922))
                            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(12.dp))
                            .clickable { showTimePicker = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "ساعت شروع: ${formatClock(scheduledAt!!)}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "تغییر",
                            color = accent.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
                HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
                ToggleRow(
                    title = "فقط با وای‌فای",
                    desc = "دانلود فقط وقتی به وای‌فای وصل هستید شروع شود",
                    checked = wifiOnly,
                    icon = Icons.Filled.Wifi,
                ) { wifiOnlyChoice = it }
            }
        }

        Spacer(Modifier.height(26.dp))

        val scheduledInFuture = scheduleEnabled &&
            (scheduledAt ?: 0L) > System.currentTimeMillis()
        PrimaryButton(
            text = when {
                adding -> "در حال افزودن…"
                scheduledInFuture -> "زمان‌بندی دانلود"
                else -> "شروع دانلود"
            },
            enabled = urlValid && !adding,
        ) { submit(startNow = true) }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.alpha(if (urlValid && !adding) 1f else 0.45f)) {
            SecondaryButton("افزودن به صف") {
                if (urlValid && !adding) submit(startNow = false)
            }
        }
    }

    // Time picker dialog
    if (showTimePicker) {
        val initial = remember(scheduledAt) {
            Calendar.getInstance().apply {
                if (scheduledAt != null) timeInMillis = scheduledAt!!
                else add(Calendar.HOUR_OF_DAY, 1)
            }
        }
        val timeState = rememberTimePickerState(
            initialHour = initial.get(Calendar.HOUR_OF_DAY),
            initialMinute = initial.get(Calendar.MINUTE),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = {
                showTimePicker = false
                if (scheduledAt == null) scheduleEnabled = false
            },
            containerColor = CdmColors.Surface,
            title = { Text("ساعت شروع دانلود", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = timeState)
                    Text(
                        "اگر ساعت انتخابی امروز گذشته باشد، دانلود فردا در همان ساعت شروع می‌شود",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, timeState.hour)
                        set(Calendar.MINUTE, timeState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (cal.timeInMillis <= System.currentTimeMillis()) {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    scheduledAt = cal.timeInMillis
                    scheduleEnabled = true
                    showTimePicker = false
                }) {
                    Text("ثبت ساعت", color = accent.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    if (scheduledAt == null) scheduleEnabled = false
                }) {
                    Text("انصراف", color = CdmColors.TextSecondary)
                }
            },
        )
    }
}
