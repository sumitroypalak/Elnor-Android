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
import org.junit.Test

/**
 * One editing session belongs to one note. A page can be left without closing it (another screen is
 * opened over it): the next page must never write its text into the note of the old one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorSessionTest {

    private val delayMs = 1_000L

    private fun TestScope.settle() {
        advanceTimeBy(delayMs * 3)
        runCurrent()
    }

    private class Repo(vararg existing: Note) : NoteRepository {
        val stored = linkedMapOf<Long, Note>().apply { existing.forEach { put(it.id, it) } }
        val trashed = mutableListOf<Long>()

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
        now = { 5_000L },
        autoSaveDelayMs = delayMs, timerScope = backgroundScope, savedState = SavedStateHandle(),
        newNoteId = { 777L }
    )

    private val first = Note(id = 1L, title = "Bank", body = "Account details", updatedAt = 1_000L)
    private val second = Note(id = 2L, title = "Trip", body = "Pack the bags", updatedAt = 2_000L)

    /** What a page does when it opens: start the session and give the text it shows. */
    private fun NoteEditorViewModel.showPage(note: Note?) {
        open(note)
        onTitleChange(note?.title ?: "")
        onBodyChange(note?.body ?: "")
    }

    @Test
    fun openingAnotherNote_doesNotWriteItIntoTheOneThatWasLeftOpen() = runTest {
        val repo = Repo(first, second)
        val vm = viewModel(repo)
        vm.showPage(first) // left without onBack
        vm.showPage(second)
        settle()

        assertEquals(first, repo.stored.getValue(1L))
        assertEquals(second, repo.stored.getValue(2L))
        assertEquals(2L, vm.openNoteId.value)
    }

    @Test
    fun aNewNoteAfterALeftPage_isItsOwnNote() = runTest {
        val repo = Repo(first)
        val vm = viewModel(repo)
        vm.showPage(first) // left without onBack
        vm.showPage(null)
        vm.onBodyChange("milk")
        settle()

        assertEquals(first, repo.stored.getValue(1L))
        assertEquals("milk", repo.stored.getValue(777L).body)
    }

    @Test
    fun leavingAnEmptyNewPageAfterALeftPage_doesNotTrashTheOldNote() = runTest {
        val repo = Repo(first)
        val vm = viewModel(repo)
        vm.showPage(first) // left without onBack
        vm.showPage(null)
        vm.onBack()
        settle()

        assertEquals(emptyList<Long>(), repo.trashed)
        assertEquals(first, repo.stored.getValue(1L))
    }

    @Test
    fun whatWasTypedOnALeftPage_isSavedWhenTheNextOneOpens() = runTest {
        val repo = Repo(first, second)
        val vm = viewModel(repo)
        vm.showPage(first)
        vm.onBodyChange("Account details, changed")
        vm.showPage(second)
        settle()

        assertEquals("Account details, changed", repo.stored.getValue(1L).body)
        assertEquals(second, repo.stored.getValue(2L))
    }

    @Test
    fun theDraft_isGivenOnlyToThePageOfItsNote() = runTest {
        val vm = viewModel(Repo(first, second))
        assertEquals(null, vm.draftOf(first))
        vm.showPage(first)
        vm.onBodyChange("typed")

        assertEquals("typed", vm.draftOf(first)?.body)
        assertEquals(null, vm.draftOf(second))
        assertEquals(null, vm.draftOf(null))
        vm.onBack()
        assertEquals(null, vm.draftOf(first))
    }

    @Test
    fun theDraftOfANewNote_isKeptAlsoAfterItWasSaved() = runTest {
        val vm = viewModel(Repo())
        vm.showPage(null)
        vm.onBodyChange("milk ")
        settle()

        // What a page that is built again starts with: the typed text, not the trimmed stored one
        assertEquals("milk ", vm.draftOf(null)?.body)
    }

    @Test
    fun openingTheSameNoteAgain_keepsTheSession() = runTest {
        val repo = Repo(first)
        val vm = viewModel(repo)
        vm.showPage(first)
        vm.onBodyChange("typed")
        vm.open(first) // the page was built again
        settle()

        assertEquals("typed", repo.stored.getValue(1L).body)
        assertEquals(true, vm.canUndo.value)
    }
}
