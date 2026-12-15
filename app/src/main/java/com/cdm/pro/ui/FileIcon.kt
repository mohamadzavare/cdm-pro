package com.cdm.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.cdm.pro.data.Category
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent

fun fileIconFor(fileName: String, mimeType: String?): ImageVector {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mimeType?.startsWith("video/") == true || ext in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "ts") ->
            Icons.Filled.VideoFile
        mimeType?.startsWith("audio/") == true || ext in setOf("mp3", "aac", "flac", "ogg", "wav", "m4a") ->
            Icons.Filled.AudioFile
        mimeType?.startsWith("image/") == true || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp") ->
            Icons.Filled.Image
        ext in setOf("zip", "rar", "7z", "tar", "gz", "xz", "iso") -> Icons.Filled.FolderZip
        ext == "apk" -> Icons.Filled.Android
        ext == "pdf" -> Icons.Filled.PictureAsPdf
        mimeType?.startsWith("text/") == true || ext in setOf("txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "srt") ->
            Icons.Filled.Description
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}

fun categoryIcon(category: String): ImageVector = when (category) {
    Category.VIDEO -> Icons.Filled.VideoFile
    Category.MUSIC -> Icons.Filled.AudioFile
    Category.ARCHIVE -> Icons.Filled.FolderZip
    Category.DOCUMENT -> Icons.Filled.Description
    Category.IMAGE -> Icons.Filled.Image
    Category.APP -> Icons.Filled.Android
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

/** Silver-gradient file tile used on download cards. */
@Composable
fun FileTile(fileName: String, mimeType: String?, active: Boolean = false) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (active) accent.gradient
                else Brush.linearGradient(listOf(Color(0xFF232B39), Color(0xFF171C26)))
            )
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            fileIconFor(fileName, mimeType),
            contentDescription = null,
            tint = if (active) accent.onPrimary else accent.primary,
            modifier = Modifier.size(26.dp),
        )
    }
}
