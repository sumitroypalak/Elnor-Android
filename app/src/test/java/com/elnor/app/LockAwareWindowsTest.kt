package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A dialog or menu that does not watch the app lock would be drawn above the lock screen. */
class LockAwareWindowsTest {

    @Test
    fun windowsAreOnlyOpenedThroughTheLockAwareVersions() {
        val sources = File("src/main/java/com/elnor/app").walk()
            .filter { it.extension == "kt" && it.name != "LockAwareWindows.kt" }
            .toList()
        assertTrue(sources.isNotEmpty())
        // Calls, not imports: a wildcard import would hide a raw use. "LockAwareDialog(" and
        // "something.Dialog(" do not match, because a letter or a dot comes before the name.
        val raw = Regex(
            """(?<![A-Za-z.])(AlertDialog|BasicAlertDialog|DatePickerDialog|Dialog|DropdownMenu|ExposedDropdownMenu|ModalBottomSheet|Popup)\("""
        )
        val offenders = sources.filter { raw.containsMatchIn(it.readText()) }
        assertEquals(emptyList<String>(), offenders.map { it.name })
    }
}
