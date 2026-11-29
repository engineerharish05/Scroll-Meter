package com.example

import com.example.domain.model.OverlayMode
import com.example.services.overlay.OverlayGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingOverlayLogicTest {

    @Test
    fun `default safe position places pill in upper-left safe zone away from right action rail`() {
        val pos = OverlayGeometry.defaultSafePosition(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            density = 3f
        )
        assertTrue(pos.x < 100)
        assertTrue(pos.y >= 240)
        assertTrue(pos.y < 600)
    }

    @Test
    fun `clampToBounds keeps floating counter inside visible safe viewport`() {
        val clampedNeg = OverlayGeometry.clampToBounds(
            x = -200,
            y = -50,
            viewWidthPx = 240,
            viewHeightPx = 100,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            marginPx = 24,
            topInsetPx = 84,
            bottomInsetPx = 144
        )
        assertEquals(24, clampedNeg.x)
        assertEquals(108, clampedNeg.y)

        val clampedMax = OverlayGeometry.clampToBounds(
            x = 2000,
            y = 3000,
            viewWidthPx = 240,
            viewHeightPx = 100,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            marginPx = 24,
            topInsetPx = 84,
            bottomInsetPx = 144
        )
        assertEquals(1080 - 240 - 24, clampedMax.x)
        assertEquals(2400 - 100 - 144 - 24, clampedMax.y)
    }

    @Test
    fun `snapToNearestHorizontalEdge docks pill magnetically to left or right edge`() {
        val leftSnap = OverlayGeometry.snapToNearestHorizontalEdge(
            currentX = 200,
            viewWidthPx = 220,
            screenWidthPx = 1080,
            edgeMarginPx = 30
        )
        assertEquals(30, leftSnap)

        val rightSnap = OverlayGeometry.snapToNearestHorizontalEdge(
            currentX = 600,
            viewWidthPx = 220,
            screenWidthPx = 1080,
            edgeMarginPx = 30
        )
        assertEquals(1080 - 220 - 30, rightSnap)
    }

    @Test
    fun `resolveOverlayMode selects compact, progress, warning, detox, and blocked states accurately`() {
        assertEquals(
            OverlayMode.COMPACT,
            OverlayGeometry.resolveOverlayMode(false, 0L, 12, 100, 80, expanded = false)
        )
        assertEquals(
            OverlayMode.PROGRESS,
            OverlayGeometry.resolveOverlayMode(false, 0L, 12, 100, 80, expanded = true)
        )
        assertEquals(
            OverlayMode.WARNING,
            OverlayGeometry.resolveOverlayMode(false, 0L, 85, 100, 80, expanded = false)
        )
        assertEquals(
            OverlayMode.DETOX,
            OverlayGeometry.resolveOverlayMode(false, 45_000L, 12, 100, 80, expanded = false)
        )
        assertEquals(
            OverlayMode.BLOCKED,
            OverlayGeometry.resolveOverlayMode(true, 0L, 12, 100, 80, expanded = false)
        )
        assertEquals(
            OverlayMode.BLOCKED,
            OverlayGeometry.resolveOverlayMode(false, 0L, 100, 100, 80, expanded = false)
        )
    }
}
