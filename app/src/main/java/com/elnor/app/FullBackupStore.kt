package com.elnor.app

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.IOException

/** Reads and writes the full backup ([FullBackup]) from and to the database and the media files. */
internal object FullBackupStore {

    /** Everything that is stored now. */
    suspend fun collect(context: Context): BackupData {
        val db = ElnorDatabase.get(context.applicationContext)
        val locked = NoteLocks.lockedIds(context)
        val notes = db.noteDao().getEverything().map { entity ->
            BackupNote(
                note = entity.toNote(),
                locked = entity.id in locked,
                images = db.noteImageDao().getFor(entity.id).map { BackupImage(it.imageId, it.addedAt) },
                audios = db.noteAudioDao().getFor(entity.id)
                    .map { BackupAudio(it.audioId, it.addedAt, it.durationMs) }
            )
        }
        return BackupData(
            notes = notes,
            collections = db.collectionDao().getAll().map { it.toCollection() },
            tasks = db.taskDao().getAll().map { it.toTask() }
        )
    }

    /** Writes the backup to [uri] and returns the message for the user. */
    fun export(context: Context, data: BackupData, uri: Uri): String {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Cannot open the file for writing")
        val written = stream.use { out ->
            FullBackup.write(out, data, System.currentTimeMillis()) { kind, id ->
                when (kind) {
                    MediaKind.IMAGE -> ImageStore.readPlain(context, id)
                    MediaKind.AUDIO -> AudioStore.load(context, id)
                }
            }
        }
        val wanted = data.notes.flatMap { note ->
            note.images.map { MediaKind.IMAGE to it.id } + note.audios.map { MediaKind.AUDIO to it.id }
        }.toSet()
        val photos = written.count { it.first == MediaKind.IMAGE }
        val recordings = written.size - photos
        val missing = wanted.size - written.size
        return "Backup saved. Notes: ${data.notes.size}, tasks: ${data.tasks.size}, " +
            "collections: ${data.collections.size}, photos: $photos, voice notes: $recordings." +
            if (missing > 0) " $missing photos or voice notes could not be read and are not in it." else ""
    }

    /**
     * Adds what is in the backup at [uri] and is not here yet; nothing here is changed. The files
     * are saved first and the database is written in one step, so a broken backup adds nothing.
     * Returns false for a file that was not restored, and the message for the user.
     */
    suspend fun restore(context: Context, uri: Uri): Pair<Boolean, String> {
        val app = context.applicationContext
        val db = ElnorDatabase.get(app)
        val seenNotes = db.noteDao().getEverything()
            .mapTo(HashSet()) { Triple(it.title, it.body, it.updatedAt) }

        var data: BackupData? = null
        var newNotes = emptyList<BackupNote>()
        val saved = HashSet<Pair<MediaKind, String>>()
        var wanted = emptySet<Pair<MediaKind, String>>()

        val input = app.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open the file for reading")
        val complete = input.use { stream ->
            FullBackup.read(
                stream,
                start = { read ->
                    data = read
                    newNotes = read.notes.filter {
                        seenNotes.add(Triple(it.note.title, it.note.body, it.note.updatedAt))
                    }
                    wanted = newNotes.flatMap { entry ->
                        entry.images.take(NoteImages.MAX_PER_NOTE).map { MediaKind.IMAGE to it.id } +
                            entry.audios.take(NoteAudios.MAX_PER_NOTE).map { MediaKind.AUDIO to it.id }
                    }.toSet()
                    wanted
                },
                media = { kind, id, bytes ->
                    val ok = when (kind) {
                        MediaKind.IMAGE -> ImageStore.restore(app, id, bytes)
                        MediaKind.AUDIO -> AudioStore.restore(app, id, bytes)
                    }
                    if (ok) saved.add(kind to id)
                }
            )
        }
        val backup = data
        if (!complete || backup == null) {
            return false to "This backup file is damaged or was made by a newer version of Elnor. Nothing was added."
        }

        val lockedIds = ArrayList<Long>()
        val reminders = ArrayList<Triple<Long, String, Long>>()
        var addedTasks = 0
        db.withTransaction {
            // A collection with the same name is used again instead of made twice
            val byName = db.collectionDao().getAll().associateTo(HashMap()) { it.name to it.id }
            val collectionIds = HashMap<Long, Long>()
            for (collection in backup.collections) {
                collectionIds[collection.id] = byName[collection.name]
                    ?: db.collectionDao()
                        .insert(CollectionEntity(name = collection.name, createdAt = collection.createdAt))
                        .also { byName[collection.name] = it }
            }

            for (entry in newNotes) {
                val note = entry.note.copy(collectionId = entry.note.collectionId?.let { collectionIds[it] })
                val id = db.noteDao().insert(note.toEntity().copy(id = 0L))
                for (image in entry.images) {
                    if (MediaKind.IMAGE to image.id in saved) {
                        db.noteImageDao().insert(NoteImageEntity(id, image.id, image.addedAt))
                    }
                }
                for (audio in entry.audios) {
                    if (MediaKind.AUDIO to audio.id in saved) {
                        db.noteAudioDao()
                            .insert(NoteAudioEntity(id, audio.id, audio.addedAt, audio.durationMs))
                    }
                }
                if (entry.locked) lockedIds.add(id)
            }

            val seenTasks = db.taskDao().getAll().mapTo(HashSet()) { it.title to it.createdAt }
            for (task in backup.tasks) {
                if (!seenTasks.add(task.title to task.createdAt)) continue
                val id = db.taskDao().insert(
                    TaskEntity(
                        title = task.title,
                        createdAt = task.createdAt,
                        dueDate = task.dueDate,
                        completedAt = task.completedAt,
                        remindAt = task.remindAt,
                        collectionId = task.collectionId?.let { collectionIds[it] }
                    )
                )
                addedTasks++
                val remindAt = task.remindAt
                if (task.completedAt == null && remindAt != null) {
                    reminders.add(Triple(id, task.title, remindAt))
                }
            }
        }

        NoteLocks.keepLocked(app, lockedIds)
        val now = System.currentTimeMillis()
        val scheduler = AlarmReminderScheduler(app)
        for ((id, title, remindAt) in reminders) {
            if (remindAt > now) scheduler.schedule(id, title, remindAt)
            // Already passed: not to be shown as a missed reminder later
            else MissedReminders.markShown(app, id, remindAt)
        }

        val missing = wanted.size - saved.size
        val already = backup.notes.size - newNotes.size
        return true to "Added notes: ${newNotes.size}, tasks: $addedTasks." +
            (if (already > 0) " $already notes were already in Elnor and left unchanged." else "") +
            (if (missing > 0) " $missing photos or voice notes could not be restored." else "") +
            (if (backup.skipped > 0) " ${backup.skipped} entries in the file could not be read." else "")
    }
}
