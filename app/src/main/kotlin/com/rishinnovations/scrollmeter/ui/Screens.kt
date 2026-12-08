package com.rishinnovations.scrollmeter.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.BlockMode
import com.rishinnovations.scrollmeter.domain.LimitLock
import com.rishinnovations.scrollmeter.domain.Limits
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.service.ServiceState
import com.rishinnovations.scrollmeter.widget.Widgets
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun number(value: Int): String = "%,d".format(Locale.getDefault(), value)

fun dataSize(bytes: Long): String =
    if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "${bytes / 1_000_000} MB"

fun hour12(h: Int): String = "${(h % 12).let { if (it == 0) 12 else it }} ${if (h < 12) "am" else "pm"}"

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")
private val shortFormat = DateTimeFormatter.ofPattern("d MMM")
fun LocalDate.nice(): String = format(dayFormat)
fun LocalDate.short(): String = format(shortFormat)

fun open(context: Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent) }.isSuccess

fun appInfo(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

@Composable
fun Logo(size: Int, border: Boolean = true) {
    val line = LocalPalette.current.line
    val shape = RoundedCornerShape(8.dp)
    Image(
        painterResource(R.drawable.logo_card),
        contentDescription = "ScrollMeter logo",
        modifier = Modifier.size(size.dp).clip(shape).then(if (border) Modifier.border(3.dp, line, shape) else Modifier),
    )
}

@Composable
fun ColumnScope.HomeScreen(repo: Repo, tick: Int, nav: Nav) {
    val context = LocalContext.current
    val on = remember(tick) { ServiceState.switchedOn(context) }
    val running = on && ServiceState.connected
    val usage = remember(tick) { repo.todayUsage() }
    val limits = remember(tick) { repo.prefs.limits }
    val palette = LocalPalette.current

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Logo(52)
            Label("ScrollMeter", 24, bold = true)
        }
        GearButton { nav.go(Screen.SETTINGS) }
    }

    if (!running) {
        Panel {
            Label("Service stopped", 16, bold = true)
            Label("Reels and scrolls are not being counted or blocked right now.")
        }
        Panel {
            Label("How to fix it", 16, bold = true)
            Label(
                if (on) "Your phone stopped the service. Switch it off and on again, and allow unrestricted battery."
                else "Turn the accessibility service back on. If it keeps stopping, allow unrestricted battery in Settings.",
            )
            Press("Turn on service", Modifier.fillMaxWidth(), selected = true, size = 15) {
                if (on) open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) else nav.go(Screen.DISCLOSURE)
            }
        }
        Panel {
            Label("Today, before it stopped", 16, bold = true)
            Label("${number(usage.reels)} reels · ${number(usage.swipes)} scrolls · ${usage.seconds / 60} min")
        }
        return
    }

    if (usage.reels == 0 && usage.swipes == 0) {
        Panel { Label("Service running", 16, bold = true); Label("Counting is on.") }
        Panel {
            Label("0", 72, bold = true)
            Label("Nothing counted yet", 18, bold = true)
            Label("Open Instagram Reels or YouTube Shorts and your first count will show here.")
        }
        Panel {
            Label("Your streaks start today", 16, bold = true)
            Label("Stay within your limits until the daily reset to earn day 1.")
            Press("Check your limits", Modifier.fillMaxWidth(), size = 15) { nav.go(Screen.LIMITS) }
        }
        return
    }

    Panel(Green) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("Service running", 15, bold = true, modifier = Modifier.weight(1f))
            Box(Modifier.size(16.dp).background(Color_White, CircleShape).border(3.dp, palette.line, CircleShape))
        }
    }
    Panel(palette.accent) {
        Label("Reels and Shorts today", 14, bold = true)
        Label(number(usage.reels), 72, bold = true)
        Bar(usage.reels.toFloat() / limits.reels, Black, "${usage.reels} of ${limits.reels} reels")
        Label(
            if (usage.reels <= limits.reels) "${limits.reels - usage.reels} left of your ${limits.reels} limit"
            else "${usage.reels - limits.reels} over your ${limits.reels} limit",
            13,
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Panel(Yellow, Modifier.weight(1f)) { Label(number(usage.swipes), 28, bold = true); Label("scrolls", 13) }
        Panel(modifier = Modifier.weight(1f)) { Label("${usage.seconds / 60} min", 28, bold = true); Label("watch time", 13) }
    }
    Panel {
        Label("Scroll limit", 14, bold = true)
        Bar(usage.swipes.toFloat() / limits.scrolls, Blue, "${usage.swipes} of ${limits.scrolls} scrolls")
        Label("${number(usage.swipes)} of ${number(limits.scrolls)}", 13)
    }
}

private val Color_White = androidx.compose.ui.graphics.Color.White

