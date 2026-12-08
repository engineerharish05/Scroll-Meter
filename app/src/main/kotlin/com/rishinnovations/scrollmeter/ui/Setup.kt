package com.rishinnovations.scrollmeter.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import androidx.compose.ui.unit.dp
import com.rishinnovations.scrollmeter.data.Diagnostics
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Export
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.service.ServiceState
import com.rishinnovations.scrollmeter.widget.Widgets

const val BUG_EMAIL = "rishinnovations@gmail.com"
const val DONATE_URL = "https://buymeacoffee.com/engineerharish"

@Composable
fun ColumnScope.WelcomeScreen(nav: Nav) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(220, border = false) }
    Label("Take your time back", 28, bold = true, center = true, modifier = Modifier.fillMaxWidth())
    listOf(
        "Turn on accessibility" to "Reads screen layout to count and block. Nothing leaves your phone.",
        "Allow restricted settings" to "Needed for apps installed outside the Play Store.",
        "Allow notifications" to "Optional limit and streak alerts.",
        "Keep it running" to "Battery steps for your phone brand.",
    ).forEachIndexed { i, (title, text) ->
        Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(36.dp).background(Yellow, CircleShape).border(3.dp, LocalPalette.current.line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Label("${i + 1}", 14, bold = true, color = Black) }
                Column(Modifier.weight(1f)) { Label(title, 14, bold = true); Label(text, 12) }
            }
        }
    }
    Press("Get started", Modifier.fillMaxWidth(), selected = true) { nav.go(Screen.GUIDE) }
}

private val guide = listOf(
    Triple("Home", "Your day at a glance", listOf("Reels and scrolls today", "Watch time and limit progress", "Check the service is running")),
    Triple("Analytics", "See your habits", listOf("Switch between reels and scrolls", "View day, week, month and data used", "Find your busiest hours")),
    Triple("Limits", "Set your own rules", listOf("Daily, hourly and session limits", "Choose cover, auto-back or both", "Set a cooldown after a block")),
    Triple("Rewards", "Keep your streaks", listOf("Stay within limits to build a streak", "Earn badges from Bronze to Gold", "Share streaks and achievement cards")),
    Triple("Overlay and Settings", "Make it yours", listOf("Drag the floating counter anywhere", "Change its size and transparency", "Pick theme, accent and permissions")),
)

@Composable
fun ColumnScope.GuideScreen(nav: Nav) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val palette = LocalPalette.current
    val (where, title, points) = guide[step]
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Label("${step + 1} of ${guide.size}", 14, bold = true)
        Press("Skip", Modifier.widthIn(min = 70.dp)) { nav.go(Screen.DISCLOSURE) }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Logo(140) }
    Panel(listOf(palette.accent, Yellow, Blue, Green, Yellow)[step], gap = 10) {
        Label(where, 13, bold = true)
        Label(title, 28, bold = true)
        points.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).background(Black))
                Label(it, 16)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        guide.indices.forEach { i ->
            Box(
                Modifier.padding(horizontal = 4.dp).size(14.dp).background(if (i == step) palette.ink else palette.card, RoundedCornerShape(3.dp))
                    .border(2.dp, palette.line, RoundedCornerShape(3.dp)),
            )
        }
    }
    val last = step == guide.lastIndex
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (step > 0) Press("Back", Modifier.weight(1f), size = 16) { step-- }
        if (!last) Press("Next", Modifier.weight(1f), selected = true, size = 16) { step++ }
        else Press("Set up", Modifier.weight(1f), fill = Green, size = 16) { nav.go(Screen.DISCLOSURE) }
    }
}

