package com.cdm.pro.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.cdm.pro.App
import com.cdm.pro.data.AppSettings
import com.cdm.pro.engine.UpdateChecker
import com.cdm.pro.engine.UpdateInfo
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.io.File
import kotlinx.coroutines.launch

/** Settings card: GitHub update check (repo, auto-check, manual check). */
@Composable
fun UpdateSettingsCard(app: App, settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var repoDialog by remember { mutableStateOf(false) }
    var repoDraft by remember { mutableStateOf("") }

    GlassCard(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = LocalAccent.current.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("به‌روزرسانی برنامه", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "نسخهٔ فعلی ${faNum(UpdateChecker.currentVersion)} • از ریلیزهای گیت‌هاب",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ریپوی گیت‌هاب", style = MaterialTheme.typography.bodyMedium)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            settings.updateRepo,
                            color = CdmColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                TextButton(onClick = { repoDraft = settings.updateRepo; repoDialog = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ویرایش", color = LocalAccent.current.primary)
                }
            }
            HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.55f))
            ToggleRow(
                title = "بررسی خودکار به‌روزرسانی",
                desc = "هنگام باز شدن برنامه، نسخهٔ جدید بررسی شود",
                checked = settings.autoUpdateCheck,
                icon = Icons.Filled.SystemUpdate,
            ) { v -> scope.launch { app.prefs.setAutoUpdateCheck(v) } }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (checking) "در حال بررسی…" else "بررسی به‌روزرسانی", enabled = !checking) {
                checking = true
                status = null
                scope.launch {
                    runCatching { UpdateChecker.check(app.httpClient, settings.updateRepo) }
                        .onSuccess { info ->
                            checking = false
                            if (info.isNewer) {
                                update = info
                                status = "نسخهٔ جدید ${faNum(info.latestVersion)} آماده است"
                            } else {
                                status = "برنامه به‌روز است (نسخهٔ ${faNum(info.currentVersion)})"
                            }
                        }
                        .onFailure { e ->
                            checking = false
                            status = e.message ?: "بررسی به‌روزرسانی ناموفق بود"
                        }
                }
            }
            status?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    update?.let { info ->
        UpdateDialog(app = app, info = info, onDismiss = { update = null })
    }

    if (repoDialog) {
        AlertDialog(
            onDismissRequest = { repoDialog = false },
            containerColor = CdmColors.Surface,
            title = { Text("ریپوی گیت‌هاب", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text(
                        "نام ریپو به شکل owner/name",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = repoDraft,
                            onValueChange = { repoDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = {
                                Text("mohamadzavare/cdm-pro", color = CdmColors.TextSecondary)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LocalAccent.current.primary,
                                unfocusedBorderColor = CdmColors.CardBorder,
                                focusedContainerColor = CdmColors.SurfaceRaised,
                                unfocusedContainerColor = CdmColors.SurfaceRaised,
                                focusedTextColor = CdmColors.TextPrimary,
                                unfocusedTextColor = CdmColors.TextPrimary,
                                cursorColor = LocalAccent.current.primary,
                            ),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = repoDraft.isNotBlank(),
                    onClick = {
                        repoDialog = false
                        scope.launch { app.prefs.setUpdateRepo(repoDraft.trim().trim('/')) }
                    },
                ) {
                    Text("ذخیره", color = LocalAccent.current.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { repoDialog = false }) {
                    Text("انصراف", color = CdmColors.TextSecondary)
                }
            },
        )
    }
}

/** Dialog with release notes, download progress and install action. */
@Composable
fun UpdateDialog(app: App, info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        containerColor = CdmColors.Surface,
        title = {
            Text(
                "نسخهٔ جدید ${faNum(info.latestVersion)} آماده است",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column {
                Text(
                    "نسخهٔ فعلی تو ${faNum(info.currentVersion)} است. " +
                        "به‌روزرسانی روی همین برنامه نصب می‌شود و دانلودهایت می‌مانند.",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (info.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("تغییرات این نسخه", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
                if (info.apkUrl == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "در این ریلیز فایل APK پیدا نشد؛ از صفحهٔ ریلیز گیت‌هاب دانلودش کن.",
                        color = CdmColors.Warning,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = LocalAccent.current.primary,
                        trackColor = CdmColors.CardBorder,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "در حال دانلود به‌روزرسانی… ${faNum((progress * 100).toInt())}٪",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = CdmColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
                if (downloadedFile != null && !UpdateChecker.canInstall(context)) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "برای نصب، در تنظیمات اندروید اجازهٔ نصب برنامه از CDM Pro را روشن کن، " +
                            "بعد دوباره «نصب به‌روزرسانی» را بزن.",
                        color = CdmColors.Warning,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            when {
                downloadedFile != null -> TextButton(onClick = {
                    if (UpdateChecker.canInstall(context)) {
                        runCatching { UpdateChecker.installApk(context, downloadedFile!!) }
                            .onFailure {
                                error = "باز کردن نصاب ناموفق بود: ${it.message ?: ""}"
                            }
                    } else {
                        UpdateChecker.openInstallPermissionSettings(context)
                        Toast.makeText(
                            context,
                            "اجازهٔ نصب را روشن کن و برگرد",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }) {
                    Text(
                        "نصب به‌روزرسانی",
                        color = LocalAccent.current.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                info.apkUrl != null -> TextButton(
                    enabled = !downloading,
                    onClick = {
                        downloading = true
                        error = null
                        progress = 0f
                        scope.launch {
                            runCatching {
                                UpdateChecker.downloadApk(
                                    context = context,
                                    client = app.httpClient,
                                    url = info.apkUrl,
                                    fileName = info.apkName ?: "CDM-Pro-${info.latestVersion}.apk",
                                ) { p -> progress = p }
                            }.onSuccess { file ->
                                downloading = false
                                downloadedFile = file
                            }.onFailure { e ->
                                downloading = false
                                error = e.message ?: "دانلود به‌روزرسانی ناموفق بود"
                            }
                        }
                    },
                ) {
                    Text(
                        if (downloading) "در حال دانلود…" else "دانلود به‌روزرسانی",
                        color = LocalAccent.current.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !downloading, onClick = onDismiss) {
                Text("بعداً", color = CdmColors.TextSecondary)
            }
        },
    )
}
