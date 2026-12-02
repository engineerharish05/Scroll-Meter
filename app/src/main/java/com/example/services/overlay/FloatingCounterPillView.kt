package com.example.services.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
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
 * Custom lightweight native Android View for the non-intrusive Frosted Glass Floating Scroll Meter.
 * Styled with smoked obsidian glass, diagonal specular rim highlight, and luminous progress ring:
 * - Compact mode: slim frosted pill with luminous goal-progress ring + tabular counter + platform dot.
 * - Expanded mode: live progress header, status subtitle, and frosted quick-action capsules.
 * - Subtle spring pulse animation whenever a new scroll interaction increments the count.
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
    private var lastRenderedMode: OverlayMode? = null

    init {
        orientation = VERTICAL
        elevation = 14f * dp
        setPadding((11 * dp).toInt(), (8 * dp).toInt(), (13 * dp).toInt(), (8 * dp).toInt())
        background = createFrostedGlassPillDrawable("#E6191E29", "#E60C0F16", "#55FFFFFF")

        // Top compact row: [Luminous Mini Progress Ring] [Tabular Count] [Platform Dot]
        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        ringGauge = MiniProgressRingView(context).apply {
            layoutParams = LayoutParams((24 * dp).toInt(), (24 * dp).toInt()).apply {
                marginEnd = (8 * dp).toInt()
            }
        }

        primaryCountView = TextView(context).apply {
            text = "0"
            setTextColor(Color.parseColor("#F7F8FA"))
            textSize = 13.5f
            typeface = Typeface.create(monoTypeface, Typeface.BOLD)
            includeFontPadding = false
            contentDescription = "Short videos watched today"
        }

        platformDotView = View(context).apply {
            layoutParams = LayoutParams((8 * dp).toInt(), (8 * dp).toInt()).apply {
                marginStart = (8 * dp).toInt()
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

        // Expandable details & tactile frosted quick actions
        expandedSection = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
            setPadding(0, (6 * dp).toInt(), 0, 0)
        }

        subtitleView = TextView(context).apply {
            text = "ScrollMeter active"
            setTextColor(Color.parseColor("#B8C0CE"))
            textSize = 11f
            typeface = sansTypeface
        }

        val actionsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (7 * dp).toInt(), 0, 0)
        }

        val openChip = createActionChip("Dashboard", "#F7F8FA", "#0A0B0E", "#FFFFFF") {
            onOpenDashboard()
        }
        detoxChip = createActionChip("15m Detox", "#2A10B981", "#6EE7B7", "#6610B981") {
            onStartQuickDetox()
        }
        hideChip = createActionChip("Hide 10m", "#26FFFFFF", "#E2E6EE", "#33FFFFFF") {
            onHideTemporarily()
        }
        val collapseChip = createActionChip("−", "#1AFFFFFF", "#B8C0CE", "#29FFFFFF") {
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
            OverlayMode.COMPACT -> PillPalette("#E8181D27", "#E80C0F16", "#4AFFFFFF", "#3B82F6")
            OverlayMode.PROGRESS -> PillPalette("#EE1A202C", "#EE0D1017", "#663B82F6", "#3B82F6")
            OverlayMode.WARNING -> PillPalette("#EE1F1B14", "#EE100D09", "#99F59E0B", "#F59E0B")
            OverlayMode.DETOX -> PillPalette("#EE11211B", "#EE0A130F", "#9910B981", "#10B981")
            OverlayMode.BLOCKED -> PillPalette("#F5221215", "#F512090B", "#B3EF4444", "#EF4444")
        }

        if (lastRenderedMode != state.mode) {
            background = createFrostedGlassPillDrawable(palette.bgStartHex, palette.bgEndHex, palette.borderHex)
            lastRenderedMode = state.mode
        }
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
        strokeHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 10.5f
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            setPadding((9 * dp).toInt(), (4.5f * dp).toInt(), (9 * dp).toInt(), (4.5f * dp).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
                cornerRadius = 12f * dp
            }
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (5 * dp).toInt()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createFrostedGlassPillDrawable(
        fillStartHex: String,
        fillEndHex: String,
        strokeHex: String
    ): Drawable {
        val baseLayer = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(fillStartHex), Color.parseColor(fillEndHex))
        ).apply {
            cornerRadius = 22f * dp
            setStroke((1.25f * dp).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
        }
        val specularSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#24FFFFFF"), Color.TRANSPARENT)
        ).apply {
            cornerRadius = 22f * dp
        }
        return LayerDrawable(arrayOf(baseLayer, specularSheen)).apply {
            setLayerInset(1, (1 * dp).toInt(), (1 * dp).toInt(), (1 * dp).toInt(), (10 * dp).toInt())
        }
    }

    private data class PillPalette(
        val bgStartHex: String,
        val bgEndHex: String,
        val borderHex: String,
        val ringHex: String
    )

    private class MiniProgressRingView(context: Context) : View(context) {
        private val wellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(120, 8, 10, 15)
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(55, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(70, 59, 130, 246)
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
            glowPaint.color = Color.argb(
                75,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor)
            )
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val stroke = (width * 0.14f).coerceAtLeast(3f)
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            glowPaint.strokeWidth = stroke * 1.9f
            val pad = stroke + 1.5f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawCircle(width / 2f, height / 2f, (width / 2f) - 1f, wellPaint)
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            if (progress > 0.01f) {
                canvas.drawArc(rect, -90f, 360f * progress, false, glowPaint)
                canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
            }
        }
    }
}
