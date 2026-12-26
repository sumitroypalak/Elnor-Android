package com.elnor.app

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One voice note of a note: a row of the "note_audios" table. The sound itself is an encrypted
 * file (see [AudioStore]) named [audioId]. A note can have many voice notes, and the same voice
 * note can be in two notes ("Duplicate" shares the file), so the pair is the key.
 *
 * Like the photos, voice notes are kept apart from the text of the note: nothing in the title or
 * the body points to them, so search, share, copy, Backup and the Markdown export see only the
 * text, as before. [noteId] may be the id a new note has chosen but not yet saved (see
 * NoteEditorViewModel). [addedAt] is when it was added to this note, [durationMs] how long it is.
 */
@Entity(tableName = "note_audios", primaryKeys = ["noteId", "audioId"])
data class NoteAudioEntity(
    val noteId: Long,
    val audioId: String,
    val addedAt: Long,
    val durationMs: Long
)

@Dao
interface NoteAudioDao {
    /** The voice notes of a note, in the order they were recorded. Updates by itself. */
    @Query("SELECT * FROM note_audios WHERE noteId = :noteId ORDER BY addedAt, audioId")
    fun observe(noteId: Long): Flow<List<NoteAudioEntity>>

    @Query("SELECT * FROM note_audios WHERE noteId = :noteId ORDER BY addedAt, audioId")
    suspend fun getFor(noteId: Long): List<NoteAudioEntity>

    @Query("SELECT COUNT(*) FROM note_audios WHERE noteId = :noteId")
    suspend fun count(noteId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(audio: NoteAudioEntity)

    @Query("DELETE FROM note_audios WHERE noteId = :noteId AND audioId = :audioId")
    suspend fun delete(noteId: Long, audioId: String)

    /** How many notes use this sound file. 0 means the file can be removed. */
    @Query("SELECT COUNT(*) FROM note_audios WHERE audioId = :audioId")
    suspend fun referenceCount(audioId: String): Int

    @Query("SELECT DISTINCT audioId FROM note_audios")
    suspend fun referencedAudioIds(): List<String>

    /**
     * Removes the rows of notes that no longer exist (deleted for good from the Trash). Only rows
     * older than [cutoff]: the page of a new note may add a voice note a moment before its note is saved.
     */
    @Query("DELETE FROM note_audios WHERE addedAt < :cutoff AND noteId NOT IN (SELECT id FROM notes)")
    suspend fun deleteOrphanRows(cutoff: Long)
}
