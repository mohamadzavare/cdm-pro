package com.cdm.pro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.cdm.pro.data.DownloadEntity
import java.io.File

fun entityOpenUri(context: Context, entity: DownloadEntity): Uri? {
    entity.publicUri?.let { return Uri.parse(it) }
    val path = entity.finalPath ?: return null
    val file = File(path)
    if (!file.exists()) return null
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

fun entityMime(entity: DownloadEntity): String {
    entity.mimeType?.let { return it }
    val ext = entity.fileName.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
}

fun openFile(context: Context, entity: DownloadEntity) {
    val uri = entityOpenUri(context, entity)
    if (uri == null) {
        Toast.makeText(context, "فایل پیدا نشد", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, entityMime(entity))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, entity.fileName))
    }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای باز کردن این فایل نیست", Toast.LENGTH_SHORT).show()
    }
}

fun shareFile(context: Context, entity: DownloadEntity) {
    val uri = entityOpenUri(context, entity)
    if (uri == null) {
        Toast.makeText(context, "فایل پیدا نشد", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = entityMime(entity)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, entity.fileName)) }
}
