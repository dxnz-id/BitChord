package com.music.bitchord.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

@Stable
internal class EulerSpring(initial: Float = 0f) {
    var value by mutableFloatStateOf(initial)
        private set
    private var velocity = 0f

    fun kick(delta: Float) {
        velocity += delta
    }

    fun step(
        dt: Float,
        target: Float,
        stiffness: Float,
        damping: Float,
        positionEps: Float = 0.0003f,
        velocityEps: Float = 0.001f,
    ): Boolean {
        if (abs(value - target) <= positionEps && abs(velocity) <= velocityEps) {
            value = target
            velocity = 0f
            return false
        }
        var remaining = dt.coerceIn(0f, 0.05f)
        var x = value
        var v = velocity
        while (remaining > 0f) {
            val h = if (remaining > 1f / 240f) 1f / 240f else remaining
            v += (-stiffness * (x - target) - damping * v) * h
            x += v * h
            remaining -= h
        }
        value = x
        velocity = v
        return true
    }
}

@Composable
internal fun rememberPressScale(pressed: Boolean): Float {
    val spring = remember { EulerSpring(1f) }
    var wasPressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        val target: Float
        val damping: Float
        if (pressed) {
            wasPressed = true
            target = 1.08f
            damping = 0.55f
        } else if (wasPressed) {
            wasPressed = false
            spring.kick(-1.2f)
            target = 1f
            damping = 0.28f
        } else {
            return@LaunchedEffect
        }
        val c = 2f * damping * sqrt(500f)
        var last = -1L
        while (true) {
            val now = withFrameNanos { it }
            if (last >= 0L) {
                val dt = (now - last) / 1e9f
                if (!spring.step(dt, target, 500f, c)) break
            }
            last = now
        }
    }
    return spring.value
}

@Stable
internal class GlassPressState {
    var pressed by mutableStateOf(false)
        internal set
    var drag by mutableStateOf(Offset.Zero)
        internal set
    internal var coordinates: LayoutCoordinates? = null
}

@Composable
internal fun rememberGlassPressState(): GlassPressState = remember { GlassPressState() }

internal fun Modifier.glassPress(
    state: GlassPressState,
    enabled: Boolean = true,
): Modifier = onGloballyPositioned { state.coordinates = it }
    .pointerInput(state, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.drag = Offset.Zero
            state.pressed = true
            state.coordinates?.let { TouchGlow.touch(it.localToWindow(down.position)) }
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    state.drag = change.position - down.position
                    state.coordinates?.let { TouchGlow.touch(it.localToWindow(change.position)) }
                }
            } finally {
                state.pressed = false
                state.drag = Offset.Zero
                TouchGlow.release()
            }
        }
    }

@Immutable
internal data class GlassPressVisual(
    val scale: Float,
    val pull: Offset,
) {
    val highlight: Float
        get() = ((scale - 1f) / 0.08f).coerceIn(0f, 1f)
}

@Composable
internal fun rememberGlassPressVisual(state: GlassPressState): GlassPressVisual {
    val scale = rememberPressScale(state.pressed)
    val unitPx = with(LocalDensity.current) { 1.dp.toPx() }
    val pullX = remember { EulerSpring() }
    val pullY = remember { EulerSpring() }
    LaunchedEffect(state, unitPx, state.pressed) {
        val held = state.pressed
        val stiffness = if (held) 420f else 294f
        val damping = 2f * (if (held) 0.75f else 0.45f) * sqrt(stiffness)
        var last = -1L
        while (true) {
            val now = withFrameNanos { it }
            if (last >= 0L) {
                val dt = (now - last) / 1e9f
                val target = if (held) pullOffset(state.drag, unitPx) else Offset.Zero
                val activeX = pullX.step(dt, target.x, stiffness, damping, 0.02f, 0.1f)
                val activeY = pullY.step(dt, target.y, stiffness, damping, 0.02f, 0.1f)
                if (!held && !activeX && !activeY) break
            }
            last = now
        }
    }
    return GlassPressVisual(scale, Offset(pullX.value, pullY.value))
}

internal fun pullOffset(drag: Offset, unitPx: Float): Offset {
    val distance = drag.getDistance()
    if (distance <= 1e-6f) return Offset.Zero
    val max = 3f * unitPx
    val pull = max * tanh(distance / (max * 2.6f + unitPx))
    return drag * (pull / distance)
}
