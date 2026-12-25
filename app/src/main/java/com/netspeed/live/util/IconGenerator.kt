package com.netspeed.live.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.core.graphics.drawable.IconCompat

/**
 * Generates crisp two-line transparent-background white bitmaps for Android notification small icons.
 * Android SystemUI automatically tints the alpha mask to match light or dark status bars.
 */
class IconGenerator {

    private var cachedKey: String? = null
    private var cachedIcon: IconCompat? = null

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        isSubpixelText = true
    }

    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        isSubpixelText = true
    }

    private val valueBounds = Rect()
    private val unitBounds = Rect()

    fun getIcon(bytesPerSec: Long): IconCompat {
        val compact = SpeedFormatter.formatForStatusBar(bytesPerSec)
        val key = compact.cacheKey
        val existing = cachedIcon
        if (key == cachedKey && existing != null) {
            return existing
        }

        val bitmap = renderBitmap(compact.value, compact.unit)
        val icon = IconCompat.createWithBitmap(bitmap)
        cachedKey = key
        cachedIcon = icon
        return icon
    }

    private fun renderBitmap(valueText: String, unitText: String): Bitmap {
        val bitmap = Bitmap.createBitmap(ICON_SIZE_PX, ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Pick largest legible text size that fits comfortably inside the square icon canvas.
        var valueSize = when {
            valueText.length <= 3 -> 60f
            valueText.length == 4 -> 52f
            else -> 44f
        }
        valuePaint.textSize = valueSize
        valuePaint.getTextBounds(valueText, 0, valueText.length, valueBounds)
        while (valueBounds.width() > ICON_SIZE_PX - 4 && valueSize > 26f) {
            valueSize -= 2f
            valuePaint.textSize = valueSize
            valuePaint.getTextBounds(valueText, 0, valueText.length, valueBounds)
        }

        var unitSize = 31f
        unitPaint.textSize = unitSize
        unitPaint.getTextBounds(unitText, 0, unitText.length, unitBounds)
        while (unitBounds.width() > ICON_SIZE_PX - 4 && unitSize > 20f) {
            unitSize -= 1.5f
            unitPaint.textSize = unitSize
            unitPaint.getTextBounds(unitText, 0, unitText.length, unitBounds)
        }

        val centerX = ICON_SIZE_PX / 2f
        val verticalGap = 8f
        val totalHeight = valueBounds.height() + verticalGap + unitBounds.height()
        val topY = (ICON_SIZE_PX - totalHeight) / 2f

        val valueBaseline = topY - valueBounds.top
        val unitBaseline = topY + valueBounds.height() + verticalGap - unitBounds.top

        canvas.drawText(valueText, centerX, valueBaseline, valuePaint)
        canvas.drawText(unitText, centerX, unitBaseline, unitPaint)

        return bitmap
    }

    companion object {
        private const val ICON_SIZE_PX = 96
    }
}
