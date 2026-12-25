package com.elnor.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** What happened when a photo was added to a note. */
internal sealed interface AddPhotoResult {
    /** Added. [count] is how many photos the note has now. */
    data class Added(val count: Int) : AddPhotoResult

    /** The note already has [NoteImages.MAX_PER_NOTE] photos. */
    data object TooMany : AddPhotoResult

    /** The picture could not be read or saved. */
    data object Failed : AddPhotoResult
}

/**
 * The photos of notes: the rows in the database ([NoteImageEntity]) and the encrypted files
 * ([ImageStore]) together. A photo belongs to a note by the note's id; a new note that is not saved
 * yet can already have photos, because its id is chosen when its page opens.
 */
internal object NoteImages {
    const val MAX_PER_NOTE = 10

    private fun dao(context: Context) = ElnorDatabase.get(context.applicationContext).noteImageDao()

    /** The image ids of a note, in the order they were added. Updates by itself. */
    fun observe(context: Context, noteId: Long): Flow<List<String>> =
        dao(context).observe(noteId).map { rows -> rows.map { it.imageId } }

    /** The ids of the notes that have photos. Updates by itself. */
    fun observeNoteIds(context: Context): Flow<Set<Long>> =
        dao(context).observeNoteIds().map { it.toSet() }

    suspend fun add(context: Context, noteId: Long, uri: Uri): AddPhotoResult = withContext(Dispatchers.IO) {
        val dao = dao(context)
        if (dao.count(noteId) >= MAX_PER_NOTE) return@withContext AddPhotoResult.TooMany
        val imageId = ImageStore.import(context, uri) ?: return@withContext AddPhotoResult.Failed
        dao.insert(NoteImageEntity(noteId, imageId, System.currentTimeMillis()))
        AddPhotoResult.Added(dao.count(noteId))
    }

    /** Takes the photo out of the note. Its file goes too, unless another note (a copy) still uses it. */
    suspend fun remove(context: Context, noteId: Long, imageId: String): Int = withContext(Dispatchers.IO) {
        val dao = dao(context)
        dao.delete(noteId, imageId)
        if (dao.referenceCount(imageId) == 0) ImageStore.deleteFile(context, imageId)
        dao.count(noteId)
    }

    /** "Duplicate": the copy shows the same photos (the files are shared, not copied). */
    suspend fun copyAll(context: Context, fromId: Long, toId: Long) = withContext(Dispatchers.IO) {
        val dao = dao(context)
        val now = System.currentTimeMillis()
        for (row in dao.getFor(fromId)) dao.insert(NoteImageEntity(toId, row.imageId, now))
    }

    private val cleanUpQueued = AtomicBoolean(false)

    /**
     * Runs [ImageStore.cleanUp] in the background (after notes were deleted for good, and at the
     * start of the app). Many calls in a row make one run.
     */
    fun cleanUpInBackground(context: Context, scope: CoroutineScope = ApplicationScope.scope) {
        if (!cleanUpQueued.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            cleanUpQueued.set(false)
            ImageStore.cleanUp(appContext)
        }
    }
}
