package com.rishinnovations.scrollmeter

import android.Manifest
import android.app.UiAutomation
import android.content.ComponentName
import android.provider.Settings
import android.app.Activity
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rishinnovations.scrollmeter.data.Repo
import com.rishinnovations.scrollmeter.service.ReelService
import com.rishinnovations.scrollmeter.service.ServiceState
import com.rishinnovations.scrollmeter.testbed.FeedActivity
import com.rishinnovations.scrollmeter.testbed.PlayerActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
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

    private fun setService(value: String, on: Int) {
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, value)
            Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, on)
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    /** Leave the phone as it was, so other tests see the service switched off. */
    @After fun switchServiceOff() {
        setService("", 0)
        val end = System.currentTimeMillis() + 15_000
        while (ServiceState.connected && System.currentTimeMillis() < end) Thread.sleep(250)
    }

    private fun shell(command: String): String {
        val out = automation.executeShellCommand(command)
        return FileInputStream(out.fileDescriptor).use { String(it.readBytes()) }
    }

    private fun why(): String =
        "\nlog:\n" + com.rishinnovations.scrollmeter.data.Diagnostics.text().takeLast(1200) +
            "\ntop: " + shell("dumpsys activity activities").lineSequence().filter { "topResumedActivity" in it }.joinToString()

    /** The stand-in screens live in the test app's own process, so they are started from the shell. */
    private fun open(screen: Class<out Activity>): Activity? {
        val started = shell("am start -W -n com.rishinnovations.scrollmeter.test/${screen.name}")
        assertTrue("could not start ${screen.simpleName}: $started", "Error" !in started && "Exception" !in started)
        return null
    }

    private fun Activity?.finish() = shell("input keyevent KEYCODE_HOME")

    @Before fun switchServiceOn() {
        Repo.get(context).prefs.onboarded = true
        setService(ComponentName(context, ReelService::class.java).flattenToString(), 1)
        val end = System.currentTimeMillis() + 30_000
        while (!ServiceState.connected && System.currentTimeMillis() < end) Thread.sleep(250)
        assertTrue("the accessibility service did not connect", ServiceState.connected)
    }

    private fun swipeUp() {
        shell("input swipe 540 1000 540 300 250")
        Thread.sleep(1_200)
    }

    @Test fun scrollsInAFeedAreCountedButNoReels() {
        val repo = Repo.get(context)
        val screen = open(FeedActivity::class.java)
        try {
            Thread.sleep(2_000)
            val before = repo.todayUsage()
            repeat(4) { swipeUp() }
            val after = repo.todayUsage()
            assertTrue("scrolls: ${before.swipes} -> ${after.swipes}" + why(), after.swipes - before.swipes >= 3)
            assertEquals("a feed is not a reel", before.reels, after.reels)
        } finally {
            screen.finish()
        }
    }

    @Test fun aPlayerLikeScreenCountsReels() {
        val repo = Repo.get(context)
        val screen = open(PlayerActivity::class.java)
        try {
            Thread.sleep(2_000)
            val before = repo.todayUsage()
            repeat(3) { swipeUp() }
            val after = repo.todayUsage()
            assertTrue("reels: ${before.reels} -> ${after.reels}" + why(), after.reels - before.reels >= 3)
        } finally {
            screen.finish()
        }
    }
}
