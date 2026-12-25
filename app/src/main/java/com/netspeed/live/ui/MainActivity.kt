package com.netspeed.live.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.netspeed.live.R
import com.netspeed.live.data.PrefsManager
import com.netspeed.live.databinding.ActivityMainBinding
import com.netspeed.live.model.SpeedSnapshot
import com.netspeed.live.service.SpeedMonitorService
import com.netspeed.live.util.DataUsageTracker
import com.netspeed.live.util.SpeedFormatter
import kotlinx.coroutines.launch

/**
 * Main control screen with Start/Stop switch, Boot Auto-Start option, live speed readout,
 * status bar preview badge, and today's Wi-Fi / Mobile data usage totals.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager
    private var suppressSwitchCallback = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SpeedMonitorService.start(this)
        } else {
            setServiceSwitchChecked(false)
            prefs.isServiceEnabled = false
            Toast.makeText(
                this,
                R.string.permission_notifications_required,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        applyWindowInsets()
        setupControls()
        observeSpeedUpdates()
        refreshInitialUsage()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }
    }

    private fun setupControls() {
        val isRunning = SpeedMonitorService.speedFlow.value.isRunning
        setServiceSwitchChecked(isRunning)
        binding.switchBootAutoStart.isChecked = prefs.isBootAutoStartEnabled

        binding.switchService.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallback) return@setOnCheckedChangeListener
            if (isChecked) {
                requestNotificationPermissionAndStart()
            } else {
                SpeedMonitorService.stop(this)
            }
        }

        binding.switchBootAutoStart.setOnCheckedChangeListener { _, isChecked ->
            prefs.isBootAutoStartEnabled = isChecked
        }

        binding.btnResetUsage.setOnClickListener {
            SpeedMonitorService.resetUsage(this)
            refreshInitialUsage()
            Toast.makeText(this, R.string.usage_reset_toast, Toast.LENGTH_SHORT).show()
        }

        binding.btnBatterySettings.setOnClickListener {
            openAppBatterySettings()
        }
    }

    private fun requestNotificationPermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        SpeedMonitorService.start(this)
    }

    private fun observeSpeedUpdates() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SpeedMonitorService.speedFlow.collect { snapshot ->
                    renderSnapshot(snapshot)
                }
            }
        }
    }

    private fun refreshInitialUsage() {
        val today = DataUsageTracker.todayString()
        val wifi = if (prefs.usageDate == today) prefs.wifiBytesToday else 0L
        val mobile = if (prefs.usageDate == today) prefs.mobileBytesToday else 0L
        binding.tvWifiUsage.text = SpeedFormatter.formatDataUsage(wifi)
        binding.tvMobileUsage.text = SpeedFormatter.formatDataUsage(mobile)
    }

    private fun renderSnapshot(snapshot: SpeedSnapshot) {
        setServiceSwitchChecked(snapshot.isRunning)

        val compact = SpeedFormatter.formatForStatusBar(snapshot.totalBytesPerSec)
        binding.tvTotalSpeedValue.text = compact.value
        binding.tvTotalSpeedUnit.text = compact.unit
        binding.tvPreviewValue.text = compact.value
        binding.tvPreviewUnit.text = compact.unit

        binding.tvDownloadSpeed.text = SpeedFormatter.formatSpeed(snapshot.downloadBytesPerSec)
        binding.tvUploadSpeed.text = SpeedFormatter.formatSpeed(snapshot.uploadBytesPerSec)

        val today = DataUsageTracker.todayString()
        val wifiBytes = if (snapshot.isRunning || snapshot.wifiBytesToday > 0L) {
            snapshot.wifiBytesToday
        } else if (prefs.usageDate == today) {
            prefs.wifiBytesToday
        } else {
            0L
        }
        val mobileBytes = if (snapshot.isRunning || snapshot.mobileBytesToday > 0L) {
            snapshot.mobileBytesToday
        } else if (prefs.usageDate == today) {
            prefs.mobileBytesToday
        } else {
            0L
        }

        binding.tvWifiUsage.text = SpeedFormatter.formatDataUsage(wifiBytes)
        binding.tvMobileUsage.text = SpeedFormatter.formatDataUsage(mobileBytes)

        if (snapshot.isRunning) {
            binding.tvStatusChip.text = getString(R.string.status_running)
            binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_chip_running)
            binding.tvStatusChip.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
            binding.tvNetworkBadge.text = snapshot.networkLabel
        } else {
            binding.tvStatusChip.text = getString(R.string.status_stopped)
            binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_chip_stopped)
            binding.tvStatusChip.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            binding.tvNetworkBadge.text = getString(R.string.network_idle)
        }
    }

    private fun setServiceSwitchChecked(checked: Boolean) {
        if (binding.switchService.isChecked == checked) return
        suppressSwitchCallback = true
        binding.switchService.isChecked = checked
        suppressSwitchCallback = false
    }

    private fun openAppBatterySettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.battery_settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}
