package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class FoldGeometryTest {

    @Test
    fun `fold curve pins ends and stays monotonic`() {
        assertEquals(0f, foldCurve(0f), 0f)
        assertEquals(1f, foldCurve(1f), 0f)
        assertEquals(1f - 0.5f.toDouble().pow(5.5).toFloat(), foldCurve(0.5f), 0.0001f)
        var previous = 0f
        var q = 0f
        while (q <= 1f) {
            val value = foldCurve(q)
            assertTrue("foldCurve fell at q=$q", value >= previous)
            previous = value
            q += 0.05f
        }
    }

    @Test
    fun `mix rect interpolates every edge and midpoint`() {
        val from = Rect(10f, 20f, 70f, 80f)
        val to = Rect(40f, 5f, 120f, 45f)
        assertEquals(from, mixRect(from, to, 0f))
        assertEquals(to, mixRect(from, to, 1f))
        val half = mixRect(from, to, 0.5f)
        assertEquals(25f, half.left, 0.0001f)
        assertEquals(12.5f, half.top, 0.0001f)
        assertEquals(95f, half.right, 0.0001f)
        assertEquals(62.5f, half.bottom, 0.0001f)
    }
}
