package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LargeTextTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = ByteArray(32) { it.toByte() }

    private fun store() = LargeText(
        folder.root,
        { ImageCrypto.encrypt(key, it) },
        { ImageCrypto.decrypt(key, it) }
    )

    @Test
    fun shortTextStaysInTheState() {
        val packed = store().pack("hello")!!
        assertEquals("hello", store().unpack(packed))
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun longTextGoesToAFileAndComesBack() {
        val text = "বাংলা abc ".repeat(60_000)
        val packed = store().pack(text)!!
        assertTrue(packed.length < 100)
        assertEquals(text, store().unpack(packed))
    }

    @Test
    fun missingFileGivesNull() {
        val packed = store().pack("a".repeat(LargeText.MAX_IN_STATE + 1))!!
        folder.root.listFiles()!!.forEach { it.delete() }
        assertNull(store().unpack(packed))
    }
}
