package com.rishinnovations.scrollmeter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Badge
import com.rishinnovations.scrollmeter.domain.Streaks
import com.rishinnovations.scrollmeter.share.CardContent
import com.rishinnovations.scrollmeter.share.ShareCard
import java.time.YearMonth

@Composable
fun ColumnScope.RewardsScreen(repo: Repo, tick: Int) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var share by remember { mutableStateOf<CardContent?>(null) }
    val today = repo.today()
    val records = remember(tick) { repo.records() }
    val reel = Streaks.streak(records, today) { it.reelsMet }
    val scroll = Streaks.streak(records, today) { it.scrollsMet }
    val earned = Streaks.earned(records, today)

    Label("Rewards", 28, bold = true)
    Choices(listOf("Streaks", "Achievements"), section) { section = it }

    if (section == 0) {
        Panel(Orange) {
            Label("Reel limit streak", 14, bold = true)
            Label("${reel.current} days", 34, bold = true)
            Label("Best ${reel.best}")
        }
        Panel(Yellow) {
            Label("Scroll limit streak", 14, bold = true)
            Label("${scroll.current} days", 34, bold = true)
            Label("Best ${scroll.best}")
        }
        Label("A day counts once it is over, the service ran that day and you stayed within the limit.", 12)
        Calendar(repo, records.associateBy { it.date })
        Press("Share streaks", fill = LocalPalette.current.accent) {
            share = CardContent(
                "My limit streaks", "${reel.current}",
                listOf("Reel limit streak: ${reel.current} days", "Scroll limit streak: ${scroll.current} days"), 0xFFFEC207,
            )
        }
    } else {
        var chosen by rememberSaveable { mutableIntStateOf(0) }
        Label("Badges are earned from your Reel limit streak.", 13, bold = true)
        Badge.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { badge ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Medal(badge, badge in earned)
                        Press(badge.label, selected = chosen == badge.ordinal) { chosen = badge.ordinal }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        val badge = Badge.entries[chosen]
        val date = earned[badge]
        Panel(if (date != null) Color(badge.color) else null) {
            Label("${badge.label} achievement", 18, bold = true)
            Label("Reel limit streak of ${badge.days} days")
            Label(
                if (date != null) "Earned ${date.nice()}" else "${(badge.days - reel.current).coerceAtLeast(0)} days to go",
                bold = true,
            )
        }
        if (date != null) {
            Press("Share achievement card", fill = LocalPalette.current.accent) {
                share = CardContent(
                    "${badge.label} badge", "${badge.days}",
                    listOf("days within my reel limit", "Earned ${date.nice()}"), badge.color,
                )
            }
        }
    }
    share?.let { ShareDialog(it) { share = null } }
}

@Composable
private fun Medal(badge: Badge, earned: Boolean) {
    val ink = LocalPalette.current.ink
    Box(
        Modifier.height(64.dp).fillMaxWidth(0.5f)
            .background(if (earned) Color(badge.color) else LocalPalette.current.card, CircleShape)
            .border(3.dp, ink, CircleShape)
            .semantics { contentDescription = "${badge.label} ${if (earned) "earned" else "locked"}" },
        contentAlignment = Alignment.Center,
    ) {
        Label(if (earned) "${badge.days}" else "Locked", if (earned) 22 else 11, bold = true, color = if (earned) Black else ink)
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Calendar(repo: Repo, records: Map<java.time.LocalDate, com.rishinnovations.scrollmeter.domain.DayRecord>) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var scrolls by rememberSaveable { mutableStateOf(false) }
    val today = repo.today()
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    Panel {
        Label("Streak calendar", 16, bold = true)
        Choices(listOf("Reels", "Scrolls"), if (scrolls) 1 else 0) { scrolls = it == 1 }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Press("<", Modifier.weight(1f), description = "Previous month") { offset-- }
            Label("${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}", bold = true, center = true, modifier = Modifier.weight(3f))
            Press(">", Modifier.weight(1f), description = "Next month", enabled = offset < 0) { offset++ }
        }
        val blanks = month.atDay(1).dayOfWeek.value % 7
        val cells: List<Int?> = List(blanks) { null } + (1..month.lengthOfMonth()).toList()
        Row { listOf("S", "M", "T", "W", "T", "F", "S").forEach { Label(it, 11, center = true, modifier = Modifier.weight(1f)) } }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (i in 0..6) {
                    val day = week.getOrNull(i)
                    val date = day?.let { month.atDay(it) }
                    val record = date?.let { records[it] }
                    val met = record?.let { if (scrolls) it.scrollsMet else it.reelsMet }
                    val colour = when {
                        date == null || met == null -> Color.Transparent
                        !met -> Orange
                        date == today -> Yellow
                        else -> Green
                    }
                    Box(Modifier.weight(1f).height(30.dp).background(colour), contentAlignment = Alignment.Center) {
                        if (day != null) Label("$day", 11, color = if (colour == Color.Transparent) LocalPalette.current.ink else Black)
                    }
                }
            }
        }
        Label("Green: within limit. Orange: over. Yellow: today so far.", 11)
    }
}

@Composable
private fun ShareDialog(content: CardContent, onClose: () -> Unit) {
    val context = LocalContext.current
    var png by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = LocalPalette.current.bg,
        title = { Text("Share", color = LocalPalette.current.ink) },
        confirmButton = { Press("Close", Modifier.fillMaxWidth(), onClick = onClose) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choices(listOf("PNG", "JPG"), if (png) 0 else 1) { png = it == 0 }
                ShareCard.apps.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (name, pkg) ->
                            Press(name, Modifier.weight(1f)) { message = ShareCard.share(context, content, png, pkg).orEmpty() }
                        }
                    }
                }
                Press("Save to phone") { message = ShareCard.saveToPhone(context, content, png) }
                Press("More apps") { message = ShareCard.share(context, content, png, null).orEmpty() }
                if (message.isNotEmpty()) Label(message, bold = true)
            }
        },
    )
}
