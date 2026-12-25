package com.elnor.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The key of the notes database (see [DatabaseEncryption]): 32 random bytes, made once on the first
 * start. It is never stored as it is. It is encrypted (AES-GCM) with a second key that lives in the
 * Android Keystore, where it cannot be read out of the phone (on most phones it is in secure
 * hardware), and only the encrypted form is kept in the private settings of the app.
 *
 * So a copy of the database file (or of the whole app folder) is useless without this phone.
 */
internal object DatabaseKey {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val WRAP_ALIAS = "elnor_database_key_wrap"
    private const val PREFS_FILE = "elnor_db_key"
    private const val PREF_WRAPPED = "wrapped"
    private const val KEY_BYTES = 32
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    /** The key exists but cannot be decrypted any more (the Keystore key is gone). The data cannot be read. */
    class KeyLostException(cause: Throwable?) :
        IllegalStateException("The key of the notes database cannot be read from the Android Keystore", cause)

    /**
     * The key as a SQLCipher passphrase (a raw key, see [DbFormat.rawKeyPassphrase]).
     *  - [mayCreate]: make a new key when there is none yet
     *  - [replaceIfLost]: when there is a key that cannot be decrypted, throw it away and make a new one.
     *    Only right when no encrypted data depends on it. Otherwise [KeyLostException] is thrown.
     * Returns null when there is no key and [mayCreate] is false.
     */
    fun passphrase(context: Context, mayCreate: Boolean, replaceIfLost: Boolean = false): ByteArray? =
        rawKey(context, mayCreate, replaceIfLost)?.let { DbFormat.rawKeyPassphrase(it) }

    /**
     * The 32 key bytes themselves. Other keys of the app (for example the one of the note photos,
     * see [ImageCrypto]) are derived from them, so there is only one secret to protect.
     */
    @Synchronized
    fun rawKey(context: Context, mayCreate: Boolean, replaceIfLost: Boolean = false): ByteArray? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val stored = prefs.getString(PREF_WRAPPED, null)
        var key: ByteArray? = null
        if (stored != null) {
            try {
                key = unwrap(stored)
            } catch (e: Exception) {
                if (!replaceIfLost) throw KeyLostException(e)
            }
        }
        if (key == null) {
            if (!mayCreate) return null
            val fresh = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
            // commit(), not apply(): the key must be on disk before a database is encrypted with it
            check(prefs.edit().putString(PREF_WRAPPED, wrap(fresh)).commit()) {
                "The key of the notes database could not be saved"
            }
            key = fresh
        }
        return key
    }

    private fun wrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(WRAP_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                WRAP_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    /** Also used by [SealedPrefs] for small private texts, so all of them share the one Keystore key. */
    internal fun wrap(plain: ByteArray): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        val bytes = cipher.iv + cipher.doFinal(plain)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    internal fun unwrap(stored: String): ByteArray {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(GCM_TAG_BITS, bytes, 0, GCM_IV_BYTES))
        return cipher.doFinal(bytes, GCM_IV_BYTES, bytes.size - GCM_IV_BYTES)
    }
}
