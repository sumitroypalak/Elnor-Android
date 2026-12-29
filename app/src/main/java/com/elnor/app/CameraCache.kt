package com.elnor.app

import java.io.File

/**
 * The camera app writes a photo, not encrypted, into the "camera" folder of the cache. It is deleted
 * as soon as it was imported, but stays behind when the app was closed before that.
 */
internal object CameraCache {
    const val FOLDER = "camera"

    /** A newer file may still be in use: Android can restart the app while the camera is open. */
    const val GRACE_MS = 60L * 60 * 1000

    fun cleanUp(cacheDir: File, now: Long = System.currentTimeMillis()) {
        File(cacheDir, FOLDER).listFiles()?.forEach {
            if (now - it.lastModified() > GRACE_MS) it.delete()
        }
    }
}
