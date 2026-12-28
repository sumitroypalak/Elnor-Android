package com.elnor.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** What came out of the chosen files: the notes to add, and how many files could not be used. */
data class TextImport(val notes: List<Note>, val skipped: Int)

/**
 * Makes notes from .txt and .md files, the other direction of [NoteExport]. The rules are here
 * without Android classes, so they are tested with plain unit tests. Reading the files is at the
 * end of this file.
 */
object NoteImport {

    /** A very long note can no longer be read from the database (Android's limit for one row). */
    const val MAX_FILE_BYTES = 500 * 1024

    /** .txt and .md (also .markdown), or null for any other file. */
    private fun formatOf(fileName: String): NoteExportFormat? =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "txt" -> NoteExportFormat.TXT
            "md", "markdown" -> NoteExportFormat.MD
            else -> null
        }

    /**
     * The note of one file, or null when the file cannot be used: another kind of file, too big,
     * not UTF-8 text, or empty.
     *
     * The title is, in this order:
     *  - .md: a "# Title" first line;
     *  - .txt: a first line with an empty line after it that the file is named after;
     *  - nothing, when the file is named after the first line of the text (a note saved by
     *    Elnor without a title);
     *  - otherwise the file name.
     */
    fun note(fileName: String, bytes: ByteArray, updatedAt: Long): Note? {
        val format = formatOf(fileName) ?: return null
        if (bytes.size > MAX_FILE_BYTES) return null
        val content = decode(bytes) ?: return null
        if (content.isEmpty()) return null

        val name = fileName.substringBeforeLast('.').trim()
        val lines = content.split('\n')
        val first = lines.first().trim()
        val rest = lines.drop(1).joinToString("\n").trim()

        fun namedAfter(title: String, body: String) =
            NoteExport.fileName(title, body, format).substringBeforeLast('.') == name

        val (title, body) = when {
            format == NoteExportFormat.MD && first.startsWith("# ") ->
                first.removePrefix("# ").trim() to rest
            format == NoteExportFormat.TXT && lines.size > 2 && lines[1].isBlank() &&
                namedAfter(first, "") -> first to rest
            namedAfter("", content) -> "" to content
            else -> name to content
        }
        return Note(id = 0L, title = title, body = body, updatedAt = updatedAt)
    }

    /** UTF-8 text with plain line breaks and no spaces around it, or null if it is not text. */
    private fun decode(bytes: ByteArray): String? {
        val text = try {
            // A new decoder reports bad bytes instead of replacing them
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            return null
        }
        if (text.indexOf('\u0000') >= 0) return null
        return text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()
    }

    fun message(summary: ImportSummary, skipped: Int): String {
        fun notes(count: Int) = if (count == 1) "1 note" else "$count notes"
        val parts = ArrayList<String>()
        parts.add(if (summary.added == 0) "No new notes were added." else "Added ${notes(summary.added)}.")
        if (summary.alreadyPresent > 0) parts.add("${notes(summary.alreadyPresent)} already in Elnor, left unchanged.")
        if (skipped > 0) {
            val files = if (skipped == 1) "1 file" else "$skipped files"
            parts.add("$files skipped (only UTF-8 .txt and .md files up to 500 KB, not empty).")
        }
        return parts.joinToString(" ")
    }
}

/** Reads the chosen files. A file that fails is counted as skipped and the others go on. */
fun readTextFiles(context: Context, uris: List<Uri>): TextImport {
    val notes = ArrayList<Note>()
    var skipped = 0
    for (uri in uris) {
        val note = runCatching { readTextFile(context, uri) }.getOrNull()
        if (note == null) skipped++ else notes.add(note)
    }
    return TextImport(notes, skipped)
}

private fun readTextFile(context: Context, uri: Uri): Note? {
    var name: String? = null
    var modified: Long? = null
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameColumn >= 0) name = cursor.getString(nameColumn)
            val timeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (timeColumn >= 0 && !cursor.isNull(timeColumn)) modified = cursor.getLong(timeColumn)
        }
    }
    val fileName = name ?: return null
    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        // Stops soon after the limit, so a huge file is never read into memory
        while (out.size() <= NoteImport.MAX_FILE_BYTES) {
            val read = stream.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    } ?: return null
    // The time of the file, so choosing the same file again does not make a copy
    return NoteImport.note(fileName, bytes, modified?.takeIf { it > 0 } ?: System.currentTimeMillis())
}
