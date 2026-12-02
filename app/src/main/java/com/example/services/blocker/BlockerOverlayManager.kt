package com.example.services.blocker

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.BlockDecision
import com.example.domain.model.BlockTriggerType
import com.example.domain.model.ShortVideoPlatform
import com.example.domain.model.SocialMediaApp
import com.example.utils.DateTimeUtils
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Displays a calm, frosted neumorphic glass pause overlay either:
 * 1) For feed-only Reels/Shorts restrictions (daily goal, detox, schedule, manual lock), or
 * 2) For the optional foreground social media anti-infinite-scroll guard.
 *
 * Hardened for overlay lifecycle safety:
 * - Generation token prevents stale main-thread posts from re-attaching an overlay after dismiss/destroy.
 * - Re-checks overlay permission on main thread before adding/updating.
 * - Single-fire button guards prevent duplicate global actions or double-tap races.
 * - Scrollable bounded container adapts safely to landscape, split-screen, and large font scaling.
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
    private val overlayGeneration = AtomicLong(0L)

    @Volatile
    private var isDestroyed: Boolean = false

    @Volatile
    private var _isShowing: Boolean = false

    private var overlayView: View? = null
    private var activeOverlayKey: String? = null
    private var reasonTextView: TextView? = null
    private var statsTextView: TextView? = null

    val isShowing: Boolean
        get() = _isShowing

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
        val accentHex = when (decision.triggerType) {
            BlockTriggerType.DETOX_SESSION -> "#10B981"
            BlockTriggerType.SCHEDULED_BLOCK -> "#3B82F6"
            BlockTriggerType.DAILY_LIMIT_REACHED -> "#F59E0B"
            else -> "#EF4444"
        }
        showOverlay(
            overlayKey = "feed:${platform.name}:${decision.triggerType?.name}",
            accentHex = accentHex,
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
        val accentHex = when {
            isPreview -> "#3B82F6"
            decision.triggerType == BlockTriggerType.FOREGROUND_APP_PAUSE -> "#F59E0B"
            else -> "#8B5CF6"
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
            accentHex = accentHex,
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
        accentHex: String,
        badgeText: String,
        titleText: String,
        reasonText: String,
        statsText: String,
        primaryButtonText: String,
        primaryAction: () -> Unit,
        secondaryButtonText: String?,
        secondaryAction: () -> Unit
    ) {
        if (isDestroyed || !Settings.canDrawOverlays(context)) return
        val requestGeneration = overlayGeneration.incrementAndGet()

        mainHandler.post {
            if (isDestroyed || overlayGeneration.get() != requestGeneration) return@post
            if (!Settings.canDrawOverlays(context)) {
                dismissInternal()
                return@post
            }

            // Avoid tearing down and recreating the window when already showing for the same state
            if (overlayView != null && activeOverlayKey == overlayKey) {
                reasonTextView?.text = reasonText
                statsTextView?.text = statsText
                return@post
            }

            dismissInternal()

            val dp = context.resources.displayMetrics.density
            val actionDispatched = AtomicBoolean(false)
            val accentColor = Color.parseColor(accentHex)
            val displayTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.outfit)
            }.getOrNull() ?: Typeface.DEFAULT_BOLD
            val sansTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
            }.getOrNull() ?: Typeface.DEFAULT
            val monoTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.jetbrains_mono)
            }.getOrNull() ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

            val scrollContainer = ScrollView(context).apply {
                isFillViewport = true
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.parseColor("#EB090B10"),
                        Color.parseColor("#F2050608")
                    )
                )
            }

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(
                    (22 * dp).toInt(),
                    (48 * dp).toInt(),
                    (22 * dp).toInt(),
                    (56 * dp).toInt()
                )
            }

            val maxCardWidthPx = (500 * dp).toInt()
            val screenWidthPx = context.resources.displayMetrics.widthPixels
            val cardWidthPx = minOf(maxCardWidthPx, (screenWidthPx - (44 * dp).toInt()).coerceAtLeast((260 * dp).toInt()))

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                elevation = 16f * dp
                setPadding((24 * dp).toInt(), (28 * dp).toInt(), (24 * dp).toInt(), (26 * dp).toInt())
                background = createFrostedGlassCardDrawable(dp, accentColor)
            }

            // Luminous Glass Badge Pill
            val badge = TextView(context).apply {
                text = badgeText
                setTextColor(accentColor)
                textSize = 11.5f
                typeface = Typeface.create(monoTypeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((14 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
                background = GradientDrawable().apply {
                    setColor(
                        Color.argb(
                            38,
                            Color.red(accentColor),
                            Color.green(accentColor),
                            Color.blue(accentColor)
                        )
                    )
                    setStroke(
                        (1f * dp).toInt().coerceAtLeast(1),
                        Color.argb(140, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                    )
                    cornerRadius = 999f * dp
                }
            }

            val title = TextView(context).apply {
                text = titleText
                setTextColor(Color.parseColor("#F7F8FA"))
                textSize = 24f
                typeface = Typeface.create(displayTypeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, (16 * dp).toInt(), 0, (8 * dp).toInt())
            }

            val reason = TextView(context).apply {
                text = reasonText
                setTextColor(Color.parseColor("#D4DAE6"))
                textSize = 15f
                typeface = sansTypeface
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, (16 * dp).toInt())
            }
            reasonTextView = reason

            // Debossed Neumorphic Stats Well
            val stats = TextView(context).apply {
                text = statsText
                setTextColor(Color.parseColor("#9AA4B5"))
                textSize = 12.5f
                typeface = monoTypeface
                gravity = Gravity.CENTER
                setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC0A0C12"))
                    setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor("#24FFFFFF"))
                    cornerRadius = 16f * dp
                }
            }
            statsTextView = stats

            val primaryButton = Button(context).apply {
                text = primaryButtonText
                contentDescription = primaryButtonText
                setTextColor(Color.WHITE)
                textSize = 15f
                typeface = Typeface.create(displayTypeface, Typeface.BOLD)
                isAllCaps = false
                elevation = 8f * dp
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        accentColor,
                        Color.argb(
                            230,
                            Color.red(accentColor),
                            Color.green(accentColor),
                            Color.blue(accentColor)
                        )
                    )
                ).apply {
                    cornerRadius = 16f * dp
                }
                minimumHeight = (50 * dp).toInt()
                setPadding((28 * dp).toInt(), 0, (28 * dp).toInt(), 0)
                setOnClickListener {
                    if (actionDispatched.compareAndSet(false, true)) {
                        primaryAction()
                    }
                }
            }

            card.addView(badge)
            card.addView(title)
            card.addView(reason)
            card.addView(
                stats,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (22 * dp).toInt() }
            )
            card.addView(
                primaryButton,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            if (!secondaryButtonText.isNullOrBlank()) {
                val overrideBtn = Button(context).apply {
                    text = secondaryButtonText
                    contentDescription = secondaryButtonText
                    setTextColor(Color.parseColor("#C2C9D6"))
                    textSize = 13.5f
                    typeface = sansTypeface
                    isAllCaps = false
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#18FFFFFF"))
                        setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor("#2EFFFFFF"))
                        cornerRadius = 16f * dp
                    }
                    minimumHeight = (48 * dp).toInt()
                    setOnClickListener {
                        if (actionDispatched.compareAndSet(false, true)) {
                            secondaryAction()
                        }
                    }
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * dp).toInt() }
                card.addView(overrideBtn, lp)
            }

            root.addView(
                card,
                LinearLayout.LayoutParams(
                    cardWidthPx,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
            scrollContainer.addView(
                root,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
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
                windowManager.addView(scrollContainer, params)
                overlayView = scrollContainer
                activeOverlayKey = overlayKey
                _isShowing = true
            }.onFailure {
                _isShowing = false
                overlayView = null
                activeOverlayKey = null
            }
        }
    }

    private fun createFrostedGlassCardDrawable(dp: Float, accentColor: Int): Drawable {
        val rimColor = Color.argb(
            135,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        val base = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F0191E29"), Color.parseColor("#F00E1118"))
        ).apply {
            cornerRadius = 28f * dp
            setStroke((1.5f * dp).toInt().coerceAtLeast(1), rimColor)
        }
        val topSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#20FFFFFF"), Color.TRANSPARENT)
        ).apply {
            cornerRadius = 28f * dp
        }
        return LayerDrawable(arrayOf(base, topSheen)).apply {
            setLayerInset(1, (1 * dp).toInt(), (1 * dp).toInt(), (1 * dp).toInt(), (120 * dp).toInt())
        }
    }

    fun dismiss() {
        val dismissGeneration = overlayGeneration.incrementAndGet()
        mainHandler.post {
            if (overlayGeneration.get() == dismissGeneration || isDestroyed) {
                dismissInternal()
            }
        }
    }

    fun destroy() {
        isDestroyed = true
        overlayGeneration.incrementAndGet()
        mainHandler.removeCallbacksAndMessages(null)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissInternal()
        } else {
            mainHandler.post { dismissInternal() }
        }
    }

    private fun dismissInternal() {
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
            overlayView = null
        }
        _isShowing = false
        activeOverlayKey = null
        reasonTextView = null
        statsTextView = null
    }
}
