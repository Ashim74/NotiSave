package com.droidnova.notificationhistory.presentation.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Sideways swipes that lead to another page of [pager] move it with the finger, also when they
 * start on a row with a swipe of its own; swipes toward a side without a page are left to that
 * row. The pager's own scrolling must be off. [onSettle] gets the page to rest on. While not
 * [enabled] a sideways swipe does nothing at all, rather than count as a tap on the row.
 */
fun Modifier.swipeBetweenPages(
    pager: PagerState,
    enabled: Boolean,
    onSettle: (Int) -> Unit
): Modifier = composed {
    val settle by rememberUpdatedState(onSettle)
    // How a finger's move to the right changes the page.
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    pointerInput(pager, enabled, direction) {
        awaitEachGesture {
            // Watched before the rows see it, so a swipe can be taken from them.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val from = pager.currentPage
            val velocity = VelocityTracker().apply { addPointerInputChange(down) }
            var swiping = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                velocity.addPointerInputChange(change)
                if (!swiping) {
                    val moved = change.position - down.position
                    if (abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) >= abs(moved.x)) return@awaitEachGesture
                    if (abs(moved.x) > viewConfiguration.touchSlop) {
                        val target = from + if (moved.x * direction > 0) 1 else -1
                        if (enabled && target !in 0 until pager.pageCount) return@awaitEachGesture
                        swiping = true
                    }
                }
                if (swiping) {
                    if (enabled) pager.dispatchRawDelta(change.positionChange().x * direction)
                    change.consume()
                }
                if (!change.pressed) break
            }
            if (swiping && enabled) {
                val moved = pager.currentPage + pager.currentPageOffsetFraction - from
                val speed = velocity.calculateVelocity().x * direction
                settle(pageAfterSwipe(from, pager.pageCount, moved, speed, FLING_SPEED.toPx()))
            }
        }
    }
}

private val FLING_SPEED = 400.dp

/** The page a swipe ends on: a flick decides by its direction, a slow drag by how far it went. */
internal fun pageAfterSwipe(from: Int, pageCount: Int, moved: Float, speed: Float, flingSpeed: Float): Int {
    val step = when {
        speed > flingSpeed -> if (moved > 0) 1 else 0
        speed < -flingSpeed -> if (moved < 0) -1 else 0
        moved > 0.35f -> 1
        moved < -0.35f -> -1
        else -> 0
    }
    return (from + step).coerceIn(0, pageCount - 1)
}
