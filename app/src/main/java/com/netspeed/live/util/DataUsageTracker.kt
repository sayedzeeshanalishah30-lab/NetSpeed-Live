package com.netspeed.live.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.SystemClock
import com.netspeed.live.data.PrefsManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Samples TrafficStats deltas to calculate accurate download/upload speeds and accumulate
 * today's Wi-Fi and Mobile data usage across screen-off pauses, reboots, and day rollovers.
 */
class DataUsageTracker(context: Context, private val prefs: PrefsManager) {

    data class Sample(
        val downloadBytesPerSec: Long,
        val uploadBytesPerSec: Long,
        val totalBytesPerSec: Long,
        val wifiBytesToday: Long,
        val mobileBytesToday: Long,
        val networkLabel: String
    )

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var lastTotalRx = TrafficStats.UNSUPPORTED.toLong()
    private var lastTotalTx = TrafficStats.UNSUPPORTED.toLong()
    private var lastMobileRx = TrafficStats.UNSUPPORTED.toLong()
    private var lastMobileTx = TrafficStats.UNSUPPORTED.toLong()
    private var lastElapsedMs = 0L

    private var wifiToday = 0L
    private var mobileToday = 0L
    private var currentDate = ""
    private var initialized = false

    init {
        loadOrResetForToday()
    }

    fun resetBaseline() {
        loadOrResetForToday()
        lastTotalRx = safeTrafficValue(TrafficStats.getTotalRxBytes())
        lastTotalTx = safeTrafficValue(TrafficStats.getTotalTxBytes())
        lastMobileRx = safeTrafficValue(TrafficStats.getMobileRxBytes())
        lastMobileTx = safeTrafficValue(TrafficStats.getMobileTxBytes())
        lastElapsedMs = SystemClock.elapsedRealtime()
        initialized = true
    }

    /**
     * Records any bytes transferred since the last sample (e.g., while screen was off)
     * without reporting an artificial speed spike.
     */
    fun accumulateWithoutSpeed() {
        sampleInternal(emitZeroSpeed = true)
    }

    fun sample(): Sample = sampleInternal(emitZeroSpeed = false)

    fun resetTodayUsage() {
        currentDate = todayString()
        wifiToday = 0L
        mobileToday = 0L
        prefs.resetDailyUsage(currentDate)
        resetBaseline()
    }

    private fun sampleInternal(emitZeroSpeed: Boolean): Sample {
        loadOrResetForToday()

        val nowElapsedMs = SystemClock.elapsedRealtime()
        val nowTotalRx = safeTrafficValue(TrafficStats.getTotalRxBytes())
        val nowTotalTx = safeTrafficValue(TrafficStats.getTotalTxBytes())
        val nowMobileRx = safeTrafficValue(TrafficStats.getMobileRxBytes())
        val nowMobileTx = safeTrafficValue(TrafficStats.getMobileTxBytes())
        val networkType = detectNetworkType()

        if (!initialized || lastElapsedMs <= 0L) {
            lastTotalRx = nowTotalRx
            lastTotalTx = nowTotalTx
            lastMobileRx = nowMobileRx
            lastMobileTx = nowMobileTx
            lastElapsedMs = nowElapsedMs
            initialized = true
            return Sample(
                downloadBytesPerSec = 0L,
                uploadBytesPerSec = 0L,
                totalBytesPerSec = 0L,
                wifiBytesToday = wifiToday,
                mobileBytesToday = mobileToday,
                networkLabel = networkType.label
            )
        }

        val elapsedMs = (nowElapsedMs - lastElapsedMs).coerceAtLeast(1L)

        // Guard against counter resets (reboot / unsupported APIs returning -1).
        val rxDelta = computeDelta(nowTotalRx, lastTotalRx)
        val txDelta = computeDelta(nowTotalTx, lastTotalTx)
        val mobileRxDelta = computeDelta(nowMobileRx, lastMobileRx)
        val mobileTxDelta = computeDelta(nowMobileTx, lastMobileTx)

        val totalDelta = rxDelta + txDelta
        val rawMobileDelta = mobileRxDelta + mobileTxDelta

        // Split total bytes cleanly between Mobile and Wi-Fi.
        val (wifiDelta, mobileDelta) = when {
            rawMobileDelta > 0L -> {
                val m = rawMobileDelta.coerceAtMost(totalDelta)
                val w = (totalDelta - m).coerceAtLeast(0L)
                w to m
            }
            networkType == NetworkType.MOBILE -> 0L to totalDelta
            networkType == NetworkType.WIFI -> totalDelta to 0L
            else -> totalDelta to 0L
        }

        if (wifiDelta > 0L || mobileDelta > 0L) {
            wifiToday += wifiDelta
            mobileToday += mobileDelta
            prefs.saveDailyUsage(currentDate, wifiToday, mobileToday)
        }

        lastTotalRx = nowTotalRx
        lastTotalTx = nowTotalTx
        lastMobileRx = nowMobileRx
        lastMobileTx = nowMobileTx
        lastElapsedMs = nowElapsedMs

        val dlSpeed = if (emitZeroSpeed) 0L else (rxDelta * 1000L) / elapsedMs
        val ulSpeed = if (emitZeroSpeed) 0L else (txDelta * 1000L) / elapsedMs

        return Sample(
            downloadBytesPerSec = dlSpeed,
            uploadBytesPerSec = ulSpeed,
            totalBytesPerSec = dlSpeed + ulSpeed,
            wifiBytesToday = wifiToday,
            mobileBytesToday = mobileToday,
            networkLabel = networkType.label
        )
    }

    private fun loadOrResetForToday() {
        val today = todayString()
        if (currentDate != today) {
            currentDate = today
            if (prefs.usageDate == today) {
                wifiToday = prefs.wifiBytesToday
                mobileToday = prefs.mobileBytesToday
            } else {
                wifiToday = 0L
                mobileToday = 0L
                prefs.saveDailyUsage(today, 0L, 0L)
            }
        }
    }

    private fun safeTrafficValue(value: Long): Long =
        if (value == TrafficStats.UNSUPPORTED.toLong() || value < 0L) -1L else value

    private fun computeDelta(current: Long, previous: Long): Long {
        if (current < 0L || previous < 0L) return 0L
        val diff = current - previous
        return if (diff >= 0L) diff else 0L
    }

    private fun detectNetworkType(): NetworkType {
        val network = connectivityManager.activeNetwork ?: return NetworkType.OFFLINE
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.MOBILE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.OTHER
        }
    }

    private enum class NetworkType(val label: String) {
        WIFI("Wi-Fi"),
        MOBILE("Mobile Data"),
        ETHERNET("Ethernet"),
        OTHER("Connected"),
        OFFLINE("Offline")
    }

    companion object {
        fun todayString(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
