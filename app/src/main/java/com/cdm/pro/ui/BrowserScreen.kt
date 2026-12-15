package com.cdm.pro.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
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
import com.cdm.pro.ui.theme.Vazirmatn
import java.net.URLDecoder
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONTokener

private const val BROWSER_HOME = "https://duckduckgo.com"
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private data class DetectedFile(
    val url: String,
    val fileName: String,
    val label: String,
    val typeLabel: String,
)

/** JS that collects downloadable links (known extensions) plus media sources. */
private val COLLECT_LINKS_JS = """
(function(){
  var exts=['mp4','mkv','webm','mov','avi','mp3','m4a','wav','flac','ogg','zip','rar','7z','pdf','apk','iso','tar','gz','docx','xlsx','pptx','epub','srt','jpg','jpeg','png','m3u8','torrent','ts'];
  var out=[]; var seen={};
  function add(u,t){
    if(!u) return;
    try{
      var clean=u.split('#')[0].split('?')[0].toLowerCase();
      for(var i=0;i<exts.length;i++){
        if(clean.endsWith('.'+exts[i])){
          if(!seen[u]){ seen[u]=1; out.push({u:u,t:(t||'').trim().slice(0,80)}); }
          break;
        }
      }
    }catch(e){}
  }
  var links=document.querySelectorAll('a[href]');
  for(var i=0;i<links.length;i++){ var h=links[i].href; if(h && h.indexOf('magnet:')===0){ if(!seen[h]){seen[h]=1; out.push({u:h,t:(links[i].innerText||'').trim().slice(0,80)});} } else add(h, links[i].innerText||links[i].title||''); }
  var media=document.querySelectorAll('video,audio');
  for(var j=0;j<media.length;j++){ add(media[j].currentSrc,''); add(media[j].src,''); }
  var sources=document.querySelectorAll('source[src]');
  for(var k=0;k<sources.length;k++) add(sources[k].src,'');
  return JSON.stringify(out);
})()
""".trimIndent()

private fun fileNameFromDetectedUrl(url: String): String {
    val raw = url.substringBefore('?').substringBefore('#')
        .substringAfterLast('/', "")
    val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    return decoded.ifBlank { "file" }
}

private val QUALITY_REGEX = Regex("""(?i)\b(2160|1440|1080|720|576|480|360|240)p?\b""")

private fun qualityLabel(fileName: String, linkText: String): String {
    val match = QUALITY_REGEX.find(fileName) ?: QUALITY_REGEX.find(linkText)
    if (match != null) return match.groupValues[1] + "p"
    val ext = fileName.substringAfterLast('.', "").uppercase()
    return ext.ifBlank { "FILE" }
}

private fun typeLabel(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val kind = when (ext) {
        "mp4", "mkv", "webm", "mov", "avi", "m3u8", "ts" -> "ویدیو"
        "torrent" -> "تورنت"
        "mp3", "m4a", "wav", "flac", "ogg" -> "صدا"
        "zip", "rar", "7z", "tar", "gz", "iso" -> "فشرده"
        "pdf", "docx", "xlsx", "pptx", "epub", "srt" -> "سند"
        "jpg", "jpeg", "png" -> "عکس"
        "apk" -> "برنامه"
        else -> "فایل"
    }
    return if (ext.isBlank()) kind else "${ext.uppercase()} • $kind"
}

