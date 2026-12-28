package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedImagesMessageTest {

    @Test
    fun says_how_many_photos_were_saved() {
        assertEquals("Could not save the photos", sharedImagesMessage(0, 2))
        assertEquals("Photo saved to Elnor", sharedImagesMessage(1, 1))
        assertEquals("Saved 10 of 12 photos to Elnor", sharedImagesMessage(10, 12))
        assertEquals("3 photos saved to Elnor", sharedImagesMessage(3, 3))
    }
}
