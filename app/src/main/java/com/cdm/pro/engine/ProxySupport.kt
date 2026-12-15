package com.cdm.pro.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * تنظیمات پروکسی دانلود.
 *
 * [type] یکی از `none` (بدون پروکسی)، `http` یا `socks5` است.
 * نام کاربری و رمز فقط برای پروکسی HTTP به صورت per-client اعمال
 * می‌شوند؛ احراز هویت SOCKS5 در جاوا فقط به صورت سراسری
 * (`Authenticator.setDefault`) ممکن است و عمداً دست‌کاری نمی‌شود.
 */
data class ProxyConfig(
    val type: String = "none",
    val host: String = "",
    val port: Int = 0,
    val username: String = "",
    val password: String = "",
) {
    /** آیا پروکسی واقعاً قابل استفاده است؟ */
    val enabled: Boolean
        get() = type.lowercase() in setOf("http", "socks5", "socks") &&
            host.isNotBlank() && port in 1..65535
}

/** اعمال [ProxyConfig] روی OkHttp و تست زندهٔ اتصال از طریق پروکسی. */
object ProxySupport {

    private const val TEST_URL = "https://www.google.com/generate_204"
    private const val TIMEOUT_SECONDS = 8L

    /**
     * پروکسی را روی [builder] اعمال می‌کند و همان builder را برمی‌گرداند
     * تا زنجیره‌ای قابل استفاده باشد. وقتی پروکسی غیرفعال است، builder
     * دست‌نخورده برمی‌گردد (رفتار پیش‌فرض OkHttp/سیستم حفظ می‌شود).
     */
    fun apply(builder: OkHttpClient.Builder, cfg: ProxyConfig): OkHttpClient.Builder {
        if (!cfg.enabled) return builder
        val address = InetSocketAddress(cfg.host.trim(), cfg.port)
        return when (cfg.type.lowercase()) {
            "http" -> {
                builder.proxy(Proxy(Proxy.Type.HTTP, address))
                if (cfg.username.isNotBlank()) {
                    val credential = Credentials.basic(cfg.username, cfg.password)
                    builder.proxyAuthenticator { _, response ->
                        // اگر پروکسی دوباره احراز هویت خواست، حلقه نساز.
                        if (response.request.header("Proxy-Authorization") != null) {
                            null
                        } else {
                            response.request.newBuilder()
                                .header("Proxy-Authorization", credential)
                                .build()
                        }
                    }
                }
                builder
            }
            "socks5", "socks" -> builder.proxy(Proxy(Proxy.Type.SOCKS, address))
            else -> builder
        }
    }

    /**
     * اتصال از طریق پروکسی را با یک درخواست سبک (generate_204) تست می‌کند.
     *
     * در موفقیت، تأخیر رفت‌وبرگشت بر حسب میلی‌ثانیه برمی‌گردد؛ در شکست،
     * [Result.failure] با علت خطا. وقتی پروکسی غیرفعال باشد، همین تست
     * روی اتصال مستقیم انجام می‌شود.
     */
    suspend fun test(cfg: ProxyConfig): Result<Long> = withContext(Dispatchers.IO) {
        val client = apply(OkHttpClient.Builder(), cfg)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder().url(TEST_URL).get().build()
        try {
            val started = System.nanoTime()
            client.newCall(request).execute().use { response ->
                val elapsedMs = (System.nanoTime() - started) / 1_000_000
                if (response.code == 204 || response.isSuccessful) {
                    Result.success(elapsedMs)
                } else {
                    Result.failure(IOException("پاسخ ناموفق از سرور تست: ${response.code}"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
