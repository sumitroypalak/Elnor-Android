package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The numbers of the shape change (see MorphShapes.kt): pill at rest, rounded square when pressed or selected. */
class MorphShapeTest {

    @Test
    fun atRest_theShapeIsAPill() {
        assertEquals(50, MorphShape.ROUND_PERCENT)
        assertEquals(MorphShape.ROUND_PERCENT, MorphShape.targetPercent(squared = false))
    }

    @Test
    fun whenSquared_theCornersAreSmaller_butStillRound() {
        val squared = MorphShape.targetPercent(squared = true)
        assertEquals(MorphShape.SQUARED_PERCENT, squared)
        assertTrue(squared in 1 until MorphShape.ROUND_PERCENT)
    }

    @Test
    fun aChosenSquaredPercent_isKeptInsideTheValidRange() {
        assertEquals(20, MorphShape.targetPercent(true, 20))
        assertEquals(50, MorphShape.targetPercent(true, 80))
        assertEquals(0, MorphShape.targetPercent(true, -5))
    }

    @Test
    fun aSpringThatGoesPastItsEnd_neverMakesAnInvalidCorner() {
        assertEquals(0, MorphShape.clampPercent(-3.4f))
        assertEquals(50, MorphShape.clampPercent(53.7f))
        assertEquals(28, MorphShape.clampPercent(27.6f))
        assertEquals(28, MorphShape.clampPercent(28.4f))
        assertEquals(50, MorphShape.clampPercent(50f))
    }
}
