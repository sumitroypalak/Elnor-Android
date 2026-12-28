package com.elnor.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissedRemindersTest {

    @Test
    fun aPassedReminderThatWasNotShownIsMissed() {
        assertTrue(MissedReminders.isMissed(remindAt = 20L, now = 30L, since = 10L, shown = false))
    }

    @Test
    fun shownOldOrFutureRemindersAreNotMissed() {
        assertFalse(MissedReminders.isMissed(remindAt = 20L, now = 30L, since = 10L, shown = true))
        assertFalse(MissedReminders.isMissed(remindAt = 5L, now = 30L, since = 10L, shown = false))
        assertFalse(MissedReminders.isMissed(remindAt = 40L, now = 30L, since = 10L, shown = false))
    }
}
