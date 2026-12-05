package com.rishinnovations.scrollmeter

import android.content.Context
import com.rishinnovations.scrollmeter.domain.CountDelta
import com.rishinnovations.scrollmeter.domain.Target
import java.time.LocalDate

data class Counts(val reels: Int, val swipes: Int)

/** Today's counts, kept on the phone. Phase 2 replaces this with a database. */
class CountStore(context: Context) {
    private val prefs = context.getSharedPreferences("counts", Context.MODE_PRIVATE)

    private fun key(target: Target, kind: String) = "${LocalDate.now()}.${target.name}.$kind"

    fun today(target: Target) = Counts(
        prefs.getInt(key(target, "reels"), 0),
        prefs.getInt(key(target, "swipes"), 0),
    )

    fun add(target: Target, delta: CountDelta) {
        if (delta.reels == 0 && delta.swipes == 0) return
        val now = today(target)
        prefs.edit()
            .putInt(key(target, "reels"), now.reels + delta.reels)
            .putInt(key(target, "swipes"), now.swipes + delta.swipes)
            .apply()
        Diagnostics.add("${target.name} +reels=${delta.reels} +scrolls=${delta.swipes}")
    }

    fun reset() = prefs.edit().clear().apply()
}

/**
 * In-memory log for tuning detection. Holds view ids and numbers only,
 * never screen text, and is lost when the app process stops.
 */
object Diagnostics {
    private const val LIMIT = 200
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(line: String) {
        if (lines.size == LIMIT) lines.removeFirst()
        lines.addLast(line)
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}
