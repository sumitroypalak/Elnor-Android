package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** The corners of the rows of a Settings group: big at the ends of the group, small between rows. */
class SegmentedRowsTest {

    private val outer = SEGMENT_OUTER_DP
    private val inner = SEGMENT_INNER_DP

    @Test
    fun aGroupOfOneRow_isRoundedOnAllCorners() {
        assertEquals(SegmentCorners(outer, outer), segmentCorners(0, 1))
    }

    @Test
    fun theFirstRowIsRoundedOnTop_theLastAtTheBottom() {
        assertEquals(SegmentCorners(outer, inner), segmentCorners(0, 3))
        assertEquals(SegmentCorners(inner, outer), segmentCorners(2, 3))
    }

    @Test
    fun aRowBetweenTwoOthers_hasSmallCorners() {
        assertEquals(SegmentCorners(inner, inner), segmentCorners(1, 3))
        assertEquals(SegmentCorners(inner, inner), segmentCorners(2, 4))
    }

    @Test
    fun twoRows_areATopAndABottom() {
        assertEquals(SegmentCorners(outer, inner), segmentCorners(0, 2))
        assertEquals(SegmentCorners(inner, outer), segmentCorners(1, 2))
    }

    @Test
    fun theOuterCornersAreBiggerThanTheInnerOnes() {
        assert(outer > inner)
    }
}
