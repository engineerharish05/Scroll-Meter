package com.rishinnovations.scrollmeter.data

import android.content.Context
import android.content.SharedPreferences
import com.rishinnovations.scrollmeter.domain.BlockMode
import com.rishinnovations.scrollmeter.domain.Limits
import com.rishinnovations.scrollmeter.domain.Target
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** All settings. The app and the accessibility service share one process, so one file is enough. */
class Prefs(context: Context) {
    val raw: SharedPreferences = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun int(key: String, default: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = raw.getInt(key, default)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) = raw.edit().putInt(key, value).apply()
    }

    private fun long(key: String) = object : ReadWriteProperty<Any?, Long> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = raw.getLong(key, 0)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) = raw.edit().putLong(key, value).apply()
    }

    private fun bool(key: String, default: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = raw.getBoolean(key, default)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) = raw.edit().putBoolean(key, value).apply()
    }

    var theme by int("theme", 1)
    var accent by int("accent", 0)
    var resetMinutes by int("reset", 0)
    var haptics by bool("haptics", true)
    var floating by bool("floating", true)
    var counterSize by int("counterSize", 0)
    var counterOpacity by int("counterOpacity", 100)
    var counterX by int("counterX", -1)
    var counterY by int("counterY", -1)
    var instagram by bool("instagram", true)
    var youtube by bool("youtube", true)
    var notifyLimit by bool("notifyLimit", true)
    var notifyBadge by bool("notifyBadge", true)
    var notifyWarn by bool("notifyWarn", true)
    var notifyStop by bool("notifyStop", true)
    var onboarded by bool("onboarded", false)
    var cooldownUntil by long("cooldownUntil")
    /** The day (epoch day, reset aware) the limits were last saved on the Limits screen. */
    var limitsSavedDay by long("limitsSavedDay")
    var sessionReels by int("sessionReels", 0)
    var sessionSeenAt by long("sessionSeenAt")

    fun watches(target: Target) = if (target == Target.INSTAGRAM) instagram else youtube

    var limits: Limits
        get() {
            val d = Limits()
            return Limits(
                raw.getInt("l.reels", d.reels),
                raw.getInt("l.scrolls", d.scrolls),
                raw.getInt("l.minutes", d.minutes),
                raw.getInt("l.hour", d.hourMinutes),
                raw.getInt("l.session", d.sessionReels),
                raw.getInt("l.cooldown", d.cooldownMinutes),
                BlockMode.entries.getOrElse(raw.getInt("l.mode", d.mode.ordinal)) { d.mode },
                raw.getBoolean("l.always", d.blockAlways),
            )
        }
        set(v) = raw.edit()
            .putInt("l.reels", v.reels).putInt("l.scrolls", v.scrolls).putInt("l.minutes", v.minutes)
            .putInt("l.hour", v.hourMinutes).putInt("l.session", v.sessionReels)
            .putInt("l.cooldown", v.cooldownMinutes).putInt("l.mode", v.mode.ordinal)
            .putBoolean("l.always", v.blockAlways).apply()
}
