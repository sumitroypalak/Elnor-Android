package com.elnor.app

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Voice notes (see NoteAudios) live apart from the text, but the editor must treat a note that has
 * voice notes as a real note: it is stored even without text, it is not sent to the Trash for having
 * no text, and adding or removing one counts as a change. The page reports the number it reads from
 * the database with audiosObserved: the first number is the starting count, a different later one
 * is a change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorVoiceNotesTest {

    private val delayMs = 1_000L
    private val savedAt = 5_000L

    private fun TestScope.settle() {
        advanceTimeBy(delayMs * 3)
        runCurrent()
    }

    private class Repo(vararg existing: Note) : NoteRepository {
        val stored = linkedMapOf<Long, Note>().apply { existing.forEach { put(it.id, it) } }
        val trashed = mutableListOf<Long>()
        var updates = 0

        override val notes: StateFlow<List<Note>> = MutableStateFlow(emptyList())
        override val trashedNotes: Flow<List<Note>> = flowOf(emptyList())
        override fun search(query: String): Flow<List<Note>> = flowOf(emptyList())
        override suspend fun insert(note: Note): Long = throw AssertionError("must use insertWithId")
        override suspend fun insertWithId(note: Note): Long {
            stored[note.id] = note
            return note.id
        }

        override suspend fun update(note: Note) = throw AssertionError("must use updateIfExists")
        override suspend fun updateIfExists(note: Note): Boolean {
            if (note.id !in stored) return false
            stored[note.id] = note
            updates++
            return true
        }

        override suspend fun moveToTrash(id: Long) {
            trashed.add(id)
        }

        override suspend fun setPinned(id: Long, pinned: Boolean) = Unit
        override suspend fun restore(id: Long) = Unit
        override suspend fun deletePermanently(id: Long) = Unit
        override suspend fun emptyTrash() = Unit
        override suspend fun exportAll(): List<Note> = emptyList()
        override suspend fun importNotes(notes: List<Note>) = ImportSummary(0, 0)
        override suspend fun purgeExpiredTrash(): Int = 0
    }

    private fun TestScope.viewModel(repo: Repo) = NoteEditorViewModel(
        repo, backgroundScope,
        now = { savedAt },
        autoSaveDelayMs = delayMs, timerScope = backgroundScope, savedState = SavedStateHandle(),
        newNoteId = { 777L }
    )

    private val existing = Note(id = 1L, title = "Trip", body = "Pack the bags", updatedAt = 1_000L)

    @Test
    fun aVoiceNoteOnANewNoteWithoutText_storesTheNote() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.audiosObserved(0) // the page opened: no voice notes yet
        vm.audiosObserved(1) // one was recorded
        settle()

        assertEquals("", repo.stored.getValue(777L).body)
        assertTrue(repo.trashed.isEmpty())
        assertTrue(vm.hasSavedNote.value)
    }

    @Test
    fun aNoteWithVoiceNotes_isNotTrashedWhenItsTextIsCleared() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.audiosObserved(2)
        vm.onTitleChange("")
        vm.onBodyChange("")
        vm.onBack()
        settle()

        assertTrue(repo.trashed.isEmpty())
        assertEquals("", repo.stored.getValue(1L).body)
    }

    @Test
    fun aNoteWithoutVoiceNotes_isStillTrashedWhenItsTextIsCleared() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.audiosObserved(0)
        vm.onTitleChange("")
        vm.onBodyChange("")
        vm.onBack()
        settle()

        assertEquals(listOf(1L), repo.trashed)
    }

    @Test
    fun removingTheLastVoiceNoteOfABlankNote_letsItGoToTheTrashWhenLeaving() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.audiosObserved(0)
        vm.audiosObserved(1)
        settle()
        vm.audiosObserved(0)
        settle()
        assertTrue("a pause never trashes", repo.trashed.isEmpty())

        vm.onBack()
        settle()
        assertEquals(listOf(777L), repo.trashed)
    }

    @Test
    fun theFirstCountOfAnOpenedNote_isNotAChange() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.audiosObserved(3)
        settle()

        assertEquals(0, repo.updates)
        assertEquals(1_000L, repo.stored.getValue(1L).updatedAt)
    }

    @Test
    fun recordingAVoiceNote_touchesTheNote() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.audiosObserved(0)
        vm.audiosObserved(1)
        settle()

        assertEquals(savedAt, repo.stored.getValue(1L).updatedAt)
    }

    @Test
    fun theSameCountAgain_isNotAChange() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.audiosObserved(1)
        vm.audiosObserved(1)
        vm.audiosObserved(1)
        settle()

        assertEquals(0, repo.updates)
    }

    @Test
    fun aNoteWithOnlyAPhoto_isNotTrashed_andOneWithOnlyAVoiceNoteIsNotEither() = runTest {
        val withPhoto = Repo(existing)
        val vm1 = viewModel(withPhoto)
        vm1.open(existing)
        vm1.imagesLoaded(1)
        vm1.audiosObserved(0)
        vm1.onTitleChange("")
        vm1.onBodyChange("")
        vm1.onBack()
        settle()
        assertTrue(withPhoto.trashed.isEmpty())

        val withVoice = Repo(existing)
        val vm2 = viewModel(withVoice)
        vm2.open(existing)
        vm2.imagesLoaded(0)
        vm2.audiosObserved(1)
        vm2.onTitleChange("")
        vm2.onBodyChange("")
        vm2.onBack()
        settle()
        assertTrue(withVoice.trashed.isEmpty())
    }

    @Test
    fun photosAndVoiceNotesAreCountedApart() = runTest {
        // One photo taken out while one voice note is added: both counts are tracked on their own,
        // so the note is still saved as changed
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(1)
        vm.audiosObserved(0)
        vm.imagesChanged(0)
        vm.audiosObserved(1)
        settle()

        assertEquals(savedAt, repo.stored.getValue(1L).updatedAt)
    }
}
