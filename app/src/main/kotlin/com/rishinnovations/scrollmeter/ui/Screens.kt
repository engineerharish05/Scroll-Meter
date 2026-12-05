package com.rishinnovations.scrollmeter.ui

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rishinnovations.scrollmeter.R
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.BlockMode
import com.rishinnovations.scrollmeter.domain.Limits
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.service.ServiceState
import com.rishinnovations.scrollmeter.widget.Widgets
import java.time.format.DateTimeFormatter
import java.util.Locale

fun number(value: Int): String = "%,d".format(Locale.getDefault(), value)

fun dataSize(bytes: Long): String =
    if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "${bytes / 1_000_000} MB"

@Composable
fun Logo(size: Int) = Image(
    painterResource(R.drawable.ic_launcher_foreground),
    contentDescription = "ScrollMeter logo",
    modifier = Modifier.size(size.dp),
)

@Composable
fun ColumnScope.HomeScreen(repo: Repo, tick: Int, nav: Nav) {
    val context = LocalContext.current
    val on = remember(tick) { ServiceState.switchedOn(context) }
    val usage = remember(tick) { repo.todayUsage() }
    val limits = remember(tick) { repo.prefs.limits }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Logo(52)
        Label("ScrollMeter", 24, bold = true, modifier = Modifier.weight(1f))
        Press("Settings", Modifier.widthIn(min = 88.dp)) { nav.go(Screen.SETTINGS) }
    }
    when {
        !on -> Panel(Orange) {
            Label("Service stopped", 18, bold = true)
            Label("Reels and scrolls are not being counted or blocked.")
            Press("Turn on service", fill = Color.White) { nav.go(Screen.DISCLOSURE) }
        }
        !ServiceState.connected -> Panel(Yellow) {
            Label("Service switched on but not running", 16, bold = true)
            Label("Your phone stopped it. Switch it off and on again, then allow background activity under Settings, Permissions.")
            Press("Open accessibility settings", fill = Color.White) {
                open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        else -> Panel(Green) { Label("Service running", 16, bold = true) }
    }
    Panel {
        Label(number(usage.reels), 56, bold = true)
        Label("reels today", 16)
        Progress(
            if (usage.reels <= limits.reels) "${limits.reels - usage.reels} left of your ${limits.reels} limit"
            else "${usage.reels - limits.reels} over your ${limits.reels} limit",
            usage.reels, limits.reels,
        )
    }
    Panel(Yellow) {
        Label("${number(usage.swipes)} scrolls today", 18, bold = true)
        Label("${usage.seconds / 60} min watched")
    }
    Panel { Progress("Scroll limit: ${usage.swipes} of ${limits.scrolls}", usage.swipes, limits.scrolls) }
    if (usage.reels == 0 && usage.swipes == 0 && on) {
        Panel {
            Label("Nothing counted yet", 16, bold = true)
            Label("Open Instagram Reels or YouTube Shorts and your first count will show here.")
        }
    }
}

@Composable
fun ColumnScope.AnalyticsScreen(repo: Repo, tick: Int) {
    var range by rememberSaveable { mutableIntStateOf(1) }
    var scrolls by rememberSaveable { mutableStateOf(false) }
    val today = repo.today()
    val days = listOf(1, 7, 30)[range]
    val start = today.minusDays(days - 1L)
    val records = remember(tick, range) { repo.records().associateBy { it.date } }
    val hourly = remember(tick, range) { repo.hourly(start) }
    val hours = if (scrolls) hourly.second else hourly.first
    val word = if (scrolls) "scrolls" else "reels"

    fun value(date: java.time.LocalDate) = records[date]?.let { if (scrolls) it.swipes else it.reels } ?: 0
    val bars: List<Pair<String, Int>> = when (range) {
        // Day view: three hour blocks, starting at midnight.
        0 -> hours.toList().chunked(3).mapIndexed { i, h -> "${i * 3}h" to h.sum() }
        1 -> (0..6).map { val d = start.plusDays(it.toLong()); d.dayOfWeek.name.take(1) to value(d) }
        else -> (0..5).map { block ->
            val first = start.plusDays(block * 5L)
            first.dayOfMonth.toString() to (0..4).sumOf { value(first.plusDays(it.toLong())) }
        }
    }

    Label("Analytics", 28, bold = true)
    Choices(listOf("Day", "Week", "Month"), range) { range = it }
    Choices(listOf("Reels", "Scrolls"), if (scrolls) 1 else 0) { scrolls = it == 1 }
    Panel {
        Label("${number(bars.sumOf { it.second })} $word", 22, bold = true)
        Label(
            listOf("Today, by time of day", "Last 7 days, per day", "Last 30 days, per 5 days")[range], 12,
        )
        val max = bars.maxOf { it.second }.coerceAtLeast(1)
        val chartHeight = 120.dp + (40 * LocalDensity.current.fontScale).dp
        Row(Modifier.fillMaxWidth().height(chartHeight), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            bars.forEach { (label, v) ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "$label: $v $word" },
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Label(if (v >= 10_000) "${v / 1000}k" else v.toString(), 10, bold = true)
                    Box(
                        Modifier.fillMaxWidth().height((110f * v / max).dp + 3.dp)
                            .background(LocalPalette.current.accent).border(2.dp, LocalPalette.current.ink),
                    )
                    Label(label, 10)
                }
            }
        }
    }
    Panel {
        Label("By app", 16, bold = true)
        Target.entries.forEach { target ->
            val t = remember(tick, range) { repo.totalsSince(start, target) }
            val mine = if (scrolls) t.swipes else t.reels
            val all = bars.sumOf { it.second }.coerceAtLeast(1)
            Progress("${target.label}: ${number(mine)} $word", mine, all)
        }
    }
    Panel {
        Label("Busiest hours", 16, bold = true)
        val max = hours.maxOrNull()?.coerceAtLeast(1) ?: 1
        listOf("12a to 7a", "8a to 3p", "4p to 11p").forEachIndexed { row, name ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Label(name, 11, modifier = Modifier.widthIn(min = 66.dp))
                for (h in row * 8 until row * 8 + 8) {
                    val colour = when {
                        hours[h] == 0 -> LocalPalette.current.card
                        hours[h] * 2 < max -> Yellow
                        else -> LocalPalette.current.accent
                    }
                    Box(
                        Modifier.weight(1f).height(20.dp).background(colour).border(2.dp, LocalPalette.current.ink)
                            .semantics { contentDescription = "Hour $h: ${hours[h]} $word" },
                    )
                }
            }
        }
        val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
        Label(if (hours[peak] == 0) "No data yet" else "Each box is one hour. Peak at $peak:00", 12, bold = true)
    }
    Panel(Blue) {
        val bytes = remember(tick, range) { Target.entries.sumOf { repo.totalsSince(start, it).bytes } }
        Label("Data used while watching (estimate)", 13, bold = true)
        Label(dataSize(bytes), 24, bold = true)
    }
}

