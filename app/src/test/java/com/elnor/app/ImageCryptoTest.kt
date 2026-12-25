package com.elnor.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCryptoTest {
    private val key = ByteArray(32) { it.toByte() }
    private val picture = ByteArray(5000) { (it * 31).toByte() }

    @Test
    fun encryptedFileOpensAgainWithTheSameKey() {
        val sealed = ImageCrypto.encrypt(key, picture)
        assertArrayEquals(picture, ImageCrypto.decrypt(key, sealed))
    }

    @Test
    fun theFileDoesNotContainThePicture() {
        val text = "UNIQUE-PICTURE-MARK-5f2d".toByteArray()
        val sealed = ImageCrypto.encrypt(key, text + picture)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("UNIQUE-PICTURE-MARK-5f2d"))
    }

    @Test
    fun sameInputGivesADifferentFileEveryTime() {
        assertNotEquals(
            ImageCrypto.encrypt(key, picture).toList(),
            ImageCrypto.encrypt(key, picture).toList()
        )
    }

    @Test
    fun aWrongKeyOpensNothing() {
        val sealed = ImageCrypto.encrypt(key, picture)
        assertNull(ImageCrypto.decrypt(ByteArray(32) { 9 }, sealed))
    }

    @Test
    fun aChangedFileOpensNothing() {
        val sealed = ImageCrypto.encrypt(key, picture)
        for (position in listOf(0, 5, 20, sealed.size - 1)) {
            val damaged = sealed.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertNull("byte $position", ImageCrypto.decrypt(key, damaged))
        }
    }

    @Test
    fun tooShortOrForeignDataOpensNothing() {
        assertNull(ImageCrypto.decrypt(key, ByteArray(0)))
        assertNull(ImageCrypto.decrypt(key, ByteArray(10)))
        assertNull(ImageCrypto.decrypt(key, ByteArray(200) { 7 }))
    }

    @Test
    fun anEmptyPictureStillRoundTrips() {
        assertArrayEquals(ByteArray(0), ImageCrypto.decrypt(key, ImageCrypto.encrypt(key, ByteArray(0))))
    }

    @Test
    fun theDerivedKeyIsStableAndDependsOnTheDatabaseKey() {
        val a = ImageCrypto.deriveKey(key)
        assertEquals(32, a.size)
        assertArrayEquals(a, ImageCrypto.deriveKey(key))
        assertFalse(a.contentEquals(key))
        assertFalse(a.contentEquals(ImageCrypto.deriveKey(ByteArray(32) { 1 })))
    }

    @Test
    fun theKeyOfTheDatabaseItselfDoesNotOpenAPhoto() {
        val sealed = ImageCrypto.encrypt(ImageCrypto.deriveKey(key), picture)
        assertNull(ImageCrypto.decrypt(key, sealed))
        assertTrue(ImageCrypto.decrypt(ImageCrypto.deriveKey(key), sealed) != null)
    }
}
