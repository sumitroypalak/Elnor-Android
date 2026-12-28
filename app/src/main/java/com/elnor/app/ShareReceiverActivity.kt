package com.elnor.app

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Receives text and pictures from other apps and saves them as a new note, without showing any screen:
 *  - "Share" > Elnor (Intent.ACTION_SEND with text/plain). A subject, if there is one, is the title.
 *  - Select text > "Save to Elnor" in the text selection menu (Intent.ACTION_PROCESS_TEXT).
 *  - "Share" > Elnor with one or more pictures (image/*): they become the photos of one note.
 *
 * The note is only written, never shown, so it works while the App lock is on: nothing of the
 * existing notes is revealed. The save runs in [ApplicationScope], so it finishes even though this
 * activity closes at once. With pictures the activity stays (invisible) until they are read.
 */
class ShareReceiverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity (the system restored it) must not save the same text a second time
        if (savedInstanceState != null) {
            finish()
            return
        }

        val incoming = when (intent?.action) {
            Intent.ACTION_SEND -> buildIncomingNote(
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
                text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            )
            Intent.ACTION_PROCESS_TEXT -> buildIncomingNote(
                subject = null,
                text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            )
            else -> null
        }

        val appContext = applicationContext
        val images = sharedImages(intent)
        if (images.isNotEmpty()) {
            saveImages(incoming, images)
            return // finishes when the photos are read: the right to read them ends with this activity
        }
        if (incoming == null) {
            Toast.makeText(appContext, "Nothing to save", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val repository = RoomNoteRepository.get(appContext)
        val note = Note(
            id = 0L, // ignored by insert: the database gives the id
            title = incoming.title,
            body = incoming.body,
            updatedAt = System.currentTimeMillis()
        )
        ApplicationScope.scope.launch {
            val saved = try {
                repository.insert(note)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    appContext,
                    if (saved) "Saved to Elnor" else "Could not save the note",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        finish()
    }

    /** The shared pictures, only content:// addresses: a file path could point anywhere. */
    private fun sharedImages(intent: Intent?): List<Uri> {
        if (intent == null || intent.type?.startsWith("image/") != true) return emptyList()
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            )
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        return uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
    }

    /** A new note with the shared pictures (and the text that came with them, if any). */
    private fun saveImages(incoming: IncomingNote?, images: List<Uri>) {
        val appContext = applicationContext
        val repository = RoomNoteRepository.get(appContext)
        ApplicationScope.scope.launch {
            var added = 0
            try {
                val noteId = repository.insert(
                    Note(
                        id = 0L,
                        title = incoming?.title.orEmpty(),
                        body = incoming?.body.orEmpty(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                for (uri in images.take(NoteImages.MAX_PER_NOTE)) {
                    // One picture that cannot be read does not stop the others
                    val result = runCatching { NoteImages.add(appContext, noteId, uri) }.getOrNull()
                    if (result is AddPhotoResult.Added) added++
                }
                // No empty note when there was nothing but unreadable pictures
                if (added == 0 && incoming == null) repository.deletePermanently(noteId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                added = 0
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, sharedImagesMessage(added, images.size), Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }
}
