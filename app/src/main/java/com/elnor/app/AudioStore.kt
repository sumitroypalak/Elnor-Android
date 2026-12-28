package com.elnor.app

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * The sound files of the voice notes. Every file is encrypted ([AudioCrypto]), so the phone's
 * storage holds no readable recording, like the notes database. They live in the app's private
 * folder "note_audio", one file per voice note, named with a random id.
 *
 * The microphone writes a plain file first (the recorder of Android can only write a file it can
 * go back in). That file is in the private cache folder of Elnor, which no other app can open; it
 * is encrypted and deleted the moment the recording ends ([import]). A file left behind by a crash
 * is deleted when the app starts ([cleanUp]).
 *
 * The functions here read and write files, so call them from a background thread.
 */
internal object AudioStore {
    private const val DIR = "note_audio"
    private const val TEMP_DIR = "voice_recording"

    /** A voice note file or a leftover recording that no note uses is only deleted after this long. */
    const val GRACE_MS = 30L * 60L * 1000L

    @Volatile
    private var audioKey: ByteArray? = null

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    private fun tempDir(context: Context): File =
        File(context.applicationContext.cacheDir, TEMP_DIR).apply { mkdirs() }

    private fun fileOf(context: Context, audioId: String): File = File(dir(context), audioId)

    private fun key(context: Context): ByteArray {
        audioKey?.let { return it }
        val raw = DatabaseKey.rawKey(context.applicationContext, mayCreate = true)
            ?: error("No database key")
        return AudioCrypto.deriveKey(raw).also { audioKey = it }
    }

    /** A new, empty file for the recorder to write the plain recording to. */
    fun newRecordingFile(context: Context): File =
        File(tempDir(context), "rec_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.m4a")

    /**
     * Encrypts the recording [plain] into the store and returns its new audio id, or null when it
     * could not be read or saved (empty, too big, storage full). The plain file is deleted in
     * every case.
     */
    fun import(context: Context, plain: File): String? {
        return try {
            if (!plain.isFile || plain.length() <= 0L || plain.length() > VoiceClip.MAX_FILE_BYTES) return null
            val sealed = AudioCrypto.encrypt(key(context), plain.readBytes())
            val id = UUID.randomUUID().toString().replace("-", "")
            val target = fileOf(context, id)
            val temp = File(target.parentFile, "$id.tmp")
            temp.writeBytes(sealed)
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            id
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            plain.delete()
        }
    }

    /** The recording as sound bytes (an .m4a file's content), or null when it cannot be read. */
    fun load(context: Context, audioId: String): ByteArray? {
        if (!ImageSizing.isImageId(audioId)) return null
        return try {
            val file = fileOf(context, audioId)
            if (!file.isFile) return null
            AudioCrypto.decrypt(key(context), file.readBytes())
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** Saves a recording of a backup again, under its old id and encrypted with the key of this phone. */
    fun restore(context: Context, audioId: String, plain: ByteArray): Boolean {
        if (!ImageSizing.isImageId(audioId)) return false
        return try {
            val target = fileOf(context, audioId)
            val temp = File(target.parentFile, "$audioId.tmp")
            temp.writeBytes(AudioCrypto.encrypt(key(context), plain))
            temp.renameTo(target).also { if (!it) temp.delete() }
        } catch (_: Exception) {
            false
        } catch (_: OutOfMemoryError) {
            false
        }
    }

    fun deleteFile(context: Context, audioId: String) {
        if (!ImageSizing.isImageId(audioId)) return
        fileOf(context, audioId).delete()
    }

    /**
     * Removes what no note uses any more: the rows of notes that were deleted for good, then the
     * files without a row (both only when older than [GRACE_MS]), and the plain recordings left in
     * the cache folder that are at least [tempGraceMs] old (0 at the start of the app: no
     * recording can be running then). Failures are ignored: it is only housekeeping.
     */
    suspend fun cleanUp(
        context: Context,
        now: Long = System.currentTimeMillis(),
        tempGraceMs: Long = GRACE_MS
    ) {
        try {
            val dao = ElnorDatabase.get(context.applicationContext).noteAudioDao()
            dao.deleteOrphanRows(now - GRACE_MS)
            val referenced = dao.referencedAudioIds().toSet()
            val files = dir(context).listFiles().orEmpty()
                .filter { it.isFile }
                .map { it.name to it.lastModified() }
            for (name in ImageSizing.unusedFiles(files, referenced, now, GRACE_MS)) {
                File(dir(context), name).delete()
            }
        } catch (_: Exception) {
            // housekeeping only
        }
        try {
            for (file in tempDir(context).listFiles().orEmpty()) {
                if (file.isFile && System.currentTimeMillis() - file.lastModified() >= tempGraceMs) file.delete()
            }
        } catch (_: Exception) {
            // housekeeping only
        }
    }
}
