package com.cdm.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.cdm.pro.App
import com.cdm.pro.data.Category
import com.cdm.pro.data.DownloadEntity
import com.cdm.pro.data.Status
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import kotlinx.coroutines.launch

private fun completedSize(e: DownloadEntity): Long =
    if (e.totalBytes > 0) e.totalBytes else e.downloadedBytes

@Composable
fun FilesScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current

    val all by app.db.downloads().observeAll().collectAsState(initial = emptyList())
    val completed = remember(all) {
        all.filter { it.statusEnum == Status.COMPLETED }
            .sortedByDescending { it.completedAt ?: it.createdAt }
    }

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<DownloadEntity?>(null) }
    var deleteWithFile by remember { mutableStateOf(true) }

    val counts = remember(completed) { completed.groupingBy { it.category }.eachCount() }
    val totalSize = remember(completed) { completed.sumOf { completedSize(it) } }
    val visible = remember(completed, selectedCategory, query) {
        completed.filter { e ->
            (selectedCategory == null || e.category == selectedCategory) &&
                (query.isBlank() || e.fileName.contains(query.trim(), ignoreCase = true))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("فایل‌ها", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${faNum(completed.size)} فایل دانلودشده • ${formatBytes(totalSize)}",
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SmallChip(formatBytesShort(totalSize), filled = true)
        }
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("جستجوی فایل…", color = CdmColors.TextSecondary) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = CdmColors.TextSecondary)
            },
            shape = RoundedCornerShape(16.dp),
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
        Spacer(Modifier.height(12.dp))

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                label = "همه (${faNum(completed.size)})",
                selected = selectedCategory == null,
            ) { selectedCategory = null }
            Category.all.forEach { key ->
                val count = counts[key] ?: 0
                if (count > 0 || selectedCategory == key) {
                    FilterChip(
                        label = "${Category.label(key)} (${faNum(count)})",
                        selected = selectedCategory == key,
                    ) { selectedCategory = key }
                }
            }
        }
        Spacer(Modifier.height(6.dp))

        if (completed.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.FolderOpen,
                title = "هنوز فایلی نداری",
                subtitle = "دانلودهای تمام‌شده اینجا نمایش داده می‌شوند",
            )
        } else if (visible.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "چیزی پیدا نشد",
                subtitle = "جستجو یا دسته‌بندی را تغییر بده",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp),
            ) {
                items(visible, key = { it.id }) { entity ->
                    CompletedFileCard(
                        entity = entity,
                        onOpen = { openFile(context, entity) },
                        onShare = { shareFile(context, entity) },
                        onDelete = {
                            deleteWithFile = true
                            deleteTarget = entity
                        },
                        onClick = { nav.navigate("details/${entity.id}") },
                    )
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = CdmColors.Surface,
            titleContentColor = CdmColors.TextPrimary,
            textContentColor = CdmColors.TextSecondary,
            title = { Text("حذف فایل", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column {
                    Text(
                        "«${target.fileName}» از لیست دانلودها حذف شود؟",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteWithFile = !deleteWithFile }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = deleteWithFile,
                            onCheckedChange = { deleteWithFile = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = accent.primary,
                                checkmarkColor = accent.onPrimary,
                                uncheckedColor = CdmColors.TextSecondary,
                            ),
                        )
                        Text(
                            "فایل از حافظهٔ گوشی هم حذف شود",
                            color = CdmColors.TextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val withFile = deleteWithFile
                    deleteTarget = null
                    scope.launch { app.controller.delete(target.id, withFile) }
                }) {
                    Text("حذف", color = CdmColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("انصراف", color = CdmColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun CompletedFileCard(
    entity: DownloadEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileTile(entity.fileName, entity.mimeType)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entity.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    val whenText = entity.completedAt?.let { ts ->
                        if (isToday(ts)) "امروز ${formatClock(ts)}" else formatDateTime(ts)
                    } ?: "—"
                    Text(
                        "${formatBytes(completedSize(entity))} • $whenText",
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SmallChip(Category.label(entity.category))
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = CdmColors.CardBorder.copy(alpha = 0.6f))
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FileActionButton(
                    Icons.AutoMirrored.Filled.OpenInNew, "باز کردن",
                    CdmColors.TextPrimary, onOpen, Modifier.weight(1f),
                )
                FileActionButton(
                    Icons.Filled.Share, "اشتراک‌گذاری",
                    CdmColors.TextPrimary, onShare, Modifier.weight(1f),
                )
                FileActionButton(
                    Icons.Filled.Delete, "حذف",
                    CdmColors.Danger, onDelete, Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FileActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF1E2531))
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = tint,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
