package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** VoiceText (where spoken words go in a note) and VoiceLanguage (Settings > Voice typing language). */
class VoiceTypingTest {

    @Test
    fun emptyNote_getsTheWordsOnly() {
        assertEquals(TextEdit("hello world", 11, 11), VoiceText.insert("", 0, 0, "hello world"))
    }

    @Test
    fun atTheEnd_aSpaceSeparatesTheWords() {
        assertEquals(TextEdit("Buy milk and eggs", 17, 17), VoiceText.insert("Buy milk", 8, 8, "and eggs"))
    }

    @Test
    fun afterASpaceOrANewline_noSecondSpace() {
        assertEquals(TextEdit("Buy milk and", 12, 12), VoiceText.insert("Buy milk ", 9, 9, "and"))
        assertEquals(TextEdit("line one\nline two", 17, 17), VoiceText.insert("line one\n", 9, 9, "line two"))
    }

    @Test
    fun inTheMiddle_bothSidesGetASpaceWhereNeeded() {
        val edit = VoiceText.insert("bigapple", 3, 3, "red")
        assertEquals("big red apple", edit.text)
        assertEquals(7, edit.selStart)
        assertEquals(7, edit.selEnd)
    }

    @Test
    fun beforeAnExistingSpace_noDoubleSpace() {
        val edit = VoiceText.insert("hello world", 5, 5, "big")
        assertEquals("hello big world", edit.text)
        assertEquals(9, edit.selStart)
    }

    @Test
    fun beforePunctuation_noSpaceIsAdded() {
        assertEquals("hello there.", VoiceText.insert("hello.", 5, 5, "there").text)
        assertEquals("kemon acho\u0964", VoiceText.insert("kemon\u0964", 5, 5, "acho").text)
    }

    @Test
    fun aSelection_isReplaced() {
        val edit = VoiceText.insert("one two three", 4, 7, "2")
        assertEquals("one 2 three", edit.text)
        assertEquals(5, edit.selStart)
        assertEquals(5, edit.selEnd)
    }

    @Test
    fun aBackwardSelection_worksLikeAForwardOne() {
        assertEquals(VoiceText.insert("one two three", 4, 7, "2"), VoiceText.insert("one two three", 7, 4, "2"))
    }

    @Test
    fun outOfRangeSelection_isKeptInsideTheText() {
        val edit = VoiceText.insert("abc", -5, 99, "x")
        assertEquals("x", edit.text)
        assertEquals(1, edit.selStart)
    }

    @Test
    fun spacesAroundTheSpokenWords_areTrimmed() {
        assertEquals("a b", VoiceText.insert("a", 1, 1, "  b \n").text)
    }

    @Test
    fun emptySpeech_changesNothing() {
        assertEquals(TextEdit("note", 2, 2), VoiceText.insert("note", 2, 2, ""))
        assertEquals(TextEdit("note", 1, 3), VoiceText.insert("note", 1, 3, "   "))
    }

    @Test
    fun bengaliWords_areInsertedAsTheyAre() {
        val edit = VoiceText.insert("আজ", 2, 2, "বাজার করতে হবে")
        assertEquals("আজ বাজার করতে হবে", edit.text)
        assertEquals(edit.text.length, edit.selStart)
    }

    @Test
    fun voiceLanguage_choicesAndDefault() {
        assertEquals(
            listOf(VoiceLanguage.PHONE, VoiceLanguage.BENGALI, VoiceLanguage.ENGLISH),
            VoiceLanguage.entries.toList()
        )
        assertEquals(VoiceLanguage.PHONE, VoiceLanguage.DEFAULT)
        assertNull(VoiceLanguage.PHONE.tag) // no language sent: the phone's own
        assertEquals("bn-BD", VoiceLanguage.BENGALI.tag)
        assertEquals("en-US", VoiceLanguage.ENGLISH.tag)
    }

    @Test
    fun voiceLanguage_savedValuesComeBack_andUnknownGivesTheDefault() {
        for (choice in VoiceLanguage.entries) {
            assertEquals(choice, VoiceLanguage.fromStorage(choice.storageValue))
        }
        assertEquals(VoiceLanguage.DEFAULT, VoiceLanguage.fromStorage(null))
        assertEquals(VoiceLanguage.DEFAULT, VoiceLanguage.fromStorage("klingon"))
    }

    @Test
    fun voiceLanguage_storageValuesAreDifferent_andLabelsAreNotEmpty() {
        val values = VoiceLanguage.entries.map { it.storageValue }
        assertEquals(values.size, values.toSet().size)
        assertTrue(VoiceLanguage.entries.all { it.label().isNotBlank() })
        assertNotEquals(VoiceLanguage.BENGALI.label(), VoiceLanguage.ENGLISH.label())
    }
}
