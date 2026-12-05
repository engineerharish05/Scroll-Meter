package com.rishinnovations.scrollmeter

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.domain.Target
import com.rishinnovations.scrollmeter.share.CardContent
import com.rishinnovations.scrollmeter.share.ShareCard
import com.rishinnovations.scrollmeter.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun clean() {
        Repo.get(context).deleteAll()
        Repo.get(context).prefs.onboarded = false
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
    private fun tab(name: String) = ui.onNodeWithContentDescription("Open $name").assertIsDisplayed().performClick()

    @Test fun firstRunReachesHome() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Get started")
            repeat(4) { tap("Next") }
            tap("Set up")
            tap("Not now")
            tap("Save limits")
            tap("Settings")
        }
    }

    @Test fun everyScreenOpens() {
        val repo = Repo.get(context)
        repo.prefs.onboarded = true
        repo.add(Target.INSTAGRAM, reels = 3, swipes = 2, seconds = 90, bytes = 5_000_000)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            tab("Stats")
            tap("Month")
            tap("Day")
            tap("Scrolls")
            tab("Limits")
            tap("Cover")
            tab("Rewards")
            tap("Share streaks")
            ui.onNodeWithText("Close").performClick()
            tap("Achievements")
            tap("Gold")
            tab("Home")
            tap("Settings")
            tap("Dark")
            for (name in listOf("Alerts", "Permissions", "About", "Data")) tap(name)
            tap("Privacy policy")
            tap("Back")
            scenario.recreate()
        }
    }

    @Test fun countsAreStoredAndWidgetsAndCardsWork() {
        val repo = Repo.get(context)
        repo.add(Target.YOUTUBE, reels = 2, swipes = 1)
        repo.add(Target.INSTAGRAM, reels = 1)
        assertEquals(3, repo.todayUsage().reels)
        assertEquals(1, repo.records().size)
        Widgets.refresh(context)
        assertEquals("Saved to Pictures/ScrollMeter", ShareCard.saveToPhone(context, CardContent("t", "1", listOf("a"), 0xFFFEC207), true))
        repo.deleteAll()
        assertEquals(0, repo.todayUsage().reels)
    }
}
