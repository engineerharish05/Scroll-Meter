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

    @Synchronized
    fun open(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("log", Context.MODE_PRIVATE)
        load()
    }

    private val lines = ArrayDeque<String>()
    private var savedAt = 0L

    private fun load() {
        lines.clear()
        prefs?.getString("lines", null)?.split('\n')?.let { lines.addAll(it) }
    }

    /** Kept in memory and written at most every few seconds, to spare the storage. */
    @Synchronized
    fun add(line: String) {
        lines.addLast("${LocalTime.now().withNano(0)} $line")
        while (lines.size > LIMIT) lines.removeFirst()
        if (System.currentTimeMillis() - savedAt > 10_000) save()
    }

    @Synchronized
    fun save() {
        savedAt = System.currentTimeMillis()
        prefs?.edit()?.putString("lines", lines.joinToString("\n"))?.apply()
    }

    @Synchronized
    fun clear() {
        lines.clear()
        prefs?.edit()?.clear()?.apply()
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

    @Synchronized
    fun text(): String = lines.joinToString("\n")
}
