package com.rishinnovations.scrollmeter.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.domain.DayRecord
import com.rishinnovations.scrollmeter.domain.Limits
import com.rishinnovations.scrollmeter.domain.Usage
import java.time.LocalDate

/** Draws the widget faces (neubrutalism cards) as bitmaps, sized in dp and scaled for the screen. */
class WidgetArt(private val context: Context, private val wDp: Int, private val hDp: Int) {
    private val scale: Float = run {
        val density = context.resources.displayMetrics.density
        // Keep the bitmap well inside the launcher's memory limit.
        minOf(density, 2.6f, 1_200_000f.let { Math.sqrt((it / (wDp * hDp)).toDouble()).toFloat() })
    }
    private val bold: Typeface = runCatching { context.resources.getFont(R.font.space_grotesk_bold) }.getOrDefault(Typeface.DEFAULT_BOLD)
    private val bitmap = Bitmap.createBitmap((wDp * scale).toInt(), (hDp * scale).toInt(), Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = INK; strokeWidth = 3f * scale }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = bold; color = INK }

    private fun d(v: Float) = v * scale

    private fun card(x: Float, y: Float, w: Float, h: Float, color: Int, shadow: Boolean = true, radius: Float = 10f) {
        val r = d(radius)
        if (shadow) {
            fill.color = INK
            canvas.drawRoundRect(RectF(d(x + 3), d(y + 3), d(x + w + 3), d(y + h + 3)), r, r, fill)
        }
        fill.color = color
        val box = RectF(d(x), d(y), d(x + w), d(y + h))
        canvas.drawRoundRect(box, r, r, fill)
        stroke.strokeWidth = d(3f)
        canvas.drawRoundRect(box, r, r, stroke)
    }

    private fun write(value: String, x: Float, baseline: Float, size: Float, color: Int = INK, centre: Boolean = false, maxWidth: Float = 0f) {
        text.color = color
        text.textSize = d(size)
        if (maxWidth > 0f) {
            while (text.measureText(value) > d(maxWidth) && text.textSize > d(8f)) text.textSize -= d(0.5f)
        }
        text.textAlign = if (centre) Paint.Align.CENTER else Paint.Align.LEFT
        canvas.drawText(value, d(x), d(baseline), text)
    }

    private fun bar(x: Float, y: Float, w: Float, h: Float, fraction: Float, color: Int) {
        card(x, y, w, h, WHITE, shadow = false, radius = 5f)
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            fill.color = color
            val inset = 1.5f
            canvas.drawRoundRect(RectF(d(x + inset), d(y + inset), d(x + inset + (w - 2 * inset) * f), d(y + h - inset)), d(3f), d(3f), fill)
        }
    }

    private fun logo(x: Float, y: Float, size: Float) {
        val icon = BitmapFactory.decodeResource(context.resources, R.drawable.logo_card) ?: return
        val box = RectF(d(x), d(y), d(x + size), d(y + size))
        canvas.drawBitmap(icon, null, box, Paint(Paint.FILTER_BITMAP_FLAG))
        icon.recycle()
        stroke.strokeWidth = d(2f)
        canvas.drawRoundRect(box, d(6f), d(6f), stroke)
    }

    private fun days(x: Float, y: Float, w: Float, records: List<DayRecord>, today: LocalDate, met: (DayRecord) -> Boolean) {
        val gap = 3f
        val size = (w - gap * 6) / 7
        for (i in 0 until 7) {
            val date = today.minusDays((6 - i).toLong())
            val record = records.firstOrNull { it.date == date }
            val color = when {
                record == null -> WHITE
                met(record) -> GREEN
                else -> RED
            }
            card(x + i * (size + gap), y, size, size, color, shadow = false, radius = 4f)
        }
    }

    fun streakSmall(reelStreak: Int): Bitmap {
        val w = wDp - 4f
        val h = hDp - 4f
        card(0f, 0f, w, h, ORANGE)
        write("Reel limit streak", w / 2, 22f, 12f, centre = true, maxWidth = w - 16)
        write(reelStreak.toString(), w / 2, h / 2 + 22f, 54f, centre = true, maxWidth = w - 20)
        write(if (reelStreak == 1) "day" else "days", w / 2, h - 12f, 13f, centre = true)
        return bitmap
    }

    fun streakWide(reelStreak: Int, scrollStreak: Int, records: List<DayRecord>, today: LocalDate): Bitmap {
        val gap = 10f
        val w = (wDp - 4f - gap) / 2
        val h = hDp - 4f
        listOf(
            Triple("Reel limit streak", reelStreak, ORANGE) to { r: DayRecord -> r.reelsMet },
            Triple("Scroll limit streak", scrollStreak, BLUE) to { r: DayRecord -> r.scrollsMet },
        ).forEachIndexed { i, (spec, met) ->
            val x = i * (w + gap)
            card(x, 0f, w, h, spec.third)
            write(spec.first, x + 10, 22f, 11f, maxWidth = w - 20)
            write(spec.second.toString(), x + 10, h / 2 + 12f, 42f, maxWidth = w - 20)
            write(if (spec.second == 1) "day" else "days", x + 10, h / 2 + 30f, 12f)
            days(x + 10, h - 22f, w - 20, records, today, met)
        }
        return bitmap
    }

    fun dashboard(usage: Usage, limits: Limits, bytes: Long, week: List<Int>, large: Boolean): Bitmap {
        val w = wDp - 4f
        val h = hDp - 4f
        card(0f, 0f, w, h, CREAM)
        write("Today", 12f, 28f, 20f)
        logo(w - 40f, 8f, 28f)

        val tiles = listOf(
            Triple("Reels", "${usage.reels}", ORANGE),
            Triple("Scrolls", "${usage.swipes}", BLUE),
            Triple("Time", "${usage.seconds / 60} min", YELLOW),
        )
        val tileGap = 6f
        val tileW = (w - 24 - tileGap * 2) / 3
        val tileH = if (large) 52f else 46f
        tiles.forEachIndexed { i, (label, value, color) ->
            val x = 12 + i * (tileW + tileGap)
            card(x, 40f, tileW, tileH, color, shadow = false, radius = 8f)
            write(label, x + 8, 56f, 10f, maxWidth = tileW - 12)
            write(value, x + 8, 40f + tileH - 8, if (large) 20f else 18f, maxWidth = tileW - 12)
        }
        var y = 40f + tileH + 10f
        val left = (limits.reels - usage.reels).coerceAtLeast(0)
        bar(12f, y, w - 24, 12f, if (limits.reels > 0) usage.reels / limits.reels.toFloat() else 0f, ORANGE)
        y += 12f + 14f
        write(
            if (usage.reels > limits.reels) "Reel limit reached" else "$left reels left", 12f, y, 13f, maxWidth = w - 24,
        )
        if (large) {
            y += 12f
            write("Data (estimated)", 12f, y + 10f, 10f)
            write(if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "${bytes / 1_000_000} MB", w - 12, y + 10f, 12f, maxWidth = 90f).also { }
            y += 24f
            write("Reels, last 7 days", 12f, y + 8f, 10f)
            val top = y + 14f
            val bottom = h - 10f
            val peak = (week.maxOrNull() ?: 0).coerceAtLeast(1)
            val barGap = 5f
            val barW = (w - 24 - barGap * 6) / 7
            week.forEachIndexed { i, count ->
                val bh = ((bottom - top) * count / peak).coerceAtLeast(3f)
                card(12 + i * (barW + barGap), bottom - bh, barW, bh, if (i == 6) ORANGE else WHITE, shadow = false, radius = 3f)
            }
        }
        return bitmap
    }

    private companion object {
        const val INK = 0xFF010100.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val CREAM = 0xFFF5EFDF.toInt()
        const val ORANGE = 0xFFFF5206.toInt()
        const val BLUE = 0xFF1B70ED.toInt()
        const val YELLOW = 0xFFFEC207.toInt()
        const val GREEN = 0xFF1CAD68.toInt()
        const val RED = 0xFFFF6B80.toInt()
    }
}
