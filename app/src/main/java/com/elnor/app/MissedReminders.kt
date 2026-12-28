package com.elnor.app

import android.content.Context

/**
 * A reminder whose time passes while the phone is off never goes off. To show it later, Elnor
 * remembers which reminders it has shown, and since when it has been remembering: reminders that
 * are older than that are left alone, so an update does not bring back old ones.
 */
object MissedReminders {

    private const val FILE = "elnor_reminders"
    private const val KEY_SINCE = "since"
    private const val KEY_SHOWN = "shown_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The time Elnor started to remember. Set on the first call, the same from then on. */
    fun since(context: Context): Long {
        val prefs = prefs(context)
        val stored = prefs.getLong(KEY_SINCE, 0L)
        if (stored > 0L) return stored
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_SINCE, now).apply()
        return now
    }

    fun wasShown(context: Context, taskId: Long, remindAt: Long): Boolean =
        prefs(context).getLong(KEY_SHOWN + taskId, 0L) == remindAt

    fun markShown(context: Context, taskId: Long, remindAt: Long) {
        prefs(context).edit().putLong(KEY_SHOWN + taskId, remindAt).apply()
    }

    /** True when the time of a reminder passed after [since] and it was never shown. */
    fun isMissed(remindAt: Long, now: Long, since: Long, shown: Boolean): Boolean =
        !shown && remindAt > since && remindAt <= now
}
