package com.example.services.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs

/**
 * Manages the Android WindowManager overlay attachment, non-intrusive window flags,
 * smooth drag + magnetic horizontal edge-snap animation, orientation clamping, and
 * leak-free teardown for FloatingCounterPillView.
 */
class FloatingCounterOverlayController(
    private val context: Context,
    private val onPositionSettled: (x: Int, y: Int) -> Unit,
    private val onSingleTap: () -> Unit,
    private val onOpenDashboard: () -> Unit,
    private val onStartQuickDetox: () -> Unit,
    private val onHideTemporarily: () -> Unit,
    private val onToggleExpanded: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val dp = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var pillView: FloatingCounterPillView? = null
    private var params: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var snapToEdgeEnabled: Boolean = true

    val isAttached: Boolean
        get() = pillView != null

    @SuppressLint("ClickableViewAccessibility")
    fun attach(savedX: Int, savedY: Int, snapToEdge: Boolean): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        if (pillView != null) return true

        snapToEdgeEnabled = snapToEdge
        val (screenW, screenH) = currentScreenSize()
        val defaultPos = OverlayGeometry.defaultSafePosition(screenW, screenH, dp)
        val startX = if (savedX >= 0) savedX else defaultPos.x
        val startY = if (savedY >= 0) savedY else defaultPos.y

        val view = FloatingCounterPillView(
            context = context,
            onOpenDashboard = onOpenDashboard,
            onStartQuickDetox = onStartQuickDetox,
            onHideTemporarily = onHideTemporarily,
            onToggleExpanded = onToggleExpanded
        )

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL ensure host app receives all outside touches & back keys
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var isDragging = false

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val (w, h) = currentScreenSize()
                        val clamped = OverlayGeometry.clampToBounds(
                            x = initialX + dx,
                            y = initialY + dy,
                            viewWidthPx = v.width.coerceAtLeast((64 * dp).toInt()),
                            viewHeightPx = v.height.coerceAtLeast((36 * dp).toInt()),
                            screenWidthPx = w,
                            screenHeightPx = h,
                            marginPx = (8 * dp).toInt(),
                            topInsetPx = (28 * dp).toInt(),
                            bottomInsetPx = (48 * dp).toInt()
                        )
                        layoutParams.x = clamped.x
                        layoutParams.y = clamped.y
                        safeUpdateLayout(v, layoutParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) {
                        settlePosition(v, layoutParams)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        onSingleTap()
                    }
                    true
                }
                else -> false
            }
        }

        return runCatching {
            windowManager.addView(view, layoutParams)
            pillView = view
            params = layoutParams
            true
        }.getOrDefault(false)
    }

    fun updateState(
        renderState: FloatingCounterRenderState,
        visible: Boolean,
        snapToEdge: Boolean
    ) {
        snapToEdgeEnabled = snapToEdge
        val view = pillView ?: return
        view.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            view.render(renderState)
        }
    }

    fun resetToSafePosition() {
        val view = pillView ?: return
        val lp = params ?: return
        val (w, h) = currentScreenSize()
        val pos = OverlayGeometry.defaultSafePosition(w, h, dp)
        lp.x = pos.x
        lp.y = pos.y
        safeUpdateLayout(view, lp)
        onPositionSettled(pos.x, pos.y)
    }

    fun onConfigurationChanged() {
        val view = pillView ?: return
        val lp = params ?: return
        val (w, h) = currentScreenSize()
        val clamped = OverlayGeometry.clampToBounds(
            x = lp.x,
            y = lp.y,
            viewWidthPx = view.width.coerceAtLeast((64 * dp).toInt()),
            viewHeightPx = view.height.coerceAtLeast((36 * dp).toInt()),
            screenWidthPx = w,
            screenHeightPx = h,
            marginPx = (8 * dp).toInt(),
            topInsetPx = (28 * dp).toInt(),
            bottomInsetPx = (48 * dp).toInt()
        )
        lp.x = if (snapToEdgeEnabled) {
            OverlayGeometry.snapToNearestHorizontalEdge(
                currentX = clamped.x,
                viewWidthPx = view.width.coerceAtLeast((64 * dp).toInt()),
                screenWidthPx = w,
                edgeMarginPx = (10 * dp).toInt()
            )
        } else {
            clamped.x
        }
        lp.y = clamped.y
        safeUpdateLayout(view, lp)
    }

    fun detach() {
        snapAnimator?.cancel()
        snapAnimator = null
        pillView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        pillView = null
        params = null
    }

    private fun settlePosition(view: View, lp: WindowManager.LayoutParams) {
        val (w, _) = currentScreenSize()
        val targetX = if (snapToEdgeEnabled) {
            OverlayGeometry.snapToNearestHorizontalEdge(
                currentX = lp.x,
                viewWidthPx = view.width.coerceAtLeast((64 * dp).toInt()),
                screenWidthPx = w,
                edgeMarginPx = (10 * dp).toInt()
            )
        } else {
            lp.x
        }

        if (targetX == lp.x) {
            onPositionSettled(lp.x, lp.y)
            return
        }

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                safeUpdateLayout(view, lp)
            }
            start()
        }
        onPositionSettled(targetX, lp.y)
    }

    private fun safeUpdateLayout(view: View, lp: WindowManager.LayoutParams) {
        if (view.isAttachedToWindow && Settings.canDrawOverlays(context)) {
            runCatching { windowManager.updateViewLayout(view, lp) }
        }
    }

    private fun currentScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }
}
