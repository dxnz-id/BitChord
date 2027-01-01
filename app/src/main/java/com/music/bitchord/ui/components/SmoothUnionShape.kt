package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

internal class SmoothUnionShape(val lobes: GlassLobes) : Shape {
    private var cachedPath: Path? = null

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val primary = lobes.primary
        val primaryRadius = clampRadius(primary, lobes.primaryRadius)
        if (lobes.blend <= 0f || lobes.secondary.width <= 0f || lobes.secondary.height <= 0f) {
            return Outline.Rounded(
                RoundRect(primary, CornerRadius(primaryRadius, primaryRadius))
            )
        }
        val path = cachedPath ?: buildPath().also { cachedPath = it }
        return Outline.Generic(path)
    }

    private fun buildPath(): Path {
        val path = Path().apply { fillType = PathFillType.NonZero }
        val primary = lobes.primary
        val secondary = lobes.secondary
        val primaryRadius = clampRadius(primary, lobes.primaryRadius)
        val secondaryRadius = clampRadius(secondary, lobes.secondaryRadius)
        val blend = lobes.blend
        val margin = blend * 0.3f + 2f
        val left = min(primary.left, secondary.left) - margin
        val right = max(primary.right, secondary.right) + margin
        val top = min(primary.top, secondary.top) - margin
        val bottom = max(primary.bottom, secondary.bottom) + margin
        val centerY = primary.center.y

        fun sdfAt(x: Float, y: Float): Float = smoothUnionSdf(
            x = x,
            y = y,
            primary = primary,
            secondary = secondary,
            primaryRadius = primaryRadius,
            secondaryRadius = secondaryRadius,
            blend = blend,
        )

        fun findTop(x: Float): Float {
            var lo = top
            var hi = centerY
            repeat(12) {
                val mid = (lo + hi) * 0.5f
                if (sdfAt(x, mid) <= 0f) hi = mid else lo = mid
            }
            return (lo + hi) * 0.5f
        }

        fun findBottom(x: Float): Float {
            var lo = centerY
            var hi = bottom
            repeat(12) {
                val mid = (lo + hi) * 0.5f
                if (sdfAt(x, mid) <= 0f) lo = mid else hi = mid
            }
            return (lo + hi) * 0.5f
        }

        fun refineCrossing(a: Float, b: Float): Float {
            var lo = a
            var hi = b
            val loInside = sdfAt(lo, centerY) <= 0f
            repeat(12) {
                val mid = (lo + hi) * 0.5f
                if ((sdfAt(mid, centerY) <= 0f) == loInside) lo = mid else hi = mid
            }
            return (lo + hi) * 0.5f
        }

        val xs = ArrayList<Float>()
        val tops = ArrayList<Float>()
        val bottoms = ArrayList<Float>()

        fun appendSample(x: Float) {
            if (xs.isNotEmpty() && abs(xs[xs.lastIndex] - x) < 0.0001f) return
            xs.add(x)
            tops.add(findTop(x))
            bottoms.add(findBottom(x))
        }

        fun emitRun() {
            if (xs.size >= 2) {
                path.moveTo(xs[0], tops[0])
                for (i in 1 until xs.size) {
                    path.lineTo(xs[i], tops[i])
                }
                path.lineTo(xs[xs.lastIndex], bottoms[bottoms.lastIndex])
                for (i in xs.size - 2 downTo 0) {
                    path.lineTo(xs[i], bottoms[i])
                }
                path.close()
            }
            xs.clear()
            tops.clear()
            bottoms.clear()
        }

        val step = 1.5f
        var previousX = left
        var previousInside = sdfAt(left, centerY) <= 0f
        if (previousInside) appendSample(left)
        var x = left + step
        while (x <= right) {
            val inside = sdfAt(x, centerY) <= 0f
            if (inside && !previousInside) {
                appendSample(refineCrossing(previousX, x))
                appendSample(x)
            } else if (inside && previousInside) {
                appendSample(x)
            } else if (!inside && previousInside) {
                appendSample(refineCrossing(previousX, x))
                emitRun()
            }
            previousX = x
            previousInside = inside
            x += step
        }
        if (previousInside) {
            appendSample(refineCrossing(previousX, right))
            emitRun()
        }
        return path
    }
}

private fun clampRadius(rect: Rect, radius: Float): Float {
    val limit = min(rect.width, rect.height) * 0.5f
    if (limit <= 0f) return 0f
    return radius.coerceIn(0f, limit)
}

private fun roundedRectSdf(
    x: Float,
    y: Float,
    rect: Rect,
    radius: Float,
): Float {
    val halfWidth = rect.width * 0.5f
    val halfHeight = rect.height * 0.5f
    val r = clampRadius(rect, radius)
    val qx = abs(x - rect.center.x) - (halfWidth - r)
    val qy = abs(y - rect.center.y) - (halfHeight - r)
    val outsideX = max(qx, 0f)
    val outsideY = max(qy, 0f)
    val outside = sqrt(outsideX * outsideX + outsideY * outsideY)
    val inside = min(max(qx, qy), 0f)
    return outside + inside - r
}

internal fun smoothUnionSdf(
    x: Float,
    y: Float,
    primary: Rect,
    secondary: Rect,
    primaryRadius: Float,
    secondaryRadius: Float,
    blend: Float,
): Float {
    val sd1 = roundedRectSdf(x, y, primary, primaryRadius)
    val sd2 = roundedRectSdf(x, y, secondary, secondaryRadius)
    val mn = min(sd1, sd2)
    if (blend <= 0f || mn >= blend) return mn
    val g1 = roundedRectSdfGradient(x, y, primary, primaryRadius)
    val g2 = roundedRectSdfGradient(x, y, secondary, secondaryRadius)
    val u1 = max(blend - sd1, 0f)
    val u2 = max(blend - sd2, 0f)
    val ul = max(sqrt(u1 * u1 + u2 * u2), 0.0001f)
    val rounded = blend - ul
    val t = smoothstep(0.4f, 0.8335f, 1f - (g1.x * g2.x + g1.y * g2.y))
    return mn + (rounded - mn) * t
}

private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun roundedRectSdfGradient(
    x: Float,
    y: Float,
    rect: Rect,
    radius: Float,
): Offset {
    val halfWidth = rect.width * 0.5f
    val halfHeight = rect.height * 0.5f
    val r = clampRadius(rect, radius)
    val cx = x - rect.center.x
    val cy = y - rect.center.y
    val qx = abs(cx) - (halfWidth - r)
    val qy = abs(cy) - (halfHeight - r)
    if (qx >= 0f || qy >= 0f) {
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        val len = sqrt(ox * ox + oy * oy)
        if (len <= 0.00001f) return Offset.Zero
        val sx = if (cx > 0f) 1f else if (cx < 0f) -1f else 0f
        val sy = if (cy > 0f) 1f else if (cy < 0f) -1f else 0f
        return Offset(sx * ox / len, sy * oy / len)
    }
    val gradX = if (qx >= qy) 1f else 0f
    return Offset(sign(cx) * gradX, sign(cy) * (1f - gradX))
}