@Composable
fun ColumnScope.AnalyticsScreen(repo: Repo, tick: Int, nav: Nav) {
    var range by rememberSaveable { mutableIntStateOf(1) }
    var scrolls by rememberSaveable { mutableStateOf(false) }
    val palette = LocalPalette.current
    val today = repo.today()
    val days = listOf(1, 7, 30)[range]
    val start = today.minusDays(days - 1L)
    val records = remember(tick, range) { repo.records().associateBy { it.date } }
    val hourly = remember(tick, range) { repo.hourly(start) }
    val hours = if (scrolls) hourly.second else hourly.first
    val word = if (scrolls) "scrolls" else "reels"

    fun value(date: LocalDate) = records[date]?.let { if (scrolls) it.swipes else it.reels } ?: 0
    val bars: List<Pair<String, Int>> = when (range) {
        0 -> hours.toList().chunked(3).mapIndexed { i, h -> listOf("12a", "3a", "6a", "9a", "12p", "3p", "6p", "9p")[i] to h.sum() }
        1 -> (0..6).map { val d = start.plusDays(it.toLong()); d.dayOfWeek.name.take(1) to value(d) }
        else -> (0..5).map { block ->
            val first = start.plusDays(block * 5L)
            first.dayOfMonth.toString() to (0..4).sumOf { value(first.plusDays(it.toLong())) }
        }
    }
    val total = bars.sumOf { it.second }

    Header("Analytics") { nav.go(Screen.SETTINGS) }
    Choices(listOf("Day", "Week", "Month"), range) { range = it }
    Choices(listOf("Reels", "Scrolls"), if (scrolls) 1 else 0, selectedFill = Green, size = 13) { scrolls = it == 1 }
    Panel {
        Label(
            "${number(total)} $word " + listOf("today", "this week", "in 30 days")[range], 18, bold = true,
        )
        Label(
            listOf("${word.replaceFirstChar { it.uppercase() }} by time of day", "${start.short()} to ${today.short()}", "Last 30 days, 5 days per bar")[range],
            12,
        )
        val max = bars.maxOf { it.second }.coerceAtLeast(1)
        val chart = (112 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
        Row(Modifier.fillMaxWidth().height(chart), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bars.forEach { (label, v) ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "$label: $v $word" },
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Label(if (v >= 10_000) "${v / 1000}k" else v.toString(), 10, bold = true)
                    Box(
                        Modifier.fillMaxWidth().height(((chart.value - 40) * v / max).dp + 3.dp)
                            .background(palette.accent).border(2.dp, palette.line),
                    )
                    Label(label, 11)
                }
            }
        }
    }
    Panel {
        Label("By app", 15, bold = true)
        val per = Target.entries.map { repo.totalsSince(start, it).let { t -> if (scrolls) t.swipes else t.reels } }
        val all = per.sum().coerceAtLeast(1)
        Target.entries.forEachIndexed { i, target ->
            val pct = per[i] * 100 / all
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Label(if (target == Target.INSTAGRAM) "Instagram" else "YouTube", 14, bold = true)
                Label("$pct%", 14, bold = true)
            }
            Bar(per[i].toFloat() / all, if (i == 0) palette.accent else Blue, "${target.label} $pct%")
        }
    }
    Panel {
        Label("Busiest hours", 15, bold = true)
        val max = hours.maxOrNull()?.coerceAtLeast(1) ?: 1
        listOf("12a to 7a", "8a to 3p", "4p to 11p").forEachIndexed { row, name ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(name, 11, modifier = Modifier.widthIn(min = 62.dp))
                for (h in row * 8 until row * 8 + 8) {
                    val colour = when {
                        hours[h] == 0 -> palette.card
                        hours[h] * 2 < max -> Yellow
                        else -> palette.accent
                    }
                    Box(
                        Modifier.weight(1f).height(18.dp).background(colour).border(2.dp, palette.line)
                            .semantics { contentDescription = "Hour $h: ${hours[h]} $word" },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Low" to palette.card, "Medium" to Yellow, "High" to palette.accent).forEach { (name, colour) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(12.dp).background(colour).border(2.dp, palette.line))
                    Label(name, 11)
                }
            }
        }
        val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
        Label(if (hours[peak] == 0) "No data yet" else "Each box is one hour · peak at ${hour12(peak)}", 12)
    }
    Panel(Yellow) {
        val bytes = remember(tick, range) { Target.entries.sumOf { repo.totalsSince(start, it).bytes } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label("Data used (estimated)", 14, bold = true, modifier = Modifier.weight(1f))
            Label(dataSize(bytes), 20, bold = true)
        }
    }
}