private fun parseDetectedLinks(raw: String?): List<DetectedFile> {
    if (raw.isNullOrBlank() || raw == "null") return emptyList()
    return runCatching {
        val inner = JSONTokener(raw).nextValue() as? String ?: return emptyList()
        val array = JSONArray(inner)
        val result = mutableListOf<DetectedFile>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("u")
            if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("magnet:")) {
                val name = if (url.startsWith("magnet:"))
                    com.cdm.pro.engine.TorrentParser.parseMagnet(url)?.displayName ?: "تورنت"
                else fileNameFromDetectedUrl(url)
                result.add(
                    DetectedFile(
                        url = url,
                        fileName = name,
                        label = if (url.startsWith("magnet:")) "MAGNET" else if (name.endsWith(".m3u8", true)) "HLS" else qualityLabel(name, obj.optString("t")),
                        typeLabel = if (url.startsWith("magnet:")) "مگنت • تورنت" else typeLabel(name),
                    )
                )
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
    var panelOpen by remember { mutableStateOf(false) }
    var barDismissed by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var enqueuedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    val blockedCount by com.cdm.pro.browser.AdBlock.blockedCount.collectAsState()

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

    fun scanPage(view: WebView?) {
        view?.evaluateJavascript(COLLECT_LINKS_JS) { raw ->
            detected = parseDetectedLinks(raw)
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
            settings.userAgentString = when (appSettings.userAgentMode) {
                "desktop" -> DESKTOP_UA
                "custom" -> appSettings.customUserAgent.ifBlank { App.USER_AGENT }
                else -> App.USER_AGENT
            }
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                    // Late-loading players inject media after progress hits high values.
                    if (newProgress >= 90) scanPage(view)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (url != null && !addressFocused) address = url
                    detected = emptyList()
                    panelOpen = false
                    barDismissed = false
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != null && !addressFocused) address = url
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    loadProgress = 100
                    scanPage(view)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    canGoBack = view?.canGoBack() == true
                    canGoForward = view?.canGoForward() == true
                    if (url != null && !addressFocused) address = url
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val url = request?.url?.toString() ?: return null
                    if (appSettings.adBlock && request.isForMainFrame != true &&
                        com.cdm.pro.browser.AdBlock.shouldBlock(url)
                    ) {
                        return WebResourceResponse(
                            "text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return null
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
                    if (scheme == "magnet") {
                        enqueue(url.toString(), null, goHome = false)
                        return true
                    }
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
            .padding(horizontal = 10.dp)
            .padding(top = 8.dp, bottom = 104.dp)
    ) {
        // Slim address bar (concept 3): back / forward / reload-stop,
        // LTR URL pill with lock, browser menu.
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1C1F24), Color(0xFF121418), Color(0xFF0B0C0F))
                    )
                )
                .border(1.dp, Color(0xFF2E3238), RoundedCornerShape(20.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrowserNavButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    desc = "برگشت",
                    enabled = canGoBack,
                ) { webView.goBack() }
                BrowserNavButton(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    desc = "جلو",
                    enabled = canGoForward,
                ) { webView.goForward() }
                BrowserNavButton(
                    icon = if (loadProgress in 1..99) Icons.Filled.Close else Icons.Filled.Refresh,
                    desc = if (loadProgress in 1..99) "توقف بارگذاری" else "بارگذاری دوباره",
                    enabled = true,
                ) {
                    if (loadProgress in 1..99) webView.stopLoading() else webView.reload()
                }
                Spacer(Modifier.width(2.dp))

                // URL pill (LTR).
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF23262C))
                            .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (address.startsWith("https://")) Icons.Filled.Lock else Icons.Filled.Search,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        BasicTextField(
                            value = address,
                            onValueChange = { address = it },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { addressFocused = it.isFocused },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = CdmColors.TextPrimary,
                                fontSize = 13.5.sp,
                                fontFamily = Vazirmatn,
                                fontWeight = FontWeight.Bold,
                            ),
                            cursorBrush = SolidColor(accent.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { webView.loadUrl(normalizeAddress(address)) }
                            ),
                            decorationBox = { inner ->
                                if (address.isEmpty()) {
                                    Text(
                                        "https://…",
                                        color = CdmColors.TextSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                }
                                inner()
                            },
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "ابزار مرورگر",
                            tint = CdmColors.TextPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("جستجوی دوباره فایل‌ها") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                barDismissed = false
                                panelOpen = true
                                scanPage(webView)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (appSettings.adBlock)
                                        "تبلیغ‌گیر: روشن (${faNum(blockedCount)} مسدود)"
                                    else "تبلیغ‌گیر: خاموش"
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                scope.launch { app.prefs.setAdBlock(!appSettings.adBlock) }
                                webView.reload()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "نوع مرورگر: " + when (appSettings.userAgentMode) {
                                        "desktop" -> "دسکتاپ"
                                        "custom" -> "سفارشی"
                                        else -> "موبایل"
                                    }
                                )
                            },
                            leadingIcon = { Icon(Icons.Filled.Devices, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                val next = when (appSettings.userAgentMode) {
                                    "mobile" -> "desktop"
                                    "desktop" -> "custom"
                                    else -> "mobile"
                                }
                                scope.launch { app.prefs.setUserAgentMode(next) }
                                webView.settings.userAgentString = when (next) {
                                    "desktop" -> DESKTOP_UA
                                    "custom" -> appSettings.customUserAgent.ifBlank { App.USER_AGENT }
                                    else -> App.USER_AGENT
                                }
                                webView.reload()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("اشتراک‌گذاری صفحه") },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, address)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(send, "اشتراک‌گذاری"))
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("کپی لینک صفحه") },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                val clipboard =
                                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("CDM Pro", address))
                                Toast.makeText(context, "لینک کپی شد", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }

        // Thin loading progress line under the address bar (space always
        // reserved so the page does not jump when loading starts/ends).
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (loadProgress in 1..99) {
                Box(
                    Modifier
                        .fillMaxWidth(loadProgress / 100f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.gradient)
                )
            }
        }

        // Slim "file found" notification bar (concept 3). Hidden entirely
        // when nothing is detected or after dismissing for this page, so
        // the web page keeps the maximum height.
        if (detected.isNotEmpty() && !barDismissed) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF202329), Color(0xFF14161A), Color(0xFF0B0C0F))
                        )
                    )
                    .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // File icon in a silver circle.
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent.gradient),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = accent.onPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "فایل پیدا شد",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                            Text(
                                "${faNum(detected.size)} فایل آماده دانلود است",
                                color = CdmColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        // Silver مشاهده / بستن pill: expands to the file list
                        // and collapses back to this slim bar.
                        Box(
                            Modifier
                                .shadow(6.dp, RoundedCornerShape(50))
                                .clip(RoundedCornerShape(50))
                                .background(accent.gradient)
                                .clickable { panelOpen = !panelOpen }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (panelOpen) "بستن" else "مشاهده",
                                    color = accent.onPrimary,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    if (panelOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = null,
                                    tint = accent.onPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                barDismissed = true
                                panelOpen = false
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "بستن اعلان فایل",
                                tint = CdmColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (panelOpen) {
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 264.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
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
        Spacer(Modifier.height(8.dp))

        // Web page fills all remaining height, minimal rounding/padding.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF2E3238), RoundedCornerShape(14.dp))
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )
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
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(
            icon,
            contentDescription = desc,
            tint = if (enabled) CdmColors.TextPrimary
            else CdmColors.TextSecondary.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DetectedFileRow(file: DetectedFile, added: Boolean, onDownload: () -> Unit) {
    val accent = LocalAccent.current
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Quality / type badge, like the 1080p chip in the concept.
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF23262C))
                    .border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    file.label,
                    color = CdmColors.TextPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1C1F24))
                        .border(1.dp, Color(0xFF2E3238), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        file.typeLabel,
                        color = CdmColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            // Silver gradient download button.
            Box(
                Modifier
                    .shadow(6.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (added) Brush.linearGradient(listOf(Color(0xFF23262C), Color(0xFF23262C)))
                        else accent.gradient
                    )
                    .clickable(enabled = !added) { onDownload() }
                    .padding(horizontal = 16.dp, vertical = 11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (added) Icons.Filled.Check else Icons.Filled.Download,
                        contentDescription = null,
                        tint = if (added) CdmColors.Success else accent.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (added) "اضافه شد" else "دانلود",
                        color = if (added) CdmColors.TextPrimary else accent.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.06f))
        )
    }
}
