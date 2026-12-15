package com.cdm.pro.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.cdm.pro.App
import com.cdm.pro.data.AppSettings
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent
import java.net.URLDecoder
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONTokener

private const val BROWSER_HOME = "https://duckduckgo.com"

private data class DetectedFile(val url: String, val fileName: String)

/** JS that collects downloadable links (known extensions) plus media sources. */
private val COLLECT_LINKS_JS = """
(function(){
  var exts=['mp4','mkv','mp3','zip','rar','7z','pdf','apk','iso','tar','gz','docx','xlsx','pptx','epub','srt','jpg','png'];
  var out=[]; var seen={};
  function add(u){
    if(!u) return;
    try{
      var clean=u.split('#')[0].split('?')[0].toLowerCase();
      for(var i=0;i<exts.length;i++){
        if(clean.endsWith('.'+exts[i])){
          if(!seen[u]){ seen[u]=1; out.push(u); }
          break;
        }
      }
    }catch(e){}
  }
  var links=document.querySelectorAll('a[href]');
  for(var i=0;i<links.length;i++) add(links[i].href);
  var media=document.querySelectorAll('video[src],audio[src],source[src]');
  for(var j=0;j<media.length;j++) add(media[j].src);
  return JSON.stringify(out);
})()
""".trimIndent()

private fun fileNameFromDetectedUrl(url: String): String {
    val raw = url.substringBefore('?').substringBefore('#')
        .substringAfterLast('/', "")
    val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    return decoded.ifBlank { "file" }
}

private fun parseDetectedLinks(raw: String?): List<DetectedFile> {
    if (raw.isNullOrBlank() || raw == "null") return emptyList()
    return runCatching {
        // evaluateJavascript returns the JS string JSON-encoded (quoted/escaped).
        val inner = JSONTokener(raw).nextValue() as? String ?: return emptyList()
        val array = JSONArray(inner)
        val result = mutableListOf<DetectedFile>()
        for (i in 0 until array.length()) {
            val url = array.optString(i)
            if (url.startsWith("http://") || url.startsWith("https://")) {
                result.add(DetectedFile(url, fileNameFromDetectedUrl(url)))
            }
            if (result.size >= 60) break
        }
        result.distinctBy { it.url }
    }.getOrDefault(emptyList())
}

private fun normalizeAddress(input: String): String {
    val text = input.trim()
    if (text.isEmpty()) return BROWSER_HOME
    if (text.startsWith("http://") || text.startsWith("https://")) return text
    return if (!text.contains(' ') && text.contains('.')) {
        "https://$text"
    } else {
        "https://duckduckgo.com/?q=" + Uri.encode(text)
    }
}

@Composable
fun BrowserScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val appSettings by app.prefs.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current

    var address by remember { mutableStateOf(BROWSER_HOME) }
    var addressFocused by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf<List<DetectedFile>>(emptyList()) }
    var panelDismissed by remember { mutableStateOf(false) }
    var enqueuedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun enqueue(url: String, fileName: String?, goHome: Boolean) {
        scope.launch {
            val id = app.controller.addDownload(
                url = url,
                fileName = fileName,
                parts = appSettings.defaultParts,
                wifiOnly = appSettings.wifiOnly,
            )
            app.controller.requestStart(id)
            Toast.makeText(context, "دانلود به CDM اضافه شد", Toast.LENGTH_SHORT).show()
            if (goHome) {
                nav.navigate("home") {
                    popUpTo("home") { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = App.USER_AGENT

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (url != null && !addressFocused) address = url
                    detected = emptyList()
                    panelDismissed = false
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != null && !addressFocused) address = url
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    loadProgress = 100
                    view?.evaluateJavascript(COLLECT_LINKS_JS) { raw ->
                        detected = parseDetectedLinks(raw)
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    if (url != null && !addressFocused) address = url
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val url = request?.url ?: return false
                    val scheme = url.scheme?.lowercase()
                    if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data") {
                        return false
                    }
                    // External schemes (intent:, market:, tel:, ...) leave the WebView.
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url))
                    }
                    return true
                }
            }
            setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                enqueue(url, name, goHome = true)
            }
            loadUrl(BROWSER_HOME)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    BackHandler(enabled = canGoBack) {
        webView.goBack()
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp, bottom = 110.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "مرورگر",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            if (detected.isNotEmpty()) {
                SmallChip("فایل شناسایی‌شده: ${faNum(detected.size)}", filled = true)
            }
        }
        Spacer(Modifier.height(12.dp))

        // Address bar (LTR) with navigation buttons.
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrowserNavButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                desc = "برگشت",
                enabled = canGoBack,
            ) { webView.goBack() }
            Spacer(Modifier.width(6.dp))
            BrowserNavButton(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                desc = "جلو",
                enabled = canGoForward,
            ) { webView.goForward() }
            Spacer(Modifier.width(8.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { addressFocused = it.isFocused },
                    singleLine = true,
                    placeholder = { Text("https://…", color = CdmColors.TextSecondary) },
                    trailingIcon = {
                        IconButton(onClick = { webView.reload() }) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "بارگذاری دوباره",
                                tint = CdmColors.TextSecondary,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { webView.loadUrl(normalizeAddress(address)) }
                    ),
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
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(accent.gradient)
                    .clickable { webView.loadUrl(normalizeAddress(address)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "برو",
                    tint = accent.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (loadProgress in 1..99) {
            Spacer(Modifier.height(8.dp))
            ProgressBar(loadProgress / 100f)
        }
        Spacer(Modifier.height(10.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { webView },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(18.dp)),
            )

            if (detected.isNotEmpty() && !panelDismissed) {
                GlassCard(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "فایل‌های قابل دانلود این صفحه",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            SmallChip(faNum(detected.size))
                            IconButton(
                                onClick = { panelDismissed = true },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "بستن",
                                    tint = CdmColors.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 250.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(detected, key = { it.url }) { file ->
                                DetectedFileRow(
                                    file = file,
                                    added = file.url in enqueuedUrls,
                                ) {
                                    enqueuedUrls = enqueuedUrls + file.url
                                    enqueue(file.url, file.fileName, goHome = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF1E2531), Color(0xFF1E2531))))
            .border(1.dp, CdmColors.CardBorder, CircleShape)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = desc,
            tint = if (enabled) CdmColors.TextPrimary else CdmColors.TextSecondary.copy(alpha = 0.4f),
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun DetectedFileRow(file: DetectedFile, added: Boolean, onDownload: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF141922))
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileTile(file.fileName, null)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                file.url,
                color = CdmColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (added) Brush.linearGradient(listOf(Color(0xFF232B39), Color(0xFF232B39)))
                    else accent.gradient
                )
                .clickable(enabled = !added) { onDownload() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (added) Icons.Filled.Check else Icons.Filled.Download,
                    contentDescription = null,
                    tint = if (added) CdmColors.Success else accent.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    if (added) "اضافه شد" else "دانلود با CDM",
                    color = if (added) CdmColors.TextPrimary else accent.onPrimary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