@Composable
fun ColumnScope.DisclosureScreen(repo: Repo, tick: Int, nav: Nav) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    var agreed by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    val on = remember(tick, resumed) { ServiceState.switchedOn(context) }
    val next = if (repo.prefs.onboarded) Screen.HOME else Screen.FIRST_LIMITS

    Label("Before you turn on accessibility", 26, bold = true)
    Panel { Label("What ScrollMeter reads", 16, bold = true); Label("Which supported app is open, and the screen layout that shows a Reel or Short and when you scroll.") }
    Panel { Label("What it does with it", 16, bold = true); Label("Counts reels and scrolls, shows the floating counter, covers the Reels or Shorts icon and goes back when you choose blocking.") }
    Panel { Label("What it never does", 16, bold = true); Label("It does not save messages, captions, passwords or screenshots, and nothing is sent off your phone.") }
    if (on) {
        Panel(Green) { Label("Accessibility is on", 16, bold = true) }
        Press("Continue", Modifier.fillMaxWidth(), selected = true, size = 15) { nav.go(next) }
        return
    }
    PressBox(Modifier.fillMaxWidth(), palette.card, selected = agreed, minHeight = 48, onClick = { agreed = !agreed }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(24.dp).background(if (agreed) Green else palette.card, RoundedCornerShape(4.dp))
                    .border(3.dp, palette.line, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) { if (agreed) Label("✓", 14, bold = true, color = Black) }
            Label("I understand and agree", 15, bold = true)
        }
    }
    if (agreed) {
        Panel {
            Label("Greyed out or restricted?", 14, bold = true)
            Label("Open App info, tap the three dots, choose Allow restricted settings, then come back.", 13)
            Press("Open App info", Modifier.fillMaxWidth()) { open(context, appInfo(context)) }
        }
    }
    Press("Open accessibility settings", Modifier.fillMaxWidth(), selected = true, enabled = agreed, size = 15) {
        open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    if (!agreed) Label("Tick the box to continue.", 13)
    Press("Not now", Modifier.fillMaxWidth(), size = 15) { nav.go(next) }
}

@Composable
fun ColumnScope.FirstLimitsScreen(repo: Repo, nav: Nav) {
    val context = LocalContext.current
    val start = remember { repo.prefs.limits }
    var reels by rememberSaveable { mutableIntStateOf(start.reels) }
    var scrolls by rememberSaveable { mutableIntStateOf(start.scrolls) }
    var minutes by rememberSaveable { mutableIntStateOf(start.minutes) }
    var notify by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify = it }

    Label("Set your first limits", 28, bold = true)
    Label("After this you can change your limits once a day.", 15)
    Panel { Stepper("Reels per day", "$reels", wide = true, onMinus = { reels = (reels - 5).coerceAtLeast(5) }) { reels = (reels + 5).coerceAtMost(500) } }
    Panel { Stepper("Scrolls per day", "$scrolls", wide = true, onMinus = { scrolls = (scrolls - 25).coerceAtLeast(25) }) { scrolls = (scrolls + 25).coerceAtMost(3000) } }
    Panel { Stepper("Minutes per day", "$minutes", wide = true, onMinus = { minutes = (minutes - 5).coerceAtLeast(5) }) { minutes = (minutes + 5).coerceAtMost(720) } }
    if (!notify) Press("Allow limit and badge notifications", Modifier.fillMaxWidth(), size = 15) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Press("Save limits", Modifier.fillMaxWidth(), selected = true, size = 15) {
        repo.prefs.limits = repo.prefs.limits.copy(reels = reels, scrolls = scrolls, minutes = minutes)
        repo.applyLimitsToToday()
        Widgets.refresh(context)
        nav.go(Screen.HOME)
    }
    Press("Skip for now", Modifier.fillMaxWidth(), size = 15) { nav.go(Screen.HOME) }
}

/** Where each maker usually hides the background activity switch. Menu names vary by version. */
private fun batteryTip(maker: String): String = when (maker.lowercase()) {
    "realme", "oppo", "oneplus" -> "App info, Battery usage: allow background activity. Also lock ScrollMeter in recent apps."
    "xiaomi", "redmi", "poco" -> "App info: turn on Autostart, and set Battery saver to No restrictions."
    "vivo", "iqoo" -> "Battery settings: allow high background power use. Also allow Autostart."
    "samsung" -> "App info, Battery: choose Unrestricted. Remove ScrollMeter from sleeping apps."
    "huawei", "honor" -> "App launch settings: manage ScrollMeter manually and allow all three options."
    else -> "App info, Battery: choose Unrestricted or allow background activity."
}

@Composable
private fun SettingRow(label: String, value: String, on: Boolean?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(label, 14, bold = true, modifier = Modifier.weight(1f))
        // A switch is green when on. A cycling choice always shows the accent.
        Press(value, Modifier.widthIn(min = 99.dp), fill = if (on == true) Green else null, selected = if (on == null) true else null, description = "$label: $value", onClick = onClick)
    }
}