@Composable
fun ColumnScope.LimitsScreen(repo: Repo, nav: Nav) {
    val context = LocalContext.current
    val today = remember { repo.today().toEpochDay() }
    var locked by remember { mutableStateOf(LimitLock.isLocked(repo.prefs.limitsSavedDay, today)) }
    var limits by remember { mutableStateOf(repo.prefs.limits) }
    fun commit() {
        val next = limits
        // A running cooldown ends only when the rules behind it are switched off.
        if (next.mode == BlockMode.OFF || next.cooldownMinutes == 0 || (next.hourMinutes == 0 && next.sessionReels == 0)) {
            repo.prefs.cooldownUntil = 0
        }
        repo.prefs.limits = next
        repo.prefs.limitsSavedDay = today
        repo.applyLimitsToToday()
        Widgets.refresh(context)
        locked = true
    }
    // Edits only change the draft. Nothing applies until the person saves, and a save locks the day.
    fun save(next: Limits) {
        limits = next
    }
    fun off(v: Int) = if (v == 0) "Off" else v.toString()

    Header("Limits") { nav.go(Screen.SETTINGS) }
    if (locked) {
        LockedLimits(limits, repo.prefs.resetMinutes)
        return
    }
    Panel(Yellow) {
        Label("You can save your limits once a day.", 14, bold = true)
        Label("After you save, they are locked until the daily reset.", 13)
    }
    Panel {
        Label("Daily limits", 16, bold = true)
        Stepper("Reels / Shorts", "${limits.reels}", onMinus = { save(limits.copy(reels = (limits.reels - 5).coerceAtLeast(5))) }) {
            save(limits.copy(reels = (limits.reels + 5).coerceAtMost(500)))
        }
        Stepper("Scrolls", "${limits.scrolls}", onMinus = { save(limits.copy(scrolls = (limits.scrolls - 25).coerceAtLeast(25))) }) {
            save(limits.copy(scrolls = (limits.scrolls + 25).coerceAtMost(3000)))
        }
        Stepper("Minutes", "${limits.minutes}", onMinus = { save(limits.copy(minutes = (limits.minutes - 5).coerceAtLeast(5))) }) {
            save(limits.copy(minutes = (limits.minutes + 5).coerceAtMost(720)))
        }
    }
    Panel {
        Label("Custom limits", 16, bold = true)
        Stepper("Per hour (min)", off(limits.hourMinutes), onMinus = { save(limits.copy(hourMinutes = (limits.hourMinutes - 5).coerceAtLeast(0))) }) {
            save(limits.copy(hourMinutes = (limits.hourMinutes + 5).coerceAtMost(60)))
        }
        Stepper("Per session (reels)", off(limits.sessionReels), onMinus = { save(limits.copy(sessionReels = (limits.sessionReels - 5).coerceAtLeast(0))) }) {
            save(limits.copy(sessionReels = (limits.sessionReels + 5).coerceAtMost(200)))
        }
        Stepper("Cooldown (min)", off(limits.cooldownMinutes), onMinus = { save(limits.copy(cooldownMinutes = (limits.cooldownMinutes - 1).coerceAtLeast(0))) }) {
            save(limits.copy(cooldownMinutes = (limits.cooldownMinutes + 1).coerceAtMost(120)))
        }
        Label("Custom limits can go down to Off. Per hour is capped at 60 minutes. Cooldown is the wait after a block.", 12)
    }
    Label("Blocking mode", 16, bold = true)
    val details = listOf("Count only", "Hide the Reels or Shorts icon", "Leave the screen when it opens", "Cover and auto-back")
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BlockMode.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { mode ->
                    PressBox(
                        Modifier.weight(1f),
                        if (mode == limits.mode) Yellow else LocalPalette.current.card,
                        selected = mode == limits.mode,
                        minHeight = 64,
                        onClick = { save(limits.copy(mode = mode)) },
                    ) {
                        val ink = if (mode == limits.mode) Black else LocalPalette.current.ink
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Label(mode.label, 14, bold = true, color = ink, center = true)
                            Label(details[mode.ordinal], 11, color = ink, center = true)
                        }
                    }
                }
            }
        }
    }
    if (limits.mode == BlockMode.OFF) {
        Label("Blocking is off. Reels and scrolls are still counted.", 13)
    } else {
        Choices(listOf("Block always", "After limit"), if (limits.blockAlways) 0 else 1, selectedFill = Green) {
            save(limits.copy(blockAlways = it == 0))
        }
    }
    Press("Save limits", Modifier.fillMaxWidth(), selected = true, size = 15) { commit() }

}


/** The limits as plain text once they are saved for the day. */
@Composable
private fun LockedLimits(limits: Limits, resetMinutes: Int) {
    fun off(v: Int) = if (v == 0) "Off" else v.toString()
    Panel(Yellow) {
        Label("Limits are locked", 16, bold = true)
        Label("You saved them today. You can change them again after the daily reset at ${hour12(resetMinutes / 60)}.", 13)
    }
    Panel {
        Label("Daily limits", 16, bold = true)
        LockedRow("Reels / Shorts", "${limits.reels}")
        LockedRow("Scrolls", "${limits.scrolls}")
        LockedRow("Minutes", "${limits.minutes}")
    }
    Panel {
        Label("Custom limits", 16, bold = true)
        LockedRow("Per hour (min)", off(limits.hourMinutes))
        LockedRow("Per session (reels)", off(limits.sessionReels))
        LockedRow("Cooldown (min)", off(limits.cooldownMinutes))
    }
    Panel {
        Label("Blocking mode", 16, bold = true)
        LockedRow("Mode", limits.mode.label)
        LockedRow("When", if (limits.blockAlways) "Block always" else "After limit")
    }
}

@Composable
private fun LockedRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(label, 14, bold = true, modifier = Modifier.weight(1f))
        Label(value, 14)
    }
}
