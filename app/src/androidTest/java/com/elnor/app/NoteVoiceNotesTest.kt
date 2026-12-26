package com.elnor.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented tests of the voice notes: the database table and its update from version 9, and the
 * encrypted sound files. They need the real Android Keystore, so they run on an emulator (the
 * "Instrumented tests" workflow). The microphone itself is not tested here.
 */
@RunWith(AndroidJUnit4::class)
class NoteVoiceNotesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val migrationDb = "voice_migration_test.db"
    private val created = mutableListOf<File>()

    @Before
    fun setUp() {
        context.deleteDatabase(migrationDb)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(migrationDb)
        created.forEach { it.delete() }
    }

    // ---- The table, and the update from version 9 ----

    @Test
    fun updateFromVersion9_keepsTheNotesAndPhotos_andAddsTheEmptyVoiceNoteTable() = runBlocking {
        // A database exactly as the app of version 9 had it
        val path = context.getDatabasePath(migrationDb)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL(
                "CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, " +
                    "body TEXT NOT NULL, updatedAt INTEGER NOT NULL, searchText TEXT NOT NULL, " +
                    "deletedAt INTEGER, pinnedAt INTEGER, archivedAt INTEGER, collectionId INTEGER)"
            )
            old.execSQL(
                "CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, " +
                    "createdAt INTEGER NOT NULL, dueDate INTEGER, completedAt INTEGER, remindAt INTEGER, " +
                    "collectionId INTEGER)"
            )
            old.execSQL(
                "CREATE TABLE collections (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, createdAt INTEGER NOT NULL)"
            )
            old.execSQL(
                "CREATE TABLE note_images (noteId INTEGER NOT NULL, imageId TEXT NOT NULL, " +
                    "addedAt INTEGER NOT NULL, PRIMARY KEY(noteId, imageId))"
            )
            old.insert(
                "notes", null,
                ContentValues().apply {
                    put("title", "Trip")
                    put("body", "Pack the bags")
                    put("updatedAt", 1234L)
                    put("searchText", "trip pack the bags")
                }
            )
            old.insert(
                "note_images", null,
                ContentValues().apply {
                    put("noteId", 1L)
                    put("imageId", "f".repeat(32))
                    put("addedAt", 5L)
                }
            )
            old.version = 9
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, migrationDb)
            .addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10
            )
            .build()
        try {
            val notes = db.noteDao().getAll()
            assertEquals(1, notes.size)
            assertEquals("Pack the bags", notes[0].body)
            assertEquals(1, db.noteImageDao().count(notes[0].id))

            val voice = db.noteAudioDao()
            assertEquals(0, voice.count(notes[0].id))
            voice.insert(NoteAudioEntity(notes[0].id, "a".repeat(32), 1L, 4_200L))
            assertEquals(1, voice.count(notes[0].id))
            assertEquals(4_200L, voice.getFor(notes[0].id).single().durationMs)
        } finally {
            db.close()
        }
    }

    private fun memoryDb() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    @Test
    fun aVoiceNoteCanBeInTwoNotes_andItsFileIsFreeOnlyWhenNoNoteUsesIt() = runBlocking {
        val db = memoryDb()
        try {
            val dao = db.noteAudioDao()
            val shared = "b".repeat(32)
            dao.insert(NoteAudioEntity(1L, shared, 10L, 1_000L))
            dao.insert(NoteAudioEntity(2L, shared, 20L, 1_000L))
            dao.insert(NoteAudioEntity(2L, shared, 30L, 9_999L)) // the same pair again: ignored
            assertEquals(2, dao.referenceCount(shared))
            assertEquals(1, dao.count(2L))
            assertEquals(1_000L, dao.getFor(2L).single().durationMs)

            dao.delete(1L, shared)
            assertEquals(1, dao.referenceCount(shared))
            dao.delete(2L, shared)
            assertEquals(0, dao.referenceCount(shared))
        } finally {
            db.close()
        }
    }

    @Test
    fun voiceNotesComeInTheOrderTheyWereRecorded() = runBlocking {
        val db = memoryDb()
        try {
            val dao = db.noteAudioDao()
            dao.insert(NoteAudioEntity(1L, "2".repeat(32), 300L, 1L))
            dao.insert(NoteAudioEntity(1L, "1".repeat(32), 100L, 1L))
            dao.insert(NoteAudioEntity(1L, "3".repeat(32), 200L, 1L))
            assertEquals(
                listOf("1".repeat(32), "3".repeat(32), "2".repeat(32)),
                dao.getFor(1L).map { it.audioId }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun rowsOfNotesThatNoLongerExist_areRemovedOnlyWhenOldEnough() = runBlocking {
        val db = memoryDb()
        try {
            val noteId = db.noteDao().insert(
                NoteEntity(title = "kept", body = "", updatedAt = 1L, searchText = "")
            )
            val dao = db.noteAudioDao()
            dao.insert(NoteAudioEntity(noteId, "c".repeat(32), 100L, 1L)) // note exists: stays
            dao.insert(NoteAudioEntity(9_001L, "d".repeat(32), 100L, 1L)) // no such note, old: goes
            dao.insert(NoteAudioEntity(9_002L, "e".repeat(32), 5_000L, 1L)) // no such note, new: stays for now

            dao.deleteOrphanRows(cutoff = 1_000L)

            assertEquals(setOf("c".repeat(32), "e".repeat(32)), dao.referencedAudioIds().toSet())
        } finally {
            db.close()
        }
    }

    // ---- The encrypted sound files ----

    private fun plainRecording(bytes: ByteArray): File {
        val file = AudioStore.newRecordingFile(context)
        file.writeBytes(bytes)
        created.add(file)
        return file
    }

    private fun storedFile(id: String) = File(File(context.filesDir, "note_audio"), id)

    private val sound = ByteArray(40_000) { (it * 7).toByte() }

    @Test
    fun aRecordingIsStoredEncrypted_opensAgain_andThePlainFileIsGone() {
        val plain = plainRecording(sound)
        val id = AudioStore.import(context, plain)
        assertNotNull(id)
        try {
            assertTrue(ImageSizing.isImageId(id!!))
            assertFalse("the plain recording must be deleted", plain.exists())
            val raw = storedFile(id).readBytes()
            // 4 bytes of format mark + 12 bytes of IV + 16 bytes of authentication tag around the sound
            assertEquals(sound.size + 32, raw.size)
            assertFalse("not the plain sound", raw.copyOfRange(16, 64).contentEquals(sound.copyOfRange(0, 48)))
            assertArrayEquals(sound, AudioStore.load(context, id))
        } finally {
            id?.let { AudioStore.deleteFile(context, it) }
        }
    }

    @Test
    fun anEmptyRecordingIsRefused_andItsFileIsRemoved() {
        val plain = plainRecording(ByteArray(0))
        assertNull(AudioStore.import(context, plain))
        assertFalse(plain.exists())
    }

    @Test
    fun aMissingFileIsRefused() {
        assertNull(AudioStore.import(context, File(context.cacheDir, "nothing_${System.nanoTime()}.m4a")))
    }

    @Test
    fun aDamagedFileOrAForeignNameOpensNothing() {
        val id = AudioStore.import(context, plainRecording(sound))!!
        try {
            val stored = storedFile(id)
            val bytes = stored.readBytes()
            bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 1).toByte()
            stored.writeBytes(bytes)
            assertNull(AudioStore.load(context, id))
            assertNull(AudioStore.load(context, "../databases/elnor_notes_room.db"))
        } finally {
            AudioStore.deleteFile(context, id)
        }
    }

    @Test
    fun aPhotoFileDoesNotOpenAsAVoiceNote() {
        // A voice note id that points at a file made by the photo code is refused (other key and mark)
        val id = "9".repeat(32)
        val file = storedFile(id)
        file.parentFile?.mkdirs()
        file.writeBytes(ImageCrypto.encrypt(ByteArray(32) { 3 }, sound))
        try {
            assertNull(AudioStore.load(context, id))
        } finally {
            file.delete()
        }
    }

    @Test
    fun deletingAVoiceNoteRemovesItsFile() {
        val id = AudioStore.import(context, plainRecording(sound))!!
        assertTrue(storedFile(id).isFile)
        AudioStore.deleteFile(context, id)
        assertFalse(storedFile(id).exists())
    }

    @Test
    fun aPlainRecordingLeftInTheCache_isDeletedAtTheStartOfTheApp() = runBlocking {
        val leftover = plainRecording(sound)
        assertTrue(leftover.isFile)
        AudioStore.cleanUp(context, tempGraceMs = 0L)
        assertFalse("a leftover plain recording must not stay", leftover.exists())
    }

    @Test
    fun aFreshRecordingIsKept_whileTheAppRuns() = runBlocking {
        // After notes were deleted the clean-up runs with the usual grace time: a recording that
        // may be running right now must not be touched
        val running = plainRecording(sound)
        AudioStore.cleanUp(context)
        assertTrue(running.isFile)
    }
}
