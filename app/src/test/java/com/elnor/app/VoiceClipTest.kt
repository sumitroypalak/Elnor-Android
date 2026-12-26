package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VoiceClip: the time text, the progress, the length rules and the in-memory reading of a clip. */
class VoiceClipTest {

    @Test
    fun timeIsMinutesAndTwoDigitSeconds() {
        assertEquals("0:00", VoiceClip.formatTime(0))
        assertEquals("0:00", VoiceClip.formatTime(999))
        assertEquals("0:01", VoiceClip.formatTime(1_000))
        assertEquals("0:07", VoiceClip.formatTime(7_400))
        assertEquals("0:59", VoiceClip.formatTime(59_999))
        assertEquals("1:00", VoiceClip.formatTime(60_000))
        assertEquals("12:03", VoiceClip.formatTime(723_000))
        assertEquals("10:00", VoiceClip.formatTime(VoiceClip.MAX_DURATION_MS.toLong()))
    }

    @Test
    fun aNegativeTimeShowsZero() {
        assertEquals("0:00", VoiceClip.formatTime(-5_000))
    }

    @Test
    fun progressIsBetweenZeroAndOne() {
        assertEquals(0f, VoiceClip.progress(0, 10_000), 0f)
        assertEquals(0.5f, VoiceClip.progress(5_000, 10_000), 0.0001f)
        assertEquals(1f, VoiceClip.progress(10_000, 10_000), 0f)
        assertEquals(1f, VoiceClip.progress(12_000, 10_000), 0f) // a little past the end
        assertEquals(0f, VoiceClip.progress(-5, 10_000), 0f)
    }

    @Test
    fun aClipOfUnknownLengthHasNoProgress() {
        assertEquals(0f, VoiceClip.progress(500, 0), 0f)
        assertEquals(0f, VoiceClip.progress(500, -1), 0f)
    }

    @Test
    fun aSlipOfTheFingerIsTooShort() {
        assertFalse(VoiceClip.isLongEnough(0))
        assertFalse(VoiceClip.isLongEnough(VoiceClip.MIN_DURATION_MS - 1))
        assertTrue(VoiceClip.isLongEnough(VoiceClip.MIN_DURATION_MS))
        assertTrue(VoiceClip.isLongEnough(5_000))
    }

    @Test
    fun theLimitsAreSane() {
        assertEquals(10 * 60 * 1000, VoiceClip.MAX_DURATION_MS)
        // 10 minutes at 32 kbit/s is about 2.4 MB: far below the file limit
        val tenMinutesBytes = 32_000L / 8 * 600
        assertTrue(tenMinutesBytes * 3 < VoiceClip.MAX_FILE_BYTES)
    }

    private val data = ByteArray(100) { it.toByte() }

    @Test
    fun readingCopiesTheRequestedPart() {
        val buffer = ByteArray(50)
        assertEquals(10, VoiceClip.readAt(data, 20, buffer, 5, 10))
        for (i in 0 until 10) assertEquals((20 + i).toByte(), buffer[5 + i])
        assertEquals(0.toByte(), buffer[4]) // nothing before the offset was touched
        assertEquals(0.toByte(), buffer[15])
    }

    @Test
    fun readingNearTheEndGivesWhatIsLeft() {
        val buffer = ByteArray(50)
        assertEquals(5, VoiceClip.readAt(data, 95, buffer, 0, 50))
        assertEquals(99.toByte(), buffer[4])
    }

    @Test
    fun readingAtOrAfterTheEndGivesMinusOne() {
        val buffer = ByteArray(8)
        assertEquals(-1, VoiceClip.readAt(data, 100, buffer, 0, 8))
        assertEquals(-1, VoiceClip.readAt(data, 5_000, buffer, 0, 8))
        assertEquals(-1, VoiceClip.readAt(data, -1, buffer, 0, 8))
    }

    @Test
    fun readingZeroBytesGivesZero() {
        assertEquals(0, VoiceClip.readAt(data, 10, ByteArray(8), 0, 0))
    }
}
