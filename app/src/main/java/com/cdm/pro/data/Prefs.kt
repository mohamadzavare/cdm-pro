package com.cdm.pro.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cdm_pro_settings")

data class AppSettings(
    val maxSimultaneous: Int = 3,
    val defaultParts: Int = 8,
    /** Turbo mode: allow up to 16 parallel parts per download. */
    val turbo: Boolean = true,
    val wifiOnly: Boolean = false,
    val globalSpeedLimit: Long = 0,
    /** Resume interrupted downloads automatically when the app/network returns. */
    val autoResume: Boolean = true,
    /** Sort finished files into category sub-folders. */
    val autoCategorize: Boolean = true,
    /** Display name of the save folder (Download/CDM). */
    val saveFolder: String = "Download/CDM",
    /** Night schedule: only auto-start queued downloads inside the window. */
    val nightSchedule: Boolean = false,
    val nightStartHour: Int = 2,
    val nightEndHour: Int = 7,
    val notifyDone: Boolean = true,
    val notifySound: Boolean = true,
    val vibrateDone: Boolean = true,
    /** silver | emerald | teal | coral | gold */
    val accent: String = "silver",
    val adBlock: Boolean = true,
    val clipboardCatcher: Boolean = true,
    /** mobile | desktop | custom */
    val userAgentMode: String = "mobile",
    val customUserAgent: String = "",
    /** none | http | socks5 */
    val proxyType: String = "none",
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val proxyUser: String = "",
    val proxyPass: String = "",
    /** GitHub repo "owner/name" checked for app updates. */
    val updateRepo: String = "mohamadzavare/cdm-pro",
    val autoUpdateCheck: Boolean = true,
) {
    /** Effective parts for a new download, honouring turbo. */
    fun effectiveParts(requested: Int): Int =
        requested.coerceIn(1, if (turbo) 16 else 8)
}

