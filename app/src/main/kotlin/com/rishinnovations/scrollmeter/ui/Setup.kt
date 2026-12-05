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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
    Logo(160)
    Label("Take your time back", 28, bold = true)
    Panel(Orange) { Label("1. Accessibility", bold = true); Label("Lets ScrollMeter count Reels, Shorts and scrolls, and block them.") }
    Panel(Yellow) { Label("2. Restricted settings", bold = true); Label("Apps installed from a file need one extra permission first.") }
    Panel(Blue) { Label("3. Notifications", bold = true); Label("Optional. Only for limits and badges.") }
    Panel(Green) { Label("4. Keep it running", bold = true); Label("Allow background activity so your phone does not stop it.") }
    Press("Get started", fill = LocalPalette.current.accent) { nav.go(Screen.GUIDE) }
}

private val guide = listOf(
    Triple("Home", "Your day at a glance", listOf("Reels watched and scrolls today", "Watch time and your limit progress", "Check that the service is running")),
    Triple("Analytics", "See your habits", listOf("Switch between reels and scrolls", "View day, week, month and data used", "Find your busiest hours")),
    Triple("Limits", "Set your own rules", listOf("Daily, hourly and session limits", "Choose cover, auto-back or both", "Set a cooldown after a block")),
    Triple("Rewards", "Keep your streaks", listOf("Stay within limits to build a streak", "Earn badges from Bronze to Gold", "Share streaks and achievement cards")),
    Triple("Overlay and Settings", "Make it yours", listOf("Drag the floating counter anywhere", "Change its size and transparency", "Pick theme, accent and permissions")),
)

@Composable
fun ColumnScope.GuideScreen(nav: Nav) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val (where, title, points) = guide[step]
    Label("${step + 1} of ${guide.size}", bold = true)
    Press("Skip") { nav.go(Screen.DISCLOSURE) }
    Logo(120)
    Panel(listOf(Orange, Yellow, Blue, Green, Yellow)[step]) {
        Label(where, 13, bold = true)
        Label(title, 28, bold = true)
        points.forEach { Label("•  $it", 16) }
    }
    if (step > 0) Press("Back") { step-- }
    Press(if (step < guide.lastIndex) "Next" else "Set up", fill = LocalPalette.current.accent) {
        if (step < guide.lastIndex) step++ else nav.go(Screen.DISCLOSURE)
    }
}

