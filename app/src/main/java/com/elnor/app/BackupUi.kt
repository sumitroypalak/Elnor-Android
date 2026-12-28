@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** A backup file bigger than this is refused, so a wrong file cannot fill the memory. */
private const val MAX_BACKUP_BYTES = 50L * 1024L * 1024L

/**
 * What a backup or restore is doing, and what it said at the end.
 *
 * The work runs in [ApplicationScope], so it goes on when the screen is recreated (for example by
 * turning the phone). This state must outlive the screen too: if it lived in the screen, the new
 * screen would think nothing is running (the buttons would work again and a second run could
 * start), and the running work would write its result into a screen that no longer exists.
 */
internal object BackupState {
    private val _busy = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)

    /** True while a backup or a restore is running. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** The result of the last run (success or error text), or null. */
    val message: StateFlow<String?> = _message.asStateFlow()

    /**
     * Marks a run as started. Returns false, and changes nothing, when one is already running,
     * so two runs can never overlap.
     */
    fun tryStart(): Boolean {
        if (!_busy.compareAndSet(expect = false, update = true)) return false
        _message.value = null
        return true
    }

    /** Ends the run that [tryStart] began and shows [result] (null: no message, e.g. cancelled). */
    fun finish(result: String?) {
        _message.value = result
        _busy.value = false
    }

    /** A message that is not the result of a run (for example "There are no notes to back up yet."). */
    fun showMessage(text: String) {
        if (!_busy.value) _message.value = text
    }

    /** Forgets an old result when the screen is opened afresh. A run that is still going is kept. */
    fun clearOldResult() {
        if (!_busy.value) _message.value = null
    }
}

/**
 * Backup and restore: save all notes into one file that the user places (Downloads, Google Drive,
 * a memory card ...), and add the notes of such a file back.
 *
 * The file is chosen with the system file picker, so Elnor needs no storage permission.
 * The work runs in [ApplicationScope], like saving a note, so leaving this screen cannot stop a
 * file half-way written.
 */
