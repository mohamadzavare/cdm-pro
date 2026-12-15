package com.cdm.pro.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.VideoView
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.viewinterop.AndroidView
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import kotlinx.coroutines.delay
import java.io.File

/**
 * پخش‌کنندهٔ ویدیوی داخلی CDM Pro روی [VideoView] (بدون وابستگی اضافه).
 *
 * [filePath] می‌تواند مسیر فایل معمولی، نشانی `file://`، نشانی
 * `content://` یا حتی `http(s)://` باشد. دکمهٔ تصویر در تصویر (PiP)
 * روی اندروید ۸ به بالا کار می‌کند؛ برای فعال‌شدنش اکتیویتی باید در
 * مانیفست `android:supportsPictureInPicture="true"` داشته باشد.
 */
@Composable
fun PlayerScreen(filePath: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    val activity = remember(context) { context.findActivity() }

    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var scrubMs by remember { mutableStateOf<Int?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val videoView = remember(filePath) {
        VideoView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setOnPreparedListener { player ->
                durationMs = duration.coerceAtLeast(0)
                player.setOnInfoListener { _, _, _ -> false }
                start()
                isPlaying = true
            }
            setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
                controlsVisible = true
            }
            setOnErrorListener { _, _, _ ->
                isPlaying = false
                errorText = "پخش این ویدیو ممکن نیست؛ قالب فایل پشتیبانی نمی‌شود."
                controlsVisible = true
                true
            }
            setVideoURI(uriOf(filePath))
        }
    }

    // صفحه هنگام پخش روشن بماند و با خروج از صفحه به حالت عادی برگردد.
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            videoView.stopPlayback()
        }
    }

    // به‌روزرسانی موقعیت پخش برای نوار جابه‌جایی.
    LaunchedEffect(isPlaying, scrubMs) {
        while (isPlaying && scrubMs == null) {
            positionMs = videoView.currentPosition.coerceAtLeast(0)
            if (durationMs <= 0) durationMs = videoView.duration.coerceAtLeast(0)
            delay(400)
        }
    }

    fun togglePlay() {
        if (videoView.isPlaying) {
            videoView.pause()
            isPlaying = false
        } else {
            if (durationMs > 0 && positionMs >= durationMs - 500) videoView.seekTo(0)
            videoView.start()
            isPlaying = true
        }
        controlsVisible = true
    }

    fun seekBy(deltaMs: Int) {
        val target = (videoView.currentPosition + deltaMs)
            .coerceIn(0, durationMs.coerceAtLeast(0))
        videoView.seekTo(target)
        positionMs = target
        controlsVisible = true
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { videoView }, modifier = Modifier.fillMaxSize())

        // ضربه روی ویدیو: نمایش/پنهان‌کردن کنترل‌ها
        Box(
            Modifier.fillMaxSize().clickable { controlsVisible = !controlsVisible }
        )

        if (errorText != null) {
            Column(
                Modifier.align(Alignment.Center).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "خطا در پخش ویدیو",
                    color = CdmColors.TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    errorText.orEmpty(),
                    color = CdmColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(18.dp))
                SecondaryButton("بازگشت", Modifier.width(180.dp)) { onBack() }
            }
        }

        if (controlsVisible && errorText == null) {
            // نوار بالا: بازگشت، عنوان، تصویر در تصویر
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", onBack)
                Spacer(Modifier.width(12.dp))
                Text(
                    title,
                    color = CdmColors.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                CircleIconButton(Icons.Filled.PictureInPictureAlt, "تصویر در تصویر", {
                    activity?.let { enterPip(it) }
                })
            }

            // کنترل مرکزی: ۱۰ ثانیه عقب، پخش/توقف، ۱۰ ثانیه جلو
            Row(
                Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                PlayerRoundButton(Icons.Filled.Replay10, "۱۰ ثانیه عقب", 56) { seekBy(-10_000) }
                Box(
                    Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(accent.gradient)
                        .clickable { togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "توقف" else "پخش",
                        tint = accent.onPrimary,
                        modifier = Modifier.size(40.dp),
                    )
                }
                PlayerRoundButton(Icons.Filled.Forward10, "۱۰ ثانیه جلو", 56) { seekBy(10_000) }
            }

            // نوار پایین: زمان سپری‌شده، جابه‌جایی، مدت کل
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                val shownMs = scrubMs ?: positionMs
                Slider(
                    value = if (durationMs > 0) shownMs.toFloat() / durationMs else 0f,
                    onValueChange = { fraction ->
                        if (durationMs > 0) scrubMs = (fraction * durationMs).toInt()
                    },
                    onValueChangeFinished = {
                        scrubMs?.let { target ->
                            videoView.seekTo(target)
                            positionMs = target
                        }
                        scrubMs = null
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = accent.bright,
                        activeTrackColor = accent.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                    ),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        formatPlayerTime(shownMs),
                        color = CdmColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatPlayerTime(durationMs),
                        color = CdmColors.TextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

/**
 * ورود به حالت تصویر در تصویر (PiP) با نسبت تصویر ۱۶:۹.
 * روی اندروید کمتر از ۸ یا وقتی دستگاه پشتیبانی نکند، بی‌صدا نادیده گرفته می‌شود.
 */
fun enterPip(activity: Activity) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    try {
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        activity.enterPictureInPictureMode(params)
    } catch (_: Exception) {
        // برخی دستگاه‌ها PiP را برای این اکتیویتی اجازه نمی‌دهند.
    }
}

private fun uriOf(filePath: String): Uri = when {
    filePath.startsWith("content://") || filePath.startsWith("file://") ||
        filePath.startsWith("http://") || filePath.startsWith("https://") ->
        Uri.parse(filePath)
    else -> Uri.fromFile(File(filePath))
}

/** میلی‌ثانیه به «۰۱:۲۳» یا «۱:۰۱:۲۳» با رقم فارسی. */
private fun formatPlayerTime(ms: Int): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    val mm = m.toString().padStart(2, '0')
    val ss = s.toString().padStart(2, '0')
    return faNum(if (h > 0) "$h:$mm:$ss" else "$mm:$ss")
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