@Composable
fun ColumnScope.SettingsScreen(repo: Repo, tick: Int, nav: Nav, onLook: () -> Unit) {
    val context = LocalContext.current
    val prefs = repo.prefs
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var changes by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    changes.let { }
    fun change(block: () -> Unit) {
        block()
        changes++
        onLook()
    }

    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            open(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        changes++
    }
    fun export(uri: Uri?, content: () -> String) {
        if (uri == null) return
        message = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(content().toByteArray()) }
            "Exported"
        }.getOrDefault("Export failed")
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it) { Export.csv(repo.records()) } }
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { export(it) { Export.json(repo.records()) } }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label("Settings", 28, bold = true, modifier = Modifier.weight(1f))
        Press("Back", Modifier.widthIn(min = 70.dp)) { nav.back() }
    }
    Choices(listOf("General", "Alerts", "Permissions", "Data", "About"), tab, perRow = 3, size = 13) { tab = it; message = "" }

    fun sw(label: String, value: Boolean, set: (Boolean) -> Unit): @Composable () -> Unit =
        { SettingRow(label, if (value) "On" else "Off", value) { change { set(!value) } } }

    when (tab) {
        0 -> Panel(gap = 14) {
            val themes = listOf("System", "Light", "Dark")
            SettingRow("Theme", themes[prefs.theme.coerceIn(0, 2)], null) { change { prefs.theme = (prefs.theme + 1) % 3 } }
            SettingRow("Accent colour", listOf("Orange", "Blue", "Green")[prefs.accent.coerceIn(0, 2)], null) { change { prefs.accent = (prefs.accent + 1) % 3 } }
            val resets = listOf(0, 4, 6)
            val reset = resets.indexOf(prefs.resetMinutes / 60).coerceAtLeast(0)
            SettingRow("Daily reset time", listOf("12:00 am", "4:00 am", "6:00 am")[reset], null) {
                change { prefs.resetMinutes = resets[(reset + 1) % 3] * 60; repo.applyLimitsToToday(); Widgets.refresh(context) }
            }
            sw("Haptics", prefs.haptics) { prefs.haptics = it }()
            sw("Floating counter", prefs.floating) { prefs.floating = it }()
            SettingRow("Counter size", listOf("Small", "Medium", "Large")[prefs.counterSize.coerceIn(0, 2)], null) { change { prefs.counterSize = (prefs.counterSize + 1) % 3 } }
            val levels = listOf(100, 80, 60, 40)
            val level = levels.indexOf(prefs.counterOpacity).coerceAtLeast(0)
            SettingRow("Counter opacity", "${levels[level]}%", null) { change { prefs.counterOpacity = levels[(level + 1) % 4] } }
            sw("Instagram Reels", prefs.instagram) { prefs.instagram = it }()
            sw("YouTube Shorts", prefs.youtube) { prefs.youtube = it }()
        }
        1 -> Panel(gap = 14) {
            sw("Limit warning", prefs.notifyWarn) { prefs.notifyWarn = it }()
            sw("Limit reached", prefs.notifyLimit) { prefs.notifyLimit = it }()
            sw("Badge earned", prefs.notifyBadge) { prefs.notifyBadge = it }()
            sw("Service stopped", prefs.notifyStop) { prefs.notifyStop = it }()
        }
        2 -> {
            val on = remember(tick, resumed) { ServiceState.switchedOn(context) }
            val notify = remember(tick, changes, resumed) { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
            val unrestricted = remember(tick, resumed) { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }
            @Composable
            fun permission(name: String, detail: String, allowed: Boolean?, action: () -> Unit) = Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Label(name, 14, bold = true); Label(detail, 12) }
                    Press(
                        if (allowed == true) "Allowed" else if (allowed == null) "Open" else "Allow",
                        Modifier.widthIn(min = 90.dp), fill = if (allowed == true) Green else Yellow, onClick = action,
                    )
                }
            }
            permission("Accessibility service", "Required: counts and blocks", on) {
                if (on) open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) else nav.go(Screen.DISCLOSURE)
            }
            permission("Notifications", "Optional: limit and streak alerts", notify) { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
            permission("Unrestricted battery", "Optional: keeps the app running", unrestricted) {
                open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            Label("On ${Build.MANUFACTURER}: ${batteryTip(Build.MANUFACTURER)}", 12, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
            Label("Restart after reboot is granted automatically. No internet or storage permission is used.", 12, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        }
        3 -> {
            Panel {
                Label("Your data", 16, bold = true)
                Press("Export CSV", Modifier.fillMaxWidth()) { saveCsv.launch("scrollmeter.csv") }
                Press("Export JSON", Modifier.fillMaxWidth()) { saveJson.launch("scrollmeter.json") }
                Press("Delete all data", Modifier.fillMaxWidth(), selected = true) { confirm = true }
            }
            Panel(Green) {
                Label("Privacy policy", 16, bold = true)
                Label("Everything stays on this phone. No account, no ads, no internet permission.", 13)
                Press("Read full policy", Modifier.fillMaxWidth(), fill = Color.White, size = 15) { nav.go(Screen.PRIVACY) }
            }
        }
        else -> {
            Panel {
                Label("Help", 16, bold = true)
                Press("Report a bug", Modifier.fillMaxWidth(), fill = Yellow) {
                    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$BUG_EMAIL"))
                        .putExtra(Intent.EXTRA_EMAIL, arrayOf(BUG_EMAIL))
                        .putExtra(Intent.EXTRA_SUBJECT, "ScrollMeter bug report")
                        .putExtra(Intent.EXTRA_TEXT, "Phone: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE}\n\nWhat happened:\n")
                    if (!open(context, mail)) message = "No email app found. Write to $BUG_EMAIL"
                }
                Press("Donate to the developer", Modifier.fillMaxWidth(), fill = Blue) {
                    if (!open(context, Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL)))) message = "No browser found"
                }
            }
            Panel {
                Label("About", 16, bold = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Logo(64)
                    Column(Modifier.weight(1f)) {
                        Label("ScrollMeter 1.0", 14, bold = true)
                        Label("Free and open source, GPL-3.0. Reference: Nudge.", 12)
                    }
                }
            }
            Panel {
                Label("Detection check", 14, bold = true)
                Target.entries.forEach { Label("${it.label}: ${remember(tick) { Diagnostics.status(it) }}", 12) }
                Label("The log holds view ids and numbers, no messages or captions.", 12)
                Press("Share detection log", Modifier.fillMaxWidth()) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE}\n" + Diagnostics.text())
                    open(context, Intent.createChooser(send, "Share detection log"))
                }
            }
        }
    }
    if (message.isNotEmpty()) Label(message, 13, bold = true)
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = LocalPalette.current.bg,
            title = { Label("Delete all data?", 18, bold = true) },
            text = { Label("This removes counts, limits, streaks and badges from this phone. It cannot be undone. Export first if you want a copy.") },
            confirmButton = {
                Press("Delete everything", Modifier.widthIn(min = 150.dp), selected = true, size = 15) {
                    confirm = false
                    repo.deleteAll()
                    Widgets.refresh(context)
                    change { message = "Data deleted" }
                }
            },
            dismissButton = { Press("Cancel", Modifier.widthIn(min = 90.dp), size = 15) { confirm = false } },
        )
    }
}

@Composable
fun ColumnScope.PrivacyScreen(nav: Nav) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label("Privacy policy", 28, bold = true, modifier = Modifier.weight(1f))
        Press("Back", Modifier.widthIn(min = 70.dp), size = 15) { nav.back() }
    }
    listOf(
        "Stored on your phone" to "Reel and scroll counts, watch time, estimated data use, your limits, streaks, badges and settings, plus a short detection log of view ids.",
        "Accessibility service" to "Used to detect Reels and Shorts, count scrolls and apply blocking. Message text, passwords and screenshots are not saved.",
        "No internet, no account" to "The app has no internet permission, no sign-in, no ads and no analytics. Nothing is sent to the developer.",
        "Sharing and export" to "A file leaves ScrollMeter only when you export or share it yourself.",
        "Deleting" to "Use Settings, Data, Delete all data, or uninstall the app. Files you already exported stay where you saved them.",
        "Links" to "Bug reports go by email from your own mail app to $BUG_EMAIL. The donation page opens in your browser. Those services follow their own policies.",
    ).forEach { (title, body) -> Panel { Label(title, 16, bold = true); Label(body) } }
}
