package com.elnor.app

import android.content.SharedPreferences

/**
 * Small private texts kept in the app's settings (the recent searches, the ids of the locked
 * notes) are encrypted with the same Android Keystore key that protects the database key (see
 * [DatabaseKey]), so a copy of the app folder shows none of them. Both keys are lost together:
 * when the Keystore key is gone, the database cannot be read either.
 *
 * [seal] and [open] return null instead of throwing: callers decide what a text that cannot be
 * encrypted or read means for them.
 */
internal object SealedPrefs {

    /** [text] encrypted (AES-GCM) and written as Base64, or null when the Keystore fails. */
    fun seal(text: String): String? =
        try {
            DatabaseKey.wrap(text.toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }

    /** What [seal] made readable again, or null when it is damaged or the Keystore key is gone. */
    fun open(sealed: String): String? =
        try {
            String(DatabaseKey.unwrap(sealed), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
}

/**
 * Where the ids of the locked notes are saved: one sealed text, "12,40,7". Older versions kept
 * them as a plain string set; that is read once, sealed, and the plain copy is removed.
 */
internal object LockedIdsStore {
    private const val KEY_PLAIN = "locked_ids"
    private const val KEY_SEALED = "locked_ids_sealed"

    fun encode(ids: Set<String>): String = ids.sorted().joinToString(",")

    /** The ids in [text]. Anything that is not a number is ignored. */
    fun decode(text: String?): Set<String> =
        text?.split(',')
            ?.map { it.trim() }
            ?.filterTo(HashSet()) { it.toLongOrNull() != null }
            .orEmpty()

    /**
     * The saved ids, or null when a sealed list exists but cannot be read (the Keystore failed or the
     * data is damaged). Null is not "no locks": the caller must not save over it.
     */
    fun load(prefs: SharedPreferences): Set<String>? {
        val sealed = prefs.getString(KEY_SEALED, null)
        if (sealed != null) return SealedPrefs.open(sealed)?.let { decode(it) }
        val plain = prefs.getStringSet(KEY_PLAIN, null)?.toSet() ?: return emptySet()
        save(prefs, plain)
        return plain
    }

    fun save(prefs: SharedPreferences, ids: Set<String>) {
        val sealed = SealedPrefs.seal(encode(ids))
        val edit = prefs.edit()
        if (sealed != null) {
            edit.putString(KEY_SEALED, sealed).remove(KEY_PLAIN)
        } else {
            // Cannot encrypt right now: the locks must keep working, so the plain copy stays
            edit.remove(KEY_SEALED).putStringSet(KEY_PLAIN, ids)
        }
        edit.apply()
    }
}
