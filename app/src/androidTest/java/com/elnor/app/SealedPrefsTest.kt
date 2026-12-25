package com.elnor.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented test of the encrypted small settings (recent searches, ids of locked notes): it needs
 * the real Android Keystore, so it runs on a device or emulator (the "Instrumented tests" workflow).
 */
@RunWith(AndroidJUnit4::class)
class SealedPrefsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefsName = "sealed_prefs_test"
    private val prefs get() = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val secret = "UNIQUE-SECRET-SEARCH-77a1c9"

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
    }

    @Test
    fun sealedTextIsNotReadableButOpensAgain() {
        val sealed = SealedPrefs.seal(secret)
        assertNotNull(sealed)
        assertFalse(sealed!!.contains(secret))
        assertEquals(secret, SealedPrefs.open(sealed))
    }

    @Test
    fun sealingTheSameTextTwiceGivesDifferentResults() {
        assertNotEquals(SealedPrefs.seal(secret), SealedPrefs.seal(secret))
    }

    @Test
    fun damagedSealedTextOpensAsNull() {
        val sealed = SealedPrefs.seal(secret)!!
        val damaged = sealed.dropLast(6) + (if (sealed.takeLast(6) == "AAAAAA") "BBBBBB" else "AAAAAA")
        assertNull(SealedPrefs.open(damaged))
        assertNull(SealedPrefs.open("not-base64-at-all"))
    }

    @Test
    fun recentSearchesAreSavedSealedAndReadBack() {
        saveRecentSearches(prefs, listOf(secret, "milk"))
        val stored = prefs.all
        assertFalse(stored.containsKey("recent_searches"))
        assertTrue(stored.containsKey("recent_searches_sealed"))
        assertFalse(stored.toString().contains(secret))
        assertEquals(listOf(secret, "milk"), loadRecentSearches(prefs))
    }

    @Test
    fun plainRecentSearchesOfAnOlderVersionAreSealedOnFirstRead() {
        prefs.edit().putString("recent_searches", "[\"$secret\",\"milk\"]").commit()
        assertEquals(listOf(secret, "milk"), loadRecentSearches(prefs))
        val stored = prefs.all
        assertFalse(stored.containsKey("recent_searches"))
        assertFalse(stored.toString().contains(secret))
        assertEquals(listOf(secret, "milk"), loadRecentSearches(prefs))
    }

    @Test
    fun clearingTheRecentSearchesRemovesEverything() {
        saveRecentSearches(prefs, listOf(secret))
        saveRecentSearches(prefs, emptyList())
        assertTrue(prefs.all.isEmpty())
        assertEquals(emptyList<String>(), loadRecentSearches(prefs))
    }

    @Test
    fun lockedIdsAreSavedSealedAndReadBack() {
        LockedIdsStore.save(prefs, setOf("4", "17"))
        val stored = prefs.all
        assertFalse(stored.containsKey("locked_ids"))
        assertNotEquals("4,17", stored["locked_ids_sealed"])
        assertEquals(setOf("4", "17"), LockedIdsStore.load(prefs))
    }

    @Test
    fun plainLockedIdsOfAnOlderVersionAreKeptAndSealedOnFirstRead() {
        prefs.edit().putStringSet("locked_ids", setOf("4", "17")).commit()
        assertEquals(setOf("4", "17"), LockedIdsStore.load(prefs))
        assertFalse(prefs.all.containsKey("locked_ids"))
        assertTrue(prefs.all.containsKey("locked_ids_sealed"))
        assertEquals(setOf("4", "17"), LockedIdsStore.load(prefs))
    }

    @Test
    fun unreadableSealedLockListIsNullNotEmpty() {
        prefs.edit().putString("locked_ids_sealed", "not-base64-at-all").commit()
        assertNull(LockedIdsStore.load(prefs))
    }

    @Test
    fun noSavedLockListIsEmpty() {
        assertEquals(emptySet<String>(), LockedIdsStore.load(prefs))
    }

    @Test
    fun unlockingTheLastNoteSavesAnEmptyList() {
        LockedIdsStore.save(prefs, setOf("4"))
        LockedIdsStore.save(prefs, emptySet())
        assertEquals(emptySet<String>(), LockedIdsStore.load(prefs))
    }
}
