package com.elnor.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** What happened when a recording was added to a note. */
internal sealed interface AddAudioResult {
    /** Added. [count] is how many voice notes the note has now. */
    data class Added(val count: Int) : AddAudioResult

    /** The note already has [NoteAudios.MAX_PER_NOTE] voice notes. */
    data object TooMany : AddAudioResult

    /** The recording could not be saved. */
    data object Failed : AddAudioResult
}

/**
 * The voice notes of notes: the rows in the database ([NoteAudioEntity]) and the encrypted files
 * ([AudioStore]) together. A voice note belongs to a note by the note's id; a new note that is not
 * saved yet can already have voice notes, because its id is chosen when its page opens.
 */
internal object NoteAudios {
    const val MAX_PER_NOTE = 10

    private fun dao(context: Context) = ElnorDatabase.get(context.applicationContext).noteAudioDao()

    /** The voice notes of a note, in the order they were recorded. Updates by itself. */
    fun observe(context: Context, noteId: Long): Flow<List<NoteAudioEntity>> =
        dao(context).observe(noteId)

    /**
     * Saves the plain recording [plain] (which is deleted) as a voice note of the note. [durationMs]
     * is how long the recording is.
     */
    suspend fun add(context: Context, noteId: Long, plain: File, durationMs: Long): AddAudioResult =
        withContext(Dispatchers.IO) {
            val dao = dao(context)
            if (dao.count(noteId) >= MAX_PER_NOTE) {
                plain.delete()
                return@withContext AddAudioResult.TooMany
            }
            val audioId = AudioStore.import(context, plain) ?: return@withContext AddAudioResult.Failed
            dao.insert(NoteAudioEntity(noteId, audioId, System.currentTimeMillis(), durationMs))
            AddAudioResult.Added(dao.count(noteId))
        }

    /** Takes the voice note out of the note. Its file goes too, unless another note (a copy) still uses it. */
    suspend fun remove(context: Context, noteId: Long, audioId: String): Int = withContext(Dispatchers.IO) {
        val dao = dao(context)
        dao.delete(noteId, audioId)
        if (dao.referenceCount(audioId) == 0) AudioStore.deleteFile(context, audioId)
        dao.count(noteId)
    }

    /** "Duplicate": the copy has the same voice notes (the files are shared, not copied). */
    suspend fun copyAll(context: Context, fromId: Long, toId: Long) = withContext(Dispatchers.IO) {
        val dao = dao(context)
        val now = System.currentTimeMillis()
        for (row in dao.getFor(fromId)) dao.insert(row.copy(noteId = toId, addedAt = now))
    }

    private val cleanUpQueued = AtomicBoolean(false)

    /**
     * Runs [AudioStore.cleanUp] in the background (after notes were deleted for good, and at the
     * start of the app). Many calls in a row make one run. [tempGraceMs] is passed on: 0 only
     * where no recording can be running (the start of the app).
     */
    fun cleanUpInBackground(
        context: Context,
        scope: CoroutineScope = ApplicationScope.scope,
        tempGraceMs: Long = AudioStore.GRACE_MS
    ) {
        if (!cleanUpQueued.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            cleanUpQueued.set(false)
            AudioStore.cleanUp(appContext, tempGraceMs = tempGraceMs)
        }
    }
}