@Composable
fun BackupScreen(
    repository: NoteRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val bgColor = MaterialTheme.colorScheme.background
    val uiScope = rememberCoroutineScope()
    // An old result is forgotten only when the screen is opened afresh. The initializer of
    // rememberSaveable runs once per opening (not again after rotation), and it comes before the
    // collectors below, so an old result is never drawn for a moment.
    rememberSaveable { BackupState.clearOldResult(); true }
    // The state lives in BackupState, not here: see the comment there (it survives rotation)
    val busy by BackupState.busy.collectAsState()
    val message by BackupState.message.collectAsState()

    // The vibration for the result. The work runs off the main thread, so it only leaves the kind
    // here and the screen performs it. Not saved, so turning the phone does not vibrate again.
    val haptic = rememberHaptic()
    var resultHaptic by remember { mutableStateOf<HapticKind?>(null) }
    LaunchedEffect(resultHaptic) {
        val kind = resultHaptic ?: return@LaunchedEffect
        haptic(kind)
        resultHaptic = null
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // the user cancelled
        if (!BackupState.tryStart()) return@rememberLauncherForActivityResult // one is running
        ApplicationScope.scope.launch {
            var result: String? = null
            try {
                result = try {
                    val saved = withContext(Dispatchers.IO) {
                        FullBackupStore.export(context, FullBackupStore.collect(context), uri)
                    }
                    resultHaptic = HapticKind.CONFIRM
                    saved
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    resultHaptic = HapticKind.REJECT
                    "The backup could not be saved. Please try another place."
                }
            } finally {
                BackupState.finish(result)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!BackupState.tryStart()) return@rememberLauncherForActivityResult // one is running
        ApplicationScope.scope.launch {
            var result: String? = null
            try {
                result = try {
                    if (withContext(Dispatchers.IO) { isZip(context, uri) }) {
                        val (ok, text) = withContext(Dispatchers.IO) { FullBackupStore.restore(context, uri) }
                        resultHaptic = if (ok) HapticKind.CONFIRM else HapticKind.REJECT
                        text
                    } else {
                        // A .json file from an older version: only notes
                        val text = withContext(Dispatchers.IO) { readBackup(context, uri) }
                        when (val parsed = BackupFormat.fromJson(text)) {
                            is BackupParseResult.Failure -> {
                                resultHaptic = HapticKind.REJECT
                                parsed.reason.message
                            }
                            is BackupParseResult.Success -> {
                                val idsBefore = repository.exportAll().mapTo(HashSet()) { it.id }
                                val summary = repository.importNotes(parsed.notes)
                                if (parsed.locked.isNotEmpty()) {
                                    NoteLocks.keepLocked(
                                        context,
                                        BackupFormat.idsToLock(repository.exportAll(), idsBefore, parsed.locked)
                                    )
                                }
                                resultHaptic = HapticKind.CONFIRM
                                BackupFormat.importMessage(summary, parsed.skipped)
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    resultHaptic = HapticKind.REJECT
                    "The file could not be read."
                }
            } finally {
                BackupState.finish(result)
            }
        }
    }

    val textImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (!BackupState.tryStart()) return@rememberLauncherForActivityResult // one is running
        ApplicationScope.scope.launch {
            var result: String? = null
            try {
                result = try {
                    val read = withContext(Dispatchers.IO) { readTextFiles(context, uris) }
                    val summary = repository.importNotes(read.notes)
                    resultHaptic = if (read.notes.isEmpty()) HapticKind.REJECT else HapticKind.CONFIRM
                    NoteImport.message(summary, read.skipped)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    resultHaptic = HapticKind.REJECT
                    "The files could not be imported."
                }
            } finally {
                BackupState.finish(result)
            }
        }
    }

    val topBarScroll = rememberLargeTopBarScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        containerColor = bgColor,
        topBar = {
            ElnorLargeTopBar(
                title = "Backup & restore",
                bgColor = bgColor,
                scrollBehavior = topBarScroll,
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .centeredMaxWidth(ReadingMaxWidth)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }

            ActionCard(
                title = "Back up everything",
                description = "Saves notes (also in the Trash), tasks, collections, photos and " +
                    "voice notes into one .zip file. " +
                    "You choose where it goes, for example Downloads or Google Drive.",
                buttonLabel = "Save backup file",
                enabled = !busy,
                onClick = {
                    uiScope.launch {
                        // No empty backup files: there would be nothing to restore from them
                        val data = withContext(Dispatchers.IO) { FullBackupStore.collect(context) }
                        if (data.notes.isEmpty() && data.tasks.isEmpty() && data.collections.isEmpty()) {
                            BackupState.showMessage("There is nothing to back up yet.")
                        } else {
                            // The file holds the text of locked notes too, so it asks to unlock
                            NoteLocks.guard(context, data.notes.map { it.note.id }) {
                                AppLock.expectExternalScreen() // the picker is not "leaving" Elnor
                                exportLauncher.launch(FullBackup.fileName(System.currentTimeMillis()))
                            }
                        }
                    }
                }
            )

            Spacer(Modifier.height(16.dp))

            ActionCard(
                title = "Restore from a backup",
                description = "Adds what is in a backup file. Notes you already have are never " +
                    "changed or replaced, and a note that is already here is not added twice.",
                buttonLabel = "Choose backup file",
                enabled = !busy,
                onClick = {
                    AppLock.expectExternalScreen() // the picker is not "leaving" Elnor
                    importLauncher.launch(arrayOf("*/*"))
                }
            )

            Spacer(Modifier.height(16.dp))

            ActionCard(
                title = "Import text files",
                description = "Makes a note from each .txt or .md file you choose. " +
                    "Notes you already have are never changed.",
                buttonLabel = "Choose text files",
                enabled = !busy,
                onClick = {
                    AppLock.expectExternalScreen() // the picker is not "leaving" Elnor
                    // Many phones do not know the type of .md files, so octet-stream is allowed too
                    textImportLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                }
            )

            val result = message
            if (result != null) {
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Text(
                        result,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "The backup file is not encrypted and the App lock does not protect it. " +
                    "Keep it in a place only you can open.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    description: String,
    buttonLabel: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(14.dp))
            MorphTonalButton(onClick = onClick, enabled = enabled) {
                Text(buttonLabel)
            }
        }
    }
}

/** True when the file at [uri] starts like a zip file (the full backup). */
private fun isZip(context: Context, uri: Uri): Boolean {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Cannot open the file for reading")
    return input.use { it.read() == 'P'.code && it.read() == 'K'.code }
}

/** Reads the whole file at [uri] as UTF-8 text. Throws if it cannot be opened or is too big. */
private fun readBackup(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Cannot open the file for reading")
    return input.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_BACKUP_BYTES) throw IOException("The file is too big")
            out.write(buffer, 0, read)
        }
        String(out.toByteArray(), Charsets.UTF_8)
    }
}
