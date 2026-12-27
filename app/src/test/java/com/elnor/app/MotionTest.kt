package com.elnor.app

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * The numbers of the app's motion (see Motion.kt). They are the rules behind "no bounce for
 * opacity, colour and layout size, a little bounce for movement": a wrong number here would make a
 * fade overshoot or a screen take half a second to arrive.
 */
class MotionTest {

    private fun <T> spring(spec: FiniteAnimationSpec<T>): SpringSpec<T> {
        assertTrue("the app's motion is made of springs", spec is SpringSpec<*>)
        @Suppress("UNCHECKED_CAST")
        return spec as SpringSpec<T>
    }

    /** About how long a spring takes to come to rest, in seconds (mass 1, to within 2 percent). */
    private fun settleSeconds(spec: SpringSpec<*>): Double {
        val omega = sqrt(spec.stiffness.toDouble())
        return if (spec.dampingRatio >= 1f) 5.8 / omega else 4.0 / (spec.dampingRatio * omega)
    }

    @Test
    fun opacityColourAndSize_doNotBounce() {
        assertEquals(1f, spring(Motion.effects<Float>()).dampingRatio, 0f)
        assertEquals(1f, spring(Motion.size()).dampingRatio, 0f)
        assertEquals(1f, spring(Motion.sizeFast()).dampingRatio, 0f)
    }

    @Test
    fun movement_bouncesALittle() {
        for (damping in listOf(
            spring(Motion.spatial<Float>()).dampingRatio,
            spring(Motion.spatialFast<Float>()).dampingRatio,
            spring(Motion.slide()).dampingRatio,
            spring(Motion.slideFast()).dampingRatio
        )) {
            assertTrue("damping $damping", damping > 0.5f && damping < 1f)
        }
    }

    @Test
    fun smallPartsMoveFasterAndBounceMoreThanBigOnes() {
        val big = spring(Motion.spatial<Float>())
        val small = spring(Motion.spatialFast<Float>())
        assertTrue(small.stiffness > big.stiffness)
        assertTrue(small.dampingRatio < big.dampingRatio)
        assertTrue(spring(Motion.sizeFast()).stiffness > spring(Motion.size()).stiffness)
        assertEquals(big.stiffness, spring(Motion.slide()).stiffness, 0f)
        assertEquals(small.stiffness, spring(Motion.slideFast()).stiffness, 0f)
    }

    @Test
    fun aFadeIsQuickerThanAMove() {
        assertTrue(spring(Motion.effects<Float>()).stiffness > spring(Motion.spatial<Float>()).stiffness)
    }

    @Test
    fun everySpringComesToRestInHalfASecond() {
        val specs: List<SpringSpec<*>> = listOf(
            spring(Motion.spatial<Float>()),
            spring(Motion.spatialFast<Float>()),
            spring(Motion.slide()),
            spring(Motion.slideFast()),
            spring(Motion.size()),
            spring(Motion.sizeFast()),
            spring(Motion.effects<Float>())
        )
        for (spec in specs) {
            val seconds = settleSeconds(spec)
            assertTrue("takes $seconds s", seconds in 0.05..0.5)
        }
    }

    @Test
    fun layoutAnimationsStopWithinAPixel() {
        val threshold = IntOffset(1, 1)
        assertEquals(threshold, spring(Motion.slide()).visibilityThreshold)
        assertEquals(threshold, spring(Motion.slideFast()).visibilityThreshold)
        assertEquals(IntSize(1, 1), spring(Motion.size()).visibilityThreshold)
        assertNotNull(spring(Motion.sizeFast()).visibilityThreshold)
    }

    @Test
    fun theBackGesturePreviewStaysATimedAnimation() {
        // It follows the finger one to one (see PredictiveBack.kt), so its time is a fixed number
        assertEquals(250, Motion.STANDARD_MS)
    }
}
