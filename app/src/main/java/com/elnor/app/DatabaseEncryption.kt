package com.elnor.app

import android.content.Context
import android.util.Log
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.io.RandomAccessFile

/**
 * Plain helpers (no Android classes), so they can be tested on a computer.
 */
internal object DbFormat {
    /** The first 16 bytes of every ordinary (not encrypted) SQLite file. An encrypted file looks random. */
    private val PLAIN_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun isPlainSqlite(header: ByteArray): Boolean =
        header.size >= PLAIN_HEADER.size && header.copyOf(PLAIN_HEADER.size).contentEquals(PLAIN_HEADER)

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    /** SQLCipher takes a passphrase written as x'<hex digits>' as a raw key, with no slow key stretching. */
    fun rawKeyPassphrase(key: ByteArray): ByteArray = "x'${hex(key)}'".toByteArray(Charsets.US_ASCII)
}

/**
 * The notes database is encrypted with SQLCipher (AES-256), with the key of [DatabaseKey]. Taking
 * the database file off the phone (a copy of the app folder, a rooted phone, a lost phone) no
 * longer shows the notes.
 *
 * [prepare] must be called before the database is opened. It decides how:
 *  - no file yet: a new key is made, Room makes an encrypted database
 *  - an encrypted file: its key is read
 *  - an old ordinary file (every version before this one): it is copied into an encrypted file, the
 *    copy is checked (the same number of rows in every table), and only then replaces the old file.
 *    The old file is overwritten with zeros and deleted. If anything goes wrong, nothing is lost: the
 *    old file stays as it was and is used as before, and the next start tries again.
 */
internal object DatabaseEncryption {
    private const val TAG = "DatabaseEncryption"

    enum class State { MISSING, PLAINTEXT, ENCRYPTED }

    /** Loads the native library of SQLCipher. Needed once, before any use of it. */
    fun loadLibrary() {
        System.loadLibrary("sqlcipher")
    }

    fun stateOf(file: File): State {
        if (!file.exists() || file.length() == 0L) return State.MISSING
        val header = ByteArray(16)
        val read = file.inputStream().use { it.read(header) }
        return if (read == 16 && DbFormat.isPlainSqlite(header)) State.PLAINTEXT else State.ENCRYPTED
    }

    /**
     * The app can be killed in [encryptInPlace] after the old file was moved aside and before the
     * encrypted copy took its place. Then there is no database, but all notes are in ".plain-old".
     * It is moved back, so it is encrypted again instead of an empty database being made.
     */
    fun restoreInterrupted(file: File) {
        val old = File(file.path + ".plain-old")
        if (stateOf(file) != State.MISSING || stateOf(old) != State.PLAINTEXT) return
        // Going on without it would make an empty database, so a failure stops here
        check(old.renameTo(file)) { "Could not restore the old database" }
    }

    /**
     * The passphrase to open the database [dbName] with, or null when the database could not be
     * encrypted (yet) and must be opened as an ordinary file.
     * Throws [DatabaseKey.KeyLostException] when the database is encrypted and its key is gone.
     */
    fun prepare(context: Context, dbName: String): ByteArray? {
        loadLibrary()
        val file = context.getDatabasePath(dbName)
        restoreInterrupted(file)
        return when (stateOf(file)) {
            State.MISSING -> DatabaseKey.passphrase(context, mayCreate = true, replaceIfLost = true)
            State.ENCRYPTED -> DatabaseKey.passphrase(context, mayCreate = false)
                ?: throw DatabaseKey.KeyLostException(null)
            State.PLAINTEXT -> {
                val passphrase = DatabaseKey.passphrase(context, mayCreate = true, replaceIfLost = true)
                    ?: return null
                if (encryptInPlace(file, String(passphrase, Charsets.US_ASCII))) passphrase else null
            }
        }
    }

