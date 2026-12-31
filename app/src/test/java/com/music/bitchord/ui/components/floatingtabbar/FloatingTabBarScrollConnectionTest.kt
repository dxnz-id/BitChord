package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingTabBarScrollConnectionTest {

    @Test
    fun `scrolling down collapses and scrolling up expands`() {
        val connection = FloatingTabBarScrollConnection(initialIsInline = false, scrollThresholdPx = 50f)

        connection.onPreScroll(Offset(0f, -60f), NestedScrollSource.UserInput)
        assertTrue(connection.isInline)

        connection.onPreScroll(Offset(0f, 60f), NestedScrollSource.UserInput)
        assertFalse(connection.isInline)
    }

    @Test
    fun `small scrolls accumulate and direction change resets`() {
        val connection = FloatingTabBarScrollConnection(initialIsInline = false, scrollThresholdPx = 50f)

        connection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)
        assertFalse(connection.isInline)
        connection.onPreScroll(Offset(0f, 30f), NestedScrollSource.UserInput)
        connection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)
        assertFalse(connection.isInline)
        connection.onPreScroll(Offset(0f, -30f), NestedScrollSource.UserInput)
        assertTrue(connection.isInline)
    }

    @Test
    fun `explicit expand and inline win over accumulated scroll`() {
        val connection = FloatingTabBarScrollConnection(initialIsInline = false, scrollThresholdPx = 50f)

        connection.onPreScroll(Offset(0f, -40f), NestedScrollSource.UserInput)
        connection.inline()
        assertTrue(connection.isInline)
        connection.onPreScroll(Offset(0f, 40f), NestedScrollSource.UserInput)
        assertTrue(connection.isInline)
        connection.expand()
        assertFalse(connection.isInline)
    }
}
