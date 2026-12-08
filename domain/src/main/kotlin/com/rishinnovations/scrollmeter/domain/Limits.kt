package com.rishinnovations.scrollmeter.domain

enum class BlockMode(val label: String) {
    OFF("Off"), COVER("Cover"), BACK("Auto-back"), BOTH("Both");

    val covers get() = this == COVER || this == BOTH
    val goesBack get() = this == BACK || this == BOTH
}

/** A value of 0 turns that custom limit off. A cooldown of 0 means "until the daily reset". */
data class Limits(
    val reels: Int = 50,
    val scrolls: Int = 300,
    val minutes: Int = 45,
    val hourMinutes: Int = 15,
    val sessionReels: Int = 20,
    val cooldownMinutes: Int = 10,
    val mode: BlockMode = BlockMode.BOTH,
    val blockAlways: Boolean = false,
)

data class Usage(
    val reels: Int = 0,
    val swipes: Int = 0,
    val seconds: Long = 0,
    val hourSeconds: Long = 0,
    val sessionReels: Int = 0,
)

enum class BlockReason(val title: String) {
    ALWAYS("Reels and Shorts are blocked"),
    DAILY_REELS("Reel limit reached"),
    DAILY_SCROLLS("Scroll limit reached"),
    DAILY_MINUTES("Time limit reached"),
    HOURLY("Hourly limit reached"),
    SESSION("Session limit reached"),
    COOLDOWN("Cooling down"),
}

/** [untilMs] is null when the block lasts until the daily reset or the settings change. */
data class Block(val reason: BlockReason, val untilMs: Long? = null)

data class Decision(val block: Block?, val cooldownUntilMs: Long, val sessionEnded: Boolean = false)

object Blocker {
    /**
     * @param cooldownUntilMs the cooldown already running, or 0.
     * Daily limits block until the reset. Hourly and session limits start a cooldown.
     */
    fun decide(limits: Limits, usage: Usage, nowMs: Long, cooldownUntilMs: Long): Decision {
        if (limits.mode == BlockMode.OFF) return Decision(null, 0)
        if (limits.blockAlways) return Decision(Block(BlockReason.ALWAYS), 0)
        val daily = when {
            usage.reels >= limits.reels -> BlockReason.DAILY_REELS
            usage.swipes >= limits.scrolls -> BlockReason.DAILY_SCROLLS
            usage.seconds >= limits.minutes * 60L -> BlockReason.DAILY_MINUTES
            else -> null
        }
        if (daily != null) return Decision(Block(daily), cooldownUntilMs)
        // Never longer than one cooldown from now, even if the phone clock was moved back.
        val running = minOf(cooldownUntilMs, nowMs + limits.cooldownMinutes * 60_000L)
        if (running > nowMs) return Decision(Block(BlockReason.COOLDOWN, running), running)
        val custom = when {
            limits.hourMinutes > 0 && usage.hourSeconds >= limits.hourMinutes * 60L -> BlockReason.HOURLY
            limits.sessionReels > 0 && usage.sessionReels >= limits.sessionReels -> BlockReason.SESSION
            else -> null
        } ?: return Decision(null, 0)
        if (limits.cooldownMinutes == 0) return Decision(Block(custom), 0)
        val until = nowMs + limits.cooldownMinutes * 60_000L
        return Decision(Block(custom, until), until, sessionEnded = true)
    }
}

/** Limits may be saved once per day. After a save they stay locked until the daily reset moves the day on. */
object LimitLock {
    /** [lockedDay] is the day the limits were last saved (0 when never). [today] respects the reset time. */
    fun isLocked(lockedDay: Long, today: Long): Boolean = lockedDay != 0L && lockedDay == today
}
