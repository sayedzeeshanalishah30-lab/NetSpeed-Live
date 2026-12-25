package com.netspeed.live.util

import java.util.Locale

/**
 * Formats byte rates and cumulative byte totals for both the status bar icon
 * and expanded notification / main screen labels.
 */
object SpeedFormatter {

    data class CompactSpeed(val value: String, val unit: String) {
        val cacheKey: String get() = "$value|$unit"
    }

    private const val KB = 1024.0
    private const val MB = KB * 1024.0
    private const val GB = MB * 1024.0

    /**
     * Compact two-line representation for the Xiaomi-style status bar bitmap icon.
     * Examples: ("0.0", "KB/s"), ("450", "KB/s"), ("1.2", "MB/s"), ("12", "MB/s")
     */
    fun formatForStatusBar(bytesPerSec: Long): CompactSpeed {
        val safe = bytesPerSec.coerceAtLeast(0L).toDouble()
        return when {
            safe < KB -> CompactSpeed(
                value = if (safe < 1.0) "0.0" else safe.toInt().toString(),
                unit = if (safe < 1.0) "KB/s" else "B/s"
            )
            safe < MB -> {
                val kb = safe / KB
                val value = when {
                    kb < 10.0 -> String.format(Locale.US, "%.1f", kb)
                    else -> String.format(Locale.US, "%.0f", kb)
                }
                CompactSpeed(value = value, unit = "KB/s")
            }
            safe < GB -> {
                val mb = safe / MB
                val value = when {
                    mb < 100.0 -> String.format(Locale.US, "%.1f", mb)
                    else -> String.format(Locale.US, "%.0f", mb)
                }
                CompactSpeed(value = value, unit = "MB/s")
            }
            else -> {
                val gb = safe / GB
                val value = String.format(Locale.US, "%.1f", gb)
                CompactSpeed(value = value, unit = "GB/s")
            }
        }
    }

    /**
     * Single-line speed string (e.g., "1.2 MB/s", "450 KB/s", "0 B/s").
     */
    fun formatSpeed(bytesPerSec: Long): String {
        val safe = bytesPerSec.coerceAtLeast(0L).toDouble()
        return when {
            safe < KB -> "${safe.toInt()} B/s"
            safe < MB -> {
                val kb = safe / KB
                if (kb < 10.0) {
                    String.format(Locale.US, "%.1f KB/s", kb)
                } else {
                    String.format(Locale.US, "%.0f KB/s", kb)
                }
            }
            safe < GB -> String.format(Locale.US, "%.1f MB/s", safe / MB)
            else -> String.format(Locale.US, "%.2f GB/s", safe / GB)
        }
    }

    /**
     * Cumulative data usage formatter (e.g., "0.0 MB", "245.6 MB", "1.42 GB").
     */
    fun formatDataUsage(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe < KB -> "${safe.toInt()} B"
            safe < MB -> String.format(Locale.US, "%.1f KB", safe / KB)
            safe < GB -> String.format(Locale.US, "%.1f MB", safe / MB)
            else -> String.format(Locale.US, "%.2f GB", safe / GB)
        }
    }
}
