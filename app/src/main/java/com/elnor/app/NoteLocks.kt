package com.elnor.app

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Locks of single notes: only the ids of the locked notes are saved. The database and the notes are
 * not changed (a backup only marks the locked ones). Unlocking asks the phone itself (see
 * [AppLockAuth]).
 *
 * The rule: what shows the text of a locked note, deletes it or archives it asks to unlock first
 * (lists hide it, see [NoteLockRules]). A note unlocked to be read stays open only until Elnor
 * leaves the screen.
 */
object NoteLocks {

    private const val FILE = "elnor_note_locks"
    private const val KEY = "locked_ids"

    /** Null until the first change. A change redraws the cards that read it. */
    private val changed = mutableStateOf<Set<String>?>(null)

    /** The notes unlocked to be read. Only in memory: a new process starts with none. */
    private val opened = mutableStateOf<Set<Long>>(emptySet())

    /** When Elnor left for a screen it opened itself (Share, Print ...), or 0. */
    private var externalLeftAt = 0L

    private val secureCount = MutableStateFlow(0)

    /** True while a locked note is on a page: no screenshots, blank Recent Apps preview. */
    val secureNeeded: Flow<Boolean> = secureCount.map { it > 0 }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun ids(context: Context): Set<String> =
        changed.value ?: prefs(context).getStringSet(KEY, null)?.toSet().orEmpty()

    fun lockedIds(context: Context): Set<Long> =
        ids(context).mapNotNullTo(HashSet()) { it.toLongOrNull() }

    fun isLocked(context: Context, noteId: Long): Boolean = noteId.toString() in ids(context)

    fun isOpen(noteId: Long): Boolean = noteId in opened.value

    @Synchronized
    private fun setLocked(context: Context, noteIds: Collection<Long>, locked: Boolean) {
        val changedIds = noteIds.map { it.toString() }.toSet()
        val next = if (locked) ids(context) + changedIds else ids(context) - changedIds
        prefs(context).edit().putStringSet(KEY, next).apply()
        changed.value = next
    }

    /** Locks the note. Needs a screen lock on the phone, or it could never be checked. */
    fun lock(context: Context, noteId: Long) {
        if (AppLockAuth.isAvailable(context)) {
            setLocked(context, listOf(noteId), true)
            opened.value = opened.value - noteId // a page that shows it now is covered at once
        } else {
            toast(context, "Set up a screen lock on your phone first")
        }
    }

    /** Locks copies of locked notes (Duplicate, Restore of a backup). */
    fun keepLocked(context: Context, noteIds: Collection<Long>) {
        if (noteIds.isNotEmpty()) setLocked(context, noteIds, true)
    }

    fun unlock(context: Context, noteId: Long) =
        authenticate(context) { setLocked(context, listOf(noteId), false) }

    /** Runs [action] at once when none of [noteIds] is locked, else after the user unlocked. */
    fun guard(context: Context, noteIds: Collection<Long>, action: () -> Unit) {
        val locked = ids(context)
        if (noteIds.none { it.toString() in locked }) action() else authenticate(context, action)
    }

    /** [guard] for one note that is going to be read. */
    fun open(context: Context, noteId: Long, action: () -> Unit) =
        guard(context, listOf(noteId)) {
            opened.value = opened.value + noteId
            action()
        }

    /**
     * Elnor left the screen. The opened notes are locked again, except when Elnor itself opened
     * the other screen ([externalScreen]): then the time away decides, as for the App lock.
     */
    fun onAppStopped(externalScreen: Boolean) {
        if (externalScreen) {
            externalLeftAt = SystemClock.elapsedRealtime()
        } else {
            opened.value = emptySet()
        }
    }

    fun onAppStarted() {
        val left = externalLeftAt
        externalLeftAt = 0L
        if (left != 0L && SystemClock.elapsedRealtime() - left > EXTERNAL_SCREEN_GRACE_MS) {
            opened.value = emptySet()
        }
    }

    fun showSecure() = secureCount.update { it + 1 }

    fun hideSecure() = secureCount.update { it - 1 }

    /** Runs [onSuccess] after the user proved who they are. */
    fun authenticate(context: Context, onSuccess: () -> Unit) {
        when (AppLockAuth.availability(context)) {
            AppLockAuth.Availability.AVAILABLE -> {
                val activity = context.findFragmentActivity() ?: return
                AppLockAuth.authenticate(activity, "Unlock note", onSuccess = onSuccess)
            }
            // The screen lock was removed from the phone: there is nothing left to ask for
            AppLockAuth.Availability.PERMANENTLY_UNAVAILABLE -> onSuccess()
            AppLockAuth.Availability.TEMPORARILY_UNAVAILABLE ->
                toast(context, "Cannot unlock right now. Try again later")
        }
    }

    private fun toast(context: Context, message: String) =
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
