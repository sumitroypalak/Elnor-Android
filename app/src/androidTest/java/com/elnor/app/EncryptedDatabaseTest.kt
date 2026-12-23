package com.elnor.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented test of the database encryption: it needs the real SQLCipher library and the
 * Android Keystore, so it must run on a device or emulator (the "Instrumented tests" workflow).
 */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "encryption_test.db"
    private val secret = "UNIQUE-SECRET-TEXT-9f3c1d"

    @Before
    fun setUp() {
        DatabaseEncryption.loadLibrary()
        context.deleteDatabase(name)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    private val file: File get() = context.getDatabasePath(name)

    private fun open(passphrase: ByteArray?): AppDatabase {
        val builder = Room.databaseBuilder(context, AppDatabase::class.java, name)
        // The factory may clear the array it gets, so it gets a copy
        if (passphrase != null) builder.openHelperFactory(SupportOpenHelperFactory(passphrase.copyOf()))
        return builder.build()
    }

    private fun note(text: String) = NoteEntity(
        title = "title", body = text, updatedAt = 1L, searchText = SearchText.build("title", text)
    )

    /** The bytes of the database file and its -wal file (if any), as text, to look for a secret in */
    private fun rawText(): String {
        val parts = listOf(file, File(file.path + "-wal")).filter { it.exists() }
        return parts.joinToString("") { String(it.readBytes(), Charsets.ISO_8859_1) }
    }

    @Test
    fun aNewDatabase_isEncryptedFromTheStart() = runBlocking {
        val passphrase = DatabaseEncryption.prepare(context, name)!!
        val db = open(passphrase)
        db.noteDao().insert(note(secret))
        db.close()

        assertEquals(DatabaseEncryption.State.ENCRYPTED, DatabaseEncryption.stateOf(file))
        assertFalse("the text of the note is readable in the file", rawText().contains(secret))
    }

    @Test
    fun anOrdinaryDatabase_isEncryptedAndKeepsEverything() = runBlocking {
        // 1. An ordinary (old) database with notes
        var db = open(null)
        db.noteDao().insert(note(secret))
        db.noteDao().insert(note("second"))
        val lastId = db.noteDao().insert(note("third"))
        db.close()
        assertEquals(DatabaseEncryption.State.PLAINTEXT, DatabaseEncryption.stateOf(file))
        assertTrue(rawText().contains(secret))

        // The newest note is deleted. Its id must not come back after the encryption.
        db = open(null)
        db.openHelper.writableDatabase.execSQL("DELETE FROM notes WHERE id = $lastId")
        db.close()

        // 2. The encryption
        val passphrase = DatabaseEncryption.prepare(context, name)
        assertTrue("the database was not encrypted", passphrase != null)
        assertEquals(DatabaseEncryption.State.ENCRYPTED, DatabaseEncryption.stateOf(file))
        assertFalse("the text of the note is readable in the file", rawText().contains(secret))
        assertFalse(File(file.path + ".plain-old").exists())
        assertFalse(File(file.path + ".encrypting").exists())

        // 3. Room opens it with the key, and finds everything
        db = open(passphrase)
        val notes = db.noteDao().getAll()
        assertEquals(2, notes.size)
        assertTrue(notes.any { it.body == secret })
        val newId = db.noteDao().insert(note("fourth"))
        assertTrue("an id that was used before came back", newId > lastId)
        db.close()
    }

    @Test
    fun theWrongKey_cannotOpenIt() = runBlocking {
        val passphrase = DatabaseEncryption.prepare(context, name)!!
        val db = open(passphrase)
        db.noteDao().insert(note(secret))
        db.close()

        val wrong = DbFormat.rawKeyPassphrase(ByteArray(32) { 7 })
        assertNotEquals(String(passphrase), String(wrong))
        val bad = open(wrong)
        try {
            bad.noteDao().getAll()
            fail("it opened with the wrong key")
        } catch (_: Exception) {
            // expected
        } finally {
            runCatching { bad.close() }
        }
    }

    @Test
    fun theKey_staysTheSameAfterItWasStored() {
        val first = DatabaseKey.passphrase(context, mayCreate = true)!!
        val second = DatabaseKey.passphrase(context, mayCreate = false)!!
        assertEquals(String(first), String(second))
        assertEquals(67, first.size)
    }
}
