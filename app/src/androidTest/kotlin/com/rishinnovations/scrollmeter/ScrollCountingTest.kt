package com.rishinnovations.scrollmeter

import android.Manifest
import android.app.UiAutomation
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.service.ReelService
import com.rishinnovations.scrollmeter.service.ServiceState
import com.rishinnovations.scrollmeter.testbed.FeedActivity
import com.rishinnovations.scrollmeter.testbed.PlayerActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileInputStream

/** Runs the real accessibility service against stand-in apps and checks what it counts. */
@RunWith(AndroidJUnit4::class)
class ScrollCountingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val automation by lazy { instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES) }

    @Before fun switchServiceOn() {
        Repo.get(context).prefs.onboarded = true
        val me = ComponentName(context, ReelService::class.java).flattenToString()
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, me)
            Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } finally {
            automation.dropShellPermissionIdentity()
        }
        val end = System.currentTimeMillis() + 30_000
        while (!ServiceState.connected && System.currentTimeMillis() < end) Thread.sleep(250)
        assertTrue("the accessibility service did not connect", ServiceState.connected)
    }

    private fun swipeUp() {
        val out = automation.executeShellCommand("input swipe 540 1700 540 600 250")
        FileInputStream(out.fileDescriptor).use { it.readBytes() }
        Thread.sleep(1_200)
    }

    @Test fun scrollsInAFeedAreCountedButNoReels() {
        val repo = Repo.get(context)
        ActivityScenario.launch(FeedActivity::class.java).use {
            Thread.sleep(2_000)
            val before = repo.todayUsage()
            repeat(4) { swipeUp() }
            val after = repo.todayUsage()
            assertTrue("scrolls: ${before.swipes} -> ${after.swipes}", after.swipes - before.swipes >= 3)
            assertEquals("a feed is not a reel", before.reels, after.reels)
        }
    }

    @Test fun aPlayerLikeScreenCountsReels() {
        val repo = Repo.get(context)
        ActivityScenario.launch(PlayerActivity::class.java).use {
            Thread.sleep(2_000)
            val before = repo.todayUsage()
            repeat(3) { swipeUp() }
            val after = repo.todayUsage()
            assertTrue("reels: ${before.reels} -> ${after.reels}", after.reels - before.reels >= 3)
        }
    }
}
