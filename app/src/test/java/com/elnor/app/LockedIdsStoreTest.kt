package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LockedIdsStoreTest {

    @Test
    fun `encode and decode give the same ids back`() {
        val ids = setOf("12", "7", "40")
        assertEquals(ids, LockedIdsStore.decode(LockedIdsStore.encode(ids)))
    }

    @Test
    fun `equal sets give equal text whatever their order`() {
        assertEquals(
            LockedIdsStore.encode(linkedSetOf("12", "1", "5")),
            LockedIdsStore.encode(linkedSetOf("5", "12", "1"))
        )
    }

    @Test
    fun `no ids encode to an empty text and decode to an empty set`() {
        assertEquals("", LockedIdsStore.encode(emptySet()))
        assertEquals(emptySet<String>(), LockedIdsStore.decode(""))
    }

    @Test
    fun `nothing saved or damaged text gives no ids`() {
        assertEquals(emptySet<String>(), LockedIdsStore.decode(null))
        assertEquals(emptySet<String>(), LockedIdsStore.decode("abc,,x1"))
    }

    @Test
    fun `spaces are ignored and only numbers are kept`() {
        assertEquals(setOf("3", "9"), LockedIdsStore.decode(" 3 , 9 ,oops"))
    }
}
