package com.elnor.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * The picture files of the note photos. Every file is encrypted ([ImageCrypto]), so the phone's
 * storage holds no readable picture, like the notes database. They live in the app's private folder
 * "note_images", one file per photo, named with a random id.
 *
 * A photo is made smaller on the way in (the longer side at most [MAX_EDGE] pixels) and saved again
 * as JPEG. That also drops everything else in the original file: the place and time of the picture
 * (EXIF) never reach Elnor's storage.
 *
 * The functions here read and write files, so call them from a background thread.
 */
internal object ImageStore {
    const val MAX_EDGE = 2048
    private const val JPEG_QUALITY = 85
    private const val DIR = "note_images"

    /** A photo or file that no note uses is only deleted after this long (see [cleanUp]). */
    const val GRACE_MS = 30L * 60L * 1000L

    @Volatile
    private var photoKey: ByteArray? = null

    // Decoded pictures that were shown lately, so scrolling back does not decrypt them again
    private val cache = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtLeast(4 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    private fun fileOf(context: Context, imageId: String): File = File(dir(context), imageId)

    private fun key(context: Context): ByteArray {
        photoKey?.let { return it }
        val raw = DatabaseKey.rawKey(context.applicationContext, mayCreate = true)
            ?: error("No database key")
        return ImageCrypto.deriveKey(raw).also { photoKey = it }
    }

    /**
     * Reads the picture at [uri], makes it smaller, saves it encrypted and returns its new image id,
     * or null when it could not be read or saved (not a picture, no memory, storage full).
     */
    fun import(context: Context, uri: Uri): String? {
        val resolver = context.applicationContext.contentResolver
        return try {
            val exif = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = ImageSizing.sampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return null
            val upright = turn(decoded, exif)
            val (w, h) = ImageSizing.fit(upright.width, upright.height, MAX_EDGE)
            val sized = if (w == upright.width && h == upright.height) upright
            else Bitmap.createScaledBitmap(upright, w, h, true)
            val flat = onWhite(sized)
            val jpeg = ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            val sealed = ImageCrypto.encrypt(key(context), jpeg.toByteArray())
            val id = UUID.randomUUID().toString().replace("-", "")
            val target = fileOf(context, id)
            val temp = File(target.parentFile, "$id.tmp")
            temp.writeBytes(sealed)
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            id
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** The photo as a picture whose longer side is about [maxEdge] pixels, or null when it cannot be read. */
    fun load(context: Context, imageId: String, maxEdge: Int): Bitmap? {
        if (!ImageSizing.isImageId(imageId)) return null
        val cacheKey = "$imageId/$maxEdge"
        cache.get(cacheKey)?.let { return it }
        return try {
            val file = fileOf(context, imageId)
            if (!file.isFile) return null
            val jpeg = ImageCrypto.decrypt(key(context), file.readBytes()) ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = ImageSizing.sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)?.also { cache.put(cacheKey, it) }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            cache.evictAll()
            null
        }
    }

    /** The JPEG bytes of a photo, not encrypted (for the backup), or null. */
    fun readPlain(context: Context, imageId: String): ByteArray? {
        if (!ImageSizing.isImageId(imageId)) return null
        return try {
            val file = fileOf(context, imageId)
            if (!file.isFile) null else ImageCrypto.decrypt(key(context), file.readBytes())
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** Saves a photo of a backup again, under its old id and encrypted with the key of this phone. */
    fun restore(context: Context, imageId: String, plain: ByteArray): Boolean {
        if (!ImageSizing.isImageId(imageId)) return false
        return try {
            val target = fileOf(context, imageId)
            val temp = File(target.parentFile, "$imageId.tmp")
            temp.writeBytes(ImageCrypto.encrypt(key(context), plain))
            temp.renameTo(target).also { if (!it) temp.delete() }
        } catch (_: Exception) {
            false
        } catch (_: OutOfMemoryError) {
            false
        }
    }

    fun deleteFile(context: Context, imageId: String) {
        if (!ImageSizing.isImageId(imageId)) return
        fileOf(context, imageId).delete()
        cache.evictAll()
    }

    /**
     * Removes what no note uses any more: the rows of notes that were deleted for good, then the
     * files without a row. Both only when older than [GRACE_MS]. Failures are ignored: it is only
     * housekeeping.
     */
    suspend fun cleanUp(context: Context, now: Long = System.currentTimeMillis()) {
        try {
            val dao = ElnorDatabase.get(context.applicationContext).noteImageDao()
            dao.deleteOrphanRows(now - GRACE_MS)
            val referenced = dao.referencedImageIds().toSet()
            val files = dir(context).listFiles().orEmpty()
                .filter { it.isFile }
                .map { it.name to it.lastModified() }
            for (name in ImageSizing.unusedFiles(files, referenced, now, GRACE_MS)) {
                File(dir(context), name).delete()
            }
            cache.evictAll()
        } catch (_: Exception) {
            // housekeeping only
        }
    }

    private fun turn(source: Bitmap, exif: Int): Bitmap {
        val (degrees, mirror) = ImageSizing.orientation(exif)
        if (degrees == 0 && !mirror) return source
        val matrix = Matrix()
        if (mirror) matrix.postScale(-1f, 1f)
        if (degrees != 0) matrix.postRotate(degrees.toFloat())
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    // A PNG with see-through parts would turn black as a JPEG: draw it on white first
    private fun onWhite(source: Bitmap): Bitmap {
        if (!source.hasAlpha()) return source
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
        return flat
    }
}
