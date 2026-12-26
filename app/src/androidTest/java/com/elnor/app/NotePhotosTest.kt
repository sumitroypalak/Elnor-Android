package com.elnor.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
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
 * Instrumented tests of the note photos: the database table and its update from version 8, and the
 * encrypted picture files. They need the real Android Keystore and Bitmap code, so they run on an
 * emulator (the "Instrumented tests" workflow).
 */
@RunWith(AndroidJUnit4::class)
class NotePhotosTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val migrationDb = "photos_migration_test.db"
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

    // ---- The table, and the update from version 8 ----

    @Test
    fun updateFromVersion8_keepsTheNotes_andAddsTheEmptyPhotoTable() = runBlocking {
        // A database exactly as the app of version 8 had it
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
            old.insert(
                "notes", null,
                ContentValues().apply {
                    put("title", "Trip")
                    put("body", "Pack the bags")
                    put("updatedAt", 1234L)
                    put("searchText", "trip pack the bags")
                }
            )
            old.version = 8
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

            val photos = db.noteImageDao()
            assertEquals(0, photos.count(notes[0].id))
            photos.insert(NoteImageEntity(notes[0].id, "a".repeat(32), 1L))
            assertEquals(1, photos.count(notes[0].id))
        } finally {
            db.close()
        }
    }

    private fun memoryDb() = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

    @Test
    fun aPhotoCanBeInTwoNotes_andItsFileIsFreeOnlyWhenNoNoteUsesIt() = runBlocking {
        val db = memoryDb()
        try {
            val dao = db.noteImageDao()
            val shared = "b".repeat(32)
            dao.insert(NoteImageEntity(1L, shared, 10L))
            dao.insert(NoteImageEntity(2L, shared, 20L))
            dao.insert(NoteImageEntity(2L, shared, 30L)) // the same pair again: ignored
            assertEquals(2, dao.referenceCount(shared))
            assertEquals(1, dao.count(2L))

            dao.delete(1L, shared)
            assertEquals(1, dao.referenceCount(shared))
            dao.delete(2L, shared)
            assertEquals(0, dao.referenceCount(shared))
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
            val dao = db.noteImageDao()
            dao.insert(NoteImageEntity(noteId, "c".repeat(32), 100L)) // note exists: stays
            dao.insert(NoteImageEntity(9_001L, "d".repeat(32), 100L)) // no such note, old: goes
            dao.insert(NoteImageEntity(9_002L, "e".repeat(32), 5_000L)) // no such note, new: stays for now

            dao.deleteOrphanRows(cutoff = 1_000L)

            assertEquals(setOf("c".repeat(32), "e".repeat(32)), dao.referencedImageIds().toSet())
        } finally {
            db.close()
        }
    }

    // ---- The encrypted picture files ----

    private fun pictureFile(width: Int, height: Int, color: Int, png: Boolean = true): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val file = File(context.cacheDir, "photo_test_${System.nanoTime()}.${if (png) "png" else "jpg"}")
        file.outputStream().use {
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
        }
        created.add(file)
        return file
    }

    private fun storedFile(id: String) = File(File(context.filesDir, "note_images"), id)

    @Test
    fun aBigPictureIsMadeSmaller_andStoredEncrypted() {
        val id = ImageStore.import(context, Uri.fromFile(pictureFile(3000, 2000, Color.RED)))
        assertNotNull(id)
        try {
            assertTrue(ImageSizing.isImageId(id!!))
            val raw = storedFile(id).readBytes()
            // not a readable JPEG (it starts with FF D8) and not a PNG
            assertFalse(raw[0] == 0xFF.toByte() && raw[1] == 0xD8.toByte())

            val bitmap = ImageStore.load(context, id, ImageStore.MAX_EDGE)
            assertNotNull(bitmap)
            assertEquals(ImageStore.MAX_EDGE, maxOf(bitmap!!.width, bitmap.height))
            val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            assertTrue("red", Color.red(pixel) > 200 && Color.green(pixel) < 60 && Color.blue(pixel) < 60)
        } finally {
            id?.let { ImageStore.deleteFile(context, it) }
        }
    }

    @Test
    fun aSmallPictureKeepsItsSize() {
        val id = ImageStore.import(context, Uri.fromFile(pictureFile(300, 200, Color.BLUE)))!!
        try {
            val bitmap = ImageStore.load(context, id, ImageStore.MAX_EDGE)!!
            assertEquals(300, bitmap.width)
            assertEquals(200, bitmap.height)
        } finally {
            ImageStore.deleteFile(context, id)
        }
    }

    @Test
    fun aSeeThroughPictureGetsAWhiteBackground() {
        val id = ImageStore.import(context, Uri.fromFile(pictureFile(100, 100, Color.TRANSPARENT)))!!
        try {
            val pixel = ImageStore.load(context, id, 256)!!.getPixel(50, 50)
            assertTrue(Color.red(pixel) > 240 && Color.green(pixel) > 240 && Color.blue(pixel) > 240)
        } finally {
            ImageStore.deleteFile(context, id)
        }
    }

    @Test
    fun aTurnedPhotoIsStoredUpright() {
        // A JPEG of 400 x 200 that says "turn clockwise by 90 degrees" (EXIF 6): upright it is 200 x 400
        val file = pictureFile(400, 200, Color.GREEN, png = false)
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val id = ImageStore.import(context, Uri.fromFile(file))!!
        try {
            val bitmap = ImageStore.load(context, id, ImageStore.MAX_EDGE)!!
            assertEquals(200, bitmap.width)
            assertEquals(400, bitmap.height)
        } finally {
            ImageStore.deleteFile(context, id)
        }
    }

    @Test
    fun somethingThatIsNotAPictureIsRefused() {
        val file = File(context.cacheDir, "not_a_photo_${System.nanoTime()}.txt").apply {
            writeText("just some text")
            created.add(this)
        }
        assertNull(ImageStore.import(context, Uri.fromFile(file)))
    }

    @Test
    fun aDamagedFileOrAForeignNameShowsNothing() {
        val id = ImageStore.import(context, Uri.fromFile(pictureFile(64, 64, Color.RED)))!!
        try {
            val stored = storedFile(id)
            val bytes = stored.readBytes()
            bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 1).toByte()
            stored.writeBytes(bytes)
            assertNull(ImageStore.load(context, id, 256))
            assertNull(ImageStore.load(context, "../databases/elnor_notes_room.db", 256))
        } finally {
            ImageStore.deleteFile(context, id)
        }
    }

    @Test
    fun deletingAPhotoRemovesItsFile() {
        val id = ImageStore.import(context, Uri.fromFile(pictureFile(64, 64, Color.RED)))!!
        assertTrue(storedFile(id).isFile)
        ImageStore.deleteFile(context, id)
        assertFalse(storedFile(id).exists())
    }
}
