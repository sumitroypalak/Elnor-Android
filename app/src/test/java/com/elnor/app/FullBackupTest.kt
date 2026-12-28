package com.elnor.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FullBackupTest {

    private val imageId = "a".repeat(32)
    private val audioId = "b".repeat(32)

    private val data = BackupData(
        notes = listOf(
            BackupNote(
                Note(1L, "", "", 10L, collectionId = 7L),
                locked = true,
                images = listOf(BackupImage(imageId, 11L)),
                audios = listOf(BackupAudio(audioId, 12L, 3000L))
            )
        ),
        collections = listOf(NoteCollection(7L, "কাজ", 1L)),
        tasks = listOf(Task(0L, "বাজার", 2L, remindAt = 99L, collectionId = 7L))
    )

    private fun zip(): ByteArray {
        val out = ByteArrayOutputStream()
        FullBackup.write(out, data, 5L) { kind, _ -> byteArrayOf(kind.ordinal.toByte(), 42) }
        return out.toByteArray()
    }

    @Test
    fun everything_comes_back() {
        var read: BackupData? = null
        val files = HashMap<String, ByteArray>()
        val complete = FullBackup.read(
            ByteArrayInputStream(zip()),
            start = {
                read = it
                setOf(MediaKind.IMAGE to imageId, MediaKind.AUDIO to audioId)
            },
            media = { _, id, bytes -> files[id] = bytes }
        )

        assertTrue(complete)
        assertEquals(data.collections, read?.collections)
        assertEquals(data.tasks, read?.tasks)
        val note = read!!.notes.single()
        assertTrue(note.locked)
        assertEquals(7L, note.note.collectionId)
        assertEquals(data.notes[0].images, note.images)
        assertEquals(data.notes[0].audios, note.audios)
        assertArrayEquals(byteArrayOf(0, 42), files[imageId])
        assertArrayEquals(byteArrayOf(1, 42), files[audioId])
    }

    @Test
    fun a_cut_off_file_is_not_complete() {
        val bytes = zip()
        // Everything up to the last entry, without the "end" mark
        val name = "end".toByteArray()
        val cut = (0..bytes.size - name.size).first { i ->
            name.indices.all { bytes[i + it] == name[it] } && i >= 30 &&
                bytes[i - 30] == 'P'.code.toByte() && bytes[i - 29] == 'K'.code.toByte()
        } - 30
        val complete = FullBackup.read(
            ByteArrayInputStream(bytes.copyOf(cut)),
            start = { emptySet() },
            media = { _, _, _ -> }
        )

        assertFalse(complete)
    }
}
