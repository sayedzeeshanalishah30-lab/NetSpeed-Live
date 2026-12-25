package com.netspeed.live.model

/**
 * Immutable snapshot emitted every second by SpeedMonitorService for the UI.
 */
data class SpeedSnapshot(
    val isRunning: Boolean = false,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val totalBytesPerSec: Long = 0L,
    val wifiBytesToday: Long = 0L,
    val mobileBytesToday: Long = 0L,
    val networkLabel: String = "Offline"
)
