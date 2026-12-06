package com.rishinnovations.scrollmeter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.rishinnovations.scrollmeter.data.Diagnostics
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.service.Notifier
import com.rishinnovations.scrollmeter.ui.AnalyticsScreen
import com.rishinnovations.scrollmeter.ui.AppTheme
import com.rishinnovations.scrollmeter.ui.Black
import com.rishinnovations.scrollmeter.ui.BlockedPreview
import com.rishinnovations.scrollmeter.ui.PressBox
import com.rishinnovations.scrollmeter.ui.Label
import com.rishinnovations.scrollmeter.ui.DisclosureScreen
import com.rishinnovations.scrollmeter.ui.FirstLimitsScreen
import com.rishinnovations.scrollmeter.ui.GuideScreen
import com.rishinnovations.scrollmeter.ui.HomeScreen
import com.rishinnovations.scrollmeter.ui.LimitsScreen
import com.rishinnovations.scrollmeter.ui.LocalPalette
import com.rishinnovations.scrollmeter.ui.Nav
import com.rishinnovations.scrollmeter.ui.PrivacyScreen
import com.rishinnovations.scrollmeter.ui.RewardsScreen
import com.rishinnovations.scrollmeter.ui.Screen
import com.rishinnovations.scrollmeter.ui.SettingsScreen
import com.rishinnovations.scrollmeter.ui.WelcomeScreen
import com.rishinnovations.scrollmeter.widget.Widgets
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = Repo.get(this)
        Diagnostics.open(this)
        setContent { App(repo) }
    }

    override fun onResume() {
        super.onResume()
        val repo = Repo.get(this)
        if (repo.prefs.onboarded) repo.touchDay()
        Widgets.refresh(this)
        Notifier.checkBadges(this)
    }

    @Composable
    private fun App(repo: Repo) {
        var look by remember { mutableIntStateOf(0) }
        var tick by remember { mutableIntStateOf(0) }
        var stack by rememberSaveable {
            mutableStateOf(listOf(if (repo.prefs.onboarded) Screen.HOME else Screen.WELCOME))
        }
        val screen = stack.last()
        val nav = remember {
            object : Nav {
                override fun go(to: Screen) {
                    if (to == Screen.HOME) repo.prefs.onboarded = true
                    // Tabs replace each other, other screens stack on top.
                    stack = if (to.tab != null) listOf(to) else stack + to
                }

                override fun back() {
                    if (stack.size > 1) stack = stack.dropLast(1)
                }
            }
        }
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner) {
            // Refresh once a second, only while the app is visible.
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    tick++
                    delay(1000)
                }
            }
        }
        BackHandler(enabled = stack.size > 1 || (screen.tab != null && screen != Screen.HOME)) {
            if (stack.size > 1) nav.back() else nav.go(Screen.HOME)
        }

        val theme = remember(look) { repo.prefs.theme }
        val accent = remember(look) { repo.prefs.accent }
        AppTheme(theme, accent) {
            val palette = LocalPalette.current
            SideEffect {
                val style = if (palette.dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            // safeDrawing covers the status bar, cutouts, keyboard and both navigation styles.
            Column(Modifier.fillMaxSize().background(palette.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    key(screen) {
                        Column(
                            Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 11.dp, top = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (screen) {
                                Screen.WELCOME -> WelcomeScreen(nav)
                                Screen.GUIDE -> GuideScreen(nav)
                                Screen.DISCLOSURE -> DisclosureScreen(repo, tick, nav)
                                Screen.FIRST_LIMITS -> FirstLimitsScreen(repo, nav)
                                Screen.HOME -> HomeScreen(repo, tick, nav)
                                Screen.ANALYTICS -> AnalyticsScreen(repo, tick, nav)
                                Screen.LIMITS -> LimitsScreen(repo, nav)
                                Screen.REWARDS -> RewardsScreen(repo, tick, nav)
                                Screen.SETTINGS -> SettingsScreen(repo, tick, nav) { look++ }
                                Screen.PRIVACY -> PrivacyScreen(nav)
                                Screen.BLOCKED -> BlockedPreview(repo, nav)
                            }
                        }
                    }
                }
                if (screen.tab != null) {
                    Column(Modifier.fillMaxWidth().background(palette.card)) {
                        Box(Modifier.fillMaxWidth().height(3.dp).background(palette.line))
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Screen.entries.filter { it.tab != null }.forEach { to ->
                                val on = to == screen
                                PressBox(
                                    Modifier.weight(1f), if (on) palette.accent else palette.card,
                                    selected = on, description = "Open ${to.tab}", shadow = false, minHeight = 48,
                                    onClick = { nav.go(to) },
                                ) {
                                    Label(to.tab!!, 13, bold = true, color = if (on) Black else palette.ink, center = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
