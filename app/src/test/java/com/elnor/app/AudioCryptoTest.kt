package com.elnor.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AudioCrypto: the encryption of the voice note files. */
class AudioCryptoTest {
    private val key = ByteArray(32) { it.toByte() }
    private val sound = ByteArray(5000) { (it * 17).toByte() }

    @Test
    fun encryptedFileOpensAgainWithTheSameKey() {
        assertArrayEquals(sound, AudioCrypto.decrypt(key, AudioCrypto.encrypt(key, sound)))
    }

    @Test
    fun theFileDoesNotContainTheSound() {
        val mark = "UNIQUE-SOUND-MARK-91ac".toByteArray()
        val sealed = AudioCrypto.encrypt(key, mark + sound)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("UNIQUE-SOUND-MARK-91ac"))
    }

    @Test
    fun sameInputGivesADifferentFileEveryTime() {
        assertNotEquals(AudioCrypto.encrypt(key, sound).toList(), AudioCrypto.encrypt(key, sound).toList())
    }

    @Test
    fun aWrongKeyOpensNothing() {
        assertNull(AudioCrypto.decrypt(ByteArray(32) { 9 }, AudioCrypto.encrypt(key, sound)))
    }

    @Test
    fun aChangedOrCutFileOpensNothing() {
        val sealed = AudioCrypto.encrypt(key, sound)
        for (position in listOf(0, 5, 20, sealed.size - 1)) {
            val damaged = sealed.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertNull("byte $position", AudioCrypto.decrypt(key, damaged))
        }
        assertNull(AudioCrypto.decrypt(key, sealed.copyOf(sealed.size - 1)))
        assertNull(AudioCrypto.decrypt(key, ByteArray(0)))
        assertNull(AudioCrypto.decrypt(key, ByteArray(10)))
    }

    @Test
    fun aPhotoFileIsNotAVoiceNote_andTheKeysDiffer() {
        // The photo format mark and key label are not the voice note ones
        assertNull(AudioCrypto.decrypt(key, ImageCrypto.encrypt(key, sound)))
        assertFalse(AudioCrypto.deriveKey(key).contentEquals(ImageCrypto.deriveKey(key)))
    }

    @Test
    fun derivedKeyIs32Bytes_andFollowsTheDatabaseKey() {
        val a = AudioCrypto.deriveKey(key)
        assertEquals(32, a.size)
        assertArrayEquals(a, AudioCrypto.deriveKey(key))
        assertFalse(a.contentEquals(AudioCrypto.deriveKey(ByteArray(32) { 7 })))
        assertTrue(a.any { it != 0.toByte() })
    }

    @Test
    fun emptySoundRoundTrips() {
        assertArrayEquals(ByteArray(0), AudioCrypto.decrypt(key, AudioCrypto.encrypt(key, ByteArray(0))))
    }
}
