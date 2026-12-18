package com.caisse.vlm.data

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import com.caisse.vlm.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

/** Google Sheets sync configuration. */
data class SyncConfig(val scriptUrl: String = "", val secret: String = "") {
    val isConfigured get() = scriptUrl.isNotBlank() && secret.isNotBlank()

    /**
     * Connection code holding the URL and the key ("caissevlm://connect?url=…&key=…"): shown as a QR code
     * by the sheet's setup menu and by a phone already connected, so others join without typing.
     */
    fun toConnectionCode(): String =
        "$CONNECT_PREFIX?url=${URLEncoder.encode(scriptUrl.trim(), "UTF-8")}&key=${URLEncoder.encode(secret.trim(), "UTF-8")}"

    companion object {
        const val CONNECT_PREFIX = "caissevlm://connect"

        /** Reads a connection code (scanned or pasted, surrounding text ignored); null if it is not one. */
        fun fromConnectionCode(text: String): SyncConfig? {
            val start = text.indexOf(CONNECT_PREFIX).takeIf { it >= 0 } ?: return null
            val query = text.substring(start + CONNECT_PREFIX.length).trim().substringBefore(' ').removePrefix("?")
            val params = query.split('&').mapNotNull { p ->
                val (k, v) = p.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                k to runCatching { URLDecoder.decode(v, "UTF-8") }.getOrNull()
            }.toMap()
            val url = params["url"]?.trim().orEmpty()
            val key = params["key"]?.trim().orEmpty()
            return SyncConfig(url, key).takeIf { url.startsWith("https://") && key.isNotEmpty() }
        }
    }
}

/** App preferences, local to this phone. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Unique, permanent identifier of this phone. */
    val deviceId: String = prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
        prefs.edit { putString(KEY_DEVICE_ID, it) }
    }

    private val _deviceName = MutableStateFlow(prefs.getString(KEY_DEVICE_NAME, null) ?: defaultDeviceName())

    /** Readable name of this phone (or of its user), saved with every change for traceability. */
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    init {
        // New install: connect to the sheet built into the app (see app/build.gradle.kts), only when the
        // connection was never set on this phone, so a manual change or disconnection is kept.
        if (!prefs.contains(KEY_SYNC_URL) && BuildConfig.DEFAULT_SYNC_URL.isNotBlank() && BuildConfig.DEFAULT_SYNC_SECRET.isNotBlank()) {
            prefs.edit {
                putString(KEY_SYNC_URL, BuildConfig.DEFAULT_SYNC_URL)
                putString(KEY_SYNC_SECRET, BuildConfig.DEFAULT_SYNC_SECRET)
            }
        }
    }

    private val _sync = MutableStateFlow(
        SyncConfig(prefs.getString(KEY_SYNC_URL, "") ?: "", prefs.getString(KEY_SYNC_SECRET, "") ?: "")
    )
    val syncConfig: StateFlow<SyncConfig> = _sync.asStateFlow()

    /** Server cursor: everything with a higher revision has not been received yet. */
    var lastRev: Long
        get() = prefs.getLong(KEY_LAST_REV, 0)
        set(v) = prefs.edit { putLong(KEY_LAST_REV, v) }

    /** True once all local data has been uploaded at least once. */
    /** Name of this phone at the last successful sync: a different one must be sent (the sheet renames it). */
    var sentDeviceName: String?
        get() = prefs.getString(KEY_SENT_DEVICE_NAME, null)
        set(v) = prefs.edit { putString(KEY_SENT_DEVICE_NAME, v) }

    var initialUploadDone: Boolean
        get() = prefs.getBoolean(KEY_INITIAL_UPLOAD, false)
        set(v) = prefs.edit { putBoolean(KEY_INITIAL_UPLOAD, v) }

    var lastSyncAt: Long
        get() = prefs.getLong(KEY_LAST_SYNC_AT, 0)
        set(v) = prefs.edit { putLong(KEY_LAST_SYNC_AT, v) }

    /** True once the default classifications were created on this phone. */
    var seeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(v) = prefs.edit { putBoolean(KEY_SEEDED, v) }

    /** Period last shown (Period.encode()), kept between launches. */
    var period: String?
        get() = prefs.getString(KEY_PERIOD, null)
        set(v) = prefs.edit { putString(KEY_PERIOD, v) }

    /** Grouping levels of the journal, outermost first ("CLASSIFICATION,DATE"); null = default. */
    var journalGrouping: String?
        get() = prefs.getString(KEY_JOURNAL_GROUPING, null)
        set(v) = prefs.edit { putString(KEY_JOURNAL_GROUPING, v) }

    private val _hideAmounts = MutableStateFlow(prefs.getBoolean(KEY_HIDE_AMOUNTS, false))

    /** Home amounts hidden (when the phone is shown to others). */
    val hideAmounts: StateFlow<Boolean> = _hideAmounts.asStateFlow()

    fun setHideAmounts(hide: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_AMOUNTS, hide) }
        _hideAmounts.value = hide
    }

    fun setDeviceName(name: String) {
        val n = name.trim().ifEmpty { defaultDeviceName() }
        prefs.edit { putString(KEY_DEVICE_NAME, n) }
        _deviceName.value = n
    }

    /** Switching sheets starts over: everything will be sent again and re-read. */
    fun setSyncConfig(config: SyncConfig) {
        val trimmed = SyncConfig(config.scriptUrl.trim(), config.secret.trim())
        if (trimmed.scriptUrl != _sync.value.scriptUrl) {
            lastRev = 0
            initialUploadDone = false
        }
        prefs.edit {
            putString(KEY_SYNC_URL, trimmed.scriptUrl)
            putString(KEY_SYNC_SECRET, trimmed.secret)
        }
        _sync.value = trimmed
    }

    private fun defaultDeviceName(): String =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim()

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_JOURNAL_GROUPING = "journal_grouping"
        const val KEY_DEVICE_NAME = "device_name"
        const val KEY_SYNC_URL = "sync_url"
        const val KEY_SYNC_SECRET = "sync_secret"
        const val KEY_LAST_REV = "sync_last_rev"
        const val KEY_INITIAL_UPLOAD = "sync_initial_upload"
        const val KEY_LAST_SYNC_AT = "sync_last_at"
        const val KEY_SEEDED = "seeded"
        const val KEY_SENT_DEVICE_NAME = "sync_sent_device_name"
        const val KEY_HIDE_AMOUNTS = "hide_amounts"
        const val KEY_PERIOD = "period"
    }
}
