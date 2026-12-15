package com.cdm.pro.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cdm.pro.App
import com.cdm.pro.data.AppSettings
import com.cdm.pro.ui.theme.ACCENTS
import com.cdm.pro.ui.theme.AccentPalette
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.util.Locale
import kotlinx.coroutines.launch

private val SPEED_LIMIT_OPTIONS: List<Pair<Long, String>> = listOf(
    0L to "نامحدود",
    512L * 1024 to "۵۱۲ کیلوبایت",
    1L * 1024 * 1024 to "۱ مگابایت",
    2L * 1024 * 1024 to "۲ مگابایت",
    5L * 1024 * 1024 to "۵ مگابایت",
    10L * 1024 * 1024 to "۱۰ مگابایت",
)

private fun hourLabel(hour: Int): String = faNum(String.format(Locale.US, "%02d:00", hour))

@Composable
fun SettingsScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val settings by app.prefs.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current

    var folderDialogOpen by remember { mutableStateOf(false) }
    var folderDraft by remember { mutableStateOf("") }
    var proxyDialogOpen by remember { mutableStateOf(false) }
    var uaDialogOpen by remember { mutableStateOf(false) }
    var uaDraft by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 110.dp)
    ) {
        Text("تنظیمات", style = MaterialTheme.typography.headlineMedium)
        Text(
            "دانلود، ذخیره‌سازی، ظاهر و اعلان‌ها",
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(16.dp))

        // Version marker card (always visible so the installed build is obvious).
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(accent.gradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = accent.onPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("CDM Pro", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "نسخه ۳٫۲ • دانلود منیجر حرفه‌ای",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                SmallChip("بدون تبلیغ", filled = true)
            }
        }

        // ---- Download ----
        SectionTitle("دانلود")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                ToggleRow(
                    title = "حالت توربو",
                    desc = "تا ۱۶ بخش موازی برای هر دانلود؛ سرعت بیشتر روی اتصال‌های قوی",
                    checked = settings.turbo,
                    icon = Icons.Filled.Bolt,
                ) { v -> scope.launch { app.prefs.setTurbo(v) } }
                SettingsDivider()
                ChipGroup(
                    label = "تعداد بخش‌های پیش‌فرض",
                    hint = if (settings.turbo) {
                        "با توربو تا ۱۶ بخش استفاده می‌شود"
                    } else {
                        "بدون توربو حداکثر ۸ بخش استفاده می‌شود"
                    },
                    options = listOf(1, 2, 4, 8, 16).map { it to faNum(it) },
                    selected = settings.defaultParts,
                ) { v -> scope.launch { app.prefs.setDefaultParts(v) } }
                SettingsDivider()
                ChipGroup(
                    label = "دانلود هم‌زمان",
                    hint = "چند فایل با هم دانلود شوند",
                    options = (1..5).map { it to faNum(it) },
                    selected = settings.maxSimultaneous,
                ) { v -> scope.launch { app.prefs.setMaxSimultaneous(v) } }
                SettingsDivider()
                ChipGroup(
                    label = "محدودیت سرعت کلی",
                    hint = "سقف سرعت همهٔ دانلودها (بر ثانیه)",
                    options = SPEED_LIMIT_OPTIONS,
                    selected = settings.globalSpeedLimit,
                ) { v -> scope.launch { app.prefs.setGlobalSpeedLimit(v) } }
                SettingsDivider()
                ToggleRow(
                    title = "ادامهٔ خودکار",
                    desc = "دانلودهای قطع‌شده با برگشت اینترنت یا باز شدن برنامه ادامه پیدا کنند",
                    checked = settings.autoResume,
                    icon = Icons.Filled.RestartAlt,
                ) { v -> scope.launch { app.prefs.setAutoResume(v) } }
                SettingsDivider()
                ToggleRow(
                    title = "فقط با وای‌فای",
                    desc = "دانلودها روی اینترنت موبایل شروع نشوند",
                    checked = settings.wifiOnly,
                    icon = Icons.Filled.Wifi,
                ) { v -> scope.launch { app.prefs.setWifiOnly(v) } }
            }
        }

        // ---- Storage ----
        SectionTitle("ذخیره‌سازی")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            folderDraft = settings.saveFolder
                            folderDialogOpen = true
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIcon(Icons.Filled.Folder)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("پوشهٔ ذخیره‌سازی", style = MaterialTheme.typography.titleSmall)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                settings.saveFolder,
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "ویرایش پوشه",
                        tint = CdmColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                SettingsDivider()
                ToggleRow(
                    title = "دسته‌بندی خودکار",
                    desc = "فایل‌های تمام‌شده داخل زیرپوشه‌های ویدیو، موسیقی، سند و… مرتب شوند",
                    checked = settings.autoCategorize,
                    icon = Icons.Filled.Category,
                ) { v -> scope.launch { app.prefs.setAutoCategorize(v) } }
            }
        }

        // ---- Night schedule ----
        SectionTitle("زمان‌بندی")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                ToggleRow(
                    title = "دانلود شبانه",
                    desc = "شروع خودکار دانلودهای در صف فقط داخل بازهٔ شبانه",
                    checked = settings.nightSchedule,
                    icon = Icons.Filled.Bedtime,
                ) { v -> scope.launch { app.prefs.setNightSchedule(v) } }
                if (settings.nightSchedule) {
                    SettingsDivider()
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HourStepper(
                            label = "شروع",
                            hour = settings.nightStartHour,
                        ) { h -> scope.launch { app.prefs.setNightStartHour(h) } }
                        Text(
                            "تا",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        HourStepper(
                            label = "پایان",
                            hour = settings.nightEndHour,
                        ) { h -> scope.launch { app.prefs.setNightEndHour(h) } }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "دانلودها فقط بین ساعت ${hourLabel(settings.nightStartHour)} تا " +
                            "${hourLabel(settings.nightEndHour)} خودکار شروع می‌شوند",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        // ---- Appearance ----
        SectionTitle("ظاهر")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Text("رنگ برنامه", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "رنگ اصلی دکمه‌ها و نوارهای پیشرفت",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ACCENTS.forEach { palette ->
                        AccentCircle(
                            palette = palette,
                            selected = settings.accent == palette.key,
                        ) { scope.launch { app.prefs.setAccent(palette.key) } }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SettingsDivider()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIcon(Icons.Filled.Language)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "زبان برنامه",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    SmallChip("فارسی", filled = true)
                }
            }
        }

        // ---- Notifications ----
        SectionTitle("اعلان‌ها")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                ToggleRow(
                    title = "اعلان پایان دانلود",
                    desc = "وقتی دانلود تمام شد خبرت کنیم",
                    checked = settings.notifyDone,
                    icon = Icons.Filled.Notifications,
                ) { v -> scope.launch { app.prefs.setNotifyDone(v) } }
                SettingsDivider()
                ToggleRow(
                    title = "صدای اعلان",
                    desc = "پخش صدا همراه اعلان پایان دانلود",
                    checked = settings.notifySound,
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                ) { v -> scope.launch { app.prefs.setNotifySound(v) } }
                SettingsDivider()
                ToggleRow(
                    title = "لرزش",
                    desc = "لرزش گوشی هنگام تمام شدن دانلود",
                    checked = settings.vibrateDone,
                    icon = Icons.Filled.Vibration,
                ) { v -> scope.launch { app.prefs.setVibrateDone(v) } }
            }
        }


        // ---- Browser & clipboard ----
        SectionTitle("مرورگر و حافظه")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                ToggleRow(
                    title = "تبلیغ‌گیر مرورگر",
                    desc = "تبلیغ‌ها، پاپ‌آپ‌ها و ردیاب‌ها در مرورگر داخلی مسدود شوند",
                    checked = settings.adBlock,
                    icon = Icons.Filled.Block,
                ) { v -> scope.launch { app.prefs.setAdBlock(v) } }
                SettingsDivider()
                ToggleRow(
                    title = "گرفتن لینک از حافظه",
                    desc = "لینک کپی‌شده هنگام باز شدن برنامه پیشنهاد دانلود شود",
                    checked = settings.clipboardCatcher,
                    icon = Icons.Filled.ContentPaste,
                ) { v -> scope.launch { app.prefs.setClipboardCatcher(v) } }
                SettingsDivider()
                ChipGroup(
                    label = "نوع مرورگر (User-Agent)",
                    hint = "خودت را موبایل، دسکتاپ یا سفارشی معرفی کن",
                    options = listOf("mobile" to "موبایل", "desktop" to "دسکتاپ", "custom" to "سفارشی"),
                    selected = settings.userAgentMode,
                ) { v ->
                    scope.launch { app.prefs.setUserAgentMode(v) }
                    if (v == "custom") { uaDraft = settings.customUserAgent; uaDialogOpen = true }
                }
            }
        }

        // ---- Proxy ----
        SectionTitle("پروکسی")
        GlassCard(Modifier.fillMaxWidth()) {
            Column {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable { proxyDialogOpen = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIcon(Icons.Filled.VpnKey)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("پروکسی دانلود", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (settings.proxyType == "none") "خاموش"
                            else "${settings.proxyType.uppercase()} • ${settings.proxyHost}:${faNum(settings.proxyPort)}",
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("تنظیم", color = accent.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // ---- App update (GitHub Releases) ----
        SectionTitle("به‌روزرسانی")
        UpdateSettingsCard(app = app, settings = settings)

        // ---- About ----
        SectionTitle("درباره")
        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(accent.gradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = accent.onPrimary,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("CDM Pro نسخه ۳٫۲", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "دانلود منیجر حرفه‌ای، سریع و بدون تبلیغ",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "دانلود چندبخشی، ادامهٔ دانلود قطع‌شده و مرورگر داخلی",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }


    if (uaDialogOpen) {
        AlertDialog(
            onDismissRequest = { uaDialogOpen = false },
            containerColor = CdmColors.Surface,
            title = { Text("User-Agent سفارشی", style = MaterialTheme.typography.titleLarge) },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = uaDraft, onValueChange = { uaDraft = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 2,
                        placeholder = { Text("Mozilla/5.0 …", color = CdmColors.TextSecondary) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent.primary,
                            unfocusedBorderColor = CdmColors.CardBorder,
                            focusedContainerColor = CdmColors.SurfaceRaised,
                            unfocusedContainerColor = CdmColors.SurfaceRaised,
                            focusedTextColor = CdmColors.TextPrimary,
                            unfocusedTextColor = CdmColors.TextPrimary,
                            cursorColor = accent.primary,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    uaDialogOpen = false
                    scope.launch { app.prefs.setCustomUserAgent(uaDraft.trim()) }
                }) { Text("ذخیره", color = accent.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { uaDialogOpen = false }) {
                    Text("انصراف", color = CdmColors.TextSecondary)
                }
            },
        )
    }

    if (proxyDialogOpen) {
        ProxyDialog(
            initial = settings,
            onDismiss = { proxyDialogOpen = false },
            onSave = { type, host, port, user, pass ->
                proxyDialogOpen = false
                scope.launch {
                    app.prefs.setProxy(type, host, port, user, pass)
                    app.rebuildHttpClient()
                    Toast.makeText(context, "پروکسی ذخیره شد", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    if (folderDialogOpen) {
        AlertDialog(
            onDismissRequest = { folderDialogOpen = false },
            containerColor = CdmColors.Surface,
            titleContentColor = CdmColors.TextPrimary,
            textContentColor = CdmColors.TextSecondary,
            title = { Text("پوشهٔ ذخیره‌سازی", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text(
                        "مسیر پوشه نسبت به حافظهٔ داخلی گوشی",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = folderDraft,
                            onValueChange = { folderDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = {
                                Text("Download/CDM", color = CdmColors.TextSecondary)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent.primary,
                                unfocusedBorderColor = CdmColors.CardBorder,
                                focusedContainerColor = CdmColors.SurfaceRaised,
                                unfocusedContainerColor = CdmColors.SurfaceRaised,
                                focusedTextColor = CdmColors.TextPrimary,
                                unfocusedTextColor = CdmColors.TextPrimary,
                                cursorColor = accent.primary,
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = folderDraft.isNotBlank(),
                    onClick = {
                        val value = folderDraft.trim().trim('/')
                        folderDialogOpen = false
                        if (value.isNotBlank()) {
                            scope.launch { app.prefs.setSaveFolder(value) }
                        }
                    },
                ) {
                    Text("ذخیره", color = accent.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderDialogOpen = false }) {
                    Text("انصراف", color = CdmColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.55f))
}

@Composable
private fun SettingsIcon(icon: ImageVector) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xFF1E2531)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = accent.primary, modifier = Modifier.size(21.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipGroup(
    label: String,
    hint: String?,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Speed,
                contentDescription = null,
                tint = LocalAccent.current.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
        if (hint != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                hint,
                color = CdmColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, text) ->
                FilterChip(
                    label = text,
                    selected = value == selected,
                ) { onSelect(value) }
            }
        }
    }
}

@Composable
private fun HourStepper(label: String, hour: Int, onChange: (Int) -> Unit) {
    val accent = LocalAccent.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            color = CdmColors.TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepperButton(Icons.Filled.Remove, "کم کردن ساعت $label") {
                onChange((hour + 23) % 24)
            }
            Box(
                Modifier
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E2531))
                    .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    hourLabel(hour),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent.bright,
                )
            }
            StepperButton(Icons.Filled.Add, "زیاد کردن ساعت $label") {
                onChange((hour + 1) % 24)
            }
        }
    }
}

@Composable
private fun StepperButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF1E2531))
            .border(1.dp, CdmColors.CardBorder, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = CdmColors.TextPrimary, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun AccentCircle(palette: AccentPalette, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(palette.gradient)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) Color.White else CdmColors.CardBorder,
                    shape = CircleShape,
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "انتخاب‌شده",
                    tint = palette.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            palette.label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) CdmColors.TextPrimary else CdmColors.TextSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}


@Composable
private fun ProxyDialog(
    initial: AppSettings,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String) -> Unit,
) {
    val accent = LocalAccent.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(initial.proxyType) }
    var host by remember { mutableStateOf(initial.proxyHost) }
    var port by remember { mutableStateOf(if (initial.proxyPort > 0) initial.proxyPort.toString() else "") }
    var user by remember { mutableStateOf(initial.proxyUser) }
    var pass by remember { mutableStateOf(initial.proxyPass) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    @androidx.compose.runtime.Composable
    fun fieldColors() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent.primary,
        unfocusedBorderColor = CdmColors.CardBorder,
        focusedContainerColor = CdmColors.SurfaceRaised,
        unfocusedContainerColor = CdmColors.SurfaceRaised,
        focusedTextColor = CdmColors.TextPrimary,
        unfocusedTextColor = CdmColors.TextPrimary,
        cursorColor = accent.primary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CdmColors.Surface,
        title = { Text("پروکسی دانلود", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChipGroup(
                    label = "نوع پروکسی", hint = null,
                    options = listOf("none" to "خاموش", "http" to "HTTP", "socks5" to "SOCKS5"),
                    selected = type,
                ) { type = it }
                if (type != "none") {
                    Spacer(Modifier.height(10.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column {
                            OutlinedTextField(host, { host = it }, Modifier.fillMaxWidth(),
                                label = { Text("Host") }, singleLine = true,
                                shape = RoundedCornerShape(14.dp), colors = fieldColors())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(port, { port = it.filter { c -> c.isDigit() } },
                                Modifier.fillMaxWidth(), label = { Text("Port") }, singleLine = true,
                                shape = RoundedCornerShape(14.dp), colors = fieldColors())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(),
                                label = { Text("Username (اختیاری)") }, singleLine = true,
                                shape = RoundedCornerShape(14.dp), colors = fieldColors())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(),
                                label = { Text("Password (اختیاری)") }, singleLine = true,
                                shape = RoundedCornerShape(14.dp), colors = fieldColors())
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(if (testing) "در حال تست…" else "تست اتصال") {
                        if (!testing) {
                            testing = true; testResult = null
                            scope.launch {
                                val cfg = com.cdm.pro.engine.ProxyConfig(
                                    type, host.trim(), port.toIntOrNull() ?: 0, user.trim(), pass,
                                )
                                val r = com.cdm.pro.engine.ProxySupport.test(cfg)
                                testing = false
                                testResult = r.fold(
                                    onSuccess = { "اتصال برقرار شد • ${faNum(it)} میلی‌ثانیه" },
                                    onFailure = { "اتصال ناموفق: ${it.message ?: ""}" },
                                )
                            }
                        }
                    }
                    testResult?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = type == "none" || (host.isNotBlank() && (port.toIntOrNull() ?: 0) > 0),
                onClick = { onSave(type, host.trim(), port.toIntOrNull() ?: 0, user.trim(), pass) },
            ) { Text("ذخیره", color = accent.primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = CdmColors.TextSecondary)
            }
        },
    )
}
