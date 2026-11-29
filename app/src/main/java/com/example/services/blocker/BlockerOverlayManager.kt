package com.example.services.blocker

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.utils.DateTimeUtils

/**
 * Displays a calm, non-punitive blocking overlay either:
 * 1) For feed-only Reels/Shorts restrictions (daily goal, detox, schedule, manual lock), or
 * 2) For the optional foreground social media anti-infinite-scroll guard.
 *
 * Updates text in-place when already visible for the same target/trigger to avoid flickering.
 */
class BlockerOverlayManager(
    private val context: Context,
    private val onExitFeedRequested: () -> Unit,
    private val onExitAppRequested: () -> Unit = onExitFeedRequested,
    private val onEmergencyOverrideRequested: () -> Unit,
    private val onForegroundSnoozeRequested: () -> Unit = onEmergencyOverrideRequested
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var overlayView: View? = null
    private var activeOverlayKey: String? = null
    private var reasonTextView: TextView? = null
    private var statsTextView: TextView? = null

    val isShowing: Boolean
        get() = overlayView != null

    fun show(
        platform: ShortVideoPlatform,
        decision: BlockDecision,
        todayCount: Int,
        dailyGoal: Int
    ) {
        val detoxStr = if (decision.remainingDetoxMillis > 0L) {
            "\nDetox remaining: ${DateTimeUtils.formatCountdown(decision.remainingDetoxMillis)}"
        } else {
            ""
        }
        showOverlay(
            overlayKey = "feed:${platform.name}:${decision.triggerType?.name}",
            badgeText = "${platform.feedLabel.uppercase()} PAUSED",
            titleText = "Take a mindful pause",
            reasonText = decision.reasonMessage,
            statsText = "Today: $todayCount / $dailyGoal short videos$detoxStr\nOther ${platform.displayName} features remain available.",
            primaryButtonText = "Exit ${platform.feedLabel}",
            primaryAction = onExitFeedRequested,
            secondaryButtonText = if (decision.allowEmergencyOverride) "Allow 5-min override" else null,
            secondaryAction = onEmergencyOverrideRequested
        )
    }

    fun showForSocialApp(
        app: SocialMediaApp,
        decision: BlockDecision,
        scrollBurstCount: Int,
        todayCount: Int,
        dailyGoal: Int,
        isPreview: Boolean = false
    ) {
        val badge = when {
            isPreview -> "BLOCKING OVERLAY PREVIEW"
            decision.triggerType == BlockTriggerType.FOREGROUND_APP_PAUSE -> "${app.displayName.uppercase()} PAUSE"
            else -> "INFINITE SCROLL GUARD • ${app.displayName.uppercase()}"
        }
        val title = if (decision.triggerType == BlockTriggerType.FOREGROUND_APP_PAUSE) {
            "Pause before scrolling"
        } else {
            "Break the scroll loop"
        }
        val statsLine = buildString {
            if (scrollBurstCount > 0) {
                append("Continuous scrolls detected: $scrollBurstCount")
                append("\n")
            }
            append("Today's tracked short videos: $todayCount / $dailyGoal")
            if (isPreview) {
                append("\nPreview mode — appears automatically over selected social apps.")
            }
        }
        showOverlay(
            overlayKey = "social:${app.name}:${decision.triggerType?.name}:$isPreview",
            badgeText = badge,
            titleText = title,
            reasonText = decision.reasonMessage,
            statsText = statsLine,
            primaryButtonText = if (isPreview) "Close Preview" else "Leave ${app.displayName}",
            primaryAction = {
                if (isPreview) {
                    dismiss()
                } else {
                    onExitAppRequested()
                }
            },
            secondaryButtonText = if (decision.allowEmergencyOverride) {
                if (isPreview) "Snooze 5 min (Demo)" else "Continue for 5 min"
            } else {
                null
            },
            secondaryAction = {
                if (isPreview) {
                    dismiss()
                } else {
                    onForegroundSnoozeRequested()
                }
            }
        )
    }

    private fun showOverlay(
        overlayKey: String,
        badgeText: String,
        titleText: String,
        reasonText: String,
        statsText: String,
        primaryButtonText: String,
        primaryAction: () -> Unit,
        secondaryButtonText: String?,
        secondaryAction: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return

        mainHandler.post {
            // Avoid tearing down and recreating the window when already showing for the same state
            if (overlayView != null && activeOverlayKey == overlayKey) {
                reasonTextView?.text = reasonText
                statsTextView?.text = statsText
                return@post
            }

            dismissInternal()

            val dp = context.resources.displayMetrics.density
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding((28 * dp).toInt(), (40 * dp).toInt(), (28 * dp).toInt(), (40 * dp).toInt())
                setBackgroundColor(Color.parseColor("#F0000000"))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding((24 * dp).toInt(), (28 * dp).toInt(), (24 * dp).toInt(), (28 * dp).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#141414"))
                    cornerRadius = 24 * dp
                    setStroke((1.5f * dp).toInt(), Color.parseColor("#404040"))
                }
            }

            val badge = TextView(context).apply {
                text = badgeText
                setTextColor(Color.parseColor("#B3B3B3"))
                textSize = 12f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                gravity = Gravity.CENTER
            }

            val title = TextView(context).apply {
                text = titleText
                setTextColor(Color.WHITE)
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, (12 * dp).toInt(), 0, (8 * dp).toInt())
            }

            val reason = TextView(context).apply {
                text = reasonText
                setTextColor(Color.parseColor("#E5E5E5"))
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (16 * dp).toInt())
            }
            reasonTextView = reason

            val stats = TextView(context).apply {
                text = statsText
                setTextColor(Color.parseColor("#A3A3A3"))
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (24 * dp).toInt())
            }
            statsTextView = stats

            val primaryButton = Button(context).apply {
                text = primaryButtonText
                contentDescription = primaryButtonText
                setTextColor(Color.parseColor("#0A0A0A"))
                typeface = Typeface.DEFAULT_BOLD
                isAllCaps = false
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = 14 * dp
                }
                minimumHeight = (48 * dp).toInt()
                setPadding((28 * dp).toInt(), 0, (28 * dp).toInt(), 0)
                setOnClickListener { primaryAction() }
            }

            card.addView(badge)
            card.addView(title)
            card.addView(reason)
            card.addView(stats)
            card.addView(primaryButton)

            if (!secondaryButtonText.isNullOrBlank()) {
                val overrideBtn = Button(context).apply {
                    text = secondaryButtonText
                    contentDescription = secondaryButtonText
                    setTextColor(Color.parseColor("#B3B3B3"))
                    isAllCaps = false
                    setBackgroundColor(Color.TRANSPARENT)
                    minimumHeight = (48 * dp).toInt()
                    setOnClickListener { secondaryAction() }
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * dp).toInt() }
                card.addView(overrideBtn, lp)
            }

            root.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )

            runCatching {
                windowManager.addView(root, params)
                overlayView = root
                activeOverlayKey = overlayKey
            }
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
            overlayView = null
        }
        activeOverlayKey = null
        reasonTextView = null
        statsTextView = null
    }
}
