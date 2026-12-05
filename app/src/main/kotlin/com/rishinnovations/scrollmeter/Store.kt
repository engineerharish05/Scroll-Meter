package com.rishinnovations.scrollmeter

import android.content.Context
import android.content.SharedPreferences
import com.rishinnovations.scrollmeter.domain.CountDelta
import com.rishinnovations.scrollmeter.domain.Target
import java.time.LocalDate
import java.time.LocalTime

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
 * A log for tuning detection, saved on the phone so it survives the app being stopped.
 * Holds view ids and numbers only, never screen text.
 */
object Diagnostics {
    private const val LIMIT = 150
    private val lines = ArrayDeque<String>()
    private var prefs: SharedPreferences? = null

    @Synchronized
    fun open(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("log", Context.MODE_PRIVATE)
        prefs = p
        p.getString("lines", null)?.split('\n')?.let { lines.addAll(0, it) }
    }

    @Synchronized
    fun add(line: String) {
        while (lines.size >= LIMIT) lines.removeFirst()
        lines.addLast("${LocalTime.now().withNano(0)} $line")
        prefs?.edit()?.putString("lines", lines.joinToString("\n"))?.apply()
    }

    fun eventFrom(target: Target) {
        val p = prefs ?: return
        val now = System.currentTimeMillis()
        if (now - p.getLong("${target.name}.event", 0) > 1_000) p.edit().putLong("${target.name}.event", now).apply()
    }

    fun playerFound(target: Target, found: Boolean) {
        val p = prefs ?: return
        if (p.getBoolean("${target.name}.found", false) != found) p.edit().putBoolean("${target.name}.found", found).apply()
        if (found) p.edit().putBoolean("${target.name}.ever", true).apply()
    }

    /** One line for the screen: is the service hearing this app, and has it found the player? */
    fun status(target: Target): String {
        val p = prefs ?: return ""
        val last = p.getLong("${target.name}.event", 0)
        if (last == 0L) return "No signal from this app yet"
        val ago = (System.currentTimeMillis() - last) / 1000
        val player = if (p.getBoolean("${target.name}.ever", false)) "player has been found" else "player never found"
        return "Last signal ${ago}s ago, $player"
    }

    @Synchronized
    fun clear() {
        lines.clear()
        prefs?.edit()?.clear()?.apply()
    }

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}
