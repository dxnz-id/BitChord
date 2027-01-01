package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightStyle
import com.music.bitchord.ui.components.backdrop.internal.RimBandHighlightShaderString
import com.music.bitchord.ui.components.backdrop.internal.RoundedRectRefractionShaderString
import com.music.bitchord.ui.components.backdrop.internal.RoundedRectRefractionWithDispersionShaderString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.math.tanh

class PressScaleTest {

    @Test
    fun `pull offset stays within three dp and keeps direction`() {
        val unit = 2.75f
        assertEquals(Offset.Zero, pullOffset(Offset.Zero, unit))

        val max = 3f * unit
        val far = pullOffset(Offset(10_000f, 0f), unit)
        assertTrue(far.x <= max && far.x > max * 0.99f)
        assertEquals(0f, far.y, 1e-4f)

        val diagonal = pullOffset(Offset(30f, -40f), unit)
        val length = diagonal.getDistance()
        assertEquals(max * tanh(50f / (max * 2.6f + unit)), length, 1e-3f)
        assertEquals(-0.8f, diagonal.y / length, 1e-4f)
    }

    @Test
    fun `pressed highlight tracks press scale`() {
        assertEquals(0f, GlassPressVisual(1f, Offset.Zero).highlight, 0f)
        assertEquals(0.5f, GlassPressVisual(1.04f, Offset.Zero).highlight, 0.001f)
        assertEquals(1f, GlassPressVisual(1.08f, Offset.Zero).highlight, 0f)
        assertEquals(1f, GlassPressVisual(1.15f, Offset.Zero).highlight, 0f)
    }

    @Test
    fun `highlight boost brightens rim up to full alpha`() {
        assertEquals(Highlight.Default, glassHighlight(1f))
        assertEquals(0.75f, glassHighlight(1.5f).style.color.alpha, 0.001f)
        assertEquals(1f, glassHighlight(2f).style.color.alpha, 0.001f)
        assertEquals(0.5f, glassHighlight(0.5f).alpha, 0f)
    }

    @Test
    fun `runtime highlight uses the rim band shader`() {
        val band = glassHighlight(1.5f, runtimeShader = true)
        val style = band.style as HighlightStyle.RimBand
        assertEquals(1.5f, style.amount, 0f)
        assertEquals(1.1f, band.width.value, 0f)
        assertEquals(0f, band.blurRadius.value, 0f)

        val dim = glassHighlight(0.5f, runtimeShader = true)
        assertEquals(0.5f, (dim.style as HighlightStyle.RimBand).amount, 0f)
    }

    @Test
    fun `rim band shader aligns its sdf with the canvas origin`() {
        assertTrue(RimBandHighlightShaderString.contains("float2 centeredCoord = coord - halfSize;"))
        assertFalse(RimBandHighlightShaderString.contains("coord - float2(1.0) - halfSize"))
        assertTrue(RimBandHighlightShaderString.contains("if (lobeBlend > 0.0)"))
        assertTrue(RimBandHighlightShaderString.contains("mergedField("))
        assertFalse(RimBandHighlightShaderString.contains("mix(sd2, sd1, h)"))
    }

    @Test
    fun `refraction shaders use angle aware merged lobes`() {
        listOf(
            RoundedRectRefractionShaderString,
            RoundedRectRefractionWithDispersionShaderString,
        ).forEach { shader ->
            assertTrue(shader.contains("mergedField("))
            assertFalse(shader.contains("unionBlend * (1.0 - unionBlend)"))
        }
    }

    @Test
    fun `merged lobes do not bulge where edges align`() {
        val sd = smoothUnionSdf(
            x = 150f,
            y = -5f,
            primary = Rect(0f, 0f, 200f, 48f),
            secondary = Rect(120f, 0f, 180f, 48f),
            primaryRadius = 24f,
            secondaryRadius = 24f,
            blend = 44f,
        )
        assertEquals(5f, sd, 0.001f)
    }

    @Test
    fun `merged lobes fill a genuine notch with round union`() {
        val sd = smoothUnionSdf(
            x = 144f,
            y = 49f,
            primary = Rect(0f, 50f, 200f, 98f),
            secondary = Rect(120f, 0f, 168f, 48f),
            primaryRadius = 24f,
            secondaryRadius = 24f,
            blend = 44f,
        )
        assertEquals(44f - 43f * sqrt(2f), sd, 0.001f)
    }

    @Test
    fun `smooth union shape exposes lobes for the rim shader`() {
        val lobes = GlassLobes(
            primary = Rect(0f, 0f, 48f, 48f),
            secondary = Rect(100f, 0f, 148f, 48f),
            primaryRadius = 24f,
            secondaryRadius = 24f,
            blend = 44f,
        )
        assertEquals(lobes, SmoothUnionShape(lobes).lobes)
    }

    @Test
    fun `spring integrates with 240hz semi implicit euler substeps`() {
        val c = 2f * 0.55f * sqrt(500f)
        val oneBig = EulerSpring(1f)
        assertTrue(oneBig.step(0.05f, 1.08f, 500f, c))

        val manySmall = EulerSpring(1f)
        repeat(12) {
            assertTrue(manySmall.step(1f / 240f, 1.08f, 500f, c))
        }
        assertEquals(manySmall.value, oneBig.value, 1e-4f)
        assertTrue(oneBig.value > 1f)

        val clamped = EulerSpring(1f)
        clamped.step(0.5f, 1.08f, 500f, c)
        assertEquals(oneBig.value, clamped.value, 1e-4f)
    }

    @Test
    fun `spring settles on its target`() {
        val spring = EulerSpring(1f)
        val c = 2f * 0.55f * sqrt(500f)
        var active = true
        var frames = 0
        while (active && frames < 240) {
            active = spring.step(1f / 60f, 1.08f, 500f, c)
            frames++
        }
        assertFalse(active)
        assertEquals(1.08f, spring.value, 0f)
        assertTrue(frames < 120)
    }
}
