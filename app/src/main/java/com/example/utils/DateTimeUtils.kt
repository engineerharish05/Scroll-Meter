package com.example.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

interface ClockProvider {
    fun nowMillis(): Long
    fun timeZone(): TimeZone
}

object SystemClockProvider : ClockProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun timeZone(): TimeZone = TimeZone.getDefault()
}

object DateTimeUtils {

    fun dayKey(timestampMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(timestampMillis))
    }

    fun dayKeyOffset(baseDayKey: String, offsetDays: Int, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = parseDayKeyCalendar(baseDayKey, timeZone)
        cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return dayKey(cal.timeInMillis, timeZone)
    }

    fun startOfDayMillis(dayKey: String, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = parseDayKeyCalendar(dayKey, timeZone)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDayMillis(dayKey: String, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = parseDayKeyCalendar(dayKey, timeZone)
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun hourOfDay(timestampMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMillis }
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun minuteOfDay(timestampMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun isSameDay(tsA: Long, tsB: Long, timeZone: TimeZone = TimeZone.getDefault()): Boolean {
        return dayKey(tsA, timeZone) == dayKey(tsB, timeZone)
    }

    fun daysBetween(olderDayKey: String, newerDayKey: String, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val startOlder = startOfDayMillis(olderDayKey, timeZone)
        val startNewer = startOfDayMillis(newerDayKey, timeZone)
        val diffMillis = startNewer - startOlder
        // Round to nearest day to handle DST 23h/25h transitions safely
        return kotlin.math.round(diffMillis / 86_400_000.0).toInt()
    }

    fun formatDurationShort(durationSeconds: Long): String {
        val safe = durationSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatShortDateLabel(dayKey: String, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = parseDayKeyCalendar(dayKey, timeZone)
        val fmt = SimpleDateFormat("EEE", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(cal.time)
    }

    fun formatTimeOfDay(timestampMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMillis))
    }

    fun isWithinScheduleWindow(currentMinuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        return if (startMinute <= endMinute) {
            currentMinuteOfDay in startMinute until endMinute
        } else {
            // Overnight window e.g. 21:00 (1260) to 07:00 (420)
            currentMinuteOfDay >= startMinute || currentMinuteOfDay < endMinute
        }
    }

    private fun parseDayKeyCalendar(dayKey: String, timeZone: TimeZone): Calendar {
        val parts = dayKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val day = parts.getOrNull(2)?.toIntOrNull() ?: 1
        return Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
