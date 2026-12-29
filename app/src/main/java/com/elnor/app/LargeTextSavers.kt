package com.elnor.app

import android.content.Context
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.io.File

private fun largeText(context: Context): LargeText {
    // Read only when a long text is really written or read
    val key by lazy {
        ImageCrypto.deriveKey(
            DatabaseKey.rawKey(context.applicationContext, mayCreate = false) ?: error("No database key")
        )
    }
    return LargeText(
        dir = File(context.noBackupFilesDir, "editor-state"),
        encrypt = { ImageCrypto.encrypt(key, it) },
        decrypt = { ImageCrypto.decrypt(key, it) }
    )
}

/** For the title field. A value that cannot be restored falls back to the saved note. */
internal fun titleSaver(context: Context): Saver<String, String> {
    val store = largeText(context)
    return Saver(save = { store.pack(it) }, restore = { store.unpack(it) })
}

/** Like TextFieldValue.Saver (text and cursor), but safe for a long note. */
internal fun bodySaver(context: Context): Saver<TextFieldValue, Any> {
    val store = largeText(context)
    return listSaver<TextFieldValue, Any>(
        save = { value ->
            store.pack(value.text)?.let { listOf(it, value.selection.start, value.selection.end) }
                ?: emptyList()
        },
        restore = { saved ->
            store.unpack(saved[0] as String)?.let { text ->
                TextFieldValue(text, TextRange(saved[1] as Int, saved[2] as Int))
            }
        }
    )
}