    /** True when [file] is now an encrypted copy of itself. False (and [file] unchanged) when not. */
    private fun encryptInPlace(file: File, passphrase: String): Boolean {
        val encrypted = File(file.path + ".encrypting")
        val old = File(file.path + ".plain-old")
        try {
            deleteWithSideFiles(encrypted)
            deleteWithSideFiles(old)
            val tables = export(file, encrypted, passphrase)
            if (!verify(encrypted, passphrase, tables)) {
                Log.e(TAG, "The encrypted copy of the database does not match, keeping the old one")
                deleteWithSideFiles(encrypted)
                return false
            }
            // Everything of the old file is in its main file now (export reads the -wal too)
            if (!file.renameTo(old)) {
                deleteWithSideFiles(encrypted)
                return false
            }
            if (!encrypted.renameTo(file)) {
                old.renameTo(file) // put the old one back
                deleteWithSideFiles(encrypted)
                return false
            }
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
            File(file.path + "-journal").delete()
            wipeAndDelete(old)
            File(old.path + "-wal").let { wipeAndDelete(it) }
            File(old.path + "-shm").delete()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Encrypting the database failed, keeping the old one", e)
            runCatching { deleteWithSideFiles(encrypted) }
            return false
        }
    }

    /** Copies [plain] into the new encrypted file [target]. Returns the number of rows of every table of [plain]. */
    private fun export(plain: File, target: File, passphrase: String): Map<String, Long> {
        val db = SQLiteDatabase.openOrCreateDatabase(plain, "", null, null, null)
        try {
            // Everything that is still in the -wal file goes into the main file first
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", arrayOf<String>()).use { it.moveToFirst() }
            val counts = rowCounts(db)
            val version = db.rawQuery("PRAGMA user_version", arrayOf<String>()).use {
                it.moveToFirst()
                it.getInt(0)
            }
            db.execSQL("ATTACH DATABASE ? AS encrypted KEY ?", arrayOf<Any?>(target.path, passphrase))
            db.rawQuery("SELECT sqlcipher_export('encrypted')", arrayOf<String>()).use { it.moveToFirst() }
            // The counters of the AUTOINCREMENT ids, so the id of a deleted note is never used again
            runCatching {
                db.execSQL("DELETE FROM encrypted.sqlite_sequence")
                db.execSQL("INSERT INTO encrypted.sqlite_sequence SELECT name, seq FROM main.sqlite_sequence")
            }
            // Room keeps the version of the database here
            db.execSQL("PRAGMA encrypted.user_version = $version")
            db.execSQL("DETACH DATABASE encrypted")
            return counts
        } finally {
            db.close()
        }
    }

    /** Opens [encrypted] with the key and compares it with the numbers of rows of the old database. */
    private fun verify(encrypted: File, passphrase: String, expected: Map<String, Long>): Boolean {
        val db = SQLiteDatabase.openOrCreateDatabase(encrypted, passphrase, null, null, null)
        try {
            val ok = db.rawQuery("PRAGMA integrity_check", arrayOf<String>()).use {
                it.moveToFirst() && it.getString(0) == "ok"
            }
            return ok && rowCounts(db) == expected
        } finally {
            db.close()
        }
    }

    private fun rowCounts(db: SQLiteDatabase): Map<String, Long> {
        val names = ArrayList<String>()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'",
            arrayOf<String>()
        ).use {
            while (it.moveToNext()) names.add(it.getString(0))
        }
        val counts = LinkedHashMap<String, Long>()
        for (name in names) {
            counts[name] = db.rawQuery("SELECT COUNT(*) FROM \"$name\"", arrayOf<String>()).use {
                it.moveToFirst()
                it.getLong(0)
            }
        }
        return counts
    }

    private fun deleteWithSideFiles(file: File) {
        file.delete()
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
        File(file.path + "-journal").delete()
    }

    /** Overwrites the file with zeros before deleting it (best effort: flash memory may still keep old blocks). */
    private fun wipeAndDelete(file: File) {
        if (!file.exists()) return
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                val zeros = ByteArray(64 * 1024)
                var left = raf.length()
                raf.seek(0)
                while (left > 0) {
                    val n = minOf(left, zeros.size.toLong()).toInt()
                    raf.write(zeros, 0, n)
                    left -= n
                }
                raf.fd.sync()
            }
        }
        file.delete()
    }
}
