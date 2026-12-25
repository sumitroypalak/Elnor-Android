package com.elnor.app

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption of the photo files of notes. Pure Kotlin (no Android classes), so it has plain unit
 * tests. A file is: 4 bytes of format mark, 12 bytes of IV, then the encrypted picture with its
 * authentication tag (AES-256-GCM). A changed or damaged file does not decrypt at all.
 *
 * The key is not a second secret to store: it is derived from the key of the notes database
 * ([deriveKey]), which is protected by the Android Keystore. Both are lost together.
 */
internal object ImageCrypto {
    private val MAGIC = byteArrayOf('E'.code.toByte(), 'L'.code.toByte(), 'I'.code.toByte(), 1)
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val LABEL = "elnor.note-images.v1".toByteArray(Charsets.UTF_8)

    /** A 32-byte photo key from the 32-byte key of the database (HMAC-SHA256 with a fixed label). */
    fun deriveKey(databaseKey: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(databaseKey, "HmacSHA256"))
        return mac.doFinal(LABEL)
    }

    fun encrypt(key: ByteArray, plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC)
        return MAGIC + iv + cipher.doFinal(plain)
    }

    /** The picture bytes, or null when [data] is not a file made by [encrypt] with this key. */
    fun decrypt(key: ByteArray, data: ByteArray): ByteArray? {
        if (data.size < MAGIC.size + IV_BYTES + TAG_BITS / 8) return null
        for (i in MAGIC.indices) if (data[i] != MAGIC[i]) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, data, MAGIC.size, IV_BYTES)
            )
            cipher.updateAAD(MAGIC)
            val start = MAGIC.size + IV_BYTES
            cipher.doFinal(data, start, data.size - start)
        } catch (_: Exception) {
            null
        }
    }
}

/** The calculations of the photo import and display, without Android classes (unit tested). */
internal object ImageSizing {
    /**
     * The power of two for BitmapFactory.inSampleSize: the biggest one that still leaves the
     * longer side at [target] pixels or more, so the picture is only ever made smaller afterwards.
     */
    fun sampleSize(width: Int, height: Int, target: Int): Int {
        val longest = maxOf(width, height)
        if (longest <= 0 || target <= 0) return 1
        var sample = 1
        while (longest / (sample * 2) >= target) sample *= 2
        return sample
    }

    /** The size with the longer side at most [maxEdge] and the same shape. Never bigger than the original. */
    fun fit(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= maxEdge || longest <= 0) return width to height
        val scale = maxEdge.toDouble() / longest
        return maxOf(1, Math.round(width * scale).toInt()) to maxOf(1, Math.round(height * scale).toInt())
    }

    /**
     * What an EXIF orientation value (1..8) means: turn clockwise by the first number of degrees,
     * after mirroring left to right when the second is true. Unknown values mean "as it is".
     */
    fun orientation(exif: Int): Pair<Int, Boolean> = when (exif) {
        2 -> 0 to true
        3 -> 180 to false
        4 -> 180 to true
        5 -> 90 to true
        6 -> 90 to false
        7 -> 270 to true
        8 -> 270 to false
        else -> 0 to false
    }

    /** True for a file name that [ImageStore] made (32 hex letters). Anything else is never opened. */
    fun isImageId(name: String): Boolean =
        name.length == 32 && name.all { it in '0'..'9' || it in 'a'..'f' }

    /**
     * The names in [files] ((name, last change)) that can be deleted: not used by any note and older
     * than [graceMs], so a photo that was just added (its row may be a moment behind) is kept.
     */
    fun unusedFiles(
        files: List<Pair<String, Long>>,
        referenced: Set<String>,
        now: Long,
        graceMs: Long
    ): List<String> =
        files.filter { (name, modified) -> name !in referenced && now - modified > graceMs }.map { it.first }
}
