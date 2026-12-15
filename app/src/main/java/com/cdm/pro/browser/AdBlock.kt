package com.cdm.pro.browser

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URI

/**
 * سبک‌ترین مسدودکنندهٔ تبلیغات و ردیاب برای مرورگر داخلی CDM Pro.
 *
 * فهرست دامنه‌ها دستی و فشرده است (حدود ۳۰۰ دامنهٔ شناخته‌شدهٔ تبلیغاتی،
 * ردیاب و پاپ‌آپ) و با تطبیق پسوندی میزبان کار می‌کند؛ یعنی اگر
 * `doubleclick.net` در فهرست باشد، `googleads.g.doubleclick.net` هم
 * مسدود می‌شود. علاوه بر دامنه، چند الگوی مسیر شناخته‌شده
 * (مثل `/ads/` و `popunder`) هم بررسی می‌شود.
 *
 * نکته: این کلاس عمداً سند اصلی صفحه را از زیرمنابع تشخیص نمی‌دهد؛
 * فراخواننده (WebViewClient) باید فقط برای زیرمنابع از [shouldBlock]
 * استفاده کند و ناوبری اصلی کاربر را مسدود نکند.
 */
object AdBlock {

    private val _blockedCount = MutableStateFlow(0)

    /** تعداد درخواست‌های مسدودشده از آخرین [resetCount]. */
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    fun resetCount() {
        _blockedCount.value = 0
    }

    /** تعداد دامنه‌های فهرست (برای نمایش در تنظیمات مرورگر). */
    val domainCount: Int get() = BLOCKED_DOMAINS.size

    /**
     * اگر نشانی متعلق به شبکهٔ تبلیغاتی/ردیاب/پاپ‌آپ باشد `true`
     * برمی‌گرداند و شمارنده را یک واحد زیاد می‌کند.
     */
    fun shouldBlock(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        // منابع داخلی و داده‌ای هرگز تبلیغ نیستند.
        if (lower.startsWith("data:") || lower.startsWith("blob:") ||
            lower.startsWith("about:") || lower.startsWith("javascript:")
        ) {
            return false
        }
        val host = hostOf(lower)
        val blocked = (host != null && isBlockedHost(host)) ||
            PATH_PATTERNS.any { lower.contains(it) } ||
            isFacebookPixel(lower, host)
        if (blocked) _blockedCount.update { it + 1 }
        return blocked
    }

