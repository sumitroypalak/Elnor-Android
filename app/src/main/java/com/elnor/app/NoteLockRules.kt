package com.elnor.app

/**
 * What lists and search may show of a locked note (see [NoteLocks]). No Android classes, so it is
 * tested with plain unit tests.
 */
object NoteLockRules {

    const val TITLE = "Locked note"
    const val PREVIEW = "🔒 Locked"

    /** A note without a title is named by its first line, so that name is hidden too. */
    fun listTitle(note: Note, locked: Boolean): String =
        if (locked && note.title.isBlank()) TITLE else getListTitle(note)

    /** The note as search and tags may read it: a locked note without its text. */
    fun readable(note: Note, locked: Boolean): Note = if (locked) note.copy(body = "") else note

    /** Takes out the locked notes that match [query] only by their hidden text. */
    fun search(notes: List<Note>, lockedIds: Set<Long>, query: String): List<Note> =
        notes.filter { it.id !in lockedIds || SearchText.matches(it.title, "", query) }

    /** The notes the link picker may list: not a locked note that is named by its hidden text. */
    fun linkable(notes: List<Note>, lockedIds: Set<Long>): List<Note> =
        notes.filterNot { it.id in lockedIds && it.title.isBlank() }
}