@Composable
fun ColumnScope.LimitsScreen(repo: Repo) {
    var limits by remember { mutableStateOf(repo.prefs.limits) }
    val context = LocalContext.current
    fun save(next: Limits) {
        // A running cooldown ends only when the rules behind it are switched off.
        if (next.mode == BlockMode.OFF || next.cooldownMinutes == 0 || (next.hourMinutes == 0 && next.sessionReels == 0)) {
            repo.prefs.cooldownUntil = 0
        }
        limits = next
        repo.prefs.limits = next
        repo.applyLimitsToToday()
        Widgets.refresh(context)
    }
    fun off(v: Int) = if (v == 0) "Off" else v.toString()

    Label("Limits", 28, bold = true)
    Panel {
        Label("Daily limits", 16, bold = true)
        Stepper("Reels", "${limits.reels}", { save(limits.copy(reels = (limits.reels - 5).coerceAtLeast(5))) }) {
            save(limits.copy(reels = (limits.reels + 5).coerceAtMost(500)))
        }
        Stepper("Scrolls", "${limits.scrolls}", { save(limits.copy(scrolls = (limits.scrolls - 25).coerceAtLeast(25))) }) {
            save(limits.copy(scrolls = (limits.scrolls + 25).coerceAtMost(3000)))
        }
        Stepper("Minutes", "${limits.minutes}", { save(limits.copy(minutes = (limits.minutes - 5).coerceAtLeast(5))) }) {
            save(limits.copy(minutes = (limits.minutes + 5).coerceAtMost(720)))
        }
    }
    Panel {
        Label("Custom limits", 16, bold = true)
        Stepper("Per hour (min)", off(limits.hourMinutes), { save(limits.copy(hourMinutes = (limits.hourMinutes - 5).coerceAtLeast(0))) }) {
            save(limits.copy(hourMinutes = (limits.hourMinutes + 5).coerceAtMost(60)))
        }
        Stepper("Per session (reels)", off(limits.sessionReels), { save(limits.copy(sessionReels = (limits.sessionReels - 5).coerceAtLeast(0))) }) {
            save(limits.copy(sessionReels = (limits.sessionReels + 5).coerceAtMost(200)))
        }
        Stepper("Cooldown (min)", off(limits.cooldownMinutes), { save(limits.copy(cooldownMinutes = (limits.cooldownMinutes - 1).coerceAtLeast(0))) }) {
            save(limits.copy(cooldownMinutes = (limits.cooldownMinutes + 1).coerceAtMost(120)))
        }
        Label("With cooldown off, an hourly or session limit blocks only while it is exceeded.", 12)
    }
    Panel {
        Label("Blocking mode", 16, bold = true)
        Choices(BlockMode.entries.map { it.label }, limits.mode.ordinal, perRow = 2) {
            save(limits.copy(mode = BlockMode.entries[it]))
        }
        if (limits.mode == BlockMode.OFF) {
            Label("Blocking is off. Reels and scrolls are still counted.", 13)
        } else {
            Choices(listOf("Block always", "After limit"), if (limits.blockAlways) 0 else 1) {
                save(limits.copy(blockAlways = it == 0))
            }
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")
fun java.time.LocalDate.nice(): String = format(dayFormat)

fun open(context: android.content.Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent) }.isSuccess

fun appInfo(context: android.content.Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
