package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plain helpers of the database encryption (the real encryption is tested on a device, see androidTest). */
class DbFormatTest {

    @Test
    fun anOrdinarySqliteHeader_isRecognised() {
        val header = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(84)
        assertTrue(DbFormat.isPlainSqlite(header))
        assertTrue(DbFormat.isPlainSqlite(header.copyOf(16)))
    }

    @Test
    fun anEncryptedFileOrShortData_isNotAnOrdinaryDatabase() {
        assertFalse(DbFormat.isPlainSqlite(ByteArray(100) { (it * 37 + 11).toByte() })) // looks random
        assertFalse(DbFormat.isPlainSqlite(ByteArray(0)))
        assertFalse(DbFormat.isPlainSqlite("SQLite format 3".toByteArray(Charsets.US_ASCII))) // too short (no 0 byte)
        assertFalse(DbFormat.isPlainSqlite("SQLite format 4\u0000".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun hex_isLowerCaseWithTwoDigitsPerByte() {
        assertEquals("00ff10ab", DbFormat.hex(byteArrayOf(0, -1, 16, -85)))
        assertEquals("", DbFormat.hex(ByteArray(0)))
    }

    @Test
    fun rawKeyPassphrase_isTheKeyAsx_hex_quote() {
        val key = ByteArray(32) { it.toByte() }
        val passphrase = String(DbFormat.rawKeyPassphrase(key), Charsets.US_ASCII)
        assertEquals("x'" + "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f" + "'", passphrase)
        assertEquals(67, passphrase.length) // x ' + 64 digits + '
    }
}
