package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
internal fun rememberPressScale(pressed: Boolean): Float {
    val scale = remember { Animatable(1f) }
    var wasPressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            wasPressed = true
            scale.animateTo(1.08f, spring(dampingRatio = 0.55f, stiffness = 500f))
        } else if (wasPressed) {
            wasPressed = false
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.28f, stiffness = 500f),
                initialVelocity = scale.velocity - 1.2f,
            )
        }
    }
    return scale.value
}
