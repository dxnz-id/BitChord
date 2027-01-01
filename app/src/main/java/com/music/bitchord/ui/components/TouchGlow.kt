package com.music.bitchord.ui.components

import android.graphics.RuntimeShader as AndroidRuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.exp

private const val TOUCH_GLOW_NOISE = 0.2f

private const val TOUCH_GLOW_SHADER = """
uniform float2 center;
uniform float2 origin;
uniform float sigma;
uniform float alpha;
uniform float noise;
half4 main(float2 coord) {
    float2 d = coord - center;
    float g = alpha * exp(-dot(d, d) / (2.0 * sigma * sigma));
    float2 fc = coord + origin;
    float nz = fract(sin(dot(fc, float2(12.9898, 78.233))) * 43758.5453);
    float v = g * (1.0 + noise * (nz * 2.0 - 1.0));
    return half4(v, v, v, v);
}
"""

private val glowShaders = WeakHashMap<LayoutCoordinates, AndroidRuntimeShader>()

internal object TouchGlow {
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    var strength by mutableFloatStateOf(0f)
        internal set
    var target by mutableIntStateOf(0)
        private set

    fun touch(windowPosition: Offset) {
        x = windowPosition.x
        y = windowPosition.y
        target = 1
    }

    fun release() {
        target = 0
    }
}

@Composable
internal fun TouchGlowDriver() {
    LaunchedEffect(Unit) {
        snapshotFlow { TouchGlow.target }.collectLatest { target ->
            var last = -1L
            while (true) {
                val now = withFrameNanos { it }
                if (last < 0) {
                    last = now
                    continue
                }
                val dt = (now - last) / 1e9f
                last = now
                val s = TouchGlow.strength
                val ns = s + (target - s) * (1f - exp(-dt / (if (target > s) 0.07f else 0.35f)))
                val active = abs(ns - s) > 0.0004f || (target == 0 && s > 0.002f)
                if (!active) {
                    if (target == 0) TouchGlow.strength = 0f
                    break
                }
                TouchGlow.strength = if (target == 0 && ns < 0.004f) 0f else ns
            }
        }
    }
}

internal fun DrawScope.drawTouchGlow(coordinates: LayoutCoordinates?) {
    val strength = TouchGlow.strength
    if (strength <= 0f || coordinates == null) return
    val center = coordinates.windowToLocal(Offset(TouchGlow.x, TouchGlow.y))
    val sigma = 72.dp.toPx()
    val alpha = strength * 0.14f
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = glowShaders.getOrPut(coordinates) { AndroidRuntimeShader(TOUCH_GLOW_SHADER) }
        shader.setFloatUniform("center", center.x, center.y)
        val origin = coordinates.positionInWindow()
        shader.setFloatUniform("origin", origin.x, origin.y)
        shader.setFloatUniform("sigma", sigma)
        shader.setFloatUniform("alpha", alpha)
        shader.setFloatUniform("noise", TOUCH_GLOW_NOISE)
        drawRect(brush = ShaderBrush(shader), blendMode = BlendMode.Plus)
        return
    }
    val brush = Brush.radialGradient(
        0f to Color.White.copy(alpha = alpha),
        0.2f to Color.White.copy(alpha = alpha * 0.835f),
        0.4f to Color.White.copy(alpha = alpha * 0.487f),
        0.6f to Color.White.copy(alpha = alpha * 0.198f),
        0.8f to Color.White.copy(alpha = alpha * 0.056f),
        1f to Color.Transparent,
        center = center,
        radius = sigma * 3f,
    )
    drawRect(brush = brush, blendMode = BlendMode.Plus)
}
