package com.elnor.app

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A photo of a note in a backup. */
data class BackupImage(val id: String, val addedAt: Long)

/** A voice note of a note in a backup. */
data class BackupAudio(val id: String, val addedAt: Long, val durationMs: Long)

/** A note with everything that belongs to it. */
data class BackupNote(
    val note: Note,
    val locked: Boolean = false,
    val images: List<BackupImage> = emptyList(),
    val audios: List<BackupAudio> = emptyList()
)

/** Everything in a backup. [skipped] counts the entries of the file that could not be read. */
data class BackupData(
    val notes: List<BackupNote>,
    val collections: List<NoteCollection>,
    val tasks: List<Task>,
    val skipped: Int = 0
)

enum class MediaKind(val folder: String, val maxBytes: Long) {
    IMAGE("media/images/", 20L * 1024 * 1024),
    AUDIO("media/audio/", VoiceClip.MAX_FILE_BYTES)
}

/**
 * The full backup: a zip file with [DATA] (notes, collections, tasks), then the photos and voice
 * notes, then [END]. A file without [END] was cut off and is not restored at all.
 *
 * The JSON is the one of [BackupFormat] with more fields. No Android classes here, so it is tested
 * with plain unit tests.
 */
object FullBackup {

    const val FORMAT_VERSION = 2
    private const val DATA = "data.json"
    private const val END = "end"
    private const val MAX_DATA_BYTES = 50L * 1024 * 1024

    fun fileName(now: Long): String =
        "elnor-backup-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(now)) + ".zip"

    fun toJson(data: BackupData, exportedAt: Long): String {
        val lockedIds = data.notes.filter { it.locked }.mapTo(HashSet()) { it.note.id }
        val root = JSONObject(BackupFormat.toJson(data.notes.map { it.note }, exportedAt, lockedIds))
        root.put("formatVersion", FORMAT_VERSION)
        val notes = root.getJSONArray("notes")
        data.notes.forEachIndexed { index, entry ->
            val json = notes.getJSONObject(index)
            entry.note.collectionId?.let { json.put("collectionId", it) }
            json.put("images", JSONArray().apply {
                for (image in entry.images) {
                    put(JSONObject().put("id", image.id).put("addedAt", image.addedAt))
                }
            })
            json.put("audios", JSONArray().apply {
                for (audio in entry.audios) {
                    put(
                        JSONObject().put("id", audio.id).put("addedAt", audio.addedAt)
                            .put("durationMs", audio.durationMs)
                    )
                }
            })
        }
        root.put("collections", JSONArray().apply {
            for (c in data.collections) {
                put(JSONObject().put("id", c.id).put("name", c.name).put("createdAt", c.createdAt))
            }
        })
        root.put("tasks", JSONArray().apply {
            for (t in data.tasks) {
                put(
                    JSONObject().put("title", t.title).put("createdAt", t.createdAt)
                        .putOpt("dueDate", t.dueDate).putOpt("completedAt", t.completedAt)
                        .putOpt("remindAt", t.remindAt).putOpt("collectionId", t.collectionId)
                )
            }
        })
        return root.toString()
    }

    /** null when [text] is not a full backup that this version can read. */
    fun fromJson(text: String): BackupData? {
        val root = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return null
        }
        if (root.optString("app") != BackupFormat.APP_ID) return null
        if (root.optInt("formatVersion") != FORMAT_VERSION) return null
        var skipped = 0

        fun objects(array: JSONArray?): List<JSONObject> =
            (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }

        fun long(obj: JSONObject, name: String): Long? = BackupFormat.longOrNull(obj, name)

        val notes = objects(root.optJSONArray("notes")).mapNotNull { json ->
            val images = objects(json.optJSONArray("images"))
                .map { BackupImage(it.optString("id"), it.optLong("addedAt")) }
                .filter { ImageSizing.isImageId(it.id) }
            val audios = objects(json.optJSONArray("audios"))
                .map { BackupAudio(it.optString("id"), it.optLong("addedAt"), it.optLong("durationMs")) }
                .filter { ImageSizing.isImageId(it.id) }
            // A note with only photos or recordings has no title and no text
            val note = BackupFormat.readNote(json, allowBlank = images.isNotEmpty() || audios.isNotEmpty())
            if (note == null) {
                skipped++
                null
            } else {
                BackupNote(
                    note.copy(collectionId = long(json, "collectionId")),
                    json.optBoolean("locked", false),
                    images,
                    audios
                )
            }
        }
        val collections = objects(root.optJSONArray("collections")).mapNotNull { json ->
            val id = long(json, "id")
            val name = json.optString("name")
            if (id == null || name.isBlank()) null
            else NoteCollection(id, name, long(json, "createdAt") ?: 0L)
        }
        val tasks = objects(root.optJSONArray("tasks")).mapNotNull { json ->
            val title = json.optString("title")
            val createdAt = long(json, "createdAt")
            if (title.isBlank() || createdAt == null) {
                skipped++
                null
            } else {
                Task(
                    id = 0L,
                    title = title,
                    createdAt = createdAt,
                    dueDate = long(json, "dueDate"),
                    completedAt = long(json, "completedAt"),
                    remindAt = long(json, "remindAt"),
                    collectionId = long(json, "collectionId")
                )
            }
        }
        return BackupData(notes, collections, tasks, skipped)
    }

    /**
     * Writes the zip to [out]. [media] gives the plain bytes of one photo or recording, or null
     * when it cannot be read. Returns the files (kind and id) that were written.
     */
    fun write(
        out: OutputStream,
        data: BackupData,
        exportedAt: Long,
        media: (MediaKind, String) -> ByteArray?
    ): Set<Pair<MediaKind, String>> {
        val wanted = LinkedHashSet<Pair<MediaKind, String>>()
        for (entry in data.notes) {
            for (image in entry.images) wanted.add(MediaKind.IMAGE to image.id)
            for (audio in entry.audios) wanted.add(MediaKind.AUDIO to audio.id)
        }
        val written = HashSet<Pair<MediaKind, String>>()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            put(DATA, toJson(data, exportedAt).toByteArray(Charsets.UTF_8))
            for (file in wanted) {
                val bytes = media(file.first, file.second) ?: continue
                put(file.first.folder + file.second, bytes)
                written.add(file)
            }
            put(END, ByteArray(0))
        }
        return written
    }

    /**
     * Reads a zip made by [write]. [start] gets the data first and answers which files it wants;
     * [media] gets those one by one. Returns false when the file is not a complete backup.
     */
    fun read(
        input: InputStream,
        start: (BackupData) -> Set<Pair<MediaKind, String>>,
        media: (MediaKind, String, ByteArray) -> Unit
    ): Boolean {
        ZipInputStream(input).use { zip ->
            val first = zip.nextEntry ?: return false
            if (first.name != DATA) return false
            val json = readLimited(zip, MAX_DATA_BYTES) ?: return false
            val data = fromJson(String(json, Charsets.UTF_8)) ?: return false
            val wanted = start(data)
            while (true) {
                val entry = zip.nextEntry ?: return false
                if (entry.name == END) return true
                // Only names that the data asked for are used, so a name can never leave the folder
                val file = wanted.firstOrNull { it.first.folder + it.second == entry.name } ?: continue
                val bytes = readLimited(zip, file.first.maxBytes) ?: continue
                media(file.first, file.second, bytes)
            }
        }
    }

    private fun readLimited(stream: InputStream, max: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > max) return null
            out.write(buffer, 0, read)
        }
    }
}
