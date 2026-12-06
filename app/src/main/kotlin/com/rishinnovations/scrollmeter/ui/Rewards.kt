package com.rishinnovations.scrollmeter.ui

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Badge
import com.rishinnovations.scrollmeter.domain.DayRecord
import com.rishinnovations.scrollmeter.domain.Streaks
import com.rishinnovations.scrollmeter.share.CardContent
import com.rishinnovations.scrollmeter.share.ShareCard
import java.time.LocalDate

@Composable
fun ColumnScope.RewardsScreen(repo: Repo, tick: Int, nav: Nav) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    var share by remember { mutableStateOf<Pair<String, CardContent>?>(null) }
    val palette = LocalPalette.current
    val today = repo.today()
    val records = remember(tick) { repo.records() }
    val reel = Streaks.streak(records, today) { it.reelsMet }
    val scroll = Streaks.streak(records, today) { it.scrollsMet }
    val earned = Streaks.earned(records, today)

    Header("Rewards") { nav.go(Screen.SETTINGS) }
    Choices(listOf("Streaks", "Achievements"), section) { section = it }

    if (section == 0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Panel(palette.accent, Modifier.weight(1f)) {
                Label("Reel limit streak", 13, bold = true)
                Label("${reel.current} days", 32, bold = true)
                Label("Days within limit · best ${reel.best}", 12)
            }
            Panel(Yellow, Modifier.weight(1f)) {
                Label("Scroll limit streak", 13, bold = true)
                Label("${scroll.current} days", 32, bold = true)
                Label("Days within limit · best ${scroll.best}", 12)
            }
        }
        Calendar(today, records.associateBy { it.date })
        Press("Share streaks", Modifier.fillMaxWidth(), fill = Green, size = 13) {
            share = "streaks" to CardContent(
                "My limit streaks", "${reel.current}",
                listOf("Reel limit streak: ${reel.current} days", "Scroll limit streak: ${scroll.current} days"), 0xFFFEC207,
            )
        }
    } else {
        Label("Badges are earned from your Reel limit streak.", 13)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { badge ->
                        val got = badge in earned
                        PressBox(
                            Modifier.weight(1f),
                            if (got) Color(badge.color) else palette.card,
                            selected = chosen == badge.ordinal,
                            shadow = chosen == badge.ordinal,
                            minHeight = 76,
                            onClick = { chosen = badge.ordinal },
                        ) {
                            val ink = if (got) Black else palette.ink
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Label(badge.label, 13, bold = true, color = ink)
                                if (got) {
                                    Label("Earned", 11, bold = true, color = ink)
                                } else {
                                    Bar(reel.current.toFloat() / badge.days, palette.ink, "${reel.current} of ${badge.days} days")
                                    Label("${reel.current.coerceAtMost(badge.days)}/${badge.days} days", 11, color = ink)
                                }
                            }
                        }
                    }
                }
            }
        }
        val badge = Badge.entries[chosen]
        val date = earned[badge]
        Panel(if (date != null) Color(badge.color) else null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label("${badge.label} achievement", 18, bold = true)
                    Label("Reel limit streak of ${badge.days} days", 13)
                    Label(
                        if (date != null) "Earned ${date.nice()}" else "${(badge.days - reel.current).coerceAtLeast(0)} days to go",
                        12, bold = true,
                    )
                }
                Box(
                    Modifier.size(40.dp).background(Color(badge.color), CircleShape).border(3.dp, palette.line, CircleShape)
                        .semantics { contentDescription = "${badge.label} badge" },
                    contentAlignment = Alignment.Center,
                ) { Label("${badge.days}", 12, bold = true, color = Black) }
            }
            if (date != null) {
                Press("Share achievement card", Modifier.fillMaxWidth(), fill = Blue, size = 13) {
                    share = "achievement card" to CardContent(
                        "${badge.label} badge", "${badge.days}",
                        listOf("days within my reel limit", "Earned ${date.nice()}"), badge.color,
                    )
                }
            } else {
                Label("Unlock this badge to share it.", 13)
            }
        }
    }
    share?.let { (what, content) -> ShareSheet(what, content) { share = null } }
}

@Composable
private fun Calendar(today: LocalDate, records: Map<LocalDate, DayRecord>) {
    var scrolls by rememberSaveable { mutableStateOf(false) }
    val palette = LocalPalette.current
    val first = today.minusDays((today.dayOfWeek.value % 7).toLong() + 28)
    Panel {
        Label("Streak calendar", 16, bold = true)
        Choices(listOf("Reels", "Scrolls"), if (scrolls) 1 else 0, selectedFill = Yellow, size = 13) { scrolls = it == 1 }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { Label(it, 11, center = true, modifier = Modifier.weight(1f)) }
        }
        for (week in 0 until 5) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..6) {
                    val date = first.plusDays(week * 7L + i)
                    val record = records[date]
                    val met = date <= today && record != null && (if (scrolls) record.scrollsMet else record.reelsMet)
                    val future = date > today
                    val colour = if (met) palette.accent else palette.card
                    val description = "${date.short()} " + when {
                        future -> "not yet"
                        met -> "within limit"
                        record == null -> "not tracked"
                        else -> "over limit"
                    }
                    Box(
                        Modifier.weight(1f).height(28.dp)
                            .background(if (future) Color.Transparent else colour, RoundedCornerShape(4.dp))
                            .border(2.dp, if (future) palette.line.copy(alpha = 0.25f) else palette.line, RoundedCornerShape(4.dp))
                            .semantics { contentDescription = description },
                        contentAlignment = Alignment.Center,
                    ) { Label("${date.dayOfMonth}", 11, color = if (met) Black else palette.ink) }
                }
            }
        }
        Label("${first.short()} to ${today.short()} · filled days stayed within the limit", 12)
    }
}

@Composable
private fun ShareSheet(what: String, content: CardContent, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    var png by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setGravity(Gravity.BOTTOM)
        val shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
        Column(
            Modifier.fillMaxWidth().background(palette.bg, shape).border(3.dp, palette.line, shape)
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 11.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Label("Share $what", 18, bold = true)
            Label("Image format", 13, bold = true)
            Choices(listOf("PNG", "JPG"), if (png) 0 else 1, selectedFill = Yellow, size = 13) { png = it == 0 }
            Label("Share to", 13, bold = true)
            val targets = ShareCard.apps.map { it.first to it.second } + listOf("Save to phone" to "save", "More apps" to "more")
            targets.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { (name, id) ->
                        Press(name, Modifier.weight(1f), size = 13) {
                            message = when (id) {
                                "save" -> ShareCard.saveToPhone(context, content, png)
                                "more" -> ShareCard.share(context, content, png, null).orEmpty()
                                else -> ShareCard.share(context, content, png, id).orEmpty()
                            }
                        }
                    }
                }
            }
            if (message.isNotEmpty()) Label(message, 12, bold = true)
            Press("Close", Modifier.fillMaxWidth(), fill = Yellow, size = 13, onClick = onClose)
        }
    }
}
