package com.droidnova.notificationhistory.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PageSwipeTest {

    private fun end(from: Int, moved: Float, speed: Float = 0f) =
        pageAfterSwipe(from, pageCount = 2, moved = moved, speed = speed, flingSpeed = 100f)

    @Test
    fun aSlowDragCountsByDistance() {
        assertEquals(1, end(from = 0, moved = 0.5f))
        assertEquals(0, end(from = 0, moved = 0.2f))
        assertEquals(0, end(from = 1, moved = -0.5f))
    }

    @Test
    fun aFlickCountsByDirection() {
        assertEquals(1, end(from = 0, moved = 0.1f, speed = 500f))
        assertEquals(0, end(from = 0, moved = 0.6f, speed = -500f))
        assertEquals(0, end(from = 1, moved = -0.1f, speed = -500f))
    }

    @Test
    fun itNeverLeavesThePages() {
        assertEquals(1, end(from = 1, moved = 0.5f))
        assertEquals(0, end(from = 0, moved = -0.5f))
    }
}