class Prefs(private val context: Context) {
    private object K {
        val maxSim = intPreferencesKey("max_simultaneous")
        val defParts = intPreferencesKey("default_parts")
        val turbo = booleanPreferencesKey("turbo")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val globalLimit = longPreferencesKey("global_speed_limit")
        val autoResume = booleanPreferencesKey("auto_resume")
        val autoCategorize = booleanPreferencesKey("auto_categorize")
        val saveFolder = stringPreferencesKey("save_folder")
        val nightSchedule = booleanPreferencesKey("night_schedule")
        val nightStart = intPreferencesKey("night_start_hour")
        val nightEnd = intPreferencesKey("night_end_hour")
        val notifyDone = booleanPreferencesKey("notify_done")
        val notifySound = booleanPreferencesKey("notify_sound")
        val vibrateDone = booleanPreferencesKey("vibrate_done")
        val accent = stringPreferencesKey("accent")
        val adBlock = booleanPreferencesKey("ad_block")
        val clipboardCatcher = booleanPreferencesKey("clipboard_catcher")
        val uaMode = stringPreferencesKey("ua_mode")
        val uaCustom = stringPreferencesKey("ua_custom")
        val proxyType = stringPreferencesKey("proxy_type")
        val proxyHost = stringPreferencesKey("proxy_host")
        val proxyPort = intPreferencesKey("proxy_port")
        val proxyUser = stringPreferencesKey("proxy_user")
        val proxyPass = stringPreferencesKey("proxy_pass")
        val updateRepo = stringPreferencesKey("update_repo")
        val autoUpdateCheck = booleanPreferencesKey("auto_update_check")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            maxSimultaneous = p[K.maxSim] ?: 3,
            defaultParts = p[K.defParts] ?: 8,
            turbo = p[K.turbo] ?: true,
            wifiOnly = p[K.wifiOnly] ?: false,
            globalSpeedLimit = p[K.globalLimit] ?: 0L,
            autoResume = p[K.autoResume] ?: true,
            autoCategorize = p[K.autoCategorize] ?: true,
            saveFolder = p[K.saveFolder] ?: "Download/CDM",
            nightSchedule = p[K.nightSchedule] ?: false,
            nightStartHour = p[K.nightStart] ?: 2,
            nightEndHour = p[K.nightEnd] ?: 7,
            notifyDone = p[K.notifyDone] ?: true,
            notifySound = p[K.notifySound] ?: true,
            vibrateDone = p[K.vibrateDone] ?: true,
            accent = p[K.accent] ?: "silver",
            adBlock = p[K.adBlock] ?: true,
            clipboardCatcher = p[K.clipboardCatcher] ?: true,
            userAgentMode = p[K.uaMode] ?: "mobile",
            customUserAgent = p[K.uaCustom] ?: "",
            proxyType = p[K.proxyType] ?: "none",
            proxyHost = p[K.proxyHost] ?: "",
            proxyPort = p[K.proxyPort] ?: 0,
            proxyUser = p[K.proxyUser] ?: "",
            proxyPass = p[K.proxyPass] ?: "",
            updateRepo = p[K.updateRepo] ?: "mohamadzavare/cdm-pro",
            autoUpdateCheck = p[K.autoUpdateCheck] ?: true,
        )
    }

    suspend fun setMaxSimultaneous(v: Int) = context.dataStore.edit { it[K.maxSim] = v.coerceIn(1, 5) }
    suspend fun setDefaultParts(v: Int) = context.dataStore.edit { it[K.defParts] = v.coerceIn(1, 16) }
    suspend fun setTurbo(v: Boolean) = context.dataStore.edit { it[K.turbo] = v }
    suspend fun setWifiOnly(v: Boolean) = context.dataStore.edit { it[K.wifiOnly] = v }
    suspend fun setGlobalSpeedLimit(v: Long) = context.dataStore.edit { it[K.globalLimit] = v }
    suspend fun setAutoResume(v: Boolean) = context.dataStore.edit { it[K.autoResume] = v }
    suspend fun setAutoCategorize(v: Boolean) = context.dataStore.edit { it[K.autoCategorize] = v }
    suspend fun setSaveFolder(v: String) = context.dataStore.edit { it[K.saveFolder] = v }
    suspend fun setNightSchedule(v: Boolean) = context.dataStore.edit { it[K.nightSchedule] = v }
    suspend fun setNightStartHour(v: Int) = context.dataStore.edit { it[K.nightStart] = v.coerceIn(0, 23) }
    suspend fun setNightEndHour(v: Int) = context.dataStore.edit { it[K.nightEnd] = v.coerceIn(0, 23) }
    suspend fun setNotifyDone(v: Boolean) = context.dataStore.edit { it[K.notifyDone] = v }
    suspend fun setNotifySound(v: Boolean) = context.dataStore.edit { it[K.notifySound] = v }
    suspend fun setVibrateDone(v: Boolean) = context.dataStore.edit { it[K.vibrateDone] = v }
    suspend fun setAccent(v: String) = context.dataStore.edit { it[K.accent] = v }
    suspend fun setAdBlock(v: Boolean) = context.dataStore.edit { it[K.adBlock] = v }
    suspend fun setClipboardCatcher(v: Boolean) = context.dataStore.edit { it[K.clipboardCatcher] = v }
    suspend fun setUserAgentMode(v: String) = context.dataStore.edit { it[K.uaMode] = v }
    suspend fun setCustomUserAgent(v: String) = context.dataStore.edit { it[K.uaCustom] = v }
    suspend fun setUpdateRepo(v: String) = context.dataStore.edit { it[K.updateRepo] = v }
    suspend fun setAutoUpdateCheck(v: Boolean) = context.dataStore.edit { it[K.autoUpdateCheck] = v }
    suspend fun setProxy(type: String, host: String, port: Int, user: String, pass: String) =
        context.dataStore.edit {
            it[K.proxyType] = type; it[K.proxyHost] = host; it[K.proxyPort] = port
            it[K.proxyUser] = user; it[K.proxyPass] = pass
        }
}
