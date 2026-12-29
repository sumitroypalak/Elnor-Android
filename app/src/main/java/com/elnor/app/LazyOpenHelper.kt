package com.elnor.app

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper

/**
 * Puts off [makeFactory] until the database is first used. Room builds the database on the main
 * thread but opens it on a background thread, so the slow work of [DatabaseEncryption.prepare]
 * (the Android Keystore, and once the encryption of an old database) no longer blocks the screen.
 */
internal class LazyOpenHelperFactory(
    private val makeFactory: () -> SupportSQLiteOpenHelper.Factory
) : SupportSQLiteOpenHelper.Factory {

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        object : SupportSQLiteOpenHelper {
            private var writeAheadLogging: Boolean? = null
            private var opened: SupportSQLiteOpenHelper? = null

            @Synchronized
            private fun helper(): SupportSQLiteOpenHelper =
                opened ?: makeFactory().create(configuration).also { helper ->
                    writeAheadLogging?.let { helper.setWriteAheadLoggingEnabled(it) }
                    opened = helper
                }

            override val databaseName: String?
                get() = configuration.name

            @Synchronized
            override fun setWriteAheadLoggingEnabled(enabled: Boolean) {
                writeAheadLogging = enabled
                opened?.setWriteAheadLoggingEnabled(enabled)
            }

            override val writableDatabase: SupportSQLiteDatabase
                get() = helper().writableDatabase

            override val readableDatabase: SupportSQLiteDatabase
                get() = helper().readableDatabase

            @Synchronized
            override fun close() {
                opened?.close()
            }
        }
}
