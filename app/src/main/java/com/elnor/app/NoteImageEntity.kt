package com.elnor.app

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One photo of a note: a row of the "note_images" table. The picture itself is an encrypted file
 * (see [ImageStore]) named [imageId]. A note can have many photos, and the same photo can be in
 * two notes ("Duplicate" shares the file), so the pair is the key.
 *
 * The photos are kept apart from the text of the note: nothing in the title or the body points to
 * them, so search, share, copy, Backup and the Markdown export see only the text, as before.
 * [noteId] may be the id a new note has chosen but not yet saved (see NoteEditorViewModel).
 * [addedAt] is when the photo was added to this note.
 */
@Entity(tableName = "note_images", primaryKeys = ["noteId", "imageId"])
data class NoteImageEntity(
    val noteId: Long,
    val imageId: String,
    val addedAt: Long
)

@Dao
interface NoteImageDao {
    /** The photos of a note, in the order they were added. Updates by itself. */
    @Query("SELECT * FROM note_images WHERE noteId = :noteId ORDER BY addedAt, imageId")
    fun observe(noteId: Long): Flow<List<NoteImageEntity>>

    @Query("SELECT * FROM note_images WHERE noteId = :noteId ORDER BY addedAt, imageId")
    suspend fun getFor(noteId: Long): List<NoteImageEntity>

    @Query("SELECT COUNT(*) FROM note_images WHERE noteId = :noteId")
    suspend fun count(noteId: Long): Int

    /** The ids of the notes that have at least one photo. Updates by itself. */
    @Query("SELECT DISTINCT noteId FROM note_images")
    fun observeNoteIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(image: NoteImageEntity)

    @Query("DELETE FROM note_images WHERE noteId = :noteId AND imageId = :imageId")
    suspend fun delete(noteId: Long, imageId: String)

    /** How many notes use this photo file. 0 means the file can be removed. */
    @Query("SELECT COUNT(*) FROM note_images WHERE imageId = :imageId")
    suspend fun referenceCount(imageId: String): Int

    @Query("SELECT DISTINCT imageId FROM note_images")
    suspend fun referencedImageIds(): List<String>

    /**
     * Removes the rows of notes that no longer exist (deleted for good from the Trash). Only rows
     * older than [cutoff]: the page of a new note may add a photo a moment before its note is saved.
     */
    @Query("DELETE FROM note_images WHERE addedAt < :cutoff AND noteId NOT IN (SELECT id FROM notes)")
    suspend fun deleteOrphanRows(cutoff: Long)
}
