package com.elnor.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The notes of the first version (unencrypted, in SharedPreferences) are imported into the database,
 * and that copy is removed afterwards. Runs on a device or emulator.
 */
@RunWith(AndroidJUnit4::class)
class LegacyNotesImportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "legacy_import_test.db"
    private val prefs get() = context.getSharedPreferences("elnor_notes", Context.MODE_PRIVATE)
    private val oldNotes = """[{"id":1700000000000,"title":"Old","body":"Secret","updatedAt":5}]"""

    @Before
    fun setUp() {
        // The app opens its own database in the background when it starts. It is opened here first,
        // so that it cannot take the old notes that a test puts in place.
        ElnorDatabase.get(context).openHelper.writableDatabase
        context.deleteDatabase(name)
        prefs.edit().remove("notes").commit()
    }

    @After
    fun tearDown() {
        context.deleteDatabase(name)
        prefs.edit().remove("notes").commit()
    }

    /** Opens the database as the app does at a start, and gives the titles and texts in it. */
    private fun start(): List<Pair<String, String>> {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addCallback(LegacyNotesImport(context))
            .build()
        return try {
            runBlocking { db.noteDao().getEverything().map { it.title to it.body } }
        } finally {
            db.close()
        }
    }

    private fun putOldNotes(text: String) {
        prefs.edit().putString("notes", text).commit()
    }

    @Test
    fun theOldCopy_isRemovedOnceItsNotesAreInTheDatabase() {
        putOldNotes(oldNotes)

        assertEquals(listOf("Old" to "Secret"), start())
        assertNull(prefs.getString("notes", null))
        assertEquals(listOf("Old" to "Secret"), start())
    }

    @Test
    fun aCopyLeftByAnEarlierUpdate_isRemovedAndNotImportedAgain() {
        start() // the database exists already
        putOldNotes(oldNotes)

        // A note the user has deleted since must not come back
        assertEquals(emptyList<Pair<String, String>>(), start())
        assertNull(prefs.getString("notes", null))
    }

    @Test
    fun aCopyThatCannotBeRead_isKept() {
        putOldNotes("not json")

        assertEquals(emptyList<Pair<String, String>>(), start())
        assertEquals("not json", prefs.getString("notes", null))
    }
}
