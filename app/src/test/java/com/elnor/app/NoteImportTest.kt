package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteImportTest {

    private fun read(fileName: String, text: String) =
        NoteImport.note(fileName, text.toByteArray(Charsets.UTF_8), 5L)

    private fun assertNote(title: String, body: String, note: Note?) {
        assertEquals(title, note?.title)
        assertEquals(body, note?.body)
    }

    @Test
    fun exportedFilesComeBackAsTheyWere() {
        for (format in NoteExportFormat.values()) {
            for ((title, body) in listOf("বাজার" to "চাল\nডাল", "" to "first line\nsecond")) {
                val file = NoteExport.fileName(title, body, format)
                assertNote(title, body, read(file, NoteExport.text(title, body, format)))
            }
        }
    }

    @Test
    fun otherFileUsesItsNameAsTitle() {
        assertNote("meeting", "hello\n\nworld", read("meeting.txt", "hello\r\n\r\nworld\r\n"))
    }

    @Test
    fun markdownHeadingIsTheTitle() {
        assertNote("Plan", "- one", read("x.markdown", "\uFEFF# Plan\n\n- one\n"))
    }

    @Test
    fun unusableFilesAreRefused() {
        assertNull(read("photo.jpg", "text"))
        assertNull(read("empty.txt", " \n "))
        assertNull(NoteImport.note("bad.txt", byteArrayOf(0xC3.toByte(), 0x28), 5L))
        assertNull(NoteImport.note("zero.txt", byteArrayOf(65, 0, 66), 5L))
        assertNull(NoteImport.note("big.txt", ByteArray(NoteImport.MAX_FILE_BYTES + 1) { 65 }, 5L))
    }
}
