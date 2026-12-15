package com.cdm.pro.ui

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cdm.pro.data.AppSettings
import com.cdm.pro.data.Category
import com.cdm.pro.engine.Probe
import com.cdm.pro.engine.ProbeResult
import com.cdm.pro.ui.theme.CdmColors
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PART_OPTIONS = listOf(1, 4, 8, 16)
private const val FALLBACK_SPEED = 5L * 1024 * 1024 // 5 MB/s estimate

// Silver-on-black palette of the approved concept (fixed for this screen,
// independent of the accent chosen in settings).
private val SilverBright = Color(0xFFF4F6F8)
private val SilverPrimary = Color(0xFFC7CED8)
private val SilverDeep = Color(0xFF7E8894)
private val OnSilver = Color(0xFF14171C)
private val SilverBorder = Color(0xFF343B46)
private val FieldBackground = Color(0xFF101216)
private val ThinDivider = Color(0xFF22272F)
private val SilverGradient = Brush.linearGradient(listOf(SilverBright, SilverPrimary, SilverDeep))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddScreen(nav: NavController) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as com.cdm.pro.App }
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

    // Values shown in the clean info rows (derived only; no new state).
    val p = probe
    val category = Category.of(fileName.ifBlank { p?.fileName ?: "" }, p?.mimeType)
    val extension = fileName.ifBlank { p?.fileName ?: "" }
        .substringAfterLast('.', "")
        .takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
    val aggregateSpeed = liveMap.values.sumOf { it.speed }
    val etaSpeed = if (aggregateSpeed > 0) aggregateSpeed else FALLBACK_SPEED
    val scheduledInFuture = scheduleEnabled &&
        (scheduledAt ?: 0L) > System.currentTimeMillis()
    val nameFocus = remember { FocusRequester() }

    Box(
        Modifier
            .fillMaxSize()
            .background(CdmColors.Background)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 168.dp)
        ) {
            // Header: back + title
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { nav.popBackStack() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = SilverBright,
                        modifier = Modifier.size(27.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "افزودن دانلود",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            Spacer(Modifier.height(26.dp))

            // Clipboard link banner (minimal outline row)
            if (url.isBlank() && clipboardUrl != null && !clipboardDismissed) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, SilverBorder, RoundedCornerShape(16.dp))
                        .clickable { url = clipboardUrl }
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.ContentPaste,
                        contentDescription = null,
                        tint = SilverPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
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
                    IconButton(
                        onClick = { clipboardDismissed = true },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "بستن",
                            tint = CdmColors.TextSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Link field: label + single-line LTR field (paste / clear)
            FieldLabel("لینک دانلود")
            Spacer(Modifier.height(9.dp))
            LtrPillField(
                value = url,
                onValueChange = { url = it },
                placeholder = "https://example.com/file.mp4",
                shape = RoundedCornerShape(16.dp),
                isError = url.isNotBlank() && !urlValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                trailing = {
                    IconButton(
                        onClick = { pasteFromClipboard() },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = "چسباندن از حافظه",
                            tint = SilverPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (url.isNotEmpty()) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF23272F))
                                .clickable { url = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "پاک کردن",
                                tint = SilverPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                },
            )
            if (url.isNotBlank() && !urlValid) {
                Spacer(Modifier.height(8.dp))
                WarningLine(
                    "لینک معتبر نیست؛ لینک http، مگنت یا چند لینک در خط‌های جدا وارد کن",
                    CdmColors.Danger,
                )
            }
            if (batchUrls.size > 1) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "${faNum(batchUrls.size)} لینک شناسایی شد؛ همه با هم به صف می‌روند و تکراری‌ها رد می‌شوند",
                    color = SilverPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            // File name + info rows (single download; batch goes straight to queue)
            if (batchUrls.size <= 1) {
                Spacer(Modifier.height(22.dp))
                FieldLabel("نام فایل")
                Spacer(Modifier.height(9.dp))
                LtrPillField(
                    value = fileName,
                    onValueChange = {
                        fileName = it
                        nameTouched = true
                    },
                    placeholder = "نام فایل پس از بررسی لینک",
                    shape = RoundedCornerShape(50),
                    isError = false,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    focusRequester = nameFocus,
                    trailing = {
                        IconButton(
                            onClick = { nameFocus.requestFocus() },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "ویرایش نام فایل",
                                tint = SilverPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )

                Spacer(Modifier.height(28.dp))
                Text(
                    "اطلاعات فایل",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
                if (probing) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = SilverPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "در حال دریافت اطلاعات فایل…",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                InfoLine(
                    icon = Icons.Outlined.Description,
                    label = "حجم فایل",
                    value = when {
                        p != null && p.totalBytes > 0 -> formatBytes(p.totalBytes)
                        p != null || isMagnet -> "نامشخص"
                        else -> "—"
                    },
                )
                InfoLine(
                    icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                    label = "نوع فایل",
                    value = when {
                        isMagnet -> "تورنت"
                        fileName.isBlank() && p == null -> "—"
                        extension != null -> "${Category.label(category)} • ${extension.uppercase()}"
                        p?.mimeType != null -> p.mimeType
                        else -> Category.label(category)
                    },
                )
                InfoLine(
                    icon = Icons.Outlined.RestartAlt,
                    label = "ادامه‌پذیر",
                    value = when {
                        p == null || isHls -> if (isMagnet || isHls) "نامشخص" else "—"
                        p.supportsRange -> "بله"
                        else -> "خیر"
                    },
                    valueColor = when {
                        p != null && !isHls && p.supportsRange -> CdmColors.Success
                        p != null && !isHls && !p.supportsRange -> CdmColors.Warning
                        else -> CdmColors.TextPrimary
                    },
                )
                InfoLine(
                    icon = Icons.Outlined.AccessTime,
                    label = "زمان تخمینی",
                    value = if (p != null && p.totalBytes > 0) {
                        val eta = formatDuration(p.totalBytes / etaSpeed)
                        if (aggregateSpeed > 0) "$eta با سرعت فعلی" else "$eta (تخمینی)"
                    } else if (p != null || isMagnet) "نامشخص" else "—",
                )
                InfoLine(
                    icon = Icons.Outlined.FolderOpen,
                    label = "محل ذخیره",
                    value = if (settings.autoCategorize && (fileName.isNotBlank() || p != null)) {
                        "${settings.saveFolder}/${Category.folder(category)}"
                    } else settings.saveFolder,
                    valueLtr = true,
                    showDivider = false,
                )

                if (p != null && !p.supportsRange && !isHls && !isMagnet) {
                    Spacer(Modifier.height(10.dp))
                    WarningLine(
                        "سرور از دانلود چندبخشی پشتیبانی نمی‌کند؛ دانلود تک‌بخشی انجام می‌شود و با قطع شدن، از ابتدا شروع می‌شود",
                        CdmColors.Warning,
                    )
                }
                if (probeError != null) {
                    Spacer(Modifier.height(10.dp))
                    WarningLine(
                        "اطلاعات فایل از سرور دریافت نشد ($probeError)؛ باز هم می‌توانید دانلود را شروع کنید",
                        CdmColors.Warning,
                    )
                }
                torrentInfoText?.let { info ->
                    if (isMagnet) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            info,
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                // HLS quality selection
                if (isHls && hlsVariants.isNotEmpty()) {
                    Spacer(Modifier.height(26.dp))
                    Text(
                        "کیفیت ویدیو",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "یکی را انتخاب کن؛ پیش‌فرض بالاترین کیفیت است",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hlsVariants.forEach { v ->
                            val selected = hlsVariantUrl == v.url
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (selected) SilverGradient
                                        else Brush.linearGradient(
                                            listOf(Color.Transparent, Color.Transparent)
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) Color.Transparent else SilverBorder,
                                        RoundedCornerShape(50),
                                    )
                                    .clickable { hlsVariantUrl = v.url }
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    v.label,
                                    color = if (selected) OnSilver else CdmColors.TextPrimary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // Parallel parts: ×۱ ×۴ ×۸ ×۱۶ (×۱۶ locked without turbo)
            Spacer(Modifier.height(28.dp))
            Text(
                "انتخاب بخش‌های موازی",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PART_OPTIONS.forEach { option ->
                    val locked = option == 16 && !settings.turbo
                    val selected = parts == option
                    Box(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .alpha(if (locked) 0.45f else 1f)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) SilverGradient
                                else Brush.linearGradient(
                                    listOf(Color.Transparent, Color.Transparent)
                                )
                            )
                            .border(
                                1.dp,
                                if (selected) Color.Transparent else SilverBorder,
                                RoundedCornerShape(50),
                            )
                            .clickable {
                                if (!locked) {
                                    parts = option
                                    partsTouched = true
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides LayoutDirection.Ltr
                            ) {
                                Text(
                                    "×${faNum(option)}",
                                    color = if (selected) OnSilver else CdmColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            if (locked) {
                                Spacer(Modifier.width(5.dp))
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = "نیازمند حالت توربو",
                                    tint = SilverPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (!settings.turbo) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = CdmColors.TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "حالت توربو خاموش است و حداکثر ${faNum(8)} بخش فعال می‌شود؛ برای ${faNum(16)} بخش، توربو را از تنظیمات روشن کنید",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Schedule + Wi-Fi-only switches
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "زمان‌بندی شروع",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (scheduleEnabled && scheduledAt != null) {
                        val at = scheduledAt!!
                        Text(
                            if (isToday(at)) "امروز ساعت ${formatClock(at)} شروع می‌شود"
                            else "فردا ساعت ${formatClock(at)} شروع می‌شود",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                SilverSwitch(checked = scheduleEnabled) { enabled ->
                    scheduleEnabled = enabled
                    if (enabled && scheduledAt == null) showTimePicker = true
                    if (!enabled) scheduledAt = null
                }
            }
            if (scheduleEnabled) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, SilverBorder, RoundedCornerShape(14.dp))
                        .clickable { showTimePicker = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = SilverPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (scheduledAt != null) "ساعت شروع: ${formatClock(scheduledAt!!)}"
                        else "انتخاب ساعت شروع",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "تغییر",
                        color = SilverPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            HorizontalDivider(color = ThinDivider)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "فقط وای‌فای",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                SilverSwitch(checked = wifiOnly) { wifiOnlyChoice = it }
            }

            // Import buttons
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineActionButton(
                    text = "وارد کردن فایل لینک‌ها",
                    icon = Icons.Filled.FileUpload,
                    modifier = Modifier.weight(1f),
                ) { txtPicker.launch("text/plain") }
                OutlineActionButton(
                    text = "باز کردن فایل تورنت",
                    icon = Icons.Filled.FolderOpen,
                    modifier = Modifier.weight(1f),
                ) { torrentPicker.launch("*/*") }
            }
        }

        // Floating glass bottom bar: queue (outline) + start (silver gradient)
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .shadow(20.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xE61B1E24), Color(0xE60D0F12))
                    )
                )
                .border(
                    1.dp,
                    SilverPrimary.copy(alpha = 0.35f),
                    RoundedCornerShape(28.dp),
                )
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val actionsEnabled = urlValid && !adding
            // افزودن به صف (minimal outline)
            Box(
                Modifier
                    .weight(1f)
                    .height(54.dp)
                    .alpha(if (actionsEnabled) 1f else 0.45f)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, SilverBorder, RoundedCornerShape(50))
                    .clickable(enabled = actionsEnabled) { submit(startNow = false) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = null,
                        tint = SilverBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "افزودن به صف",
                        color = SilverBright,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            // شروع دانلود (silver gradient)
            Box(
                Modifier
                    .weight(1.2f)
                    .height(54.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (actionsEnabled) SilverGradient
                        else Brush.linearGradient(
                            listOf(Color(0xFF2A2E35), Color(0xFF2A2E35))
                        )
                    )
                    .clickable(enabled = actionsEnabled) { submit(startNow = true) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (adding) {
                        CircularProgressIndicator(
                            color = OnSilver,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(19.dp),
                        )
                    } else {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = if (actionsEnabled) OnSilver else CdmColors.TextSecondary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        when {
                            adding -> "در حال افزودن…"
                            scheduledInFuture -> "زمان‌بندی دانلود"
                            else -> "شروع دانلود"
                        },
                        color = if (actionsEnabled) OnSilver else CdmColors.TextSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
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
                    Text("ثبت ساعت", color = SilverPrimary, fontWeight = FontWeight.Bold)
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

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
    )
}

/**
 * Single-line LTR field with the concept's thin silver outline. While
 * unfocused the value is drawn with an ellipsis; while focused the real
 * editor (horizontally scrollable) is shown.
 */
@Composable
private fun LtrPillField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    shape: RoundedCornerShape,
    isError: Boolean,
    keyboardOptions: KeyboardOptions,
    focusRequester: FocusRequester? = null,
    trailing: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        color = CdmColors.TextPrimary,
        fontWeight = FontWeight.Bold,
        textDirection = TextDirection.Ltr,
        textAlign = TextAlign.Start,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester)
                    else Modifier
                )
                .onFocusChanged { focused = it.isFocused },
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            singleLine = true,
            maxLines = 1,
            cursorBrush = SolidColor(SilverBright),
            decorationBox = { innerTextField ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(shape)
                        .background(FieldBackground)
                        .border(
                            1.dp,
                            when {
                                isError -> CdmColors.Danger
                                focused -> SilverPrimary.copy(alpha = 0.85f)
                                else -> SilverBorder
                            },
                            shape,
                        )
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.alpha(if (focused) 1f else 0f)) {
                            innerTextField()
                        }
                        if (!focused) {
                            if (value.isEmpty()) {
                                Text(
                                    placeholder,
                                    color = CdmColors.TextSecondary,
                                    style = textStyle.copy(
                                        color = CdmColors.TextSecondary,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Text(
                                    value.lineSequence().firstOrNull().orEmpty(),
                                    color = CdmColors.TextPrimary,
                                    style = textStyle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    trailing()
                }
            },
        )
    }
}

/** Clean info row: small icon + label, value at the far end, thin divider. */
@Composable
private fun InfoLine(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color = CdmColors.TextPrimary,
    valueLtr: Boolean = false,
    showDivider: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = SilverPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (valueLtr) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    value,
                    color = valueColor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                value,
                color = valueColor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (showDivider) HorizontalDivider(color = ThinDivider)
}

@Composable
private fun WarningLine(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SilverSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = OnSilver,
            checkedTrackColor = SilverPrimary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color(0xFF9AA5B5),
            uncheckedTrackColor = Color(0xFF2A2E35),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun OutlineActionButton(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, SilverBorder, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = SilverPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
