package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteLockRulesTest {

    private val titled = Note(1L, "Bank", "secret pin", 1L)
    private val untitled = Note(2L, "", "secret first line\nmore", 1L)
    private val open = Note(3L, "", "secret but open", 1L)
    private val locked = setOf(1L, 2L)

    @Test
    fun listTitle_hidesTheFirstLineOfALockedNoteWithoutTitle() {
        assertEquals("Bank", NoteLockRules.listTitle(titled, true))
        assertEquals("Locked note", NoteLockRules.listTitle(untitled, true))
        assertEquals("secret first line", NoteLockRules.listTitle(untitled, false))
    }

    @Test
    fun readable_dropsTheTextOfALockedNoteOnly() {
        assertEquals("", NoteLockRules.readable(titled, true).body)
        assertEquals(titled, NoteLockRules.readable(titled, false))
    }

    @Test
    fun search_findsALockedNoteByItsTitleOnly() {
        val all = listOf(titled, untitled, open)

        assertEquals(listOf(open), NoteLockRules.search(all, locked, "secret"))
        assertEquals(listOf(titled, open), NoteLockRules.search(all, locked, "bank"))
        assertEquals(all, NoteLockRules.search(all, locked, ""))
    }

    @Test
    fun linkable_leavesOutLockedNotesNamedByTheirText() {
        assertEquals(listOf(titled, open), NoteLockRules.linkable(listOf(titled, untitled, open), locked))
    }
}
