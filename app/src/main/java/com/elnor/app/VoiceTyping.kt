package com.elnor.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Voice typing: the user speaks and the words are typed into the note at the cursor.
 *
 * Elnor does not listen itself. It asks the phone's own voice typing screen (the one every
 * keyboard's microphone uses) for the words, and gets the text back. So Elnor needs no
 * microphone permission and no internet permission, and it never sees or keeps the sound.
 * Which service recognizes the speech (and whether the sound leaves the phone) is up to the phone:
 * offline recognition is asked for first.
 */

/**
 * The language of Settings > Voice typing. [tag] is the language tag sent to the voice service,
 * or null for "the phone's own language".
 *
 * [storageValue] is what is saved on the phone: a fixed text, not the enum name, so renaming an
 * entry later cannot break saved settings.
 */
enum class VoiceLanguage(val storageValue: String, val tag: String?) {
    PHONE("phone", null),
    BENGALI("bengali", "bn-BD"),
    ENGLISH("english", "en-US");

    /** The text in Settings and in the dialog. */
    fun label(): String = when (this) {
        PHONE -> "Phone language"
        BENGALI -> "Bengali (বাংলা)"
        ENGLISH -> "English"
    }

    companion object {
        val DEFAULT = PHONE

        /** Turns the saved value back into a choice. Nothing saved, or anything unknown, gives [DEFAULT]. */
        fun fromStorage(stored: String?): VoiceLanguage =
            entries.firstOrNull { it.storageValue == stored } ?: DEFAULT
    }
}

private const val VOICE_SETTINGS_FILE = "elnor_settings"
private const val KEY_VOICE_LANGUAGE = "voice_language"

internal fun loadVoiceLanguage(context: Context): VoiceLanguage =
    VoiceLanguage.fromStorage(
        context.applicationContext
            .getSharedPreferences(VOICE_SETTINGS_FILE, Context.MODE_PRIVATE)
            .getString(KEY_VOICE_LANGUAGE, null)
    )

internal fun saveVoiceLanguage(context: Context, value: VoiceLanguage) {
    context.applicationContext
        .getSharedPreferences(VOICE_SETTINGS_FILE, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_VOICE_LANGUAGE, value.storageValue)
        .apply()
}

/** Puts spoken words into the text of a note. No Android classes: easy to test. */
object VoiceText {

    /** A spoken word group is not separated from these by a space (they belong to the word before). */
    private const val NO_SPACE_BEFORE = ".,;:!?)]}\u0964" // \u0964 is the Bengali full stop, "।"

    /**
     * Replaces the selection ([selStart] to [selEnd], or the cursor when they are the same) of
     * [text] with the [spoken] words. A space is added on a side where the spoken words would
     * otherwise touch another word. The cursor ends right after the spoken words.
     *
     * Nothing to insert (the voice service gave an empty text) returns [text] unchanged.
     */
    fun insert(text: String, selStart: Int, selEnd: Int, spoken: String): TextEdit {
        val start = minOf(selStart, selEnd).coerceIn(0, text.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val words = spoken.trim()
        if (words.isEmpty()) return TextEdit(text, start, end)

        val before = text.substring(0, start)
        val after = text.substring(end)
        val spaceBefore = before.isNotEmpty() && !before.last().isWhitespace()
        val spaceAfter = after.isNotEmpty() &&
            !after.first().isWhitespace() &&
            after.first() !in NO_SPACE_BEFORE

        val inserted = (if (spaceBefore) " " else "") + words
        val cursor = start + inserted.length
        val result = before + inserted + (if (spaceAfter) " " else "") + after
        return TextEdit(result, cursor, cursor)
    }
}

/** What the voice typing screen is asked, and how its answer is read. */
object VoiceTyping {

    /** The question to the phone's voice typing screen, for the chosen [language]. */
    fun intent(language: VoiceLanguage): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Recognizing on the phone first: faster, and the sound stays on the phone
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            language.tag?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
        }

    /** The best guess of the voice service, or null when it heard nothing. */
    fun firstResult(data: Intent?): String? =
        data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
}

/** The mic button of the note page calls [start]. */
class VoiceTypingLauncher internal constructor(private val launch: () -> Unit) {
    fun start() = launch()
}

/**
 * Remembers the launcher of the voice typing screen. [onText] gets the spoken words (never
 * empty) when the user has spoken, on the main thread.
 *
 * [beforeStart] runs just before the screen opens (the note page leaves the preview there, so
 * the words go to the editor).
 */
@Composable
internal fun rememberVoiceTyping(
    beforeStart: () -> Unit = {},
    onText: (String) -> Unit
): VoiceTypingLauncher {
    val context = LocalContext.current
    val currentBeforeStart by rememberUpdatedState(beforeStart)
    val currentOnText by rememberUpdatedState(onText)

    fun toast(message: String) =
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Cancelled (Back, or nothing was said): nothing to do
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = VoiceTyping.firstResult(result.data)
            if (spoken != null) currentOnText(spoken) else toast("Could not hear anything")
        }
    }

    return remember(launcher) {
        VoiceTypingLauncher {
            currentBeforeStart()
            AppLock.expectExternalScreen() // the voice screen is not "leaving" Elnor
            try {
                launcher.launch(VoiceTyping.intent(loadVoiceLanguage(context)))
            } catch (_: ActivityNotFoundException) {
                toast("No voice typing found on this phone")
            } catch (_: SecurityException) {
                toast("Voice typing could not be started")
            }
        }
    }
}

/**
 * The "Voice typing" button of the note page: a microphone. Drawn here because the icon set of
 * the app (material-icons-core) has no microphone. Tinted by Icon(), same on every phone.
 */
val MicIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Mic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // The microphone head: a capsule
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            lineTo(9f, 11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            lineTo(15f, 5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            close()
        }
        // The arc around it, and the stem and base below it
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(5.5f, 11f)
            curveTo(5.5f, 14.6f, 8.4f, 17.5f, 12f, 17.5f)
            curveTo(15.6f, 17.5f, 18.5f, 14.6f, 18.5f, 11f)
            moveTo(12f, 17.5f)
            lineTo(12f, 21.5f)
            moveTo(8.5f, 21.5f)
            lineTo(15.5f, 21.5f)
        }
    }.build()
}
