package com.example.services.overlay

import com.example.domain.model.OverlayMode

data class OverlayPoint(val x: Int, val y: Int)

/**
 * Pure geometry and state-resolution utilities for the non-intrusive floating counter overlay.
 * Keeps the overlay clamped inside safe screen margins and away from status/navigation bars
 * and host-app right-side Reels/Shorts interaction rails.
 */
object OverlayGeometry {

    fun defaultSafePosition(
        screenWidthPx: Int,
        screenHeightPx: Int,
        density: Float
    ): OverlayPoint {
        val marginX = (12 * density).toInt()
        // Place in upper-left safe zone so right-hand Like/Comment/Share buttons remain unobstructed
        val safeTopY = (screenHeightPx * 0.14f).toInt().coerceAtLeast((88 * density).toInt())
        return OverlayPoint(x = marginX.coerceIn(0, (screenWidthPx - 1).coerceAtLeast(0)), y = safeTopY)
    }

    fun clampToBounds(
        x: Int,
        y: Int,
        viewWidthPx: Int,
        viewHeightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        marginPx: Int,
        topInsetPx: Int,
        bottomInsetPx: Int
    ): OverlayPoint {
        val maxX = (screenWidthPx - viewWidthPx - marginPx).coerceAtLeast(marginPx)
        val minY = topInsetPx + marginPx
        val maxY = (screenHeightPx - viewHeightPx - bottomInsetPx - marginPx).coerceAtLeast(minY)
        return OverlayPoint(
            x = x.coerceIn(marginPx, maxX),
            y = y.coerceIn(minY, maxY)
        )
    }

    fun snapToNearestHorizontalEdge(
        currentX: Int,
        viewWidthPx: Int,
        screenWidthPx: Int,
        edgeMarginPx: Int
    ): Int {
        val centerX = currentX + viewWidthPx / 2
        val rightEdgeX = (screenWidthPx - viewWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        return if (centerX < screenWidthPx / 2) edgeMarginPx else rightEdgeX
    }

    fun resolveOverlayMode(
        isBlocked: Boolean,
        detoxRemainingMillis: Long,
        todayTotal: Int,
        dailyGoal: Int,
        warningThresholdPercent: Int,
        expanded: Boolean
    ): OverlayMode {
        val safeGoal = dailyGoal.coerceAtLeast(1)
        val warnAt = ((safeGoal * warningThresholdPercent.coerceIn(50, 95)) / 100.0).toInt().coerceAtLeast(1)
        return when {
            isBlocked -> OverlayMode.BLOCKED
            detoxRemainingMillis > 0L -> OverlayMode.DETOX
            todayTotal >= safeGoal -> OverlayMode.BLOCKED
            todayTotal >= warnAt -> OverlayMode.WARNING
            expanded -> OverlayMode.PROGRESS
            else -> OverlayMode.COMPACT
        }
    }
}
