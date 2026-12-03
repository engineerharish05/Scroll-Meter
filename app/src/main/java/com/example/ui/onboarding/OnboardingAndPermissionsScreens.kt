package com.example.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.PermissionStatusSnapshot
import com.example.ui.components.AccessibilityDisclosureDialog
import com.example.ui.components.NeumorphicGlassCard
import com.example.ui.components.NeumorphicWell
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.CalmGreen
import com.example.ui.theme.LocalNeumorphicGlassPalette
import com.example.ui.theme.MeterAccentBlue
import com.example.ui.theme.RestrictedCoral
import com.example.ui.theme.WarningAmber

private data class OnboardingPage(
    val icon: ImageVector,
    val accentColor: Color,
    val badge: String,
    val title: String,
    val body: String
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    onSetupPermissions: () -> Unit
) {
    val palette = LocalNeumorphicGlassPalette.current
    val pages = remember {
        listOf(
            OnboardingPage(
                icon = Icons.Filled.PlayCircleOutline,
                accentColor = MeterAccentBlue,
                badge = "MINDFUL AWARENESS",
                title = "Count every scroll",
                body = "Screen time hides the habit. ScrollMeter counts individual Instagram Reels, YouTube Shorts, and Facebook Reels while turning healthy focus into real XP and levels."
            ),
            OnboardingPage(
                icon = Icons.Filled.Shield,
                accentColor = CalmGreen,
                badge = "REELS & SHORTS ONLY",
                title = "Curb feeds, keep apps",
                body = "When you hit a daily goal or start a detox, ScrollMeter aims to pause only short-video feeds—keeping DMs, search, profiles, and long-form video accessible."
            ),
            OnboardingPage(
                icon = Icons.Filled.Lock,
                accentColor = AccentPurple,
                badge = "PRIVACY FIRST",
                title = "100% local on your phone",
                body = "No account, no cloud upload, no screen recording, and no message reading. Permissions are requested contextually only when you choose to enable them."
            )
        )
    }

    var pageIndex by remember { mutableIntStateOf(0) }
    val current = pages[pageIndex]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(palette.glassSurfaceElevated)
                            .border(
                                1.dp,
                                Brush.linearGradient(listOf(palette.glassRimStart, palette.glassRimEnd)),
                                RoundedCornerShape(11.dp)
                            )
                            .padding(2.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "ScrollMeter logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(9.dp))
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "ScrollMeter",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = onFinished,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text("Skip")
                }
            }

            NeumorphicGlassCard(
                cornerRadius = 30.dp,
                accentGlow = current.accentColor,
                elevated = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp)
                ) {
                    NeumorphicWell(
                        cornerRadius = 999.dp,
                        accentBorder = current.accentColor,
                        modifier = Modifier.size(104.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(current.accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = current.icon,
                                contentDescription = current.title,
                                tint = current.accentColor,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    NeumorphicWell(cornerRadius = 999.dp, accentBorder = current.accentColor) {
                        Text(
                            text = current.badge,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = current.accentColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineLarge,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = current.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pages.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = if (idx == pageIndex) 26.dp else 8.dp, height = 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == pageIndex) current.accentColor
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                if (pageIndex < pages.lastIndex) {
                    Button(
                        onClick = { pageIndex++ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = current.accentColor,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_next_button")
                    ) {
                        Text("Continue", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = {
                            onFinished()
                            onSetupPermissions()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = current.accentColor,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_setup_permissions_button")
                    ) {
                        Text("Review Permissions", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onFinished,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("onboarding_explore_first_button")
                    ) {
                        Text("Explore Dashboard First")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionSetupScreen(
    permissions: PermissionStatusSnapshot,
    onOpenAccessibility: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenOverlay: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onBack: () -> Unit
) {
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }
    var showA11yDisclosure by remember { mutableStateOf(false) }
    if (showA11yDisclosure) {
        AccessibilityDisclosureDialog(
            onAgree = {
                showA11yDisclosure = false
                onOpenAccessibility()
            },
            onDismiss = { showA11yDisclosure = false }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Permissions & Privacy") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("permissions_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NeumorphicGlassCard(
                cornerRadius = 22.dp,
                accentGlow = CalmGreen,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = "Local privacy guarantee",
                        tint = CalmGreen
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Transparent & Local-Only",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Each permission is optional until you need its feature. ScrollMeter only inspects structural UI markers inside Instagram, YouTube, and Facebook—never passwords, DMs, or personal text.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            PermissionCard(
                icon = Icons.Filled.AccessibilityNew,
                accentColor = MeterAccentBlue,
                title = "Feed Detector (Accessibility Service)",
                purpose = "Detects Reels & Shorts transitions structurally so ScrollMeter counts individual videos instead of every swipe, and powers feed-only exit during blocking.",
                granted = permissions.accessibilityEnabled,
                actionLabel = if (permissions.accessibilityEnabled) "Manage in Settings" else "Enable Service",
                tag = "perm_accessibility_btn",
                onAction = {
                    if (permissions.accessibilityEnabled) onOpenAccessibility() else showA11yDisclosure = true
                }
            )

            PermissionCard(
                icon = Icons.Filled.Layers,
                accentColor = AccentPurple,
                title = "Floating Scroll Meter (Display Over Apps)",
                purpose = "Shows the live draggable counter pill while you watch Reels or Shorts, and displays the calm pause curtain when a limit or detox is active.",
                granted = permissions.overlayGranted,
                actionLabel = if (permissions.overlayGranted) "Granted" else "Allow Overlay",
                tag = "perm_overlay_btn",
                onAction = onOpenOverlay
            )

            PermissionCard(
                icon = Icons.Filled.BarChart,
                accentColor = WarningAmber,
                title = "Usage Access (Optional)",
                purpose = "Improves foreground app awareness and verifies supported platform activity alongside accessibility events.",
                granted = permissions.usageAccessGranted,
                actionLabel = if (permissions.usageAccessGranted) "Granted" else "Grant Usage Access",
                tag = "perm_usage_btn",
                onAction = onOpenUsageAccess
            )

            PermissionCard(
                icon = Icons.Filled.Notifications,
                accentColor = RestrictedCoral,
                title = "Notifications (Android 13+)",
                purpose = "Sends gentle, non-shaming alerts when you approach your daily goal or complete a detox timer.",
                granted = permissions.notificationsGranted,
                actionLabel = if (permissions.notificationsGranted) "Granted" else "Allow Notifications",
                tag = "perm_notif_btn",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onRefreshPermissions()
                    }
                }
            )

            NeumorphicWell(
                cornerRadius = 20.dp,
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Background Service & OEM Battery Reliability",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Some Android manufacturers (Samsung, Xiaomi, OnePlus, Vivo, Oppo) may pause background Accessibility or overlay services to save battery. If counting stops after leaving the app, set ScrollMeter's Battery usage to Unrestricted in Android App Info. ScrollMeter recovers cleanly without double-counting when the service reconnects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onRefreshPermissions,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("perm_refresh_btn")
            ) {
                Text("Re-check Permission Status")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    purpose: String,
    granted: Boolean,
    actionLabel: String,
    tag: String,
    onAction: () -> Unit
) {
    NeumorphicGlassCard(
        cornerRadius = 22.dp,
        accentGlow = if (granted) CalmGreen else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background((if (granted) CalmGreen else accentColor).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = if (granted) CalmGreen else accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                }
                if (granted) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Granted",
                        tint = CalmGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = purpose,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeumorphicWell(cornerRadius = 999.dp, accentBorder = if (granted) CalmGreen else null) {
                    Text(
                        text = if (granted) "ACTIVE" else "NOT ENABLED",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (granted) CalmGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (granted) {
                    OutlinedButton(
                        onClick = onAction,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag(tag)
                    ) {
                        Text(actionLabel)
                    }
                } else {
                    Button(
                        onClick = onAction,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag(tag)
                    ) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}
