package com.elnor.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CameraCacheTest {
    @get:Rule
    val cache = TemporaryFolder()

    @Test
    fun onlyOldPhotosAreDeleted() {
        val folder = cache.newFolder(CameraCache.FOLDER)
        val now = System.currentTimeMillis()
        val old = File(folder, "old.jpg").apply { writeText("x"); setLastModified(now - 2 * CameraCache.GRACE_MS) }
        val fresh = File(folder, "fresh.jpg").apply { writeText("x") }

        CameraCache.cleanUp(cache.root, now)

        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }
}
