package com.rishinnovations.scrollmeter.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** One tracked day with the limits that applied on it. */
data class DayRecord(
    val date: LocalDate,
    val reels: Int,
    val swipes: Int,
    val seconds: Long,
    val bytes: Long,
    val reelLimit: Int,
    val scrollLimit: Int,
) {
    val reelsMet get() = reels <= reelLimit
    val scrollsMet get() = swipes <= scrollLimit
}

data class Streak(val current: Int, val best: Int)

enum class Badge(val label: String, val days: Int, val color: Long) {
    BRONZE("Bronze", 3, 0xFFE0914F),
    SILVER("Silver", 7, 0xFFD5DAE2),
    DIAMOND("Diamond", 14, 0xFF8FE3F5),
    RUBY("Ruby", 30, 0xFFFF6B80),
    EMERALD("Emerald", 60, 0xFF4FD39A),
    GOLD("Gold", 100, 0xFFFEC207),
}

object Streaks {
    /** The day a moment belongs to, when the day starts [resetMinutes] after midnight. */
    fun dayOf(time: LocalDateTime, resetMinutes: Int): LocalDate =
        time.minusMinutes(resetMinutes.toLong()).toLocalDate()

    /** Only finished days count: [today] can still go over its limit. */
    fun streak(records: List<DayRecord>, today: LocalDate, met: (DayRecord) -> Boolean): Streak {
        val byDate = records.associateBy { it.date }
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (r in records.filter { it.date < today }.sortedBy { it.date }) {
            run = when {
                !met(r) -> 0
                previous != null && previous.plusDays(1) == r.date -> run + 1
                else -> 1
            }
            previous = r.date
            best = maxOf(best, run)
        }
        val alive = previous == today.minusDays(1) && byDate[today]?.let(met) != false
        return Streak(if (alive) run else 0, best)
    }

    /** The date each badge was first earned, from the reel limit streak. */
    fun earned(records: List<DayRecord>, today: LocalDate): Map<Badge, LocalDate> {
        val result = mutableMapOf<Badge, LocalDate>()
        var run = 0
        var previous: LocalDate? = null
        for (r in records.filter { it.date < today }.sortedBy { it.date }) {
            run = when {
                !r.reelsMet -> 0
                previous != null && previous.plusDays(1) == r.date -> run + 1
                else -> 1
            }
            previous = r.date
            Badge.entries.filter { run >= it.days }.forEach { result.putIfAbsent(it, r.date) }
        }
        return result
    }
}

object Export {
    fun csv(records: List<DayRecord>): String = buildString {
        append("date,reels,scrolls,seconds,estimated_bytes,reel_limit,scroll_limit\n")
        records.sortedBy { it.date }.forEach {
            append("${it.date},${it.reels},${it.swipes},${it.seconds},${it.bytes},${it.reelLimit},${it.scrollLimit}\n")
        }
    }

    fun json(records: List<DayRecord>): String =
        records.sortedBy { it.date }.joinToString(",\n", "{\"app\":\"ScrollMeter\",\"days\":[\n", "\n]}\n") {
            """{"date":"${it.date}","reels":${it.reels},"scrolls":${it.swipes},"seconds":${it.seconds},""" +
                """"estimatedBytes":${it.bytes},"reelLimit":${it.reelLimit},"scrollLimit":${it.scrollLimit}}"""
        }
}
