package com.rishinnovations.scrollmeter

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rishinnovations.scrollmeter.domain.Target
import kotlinx.coroutines.delay

private val Cream = Color(0xFFF5EFDF)
private val Ink = Color(0xFF010100)
private val Orange = Color(0xFFFF5206)
private val Yellow = Color(0xFFFEC207)
private val Green = Color(0xFF1CAD68)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Diagnostics.open(this)
        setContent { Screen() }
    }

    private fun serviceEnabled(): Boolean {
        val me = ComponentName(this, ReelService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    @Composable
    private fun Screen() {
        val store = remember { CountStore(this) }
        var tick by remember { mutableIntStateOf(0) }
        var agreed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                tick++
            }
        }
        // Reading tick makes the screen refresh once a second.
        val enabled = tick.let { serviceEnabled() }

        Column(
            Modifier.fillMaxSize().background(Cream).safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("ScrollMeter", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Phase 0 detection test, build 0.1.1", color = Ink)

            Card(if (enabled) Green else Orange) {
                Title(if (enabled) "Service running" else "Service off")
            }

            if (!enabled) {
                Card(Color.White) {
                    Title("Before you turn on accessibility")
                    Body("ScrollMeter reads which app is open and the screen layout, to count Reels, Shorts and scrolls. It does not save messages, captions or passwords. It has no internet permission.")
                    Body("If Android says the setting is restricted: open App info below, tap the three dots, then Allow restricted settings.")
                }
                Action(if (agreed) "Agreed" else "I understand and agree", if (agreed) Green else Color.White) {
                    agreed = !agreed
                }
                if (agreed) {
                    Action("Open accessibility settings", Orange) {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                }
                Action("Open App info", Color.White) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
            }

            Target.entries.forEach { target ->
                val counts = tick.let { store.today(target) }
                Card(if (target == Target.INSTAGRAM) Yellow else Color.White) {
                    Title(target.label)
                    Text("${counts.reels} reels", color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    Body("${counts.swipes} scrolls today")
                    Body(tick.let { Diagnostics.status(target) })
                }
            }

            Action("Share detection log", Color.White) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, Diagnostics.text().ifEmpty { "Log is empty" })
                startActivity(Intent.createChooser(send, "Share detection log"))
            }
            Action("Reset counts and log", Color.White) {
                store.reset()
                Diagnostics.clear()
                tick++
            }
        }
    }
}

@Composable
private fun Card(color: Color, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().offset(5.dp, 5.dp).background(Ink, shape))
        Column(
            Modifier.fillMaxWidth().background(color, shape).border(3.dp, Ink, shape).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

@Composable
private fun Title(text: String) = Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Body(text: String) = Text(text, color = Ink, fontSize = 14.sp)

@Composable
private fun Action(label: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(color, shape)
            .border(3.dp, Ink, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Title(label) }
}
