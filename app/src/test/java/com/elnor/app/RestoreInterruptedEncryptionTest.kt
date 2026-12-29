package com.elnor.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RestoreInterruptedEncryptionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val plain = "SQLite format 3\u0000 the old notes".toByteArray(Charsets.US_ASCII)
    private val other = ByteArray(64) { 7 }

    private val file: File get() = File(folder.root, "notes.db")
    private val old: File get() = File(folder.root, "notes.db.plain-old")

    @Test
    fun theOldFileComesBackWhenThereIsNoDatabase() {
        old.writeBytes(plain)
        DatabaseEncryption.restoreInterrupted(file)
        assertArrayEquals(plain, file.readBytes())
        assertFalse(old.exists())
    }

    @Test
    fun anExistingDatabaseIsNeverReplaced() {
        file.writeBytes(other)
        old.writeBytes(plain)
        DatabaseEncryption.restoreInterrupted(file)
        assertArrayEquals(other, file.readBytes())
        assertArrayEquals(plain, old.readBytes())
    }

    @Test
    fun aFileThatIsNotADatabaseIsNotRestored() {
        old.writeBytes(other)
        DatabaseEncryption.restoreInterrupted(file)
        assertFalse(file.exists())
    }
}