    /**
     * آیا این نشانی به احتمال زیاد یک پاپ‌آپ/پاپ‌آندر تبلیغاتی است؟
     * برای تصمیم‌گیری در `onCreateWindow` مرورگر استفاده می‌شود و
     * شمارندهٔ مسدودشده‌ها را تغییر نمی‌دهد.
     */
    fun isPopupUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        val host = hostOf(lower)
        if (host != null && POPUP_DOMAINS.any { host == it || host.endsWith(".$it") }) return true
        return POPUP_PATTERNS.any { lower.contains(it) }
    }

    private fun hostOf(lowerUrl: String): String? {
        val host = try {
            URI(lowerUrl).host
        } catch (_: Exception) {
            null
        } ?: return null
        return host.removePrefix("www.").trimEnd('.')
    }

    /** تطبیق پسوندی: خود میزبان و همهٔ دامنه‌های والدش بررسی می‌شوند. */
    private fun isBlockedHost(host: String): Boolean {
        var candidate = host
        while (true) {
            if (candidate in BLOCKED_DOMAINS) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
            if (!candidate.contains('.')) return candidate in BLOCKED_DOMAINS
        }
    }

    /** پیکسل فیسبوک روی دامنهٔ اصلی فیسبوک است، پس با مسیر تشخیص داده می‌شود. */
    private fun isFacebookPixel(lowerUrl: String, host: String?): Boolean =
        host != null && (host == "facebook.com" || host.endsWith(".facebook.com")) &&
            (lowerUrl.contains("/tr?") || lowerUrl.contains("/tr/") || lowerUrl.endsWith("/tr"))

    /** الگوهای مسیر/کوئری که تقریباً همیشه تبلیغ‌اند. */
    private val PATH_PATTERNS = listOf(
        "/ads/", "/adserver", "/ad-server", "/adsense", "/adservice",
        "/pagead/", "/bannerads", "/popunder", "/pop-under", "/popupads",
        "/clickunder", "/adclick", "/ad_click", "/show_ads", "/showads",
        "doubleclick.net/", "googlesyndication.com/", "googleadservices.com/",
        "/gpt.js", "/adsbygoogle", "ad_status=", "adsbygoogle.js",
    )

    private val POPUP_PATTERNS = listOf(
        "popunder", "pop-under", "clickunder", "click-under",
        "/popup/", "popupads", "popads", "popcash", "popcash.net",
        "onclickads", "onclck", "popmyads", "pop-ads",
    )

    /** شبکه‌های پاپ‌آپ/پاپ‌آندر شناخته‌شده (زیرمجموعهٔ فهرست اصلی). */
    private val POPUP_DOMAINS = setOf(
        "popads.net", "popcash.net", "propellerads.com", "propeller-tracking.com",
        "exoclick.com", "juicyads.com", "adsterra.com", "hilltopads.com",
        "clickadu.com", "onclickads.net", "popmyads.com", "ad-maven.com",
        "admaven.com", "evadav.com", "push.house", "richpush.co",
        "galaksion.com", "adcash.com", "bidvertiser.com", "trafficjunky.net",
        "trafficfactory.biz", "ero-advertising.com", "plugrush.com",
        "crakrevenue.com", "lospollos.com", "adspyglass.com",
    )

    /**
     * فهرست فشردهٔ دامنه‌های تبلیغاتی و ردیاب. فقط دامنهٔ ریشه لازم است؛
     * همهٔ زیر دامنه‌ها با تطبیق پسوندی پوشش داده می‌شوند.
     */
    private val BLOCKED_DOMAINS: Set<String> = setOf(
        // Google Ads / DoubleClick
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "googleadsserving.cn", "adservice.google.com", "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com", "partner.googleadservices.com",
        "afs.googlesyndication.com", "securepubads.g.doubleclick.net",
        "ad.doubleclick.net", "stats.g.doubleclick.net", "cm.g.doubleclick.net",
        "google-analytics.com", "googletagmanager.com", "googletagservices.com",
        "googleoptimize.com", "app-measurement.com", "firebase-settings.crashlytics.com",
        // شبکه‌های تبلیغاتی بزرگ
        "amazon-adsystem.com", "adsystem.amazon.com", "aax.amazon-adsystem.com",
        "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
        "mgid.com", "revcontent.com", "content.ad", "zergnet.com",
        "adnxs.com", "appnexus.com", "rubiconproject.com", "pubmatic.com",
        "openx.net", "casalemedia.com", "indexww.com", "smartadserver.com",
        "adform.net", "adform.com", "sizmek.com", "flashtalking.com",
        "serving-sys.com", "adtechus.com", "adtech.de", "atdmt.com",
        "advertising.com", "adsrvr.org", "thetradedesk.com", "bidswitch.net",
        "contextweb.com", "pulsepoint.com", "33across.com", "sharethrough.com",
        "triplelift.com", "gumgum.com", "teads.tv", "teads.com",
        "spotxchange.com", "spotx.tv", "springserve.com", "freewheel.tv",
        "innovid.com", "vidoomy.com", "connatix.com",
        "primis.tech", "vidazoo.com", "smaato.net", "inmobi.com",
        "mopub.com", "applovin.com", "unityads.unity3d.com", "chartboost.com",
        "vungle.com", "ironsrc.com", "supersonicads.com", "tapjoy.com",
        "fyber.com", "digitalturbine.com", "startappservice.com", "startapp.com",
        "adcolony.com", "flurry.com", "millennialmedia.com", "leadbolt.com",
        "airpush.com", "senddroid.com", "waps.cn", "adwo.com",
        // پاپ‌آپ و تبلیغات مزاحم دانلودی
        "popads.net", "popcash.net", "propellerads.com", "propeller-tracking.com",
        "exoclick.com", "juicyads.com", "adsterra.com", "hilltopads.com",
        "clickadu.com", "onclickads.net", "popmyads.com", "ad-maven.com",
        "admaven.com", "evadav.com", "push.house", "richpush.co",
        "galaksion.com", "adcash.com", "bidvertiser.com", "trafficjunky.net",
        "trafficfactory.biz", "ero-advertising.com", "plugrush.com",
        "crakrevenue.com", "lospollos.com", "adspyglass.com", "trafficstars.com",
        "exosrv.com", "syndication.exosrv.com", "adnium.com", "clickaine.com",
        "adcenter.com", "adengage.com", "adskeeper.com", "adskeeper.co.uk",
        "adnow.com", "adsterra.ru", "monetag.com", "monetag.ru",
        "notix.io", "pushwoosh.com", "onesignal.com", "pushengage.com",
        "subscribers.com", "pushcrew.com", "gravitec.net", "sendpulse.com",
        "adpushup.com", "setupad.com", "ezoic.net", "ezoic.com",
        "mediavine.com", "adthrive.com", "monumetric.com", "nitropay.com",
        "snigelweb.com", "freestar.com", "playwire.com", "venatus.com",
        "assertiveyield.com", "yieldmo.com", "a-mo.net", "adblade.com",
        "adreactor.com", "adsco.re", "adgebra.com", "colombiaonline.com",
        "vcommission.com", "affinity.com", "silverpush.co", "xapads.com",
        "brightcom.com", "komoona.com", "strossle.com", "plista.com",
        "ligatus.com", "dianomi.com", "zemanta.com", "nativo.com",
        "sharethrough.com", "kargo.com", "undertone.com", "gourmetads.com",
        // ردیاب و آنالیتیکس
        "connect.facebook.net", "facebook.net", "analytics.facebook.com",
        "ads.facebook.com", "an.facebook.com",
        "analytics.twitter.com", "ads-twitter.com",
        "bat.bing.com", "ads.microsoft.com", "clarity.ms",
        "hotjar.com", "static.hotjar.com", "fullstory.com", "logrocket.com",
        "logrocket.io", "mouseflow.com", "crazyegg.com", "inspectlet.com",
        "smartlook.com", "sessioncam.com", "luckyorange.com", "contentsquare.net",
        "quantummetric.com", "glassbox.com", "decibel.com", "medallia.com",
        "mixpanel.com", "amplitude.com", "segment.com", "segment.io",
        "cdn.segment.com", "api.segment.io", "heapanalytics.com", "heap.io",
        "kissmetrics.com", "chartbeat.com", "chartbeat.net", "parsely.com",
        "scorecardresearch.com", "quantserve.com", "quantcount.com",
        "comscore.com", "imrworldwide.com", "nielsen.com", "sensic.net",
        "branch.io", "app.link", "adjust.com", "appsflyer.com",
        "kochava.com", "singular.net", "tenjin.io", "tune.com",
        "mathtag.com", "bluekai.com", "demdex.net", "everesttech.net",
        "krxd.net", "agkn.com", "adsymptotic.com", "rlcdn.com",
        "tapad.com", "crwdcntrl.net", "lotame.com", "exelator.com",
        "eyeota.net", "addthis.com", "addthisedge.com", "sharethis.com",
        "disqusads.com", "viglink.com", "skimresources.com", "sovrn.com",
        "lijit.com", "moatads.com", "doubleverify.com", "ias.com",
        "integralads.com", "adsafeprotected.com", "confiant.com",
        "whiteops.com", "humansecurity.com", "perimeterx.net", "px-cloud.net",
        "fingerprintjs.com", "fpjs.io", "sentry.io", "bugsnag.com",
        "newrelic.com", "nr-data.net", "datadoghq.com", "loggly.com",
        "rollbar.com", "trackjs.com", "errorception.com", "raygun.io",
        "optimizely.com", "abtasty.com", "vwo.com", "visualwebsiteoptimizer.com",
        "hs-scripts.com", "hs-analytics.net", "intercom.io", "drift.com",
        "crisp.chat", "tawk.to", "livechatinc.com", "list-manage.com",
        "klaviyo.com", "attentive.com", "yotpo.com",
        // تبلیغات بومی و کلیکی منطقه‌ای/عمومی
        "yandex.ru", "mc.yandex.ru", "yandexadexchange.net", "adfox.ru",
        "adriver.ru", "begun.ru", "sape.ru", "linkslot.ru",
        "admitad.com", "admitad.ru", "cityads.com", "actionpay.ru",
        "mixmarket.biz", "bodyclick.net", "kavanga.ru", "soloway.ru",
        "c8.net.ua", "advertur.ru", "pay-click.ru", "teaser.click",
        "kadam.net", "recreativ.ru", "relap.io", "smi2.ru",
        "24smi.org", "mediametrics.ru", "rambler.ru", "top.mail.ru",
        "counter.yadro.ru", "tns-counter.ru", "gemius.pl", "gemius.com",
        "hit.gemius.pl", "adformdsp.net", "emxdgt.com", "bidr.io",
        "beeswax.com", "iponweb.net", "mediabong.com", "stickyadstv.com",
        "loopme.com", "ogury.com", "teemo.co", "scibids.com",
        "weborama.com", "widespace.com", "adotmob.com", "s4m.io",
        "adzine.com", "adup-tech.com", "plista.com", "outbrainimg.com",
        "taboolasyndication.com", "trc.taboola.com", "images.taboola.com",
        "widgets.outbrain.com", "odb.outbrain.com", "amplify.outbrain.com",
        // متفرقهٔ شناخته‌شده
        "adskeeper.com", "adspyglass.com", "clicksor.com", "clicksor.net",
        "adbrite.com", "kontera.com", "vibrantmedia.com", "intellitxt.com",
        "infolinks.com", "skimlinks.com", "tradedoubler.com", "awin1.com",
        "linksynergy.com", "shareasale.com", "impactradius-event.com",
        "hasoffers.com", "voluumtrk.com", "redtrack.io", "bemob.com",
        "optinmonster.com", "sumo.com", "hellobar.com", "privy.com",
        "justuno.com", "wisepops.com", "poptin.com", "popupsmart.com",
    )
}
