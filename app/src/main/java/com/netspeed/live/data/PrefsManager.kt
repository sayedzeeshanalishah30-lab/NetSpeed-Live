package com.netspeed.live.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight SharedPreferences wrapper for app settings and persisted daily data usage.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isServiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_SERVICE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SERVICE_ENABLED, value).apply()

    var isBootAutoStartEnabled: Boolean
        get() = prefs.getBoolean(KEY_BOOT_AUTO_START, true)
        set(value) = prefs.edit().putBoolean(KEY_BOOT_AUTO_START, value).apply()

    var usageDate: String
        get() = prefs.getString(KEY_USAGE_DATE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USAGE_DATE, value).apply()

    var wifiBytesToday: Long
        get() = prefs.getLong(KEY_WIFI_BYTES_TODAY, 0L).coerceAtLeast(0L)
        set(value) = prefs.edit().putLong(KEY_WIFI_BYTES_TODAY, value.coerceAtLeast(0L)).apply()

    var mobileBytesToday: Long
        get() = prefs.getLong(KEY_MOBILE_BYTES_TODAY, 0L).coerceAtLeast(0L)
        set(value) = prefs.edit().putLong(KEY_MOBILE_BYTES_TODAY, value.coerceAtLeast(0L)).apply()

    fun saveDailyUsage(date: String, wifiBytes: Long, mobileBytes: Long) {
        prefs.edit()
            .putString(KEY_USAGE_DATE, date)
            .putLong(KEY_WIFI_BYTES_TODAY, wifiBytes.coerceAtLeast(0L))
            .putLong(KEY_MOBILE_BYTES_TODAY, mobileBytes.coerceAtLeast(0L))
            .apply()
    }

    fun resetDailyUsage(date: String) {
        saveDailyUsage(date, 0L, 0L)
    }

    companion object {
        private const val PREFS_NAME = "netspeed_live_prefs"
        private const val KEY_SERVICE_ENABLED = "service_enabled"
        private const val KEY_BOOT_AUTO_START = "boot_auto_start"
        private const val KEY_USAGE_DATE = "usage_date"
        private const val KEY_WIFI_BYTES_TODAY = "wifi_bytes_today"
        private const val KEY_MOBILE_BYTES_TODAY = "mobile_bytes_today"
    }
}
