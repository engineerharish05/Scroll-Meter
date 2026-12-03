package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Prominent disclosure and consent shown BEFORE the user is sent to Android's Accessibility settings.
 *
 * Google Play's AccessibilityService API policy requires a dedicated, in-app disclosure that is not
 * buried in a privacy policy, explains what is accessed and why, and requires affirmative consent.
 * Keep this text accurate: if the service ever reads or sends more data, update it and the Play
 * Console declaration.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAgree: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("a11y_disclosure_dialog"),
        title = { Text("Accessibility Service disclosure") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "ScrollMeter uses Android's Accessibility Service to count the Reels and Shorts you watch. ScrollMeter is not an accessibility tool for people with disabilities; it is a digital wellbeing app.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("What it reads", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Which supported app (Instagram, YouTube, Facebook, TikTok and similar) is on screen, structural markers such as view IDs and scroll events, and the names of selected navigation tabs such as Reels or Shorts, to tell when a new short video appears. Password fields are skipped.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("What it does with it", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Updates your counter, streaks and statistics, and, only if you turn it on, shows a pause screen over the short-video feed. If you tap Exit on that pause screen, ScrollMeter presses Back or Home for you.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("What it never does", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "It does not read or store messages, passwords, or other personal text, does not tap, type or act in other apps on its own, and does not send anything off your device. All data stays on this phone.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "You can turn the service off any time in Android Settings > Accessibility.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAgree, modifier = Modifier.testTag("a11y_disclosure_agree")) {
                Text("Agree and continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("a11y_disclosure_decline")) {
                Text("No thanks")
            }
        }
    )
}
