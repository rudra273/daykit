package com.daykit.core.designsystem.components

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardScrollTest {

    @Test
    fun cursorComfortablyInsideViewport_doesNotScroll() {
        val delta = keyboardBringIntoViewDistance(
            offset = 400f,
            size = 60f,
            containerSize = 1000f,
            bottomMarginPx = 72f,
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun cursorInsideBottomMarginZone_scrollsToKeepBreathingRoomAboveKeyboard() {
        val delta = keyboardBringIntoViewDistance(
            offset = 920f,
            size = 60f,
            containerSize = 1000f,
            bottomMarginPx = 72f,
        )
        assertEquals(52f, delta, 0.001f)
    }

    @Test
    fun cursorBelowViewport_scrollsDownPastNewLinePlusMargin() {
        val delta = keyboardBringIntoViewDistance(
            offset = 1000f,
            size = 60f,
            containerSize = 1000f,
            bottomMarginPx = 72f,
        )
        assertEquals(132f, delta, 0.001f)
    }

    @Test
    fun cursorAboveTopOfViewport_scrollsUpToTopEdge() {
        val delta = keyboardBringIntoViewDistance(
            offset = -45f,
            size = 60f,
            containerSize = 1000f,
            bottomMarginPx = 72f,
        )
        assertEquals(-45f, delta, 0.001f)
    }

    @Test
    fun tinyViewport_clampsBottomMarginSoCursorStillFits() {
        val delta = keyboardBringIntoViewDistance(
            offset = 50f,
            size = 60f,
            containerSize = 100f,
            bottomMarginPx = 72f,
        )
        assertEquals(50f, delta, 0.001f)
    }

    @Test
    fun oversizedFocusedFieldSpanningViewport_doesNotJumpToTop() {
        val delta = keyboardBringIntoViewDistance(
            offset = -300f,
            size = 1800f,
            containerSize = 1000f,
            bottomMarginPx = 72f,
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun zeroViewport_returnsZero() {
        val delta = keyboardBringIntoViewDistance(
            offset = 100f,
            size = 60f,
            containerSize = 0f,
            bottomMarginPx = 72f,
        )
        assertEquals(0f, delta, 0.001f)
    }
}
