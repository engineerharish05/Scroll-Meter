package com.rishinnovations.scrollmeter.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.widget.FrameLayout
import android.widget.ImageView
import com.rishinnovations.scrollmeter.R
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.rishinnovations.scrollmeter.data.Prefs
import kotlin.math.abs
import kotlin.math.roundToInt

private const val INK = 0xFF010100.toInt()
private const val CREAM = 0xFFF5EFDF.toInt()
private const val ORANGE = 0xFFFF5206.toInt()
private const val YELLOW = 0xFFFEC207.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** The three windows the service draws: floating counter, tab cover and block panel. */
class Overlays(private val service: AccessibilityService, private val prefs: Prefs) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val density get() = service.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()

    private var counter: View? = null
    private var counterNumber: TextView? = null
    private var counterLimit: TextView? = null
    private var counterFill: View? = null
    private var counterTrack: View? = null
    private var counterParams: WindowManager.LayoutParams? = null
    private var cover: View? = null
    private var coverParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelTitle: TextView? = null
    private var panelDetail: TextView? = null

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Use raw screen coordinates, the same ones accessibility bounds are given in.
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private val grotesk: Typeface by lazy {
        runCatching { service.resources.getFont(R.font.space_grotesk_bold) }.getOrDefault(Typeface.DEFAULT_BOLD)
    }

    private fun box(color: Int, radius: Int = 8, border: Int = 3) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(border), INK)
    }

    /** A box with the design's hard offset shadow. Needs 3dp of room right and below. */
    private fun shadowBox(color: Int, radius: Int = 8): LayerDrawable {
        val shadow = GradientDrawable().apply { setColor(INK); cornerRadius = dp(radius).toFloat() }
        val face = box(color, radius)
        return LayerDrawable(arrayOf(shadow, face)).apply {
            setLayerInset(0, dp(3), dp(3), 0, 0)
            setLayerInset(1, 0, 0, dp(3), dp(3))
        }
    }

    private fun add(view: View, layout: WindowManager.LayoutParams): Boolean =
        runCatching { windows.addView(view, layout) }.isSuccess

    private fun remove(view: View?) {
        if (view != null) runCatching { windows.removeView(view) }
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    fun showCounter(count: Int, limit: Int) {
        if (!prefs.floating) return hideCounter()
        val screen = windows.currentWindowMetrics.bounds
        val size = prefs.counterSize.coerceIn(0, 2)
        val view = counter ?: LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val number = TextView(service).apply { typeface = grotesk; setTextColor(INK); includeFontPadding = false }
            val limitText = TextView(service).apply { typeface = grotesk; setTextColor(INK); includeFontPadding = false }
            val track = FrameLayout(service).apply { background = box(WHITE, 4, 2) }
            val fill = View(service).apply { background = box(ORANGE, 3, 0) }
            track.addView(fill, FrameLayout.LayoutParams(0, FrameLayout.LayoutParams.MATCH_PARENT).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
            addView(number)
            addView(limitText)
            addView(track, LinearLayout.LayoutParams(dp(56 + size * 14), dp(8)).apply { topMargin = dp(4) })
            val layout = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
            layout.x = if (prefs.counterX >= 0) prefs.counterX else screen.width() - dp(100)
            layout.y = if (prefs.counterY >= 0) prefs.counterY else dp(80)
            setOnTouchListener(Drag(layout))
            if (!add(this, layout)) return
            counter = this
            counterParams = layout
            counterNumber = number
            counterLimit = limitText
            counterFill = fill
            counterTrack = track
        }
        view.setPadding(dp(10 + size * 2), dp(6 + size), dp(13 + size * 2), dp(9 + size))
        view.background = shadowBox(if (count >= limit) ORANGE else YELLOW)
        view.alpha = prefs.counterOpacity.coerceIn(40, 100) / 100f
        counterNumber?.textSize = floatArrayOf(22f, 28f, 36f)[size]
        counterNumber?.text = "$count"
        counterLimit?.textSize = floatArrayOf(11f, 13f, 15f)[size]
        counterLimit?.text = "/ $limit"
        counterTrack?.let { track ->
            val trackWidth = dp(56 + size * 14) - dp(4)
            val fraction = if (limit > 0) (count.toFloat() / limit).coerceIn(0f, 1f) else 0f
            counterFill?.layoutParams = (counterFill?.layoutParams as FrameLayout.LayoutParams).apply { width = (trackWidth * fraction).roundToInt() }
        }
        view.contentDescription = "$count of $limit reels today"
        // Keep it on screen after a rotation or a size change.
        counterParams?.let { layout ->
            val x = layout.x.coerceIn(0, (screen.width() - view.width).coerceAtLeast(0))
            val y = layout.y.coerceIn(0, (screen.height() - view.height).coerceAtLeast(0))
            if (view.width > 0 && (x != layout.x || y != layout.y)) {
                layout.x = x
                layout.y = y
                windows.updateViewLayout(view, layout)
            }
        }
    }

    private inner class Drag(private val layout: WindowManager.LayoutParams) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var downX = 0f
        private var downY = 0f
        private var moved = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = layout.x
                    startY = layout.y
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) + abs(dy) > ViewConfiguration.get(service).scaledTouchSlop) moved = true
                    if (moved) {
                        val screen = windows.currentWindowMetrics.bounds
                        layout.x = (startX + dx).roundToInt().coerceIn(0, (screen.width() - view.width).coerceAtLeast(0))
                        layout.y = (startY + dy).roundToInt().coerceIn(0, (screen.height() - view.height).coerceAtLeast(0))
                        runCatching { windows.updateViewLayout(view, layout) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (moved) {
                    prefs.counterX = layout.x
                    prefs.counterY = layout.y
                }
            }
            return true
        }
    }

    fun hideCounter() {
        remove(counter)
        counter = null
        counterParams = null
    }

    /** Sits exactly over the Reels or Shorts tab and swallows taps on it. */
    fun showCover(bounds: Rect) {
        val layout = coverParams ?: params(bounds.width(), bounds.height())
        val changed = layout.x != bounds.left || layout.y != bounds.top ||
            layout.width != bounds.width() || layout.height != bounds.height()
        layout.x = bounds.left
        layout.y = bounds.top
        layout.width = bounds.width()
        layout.height = bounds.height()
        val existing = cover
        if (existing != null) {
            if (changed) runCatching { windows.updateViewLayout(existing, layout) }
            return
        }
        val view = TextView(service).apply {
            text = "Blocked"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(INK)
            typeface = grotesk
            background = box(YELLOW)
            isClickable = true
        }
        if (add(view, layout)) {
            cover = view
            coverParams = layout
        }
    }

    fun hideCover() {
        remove(cover)
        cover = null
        coverParams = null
    }

    val panelShown get() = panel != null

    fun showPanel(title: String, detail: String, onBack: () -> Unit) {
        if (panel == null) {
            val logo = ImageView(service).apply {
                setImageResource(R.drawable.logo_card)
                contentDescription = null
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val titleView = TextView(service).apply {
                textSize = 26f
                gravity = Gravity.CENTER
                setTextColor(INK)
                typeface = grotesk
                setPadding(0, dp(16), 0, dp(14))
            }
            val detailView = TextView(service).apply {
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(INK)
                typeface = grotesk
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = box(YELLOW, 10)
            }
            val button = Button(service).apply {
                text = "Go back"
                isAllCaps = false
                textSize = 18f
                setTextColor(INK)
                typeface = grotesk
                background = shadowBox(ORANGE, 10)
                minHeight = dp(56)
                setOnClickListener { onBack() }
            }
            val column = LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(16), dp(24), dp(16))
                addView(logo, LinearLayout.LayoutParams(dp(150), dp(150)))
                addView(titleView)
                addView(detailView, LinearLayout.LayoutParams(dp(280), LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(button, LinearLayout.LayoutParams(dp(280), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
            }
            // Scrolls on short screens and large fonts, so Go back can always be reached.
            val view = ScrollView(service).apply {
                isFillViewport = true
                setBackgroundColor(CREAM)
                isClickable = true
                addView(column)
            }
            // Leaves the system bars free, so Home and Back always work.
            val layout = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            layout.fitInsetsTypes = android.view.WindowInsets.Type.systemBars()
            if (!add(view, layout)) return
            panel = view
            panelTitle = titleView
            panelDetail = detailView
        }
        panelTitle?.text = title
        panelDetail?.text = detail
    }

    fun hidePanel() {
        remove(panel)
        panel = null
    }

    fun hideAll() {
        hideCounter()
        hideCover()
        hidePanel()
    }
}
