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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "New checklist" opens a new note that starts with one empty item ("- [ ] "). Leaving it as it is
 * must not make a note, but a checklist with real text is saved like any other note.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorChecklistStartTest {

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

    @Test
    fun theStarterIsRecognizedWithOrWithoutTheTrailingSpace() {
        assertTrue(MarkdownFormat.isChecklistStarter(MarkdownFormat.CHECKLIST_STARTER))
        assertTrue(MarkdownFormat.isChecklistStarter("- [ ]"))
        assertFalse(MarkdownFormat.isChecklistStarter("- [ ] milk"))
        assertFalse(MarkdownFormat.isChecklistStarter("- [x]"))
        assertFalse(MarkdownFormat.isChecklistStarter(""))
    }

    @Test
    fun aNewNoteThatIsOnlyTheEmptyChecklistItem_isNotStored() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.onBodyChange(MarkdownFormat.CHECKLIST_STARTER)
        settle()
        vm.onBack()
        settle()

        assertTrue(repo.stored.isEmpty())
    }

    @Test
    fun aChecklistWithAnItem_isStored() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.onBodyChange("- [ ] milk")
        vm.onBack()
        settle()

        assertEquals("- [ ] milk", repo.stored.getValue(777L).body)
    }

    @Test
    fun aNewNoteWithATitleAndTheEmptyItem_isStored() = runTest {
        val repo = Repo()
        val vm = viewModel(repo)
        vm.open(null)
        vm.onTitleChange("Shopping")
        vm.onBodyChange(MarkdownFormat.CHECKLIST_STARTER)
        vm.onBack()
        settle()

        assertEquals("Shopping", repo.stored.getValue(777L).title)
    }

    @Test
    fun anExistingNoteThatIsOnlyAnEmptyItem_isNotTreatedAsBlank() = runTest {
        val note = Note(id = 1L, title = "", body = "- [ ] milk", updatedAt = 1_000L)
        val repo = Repo(note)
        val vm = viewModel(repo)
        vm.open(note)
        vm.onBodyChange("- [ ]")
        vm.onBack()
        settle()

        // An opened note is not "started new": it keeps what the person left
        assertTrue(repo.trashed.isEmpty())
        assertEquals("- [ ]", repo.stored.getValue(1L).body)
    }
}
