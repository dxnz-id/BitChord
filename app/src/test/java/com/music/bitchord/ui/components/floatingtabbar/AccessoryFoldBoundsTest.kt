package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AccessoryFoldBoundsTest {

    private val expanded = Rect(16f, 600f, 384f, 664f)
    private val inline = Rect(72f, 700f, 328f, 756f)

    private val navExpanded = Rect(19f, 717f, 371f, 779f)
    private val navInline = Rect(28f, 724f, 76f, 772f)
    private val searchExpanded = Rect(309f, 717f, 371f, 779f)
    private val searchInline = Rect(314f, 724f, 362f, 772f)
    private val accExpanded = Rect(19f, 661f, 371f, 709f)
    private val accInline = Rect(90f, 724f, 300f, 772f)

    @Test
    fun `both ends of the fold are the two densities untouched`() {
        assertEquals(expanded, accessoryFoldRect(expanded, inline, 0f))
        assertEquals(inline, accessoryFoldRect(expanded, inline, 1f))
        assertEquals(inline, accessoryFoldRect(inline, expanded, 0f))
        assertEquals(expanded, accessoryFoldRect(inline, expanded, 1f))
    }

    @Test
    fun `collapsing widens on accX and drops on accY`() {
        val atHalf = accessoryFoldRect(expanded, inline, 0.5f)
        assertEquals(expanded.left + (inline.left - expanded.left) * 0.75f, atHalf.left, 0.001f)
        assertEquals(expanded.width + (inline.width - expanded.width) * 0.75f, atHalf.width, 0.001f)
        assertEquals(expanded.top, atHalf.top, 0.001f)

        val atThreeQuarters = accessoryFoldRect(expanded, inline, 0.75f)
        assertEquals(expanded.top + (inline.top - expanded.top) * 0.5f, atThreeQuarters.top, 0.001f)
    }

    @Test
    fun `expanding mirrors collapsing`() {
        for (q in listOf(0.1f, 0.3f, 0.6f, 0.9f)) {
            assertRectEquals(accessoryFoldRect(expanded, inline, q), accessoryFoldRect(inline, expanded, 1f - q))
            assertRectEquals(navFoldRect(navExpanded, navInline, q), navFoldRect(navInline, navExpanded, 1f - q))
        }
    }

    @Test
    fun `nav reaches near inline halfway through the fold`() {
        assertEquals(navExpanded, navFoldRect(navExpanded, navInline, 0f))
        assertEquals(navInline, navFoldRect(navExpanded, navInline, 1f))
        val half = navFoldRect(navExpanded, navInline, 0.5f)
        assertEquals(navInline.left, half.left, 1f)
        assertEquals(navInline.top, half.top, 0.5f)
    }

    @Test
    fun `accessory never overlaps nav or search during the fold`() {
        var t = 0f
        while (t <= 1f) {
            val acc = accessoryFoldRect(accExpanded, accInline, t)
            val nav = navFoldRect(navExpanded, navInline, t)
            val search = navFoldRect(searchExpanded, searchInline, t)
            assertFalse("accessory overlaps nav at t=$t", acc.overlaps(nav))
            assertFalse("accessory overlaps search at t=$t", acc.overlaps(search))
            t += 0.005f
        }
    }

    private fun assertRectEquals(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, 0.001f)
        assertEquals(expected.top, actual.top, 0.001f)
        assertEquals(expected.right, actual.right, 0.001f)
        assertEquals(expected.bottom, actual.bottom, 0.001f)
    }
}
