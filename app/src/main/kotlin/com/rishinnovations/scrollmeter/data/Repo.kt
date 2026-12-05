package com.rishinnovations.scrollmeter.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rishinnovations.scrollmeter.domain.DayRecord
import com.rishinnovations.scrollmeter.domain.Streaks
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.domain.Usage
import com.rishinnovations.scrollmeter.service.ServiceState
import java.time.LocalDate
import java.time.LocalDateTime

data class AppTotals(val reels: Int, val swipes: Int, val seconds: Long, val bytes: Long)

/** Hourly counts per app, plus one row per tracked day holding that day's limits. */
class Repo private constructor(private val context: Context) :
    SQLiteOpenHelper(context, "scrollmeter.db", null, 1) {

    val prefs = Prefs(context)

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE usage(day INTEGER, hour INTEGER, app TEXT, reels INTEGER DEFAULT 0, " +
                "swipes INTEGER DEFAULT 0, seconds INTEGER DEFAULT 0, bytes INTEGER DEFAULT 0, PRIMARY KEY(day,hour,app))",
        )
        db.execSQL("CREATE TABLE days(day INTEGER PRIMARY KEY, reel_limit INTEGER, scroll_limit INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun today(): LocalDate = Streaks.dayOf(LocalDateTime.now(), prefs.resetMinutes)

    private var markedDay = Long.MIN_VALUE

    /**
     * Marks today as tracked, only while the service is really running. A day with no row breaks
     * a streak, so time with the service off or killed never counts as staying within a limit.
     */
    @Synchronized
    fun touchDay() {
        if (ServiceState.connected) markDay()
    }

    private fun markDay() {
        val today = today().toEpochDay()
        if (today == markedDay) return
        val limits = prefs.limits
        val row = ContentValues().apply {
            put("day", today)
            put("reel_limit", limits.reels)
            put("scroll_limit", limits.scrolls)
        }
        writableDatabase.insertWithOnConflict("days", null, row, SQLiteDatabase.CONFLICT_IGNORE)
        markedDay = today
    }

    /** A changed limit applies to today as well. Earlier days keep the limit they had. */
    @Synchronized
    fun applyLimitsToToday() {
        touchDay()
        val limits = prefs.limits
        writableDatabase.execSQL(
            "UPDATE days SET reel_limit=?, scroll_limit=? WHERE day=?",
            arrayOf<Any>(limits.reels, limits.scrolls, today().toEpochDay()),
        )
    }

    @Synchronized
    fun add(target: Target, reels: Int = 0, swipes: Int = 0, seconds: Long = 0, bytes: Long = 0) {
        markDay()
        val args = arrayOf<Any>(today().toEpochDay(), LocalDateTime.now().hour, target.name)
        val db = writableDatabase
        db.beginTransaction()
        try {
        db.execSQL("INSERT OR IGNORE INTO usage(day,hour,app) VALUES(?,?,?)", args)
        db.execSQL(
            "UPDATE usage SET reels=reels+?, swipes=swipes+?, seconds=seconds+?, bytes=bytes+? " +
                "WHERE day=? AND hour=? AND app=?",
            arrayOf<Any>(reels, swipes, seconds, bytes, *args),
        )
        db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun totals(where: String, vararg args: String): AppTotals = readableDatabase.rawQuery(
        "SELECT TOTAL(reels), TOTAL(swipes), TOTAL(seconds), TOTAL(bytes) FROM usage WHERE $where",
        args,
    ).use {
        it.moveToFirst()
        AppTotals(it.getInt(0), it.getInt(1), it.getLong(2), it.getLong(3))
    }

    fun totalsFor(day: LocalDate) = totals("day=?", day.toEpochDay().toString())

    fun totalsSince(day: LocalDate, target: Target) =
        totals("day>=? AND app=?", day.toEpochDay().toString(), target.name)

    fun todayUsage(): Usage {
        val day = today()
        val total = totalsFor(day)
        val hour = totals("day=? AND hour=?", day.toEpochDay().toString(), LocalDateTime.now().hour.toString())
        return Usage(total.reels, total.swipes, total.seconds, hour.seconds, prefs.sessionReels)
    }

    /** Reels and scrolls for each hour of the day, summed since [day]. */
    fun hourly(day: LocalDate): Pair<IntArray, IntArray> {
        val reels = IntArray(24)
        val swipes = IntArray(24)
        readableDatabase.rawQuery(
            "SELECT hour, SUM(reels), SUM(swipes) FROM usage WHERE day>=? GROUP BY hour",
            arrayOf(day.toEpochDay().toString()),
        ).use {
            while (it.moveToNext()) {
                reels[it.getInt(0)] = it.getInt(1)
                swipes[it.getInt(0)] = it.getInt(2)
            }
        }
        return reels to swipes
    }

    fun records(): List<DayRecord> {
        val out = mutableListOf<DayRecord>()
        readableDatabase.rawQuery(
            "SELECT d.day, TOTAL(u.reels), TOTAL(u.swipes), TOTAL(u.seconds), TOTAL(u.bytes), d.reel_limit, d.scroll_limit " +
                "FROM days d LEFT JOIN usage u ON u.day=d.day GROUP BY d.day ORDER BY d.day",
            null,
        ).use {
            while (it.moveToNext()) {
                out += DayRecord(
                    LocalDate.ofEpochDay(it.getLong(0)), it.getInt(1), it.getInt(2),
                    it.getLong(3), it.getLong(4), it.getInt(5), it.getInt(6),
                )
            }
        }
        return out
    }

    /** Counts, streaks, badges, limits and settings all go. The service state is kept. */
    @Synchronized
    fun deleteAll() {
        Diagnostics.open(context)
        writableDatabase.execSQL("DELETE FROM usage")
        writableDatabase.execSQL("DELETE FROM days")
        val onboarded = prefs.onboarded
        prefs.raw.edit().clear().apply()
        prefs.onboarded = onboarded
        markedDay = Long.MIN_VALUE
        touchDay()
        Diagnostics.clear()
    }

    companion object {
        @Volatile private var instance: Repo? = null
        fun get(context: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(context.applicationContext).also { instance = it }
        }
    }
}
