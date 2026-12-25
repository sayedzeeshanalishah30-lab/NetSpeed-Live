package com.netspeed.live.receiver

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.netspeed.live.data.PrefsManager
import com.netspeed.live.service.SpeedMonitorService

/**
 * Automatically starts the real-time speed monitor service after device boot
 * or app update when Boot Auto-Start is enabled.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val prefs = PrefsManager(context)
        if (!prefs.isBootAutoStartEnabled) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotificationPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotificationPermission) {
                Log.w(TAG, "Skipping auto-start: POST_NOTIFICATIONS permission not granted.")
                return
            }
        }

        try {
            SpeedMonitorService.start(context)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to auto-start SpeedMonitorService on $action", e)
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }
}
