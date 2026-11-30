package com.example.services.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.OverlayMode
import com.example.domain.model.ShortVideoPlatform
import com.example.tracking.network.DataUsageFormatter
import com.example.utils.DateTimeUtils

data class FloatingCounterRenderState(
    val todayTotal: Int = 0,
    val dailyGoal: Int = 100,
    val mode: OverlayMode = OverlayMode.COMPACT,
    val expanded: Boolean = false,
    val foregroundPlatform: ShortVideoPlatform? = null,
    val detoxRemainingMillis: Long = 0L,
    val opacity: Float = 0.92f,
    val showDataUsage: Boolean = false,
    val todayDataBytes: Long = 0L
)

/**
 * Custom lightweight native Android View for the non-intrusive floating scroll counter.
 * Designed for low RAM and minimal draw overhead inside WindowManager overlays:
 * - Compact mode: slim pill with circular goal-progress ring + tabular counter + platform dot.
 * - Expanded mode: live progress header, status subtitle, and quick-action chips (Open, 15m Detox, Hide 10m).
 * - Subtle pulse animation whenever a new scroll interaction increments the count.
 */
class FloatingCounterPillView(
    context: Context,
    private val onOpenDashboard: () -> Unit,
    private val onStartQuickDetox: () -> Unit,
    private val onHideTemporarily: () -> Unit,
    private val onToggleExpanded: () -> Unit
) : LinearLayout(context) {

    private val dp = resources.displayMetrics.density
    private val monoTypeface: Typeface = runCatching {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono)
    }.getOrNull() ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    private val sansTypeface: Typeface = runCatching {
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
    }.getOrNull() ?: Typeface.DEFAULT

    private val ringGauge: MiniProgressRingView
    private val primaryCountView: TextView
    private val platformDotView: View
    private val subtitleView: TextView
    private val expandedSection: LinearLayout
    private val detoxChip: TextView
    private val hideChip: TextView

    private var lastRenderedTotal: Int = -1

    init {
        orientation = VERTICAL
        elevation = 10f * dp
        setPadding((10 * dp).toInt(), (7 * dp).toInt(), (12 * dp).toInt(), (7 * dp).toInt())
        background = createPillDrawable("#EB0A0A0A", "#525252")

        // Top compact row: [Mini Progress Ring] [Count Text] [Platform Dot]
        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        ringGauge = MiniProgressRingView(context).apply {
            layoutParams = LayoutParams((22 * dp).toInt(), (22 * dp).toInt()).apply {
                marginEnd = (8 * dp).toInt()
            }
        }

        primaryCountView = TextView(context).apply {
            text = "0"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.create(monoTypeface, Typeface.BOLD)
            includeFontPadding = false
            contentDescription = "Short videos watched today"
        }

        platformDotView = View(context).apply {
            layoutParams = LayoutParams((7 * dp).toInt(), (7 * dp).toInt()).apply {
                marginStart = (7 * dp).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FFFFFF"))
            }
            visibility = GONE
        }

        headerRow.addView(ringGauge)
        headerRow.addView(primaryCountView)
        headerRow.addView(platformDotView)
        addView(headerRow)

        // Expandable details & non-intrusive quick actions
        expandedSection = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
            setPadding(0, (5 * dp).toInt(), 0, 0)
        }

        subtitleView = TextView(context).apply {
            text = "ScrollMeter active"
            setTextColor(Color.parseColor("#D4D4D4"))
            textSize = 11f
            typeface = sansTypeface
        }

        val actionsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * dp).toInt(), 0, 0)
        }

        val openChip = createActionChip("Dashboard", "#FFFFFF", "#0A0A0A") {
            onOpenDashboard()
        }
        detoxChip = createActionChip("15m Detox", "#2E2E2E", "#FFFFFF") {
            onStartQuickDetox()
        }
        hideChip = createActionChip("Hide 10m", "#222222", "#D4D4D4") {
            onHideTemporarily()
        }
        val collapseChip = createActionChip("−", "#1F1F1F", "#A3A3A3") {
            onToggleExpanded()
        }

        actionsRow.addView(openChip)
        actionsRow.addView(detoxChip)
        actionsRow.addView(hideChip)
        actionsRow.addView(collapseChip)

        expandedSection.addView(subtitleView)
        expandedSection.addView(actionsRow)
        addView(expandedSection)
    }

    fun render(state: FloatingCounterRenderState) {
        alpha = state.opacity.coerceIn(0.35f, 1.0f)

        val progress = (state.todayTotal.toFloat() / state.dailyGoal.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)

        val palette = when (state.mode) {
            OverlayMode.COMPACT -> PillPalette("#EB0A0A0A", "#383838", "#3B82F6")
            OverlayMode.PROGRESS -> PillPalette("#F2121212", "#404040", "#3B82F6")
            OverlayMode.WARNING -> PillPalette("#F2121212", "#F59E0B", "#F59E0B")
            OverlayMode.DETOX -> PillPalette("#F2121212", "#10B981", "#10B981")
            OverlayMode.BLOCKED -> PillPalette("#FA0A0A0A", "#EF4444", "#EF4444")
        }

        background = createPillDrawable(palette.bgHex, palette.borderHex)
        ringGauge.update(progress = progress, accentColor = Color.parseColor(palette.ringHex))

        // Platform indicator dot
        if (state.foregroundPlatform != null) {
            platformDotView.visibility = VISIBLE
            val dotColor = when (state.foregroundPlatform) {
                ShortVideoPlatform.INSTAGRAM -> "#E1306C"
                ShortVideoPlatform.YOUTUBE -> "#EF4444"
                ShortVideoPlatform.FACEBOOK -> "#2563EB"
            }
            (platformDotView.background as? GradientDrawable)?.setColor(Color.parseColor(dotColor))
        } else {
            platformDotView.visibility = GONE
        }

        val showExpanded = state.expanded || state.mode == OverlayMode.BLOCKED || state.mode == OverlayMode.DETOX
        expandedSection.visibility = if (showExpanded) VISIBLE else GONE

        val dataCompactSuffix = if (state.showDataUsage) {
            " • ${DataUsageFormatter.formatCompact(state.todayDataBytes)}"
        } else {
            ""
        }
        val dataFullSuffix = if (state.showDataUsage) {
            " • ${DataUsageFormatter.format(state.todayDataBytes)}"
        } else {
            ""
        }

        when (state.mode) {
            OverlayMode.COMPACT -> {
                primaryCountView.text = "${state.todayTotal}$dataCompactSuffix"
            }
            OverlayMode.PROGRESS -> {
                primaryCountView.text = "${state.todayTotal} / ${state.dailyGoal}$dataCompactSuffix"
                val baseSubtitle = state.foregroundPlatform?.feedLabel ?: "Tap to collapse • Drag to move"
                subtitleView.text = "$baseSubtitle$dataFullSuffix"
                detoxChip.visibility = VISIBLE
                hideChip.visibility = VISIBLE
            }
            OverlayMode.WARNING -> {
                primaryCountView.text = "${state.todayTotal} / ${state.dailyGoal}$dataCompactSuffix"
                subtitleView.text = "Daily limit nearly reached$dataFullSuffix"
                detoxChip.visibility = VISIBLE
                hideChip.visibility = VISIBLE
            }
            OverlayMode.DETOX -> {
                primaryCountView.text = DateTimeUtils.formatCountdown(state.detoxRemainingMillis)
                subtitleView.text = "Detox active$dataFullSuffix"
                detoxChip.visibility = GONE
                hideChip.visibility = VISIBLE
            }
            OverlayMode.BLOCKED -> {
                primaryCountView.text = "${state.todayTotal} / ${state.dailyGoal}$dataCompactSuffix"
                subtitleView.text = "Short-video feed restricted$dataFullSuffix"
                detoxChip.visibility = GONE
                hideChip.visibility = GONE
            }
        }

        // Subtle tactile visual pulse when scroll counter increments
        if (lastRenderedTotal in 0 until state.todayTotal) {
            animate().cancel()
            scaleX = 1.07f
            scaleY = 1.07f
            animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
        }
        lastRenderedTotal = state.todayTotal
    }

    private fun createActionChip(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 10.5f
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            setPadding((8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 10f * dp
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (5 * dp).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createPillDrawable(fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke((1.25f * dp).toInt(), Color.parseColor(strokeHex))
            cornerRadius = 20f * dp
        }
    }

    private data class PillPalette(
        val bgHex: String,
        val borderHex: String,
        val ringHex: String
    )

    private class MiniProgressRingView(context: Context) : View(context) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(60, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#3B82F6")
            strokeCap = Paint.Cap.ROUND
        }
        private val rect = RectF()
        private var progress: Float = 0f

        fun update(progress: Float, accentColor: Int) {
            this.progress = progress.coerceIn(0f, 1f)
            arcPaint.color = accentColor
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val stroke = (width * 0.16f).coerceAtLeast(3f)
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            val pad = stroke / 2f + 1f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }
    }
}
