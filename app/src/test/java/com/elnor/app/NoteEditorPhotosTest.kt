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
 * Photos (see NoteImages) live apart from the text, but the editor must treat a note that has photos
 * as a real note: it is stored even without text, it is not sent to the Trash for having no text,
 * and adding or removing a photo counts as a change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorPhotosTest {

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
    fun aPhotoOnANewNoteWithoutText_storesTheNote() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.imagesChanged(1)
        settle()

        assertEquals("", repo.stored.getValue(777L).body)
        assertTrue(repo.trashed.isEmpty())
        assertTrue(vm.hasSavedNote.value)
    }

    @Test
    fun aNoteWithPhotos_isNotTrashedWhenItsTextIsCleared() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(2)
        vm.onTitleChange("")
        vm.onBodyChange("")
        vm.onBack()
        settle()

        assertTrue(repo.trashed.isEmpty())
        assertEquals("", repo.stored.getValue(1L).body)
    }

    @Test
    fun aNoteWithoutPhotos_isStillTrashedWhenItsTextIsCleared() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(0)
        vm.onTitleChange("")
        vm.onBodyChange("")
        vm.onBack()
        settle()

        assertEquals(listOf(1L), repo.trashed)
    }

    @Test
    fun removingTheLastPhotoOfABlankNote_letsItGoToTheTrashWhenLeaving() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.imagesChanged(1)
        settle()
        vm.imagesChanged(0)
        settle()
        assertTrue("a pause never trashes", repo.trashed.isEmpty())

        vm.onBack()
        settle()
        assertEquals(listOf(777L), repo.trashed)
    }

    @Test
    fun theCountOfAnOpenedNote_isNotAChange() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(3)
        settle()

        assertEquals(0, repo.updates)
        assertEquals(1_000L, repo.stored.getValue(1L).updatedAt)
    }

    @Test
    fun addingAPhotoToANote_touchesIt() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(0)
        vm.imagesChanged(1)
        settle()

        assertEquals(savedAt, repo.stored.getValue(1L).updatedAt)
    }

    @Test
    fun aNoteWithOnlyAPhoto_isNotBlankForThePage() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(1)
        vm.onTitleChange("")
        vm.onBodyChange("  ")

        assertEquals(false, vm.isOpenNoteBlank())
        vm.imagesChanged(0)
        assertEquals(true, vm.isOpenNoteBlank())
    }

    @Test
    fun aNewNoteWithOnlyTheChecklistStarter_isBlankForThePage() = runTest {
        val vm = viewModel(Repo())
        vm.open(null)
        vm.onBodyChange(MarkdownFormat.CHECKLIST_STARTER)
        assertEquals(true, vm.isOpenNoteBlank())

        vm.onBodyChange(MarkdownFormat.CHECKLIST_STARTER + "milk")
        assertEquals(false, vm.isOpenNoteBlank())
    }

    @Test
    fun onlyTheFirstCountThePageGives_isTheStartingCount() = runTest {
        val repo = Repo(existing)
        val vm = viewModel(repo)
        vm.open(existing)
        vm.imagesLoaded(1)
        vm.imagesLoaded(5) // ignored
        vm.imagesChanged(1) // the same as the saved count: not a change
        settle()

        assertEquals(0, repo.updates)
    }
}
