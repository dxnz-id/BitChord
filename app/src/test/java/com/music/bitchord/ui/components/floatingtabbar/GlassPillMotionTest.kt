package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassPillMotionTest {

    private class TestFrameClock : MonotonicFrameClock {
        private var time = 0L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            yield()
            time += 16_000_000L
            return onFrame(time)
        }
    }

    private suspend fun settle(motion: GlassPillMotion) {
        var guard = 0
        while (!motion.isFlat && guard++ < 5000) yield()
        assertTrue("pill did not settle", motion.isFlat)
    }

    @Test
    fun `animateTo lands on target and settles flat`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 0)
        motion.stepDp = 80f

        motion.animateTo(2)
        assertFalse(motion.isFlat)
        settle(motion)

        assertEquals(2, motion.index)
        assertEquals(2f, motion.position, 0.001f)
        assertEquals(1f, motion.liveSize(androidx.compose.ui.geometry.Size(60f, 54f), androidx.compose.ui.geometry.Size(70f, 63f)).height / 54f, 0.001f)
        assertEquals(0f, motion.material, 0.001f)
        assertEquals(0f, motion.glassPresence, 0.001f)
    }

    @Test
    fun `re-choosing the current tab is a no-op`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 1)
        motion.animateTo(1)
        assertTrue(motion.isFlat)
        assertEquals(1f, motion.position, 0.001f)
    }

    @Test
    fun `reduce motion snaps with no lift`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 0)
        motion.reduceMotion = true
        motion.animateTo(2)
        assertTrue(motion.isFlat)
        assertEquals(2, motion.index)
        assertEquals(2f, motion.position, 0.001f)
        assertEquals(0f, motion.liftX, 0.001f)
        assertEquals(0f, motion.liftY, 0.001f)
    }

    @Test
    fun `drag lifts and follows finger then release settles on index`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 0)
        motion.stepDp = 80f

        motion.startDrag()
        assertFalse(motion.isFlat)
        motion.dragTo(1.4f)
        repeat(30) { yield() }
        assertEquals(1.4f, motion.position, 0.01f)
        assertTrue(motion.liftX > 0.5f)
        assertTrue(motion.glassPresence > 0.5f)

        motion.release(2)
        settle(motion)
        assertEquals(2, motion.index)
        assertEquals(2f, motion.position, 0.001f)
        assertEquals(0f, motion.liftX, 0.001f)
    }

    @Test
    fun `hold lifts the pill and release settles it flat`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 0)
        motion.stepDp = 80f

        motion.hold(true)
        assertFalse(motion.isFlat)
        repeat(20) { yield() }
        assertTrue(motion.liftX > 0.5f)

        motion.hold(false)
        settle(motion)
        assertEquals(0f, motion.liftX, 0.001f)
    }

    @Test
    fun `hold with reduce motion stays flat`() = runBlocking(TestFrameClock()) {
        val motion = GlassPillMotion(this, 0)
        motion.reduceMotion = true
        motion.hold(true)
        assertTrue(motion.isFlat)
    }

    @Test
    fun `snapTo places pill at rest`() {
        runBlocking(TestFrameClock()) {
            val motion = GlassPillMotion(this, 0)
            motion.stepDp = 80f
            motion.animateTo(2)
            repeat(5) { yield() }
            motion.snapTo(1)
            assertTrue(motion.isFlat)
            assertEquals(1, motion.index)
            assertEquals(1f, motion.position, 0.001f)
            assertEquals(0f, motion.liftX, 0.001f)
            assertEquals(0f, motion.material, 0.001f)
        }
    }
}
