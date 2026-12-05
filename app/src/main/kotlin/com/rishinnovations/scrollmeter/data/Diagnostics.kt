package com.rishinnovations.scrollmeter.data

import android.content.Context
import android.content.SharedPreferences
import com.rishinnovations.scrollmeter.domain.Target
import java.time.LocalTime

/**
 * A log for tuning detection, saved on the phone. Holds view ids and numbers only, never screen text.
 */
object Diagnostics {
    private const val LIMIT = 150
    private var prefs: SharedPreferences? = null

    fun open(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("log", Context.MODE_PRIVATE)
    }

    private fun lines(): List<String> = prefs?.getString("lines", null)?.split('\n').orEmpty()

    @Synchronized
    fun add(line: String) {
        val kept = lines().takeLast(LIMIT - 1) + "${LocalTime.now().withNano(0)} $line"
        prefs?.edit()?.putString("lines", kept.joinToString("\n"))?.apply()
    }

    fun eventFrom(target: Target) {
        val p = prefs ?: return
        val now = System.currentTimeMillis()
        if (now - p.getLong("${target.name}.event", 0) > 1_000) p.edit().putLong("${target.name}.event", now).apply()
    }

    fun playerFound(target: Target) {
        val p = prefs ?: return
        if (!p.getBoolean("${target.name}.ever", false)) p.edit().putBoolean("${target.name}.ever", true).apply()
    }

    /** Is the service hearing this app, and has it ever found the player? */
    fun status(target: Target): String {
        val p = prefs ?: return ""
        val last = p.getLong("${target.name}.event", 0)
        if (last == 0L) return "No signal from this app yet"
        val ago = (System.currentTimeMillis() - last) / 1000
        val player = if (p.getBoolean("${target.name}.ever", false)) "player has been found" else "player never found"
        return "Last signal ${ago}s ago, $player"
    }

    fun text(): String = lines().joinToString("\n")
}
