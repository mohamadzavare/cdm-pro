package com.cdm.pro.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cdm.pro.BuildConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Result of a GitHub Releases update check. */
data class UpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val isNewer: Boolean,
    val releaseNotes: String,
    val apkUrl: String?,
    val apkName: String?,
    val releaseUrl: String?,
)

object UpdateChecker {

    /** Current installed versionName, e.g. "3.1". */
    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** Compare dotted versions: returns >0 if [a] is newer than [b]. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split('.').map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pa = parts(a); val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /**
     * Query https://api.github.com/repos/{repo}/releases/latest
     * Throws with a Persian message on network / no-release errors.
     */
    suspend fun check(client: OkHttpClient, repo: String): UpdateInfo =
        withContext(Dispatchers.IO) {
            val clean = repo.trim().trim('/').removePrefix("https://github.com/")
            require(clean.count { it == '/' } == 1 && clean.all { it.isLetterOrDigit() || it in "/-._" }) {
                "نام ریپو درست نیست؛ مثل mohamadzavare/cdm-pro"
            }
            val req = Request.Builder()
                .url("https://api.github.com/repos/$clean/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CDM-Pro/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    404 -> throw Exception("هنوز هیچ ریلیزی در این ریپو منتشر نشده است")
                    403 -> throw Exception("گیت‌هاب موقتاً درخواست را محدود کرد؛ کمی بعد دوباره تلاش کن")
                    !in 200..299 -> throw Exception("خطای گیت‌هاب (${resp.code})")
                }
                val body = resp.body?.string() ?: throw Exception("پاسخ خالی از گیت‌هاب")
                val json = JSONObject(body)
                val tag = json.optString("tag_name").ifBlank { json.optString("name") }
                val latest = tag.trim().removePrefix("v").removePrefix("V")
                if (latest.isBlank()) throw Exception("نسخهٔ ریلیز مشخص نیست")
                var apkUrl: String? = null
                var apkName: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.optJSONObject(i) ?: continue
                        val name = a.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url").ifBlank { null }
                            apkName = name
                            break
                        }
                    }
                }
                UpdateInfo(
                    latestVersion = latest,
                    currentVersion = currentVersion,
                    isNewer = compareVersions(latest, currentVersion) > 0,
                    releaseNotes = json.optString("body").trim(),
                    apkUrl = apkUrl,
                    apkName = apkName,
                    releaseUrl = json.optString("html_url").ifBlank { null },
                )
            }
        }

    /** Download the update APK into cache/updates with progress 0f..1f. */
    suspend fun downloadApk(
        context: Context,
        client: OkHttpClient,
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, fileName.ifBlank { "CDM-Pro-update.apk" })
        val req = Request.Builder().url(url)
            .header("User-Agent", "CDM-Pro/${BuildConfig.VERSION_NAME}")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Exception("دانلود به‌روزرسانی ناموفق بود (${resp.code})")
            val body = resp.body ?: throw Exception("فایل به‌روزرسانی خالی است")
            val total = body.contentLength()
            body.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        onProgress(1f)
        out
    }

    /** True when Android allows this app to install packages. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Open the system screen where the user allows installs from CDM Pro. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Launch the system installer for a downloaded update APK. */
    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.files", file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
