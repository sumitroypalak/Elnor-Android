package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSizingTest {

    @Test
    fun sampleSize_neverLeavesTheLongSideBelowTheTarget() {
        assertEquals(1, ImageSizing.sampleSize(1000, 800, 2048))
        assertEquals(1, ImageSizing.sampleSize(2048, 1000, 2048))
        assertEquals(1, ImageSizing.sampleSize(4000, 3000, 2048)) // 4000 / 2 = 2000 < 2048
        assertEquals(2, ImageSizing.sampleSize(4096, 3000, 2048))
        assertEquals(4, ImageSizing.sampleSize(8192, 6000, 2048))
        assertEquals(8, ImageSizing.sampleSize(4000, 3000, 384))
    }

    @Test
    fun sampleSize_ofNothingIsOne() {
        assertEquals(1, ImageSizing.sampleSize(0, 0, 2048))
        assertEquals(1, ImageSizing.sampleSize(100, 100, 0))
    }

    @Test
    fun fit_keepsTheShapeAndNeverMakesItBigger() {
        assertEquals(1000 to 800, ImageSizing.fit(1000, 800, 2048))
        assertEquals(2048 to 1536, ImageSizing.fit(4096, 3072, 2048))
        assertEquals(1536 to 2048, ImageSizing.fit(3072, 4096, 2048))
        assertEquals(2048 to 1, ImageSizing.fit(100000, 20, 2048))
    }

    @Test
    fun orientation_followsTheExifValues() {
        assertEquals(0 to false, ImageSizing.orientation(1))
        assertEquals(0 to true, ImageSizing.orientation(2))
        assertEquals(180 to false, ImageSizing.orientation(3))
        assertEquals(180 to true, ImageSizing.orientation(4))
        assertEquals(90 to true, ImageSizing.orientation(5))
        assertEquals(90 to false, ImageSizing.orientation(6))
        assertEquals(270 to true, ImageSizing.orientation(7))
        assertEquals(270 to false, ImageSizing.orientation(8))
        assertEquals(0 to false, ImageSizing.orientation(0))
        assertEquals(0 to false, ImageSizing.orientation(99))
    }

    @Test
    fun isImageId_acceptsOnlyTheNamesTheStoreMakes() {
        assertTrue(ImageSizing.isImageId("0123456789abcdef0123456789abcdef"))
        assertFalse(ImageSizing.isImageId(""))
        assertFalse(ImageSizing.isImageId("../../databases/elnor_notes_room.db"))
        assertFalse(ImageSizing.isImageId("0123456789ABCDEF0123456789ABCDEF"))
        assertFalse(ImageSizing.isImageId("0123456789abcdef0123456789abcde"))
        assertFalse(ImageSizing.isImageId("0123456789abcdef0123456789abcdef.tmp"))
    }

    @Test
    fun unusedFiles_keepsUsedAndFreshFiles() {
        val now = 10_000_000L
        val grace = 1_800_000L
        val files = listOf(
            "used-old" to 0L,
            "unused-old" to 0L,
            "unused-fresh" to now - 1_000L,
            "unused-edge" to now - grace
        )
        assertEquals(
            listOf("unused-old"),
            ImageSizing.unusedFiles(files, referenced = setOf("used-old"), now = now, graceMs = grace)
        )
    }
}
