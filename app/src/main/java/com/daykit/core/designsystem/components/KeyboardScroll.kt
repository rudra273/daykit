@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.daykit.core.designsystem.components

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.daykit.core.designsystem.Spacing
import kotlin.math.abs

/**
 * [BringIntoViewSpec] that keeps the active cursor line (or focused input) comfortably
 * [bottomMargin] above the bottom of the scroll viewport (the top of the IME).
 */
@Composable
fun rememberKeyboardBringIntoViewSpec(
    bottomMargin: Dp = Spacing.xl,
): BringIntoViewSpec {
    val bottomMarginPx = with(LocalDensity.current) { bottomMargin.toPx() }
    return remember(bottomMarginPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = keyboardBringIntoViewDistance(
                offset = offset,
                size = size,
                containerSize = containerSize,
                bottomMarginPx = bottomMarginPx,
            )
        }
    }
}

/**
 * Computes the vertical scroll delta to bring a cursor rect or input field into view
 * while preserving [bottomMarginPx] of breathing room above the bottom of the viewport.
 */
internal fun keyboardBringIntoViewDistance(
    offset: Float,
    size: Float,
    containerSize: Float,
    bottomMarginPx: Float,
): Float {
    if (containerSize <= 0f) return 0f
    val leadingEdge = offset
    val trailingEdge = offset + size
    if (size >= containerSize) {
        if (leadingEdge <= 0f && trailingEdge >= containerSize) return 0f
        return if (abs(leadingEdge) < abs(trailingEdge - containerSize)) {
            leadingEdge
        } else {
            trailingEdge - containerSize
        }
    }
    val effectiveBottom = (containerSize - bottomMarginPx.coerceAtLeast(0f)).coerceAtLeast(size)
    return when {
        leadingEdge < 0f -> leadingEdge
        trailingEdge > effectiveBottom -> trailingEdge - effectiveBottom
        else -> 0f
    }
}
