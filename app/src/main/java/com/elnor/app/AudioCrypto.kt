package com.elnor.app

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption of the voice note files. Pure Kotlin (no Android classes), so it has plain unit
 * tests. The same scheme as [ImageCrypto] (4 bytes of format mark, 12 bytes of IV, then the
 * encrypted sound with its authentication tag, AES-256-GCM), with its own format mark and its own
 * key label, so a photo key and a voice note key are never the same.
 *
 * The key is derived from the key of the notes database ([deriveKey]), which is protected by the
 * Android Keystore. Both are lost together.
 */
internal object AudioCrypto {
    private val MAGIC = byteArrayOf('E'.code.toByte(), 'L'.code.toByte(), 'A'.code.toByte(), 1)
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val LABEL = "elnor.note-audio.v1".toByteArray(Charsets.UTF_8)

    /** A 32-byte voice note key from the 32-byte key of the database (HMAC-SHA256 with a fixed label). */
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

    /** The sound bytes, or null when [data] is not a file made by [encrypt] with this key. */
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

/** The numbers and small calculations of voice notes, without Android classes (unit tested). */
internal object VoiceClip {
    /** One recording stops by itself after this long. At the sound quality used, about 2.4 MB. */
    const val MAX_DURATION_MS = 10 * 60 * 1000

    /** A recording shorter than this is thrown away: it was a slip of the finger. */
    const val MIN_DURATION_MS = 700L

    /** A file bigger than this is never read into memory (a recording is far smaller). */
    const val MAX_FILE_BYTES = 12L * 1024 * 1024

    /** "0:07", "12:03". Under a second shows 0:00; a negative time shows 0:00. */
    fun formatTime(ms: Long): String {
        val seconds = (ms.coerceAtLeast(0L) / 1000L)
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }

    /** How far a clip has played, 0..1. Nothing is known about a clip of unknown length: 0. */
    fun progress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    /** True for a recording that is long enough to keep. */
    fun isLongEnough(durationMs: Long): Boolean = durationMs >= MIN_DURATION_MS

    /**
     * The reading of a MediaDataSource, over bytes in memory: copies up to [size] bytes of [data]
     * from [position] to [buffer] (from [offset]) and returns how many, or -1 at or after the end.
     */
    fun readAt(data: ByteArray, position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0L || position >= data.size) return -1
        if (size <= 0) return 0
        val count = minOf(size.toLong(), data.size - position).toInt()
        System.arraycopy(data, position.toInt(), buffer, offset, count)
        return count
    }
}