@Composable
fun ColumnScope.DisclosureScreen(repo: Repo, tick: Int, nav: Nav) {
    val context = LocalContext.current
    var agreed by rememberSaveable { mutableStateOf(false) }
    val on = remember(tick) { ServiceState.switchedOn(context) }
    val next = if (repo.prefs.onboarded) Screen.HOME else Screen.FIRST_LIMITS

    Label("Before you turn on accessibility", 26, bold = true)
    Panel { Label("What ScrollMeter reads", bold = true); Label("Which supported app is open, and the screen layout that shows a Reel or Short and when you scroll.") }
    Panel { Label("What it does with it", bold = true); Label("Counts reels and scrolls, shows the floating counter, covers the Reels or Shorts button and goes back when you choose blocking.") }
    Panel(Green) { Label("What it never does", bold = true); Label("It does not save messages, captions, passwords or screenshots. It has no internet permission.") }
    if (on) {
        Panel(Green) { Label("Accessibility is on", bold = true) }
        Press("Continue", fill = LocalPalette.current.accent) { nav.go(next) }
    } else {
        Press(if (agreed) "Agreed" else "I understand and agree", selected = agreed) { agreed = !agreed }
        if (agreed) {
            Panel {
                Label("Greyed out or restricted?", bold = true)
                Label("Open App info, tap the three dots, choose Allow restricted settings, then come back.")
                Press("Open App info") { open(context, appInfo(context)) }
            }
            Press("Open accessibility settings", fill = LocalPalette.current.accent) {
                open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        Press("Not now") { nav.go(next) }
    }
}

@Composable
fun ColumnScope.FirstLimitsScreen(repo: Repo, nav: Nav) {
    val start = remember { repo.prefs.limits }
    var reels by rememberSaveable { mutableIntStateOf(start.reels) }
    var scrolls by rememberSaveable { mutableIntStateOf(start.scrolls) }
    var minutes by rememberSaveable { mutableIntStateOf(start.minutes) }
    val context = LocalContext.current
    var notify by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notify = it }
    Label("Set your first limits", 28, bold = true)
    Label("You can change these any time in Limits.")
    Panel {
        Stepper("Reels per day", "$reels", { reels = (reels - 5).coerceAtLeast(5) }) { reels = (reels + 5).coerceAtMost(500) }
        Stepper("Scrolls per day", "$scrolls", { scrolls = (scrolls - 25).coerceAtLeast(25) }) {
            scrolls = (scrolls + 25).coerceAtMost(3000)
        }
        Stepper("Minutes per day", "$minutes", { minutes = (minutes - 5).coerceAtLeast(5) }) {
            minutes = (minutes + 5).coerceAtMost(720)
        }
    }
    if (!notify) Press("Allow limit and badge notifications") { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Press("Save limits", fill = LocalPalette.current.accent) {
        repo.prefs.limits = repo.prefs.limits.copy(reels = reels, scrolls = scrolls, minutes = minutes)
        repo.applyLimitsToToday()
        Widgets.refresh(context)
        nav.go(Screen.HOME)
    }
    Press("Skip for now") { nav.go(Screen.HOME) }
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
fun ColumnScope.SettingsScreen(repo: Repo, tick: Int, nav: Nav, onLook: () -> Unit) {
    val context = LocalContext.current
    val prefs = repo.prefs
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var changes by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    fun change(block: () -> Unit) {
        block()
        changes++
        onLook()
    }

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

    Label("Settings", 28, bold = true)
    Press("Back") { nav.back() }
    Choices(listOf("General", "Alerts", "Permissions", "Data", "About"), tab, perRow = 3) { tab = it; message = "" }

    // Read changes so the rows redraw after a setting is changed.
    changes.let { }
    when (tab) {
        0 -> {
            Panel { Label("Theme", bold = true); Choices(listOf("System", "Light", "Dark"), prefs.theme + changes * 0) { change { prefs.theme = it } } }
            Panel { Label("Accent colour", bold = true); Choices(listOf("Orange", "Blue", "Green"), prefs.accent + changes * 0) { change { prefs.accent = it } } }
            Panel {
                Label("Daily reset time", bold = true)
                val hours = listOf(0, 2, 4, 6)
                Choices(listOf("12 am", "2 am", "4 am", "6 am"), hours.indexOf(prefs.resetMinutes / 60) + changes * 0, perRow = 2) {
                    change { prefs.resetMinutes = hours[it] * 60; repo.applyLimitsToToday(); Widgets.refresh(context) }
                }
            }
            Toggle("Haptics", prefs.haptics, changes) { change { prefs.haptics = it } }
            Toggle("Floating counter", prefs.floating, changes) { change { prefs.floating = it } }
            Panel { Label("Counter size", bold = true); Choices(listOf("Small", "Medium", "Large"), prefs.counterSize + changes * 0) { change { prefs.counterSize = it } } }
            Panel {
                Label("Counter opacity", bold = true)
                val levels = listOf(100, 80, 60, 40)
                Choices(levels.map { "$it%" }, levels.indexOf(prefs.counterOpacity) + changes * 0) { change { prefs.counterOpacity = levels[it] } }
            }
            Toggle(Target.INSTAGRAM.label, prefs.instagram, changes) { change { prefs.instagram = it } }
            Toggle(Target.YOUTUBE.label, prefs.youtube, changes) { change { prefs.youtube = it } }
        }
        1 -> {
            Toggle("Limit reached", prefs.notifyLimit, changes) { change { prefs.notifyLimit = it } }
            Toggle("Badge earned", prefs.notifyBadge, changes) { change { prefs.notifyBadge = it } }
            Label("ScrollMeter sends no other notifications.", 12)
        }
        2 -> {
            val on = remember(tick) { ServiceState.switchedOn(context) }
            val notify = remember(tick, changes) {
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            }
            val unrestricted = remember(tick) {
                context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
            }
            Panel {
                Label("Accessibility service: ${if (on) "on" else "off"}", bold = true)
                Press(if (on) "Open accessibility settings" else "Turn on") {
                    if (on) open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) else nav.go(Screen.DISCLOSURE)
                }
            }
            Panel {
                Label("Restricted settings", bold = true)
                Label("If accessibility is greyed out: App info, three dots, Allow restricted settings.")
                Press("Open App info") { open(context, appInfo(context)) }
            }
            Panel {
                Label("Notifications: ${if (notify) "allowed" else "not allowed"}", bold = true)
                if (!notify) Press("Allow") { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
            Panel {
                Label("Background activity: ${if (unrestricted) "unrestricted" else "may be restricted"}", bold = true)
                Label(batteryTip(Build.MANUFACTURER))
                Press("Battery optimisation list") { open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                Press("Open App info") { open(context, appInfo(context)) }
            }
        }
        3 -> {
            Press("Export CSV") { saveCsv.launch("scrollmeter.csv") }
            Press("Export JSON") { saveJson.launch("scrollmeter.json") }
            Press("Delete all data", fill = Orange) { confirm = true }
            Press("Privacy policy") { nav.go(Screen.PRIVACY) }
        }
        else -> {
            Press("Report a bug") {
                val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$BUG_EMAIL"))
                    .putExtra(Intent.EXTRA_EMAIL, arrayOf(BUG_EMAIL))
                    .putExtra(Intent.EXTRA_SUBJECT, "ScrollMeter bug report")
                    .putExtra(Intent.EXTRA_TEXT, "Phone: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE}\n\nWhat happened:\n")
                if (!open(context, mail)) message = "No email app found. Write to $BUG_EMAIL"
            }
            Press("Donate to the developer") {
                if (!open(context, Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL)))) message = "No browser found"
            }
            Panel {
                Label("Detection check", bold = true)
                Target.entries.forEach { Label("${it.label}: ${remember(tick) { Diagnostics.status(it) }}", 12) }
                Label("The log holds view ids and numbers, no messages or captions.", 12)
                Press("Share detection log") {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE}\n" + Diagnostics.text())
                    open(context, Intent.createChooser(send, "Share detection log"))
                }
            }
            Panel { Label("ScrollMeter 1.0", bold = true); Label("Free and open source, GPL-3.0. Player view ids from the Nudge project.") }
        }
    }
    if (message.isNotEmpty()) Label(message, bold = true)
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = LocalPalette.current.bg,
            title = { Text("Delete all data?", color = LocalPalette.current.ink) },
            text = { Label("This removes counts, limits, streaks, badges and settings from this phone. It cannot be undone.") },
            confirmButton = {
                Press("Delete everything", fill = Orange) {
                    confirm = false
                    repo.deleteAll()
                    Widgets.refresh(context)
                    change { message = "Data deleted" }
                }
            },
            dismissButton = { Press("Cancel") { confirm = false } },
        )
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, changes: Int, onChange: (Boolean) -> Unit) {
    Panel {
        Label(label, bold = true)
        Choices(listOf("On", "Off"), (if (value) 0 else 1) + changes * 0) { onChange(it == 0) }
    }
}

@Composable
fun ColumnScope.PrivacyScreen(nav: Nav) {
    Label("Privacy policy", 28, bold = true)
    Press("Back") { nav.back() }
    listOf(
        "Stored on your phone" to "Reel and scroll counts, watch time, estimated data use, your limits, streaks, badges, settings and a short detection log of view ids.",
        "Accessibility service" to "Used to detect Reels and Shorts, count scrolls and apply blocking. Message text, passwords and screenshots are not saved.",
        "No internet, no account" to "The app has no internet permission, no sign-in, no ads and no analytics. Nothing is sent to the developer.",
        "Sharing and export" to "A file leaves ScrollMeter only when you export or share it yourself.",
        "Deleting" to "Use Settings, Data, Delete all data, or uninstall the app. Files you already exported stay where you saved them.",
        "Links" to "Bug reports go by email from your own mail app to $BUG_EMAIL. The donation page opens in your browser. Those services follow their own policies.",
    ).forEach { (title, body) -> Panel { Label(title, 16, bold = true); Label(body) } }
}
