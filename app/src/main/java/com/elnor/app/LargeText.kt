package com.elnor.app

import java.io.File
import java.security.MessageDigest

/**
 * Keeps a long editor text out of the saved instance state. The system limits that state to about
 * 1 MB, and going over it crashes the app. A short text is stored in the state as before; a long one
 * is written to an encrypted file in [dir] and only the file name goes into the state.
 *
 * The file is named after its content, so two pages can never overwrite each other's text.
 */
internal class LargeText(
    private val dir: File,
    private val encrypt: (ByteArray) -> ByteArray,
    private val decrypt: (ByteArray) -> ByteArray?,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    /** What to put in the saved state for [text], or null when it could not be written. */
    fun pack(text: String): String? {
        if (text.length <= MAX_IN_STATE) return TEXT + text
        return runCatching {
            val bytes = text.toByteArray(Charsets.UTF_8)
            val name = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            dir.mkdirs()
            dir.listFiles()?.forEach { if (now() - it.lastModified() > KEEP_MS) it.delete() }
            val file = File(dir, name)
            val temp = File(dir, "$name.tmp")
            temp.writeBytes(encrypt(bytes))
            check(temp.renameTo(file))
            FILE + name
        }.getOrNull()
    }

    /** The text of a [pack] result, or null when its file is gone or cannot be read. */
    fun unpack(packed: String): String? {
        val value = packed.drop(1)
        return when (packed.firstOrNull()) {
            TEXT -> value
            FILE -> runCatching { decrypt(File(dir, value).readBytes())?.toString(Charsets.UTF_8) }.getOrNull()
            else -> null
        }
    }

    companion object {
        const val MAX_IN_STATE = 50_000
        const val KEEP_MS = 7L * 24 * 60 * 60 * 1000
        private const val TEXT = 't'
        private const val FILE = 'f'
    }
}
