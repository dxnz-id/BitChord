package com.music.bitchord

import androidx.compose.animation.core.CubicBezierEasing

internal val SettingsSlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

internal fun settingsSeekFraction(progress: Float): Float {
    val target = progress.coerceIn(0f, 1f)
    if (target == 0f || target == 1f) return target
    var low = 0f
    var high = 1f
    repeat(24) {
        val mid = (low + high) / 2f
        if (SettingsSlideEasing.transform(mid) < target) low = mid else high = mid
    }
    return (low + high) / 2f
}
