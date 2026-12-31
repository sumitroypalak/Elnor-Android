@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.elnor.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Voice notes: recording a sound into a note, and playing it back. The sound is kept apart from the
// text (see NoteAudios) and stored encrypted (see AudioStore), so nothing here changes the text of
// the note.

// ----------------------------- Icons -----------------------------
// Drawn here: the icon set of the app (material-icons-core) has no microphone, pause or stop.

/** The "Record voice note" button: a microphone. */
val MicIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Mic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // The microphone head: a capsule
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            lineTo(9f, 11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            lineTo(15f, 5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            close()
        }
        // The arc around it, and the stem and base below it
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(5.5f, 11f)
            curveTo(5.5f, 14.6f, 8.4f, 17.5f, 12f, 17.5f)
            curveTo(15.6f, 17.5f, 18.5f, 14.6f, 18.5f, 11f)
            moveTo(12f, 17.5f)
            lineTo(12f, 21.5f)
            moveTo(8.5f, 21.5f)
            lineTo(15.5f, 21.5f)
        }
    }.build()
}

private fun solidIcon(name: String, build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply { path(fill = SolidColor(Color.Black), pathBuilder = build) }.build()

/** Play: a triangle. */
val PlayIcon: ImageVector by lazy {
    solidIcon("Play") {
        moveTo(8f, 5f)
        lineTo(19f, 12f)
        lineTo(8f, 19f)
        close()
    }
}

/** Pause: two bars. */
val PauseIcon: ImageVector by lazy {
    solidIcon("Pause") {
        moveTo(6f, 5f)
        lineTo(10f, 5f)
        lineTo(10f, 19f)
        lineTo(6f, 19f)
        close()
        moveTo(14f, 5f)
        lineTo(18f, 5f)
        lineTo(18f, 19f)
        lineTo(14f, 19f)
        close()
    }
}

/** Stop: a square. */
val StopIcon: ImageVector by lazy {
    solidIcon("Stop") {
        moveTo(6f, 6f)
        lineTo(18f, 6f)
        lineTo(18f, 18f)
        lineTo(6f, 18f)
        close()
    }
}

// ----------------------------- Data -----------------------------

/** The voice notes of the note, or null until they are read from the database (and always for a null id). */
@Composable
internal fun rememberNoteAudios(noteId: Long?): List<NoteAudioEntity>? {
    val context = LocalContext.current.applicationContext
    val flow = remember(noteId) {
        if (noteId == null) flowOf<List<NoteAudioEntity>?>(null)
        else NoteAudios.observe(context, noteId).map<List<NoteAudioEntity>, List<NoteAudioEntity>?> { it }
    }
    return flow.collectAsState(initial = null).value
}

private fun Context.findLifecycleOwner(): LifecycleOwner? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is LifecycleOwner) return current
        current = current.baseContext
    }
    return null
}

private fun voiceToast(context: Context, message: String) =
    Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()

// ----------------------------- Recording -----------------------------

/**
 * One recording at a time. [start] asks for the microphone permission when it is needed, then
 * records the sound into a plain file in the private cache folder of Elnor. [finish] ends it: the
 * file is encrypted into the store and deleted at once (see [AudioStore]), or just deleted when
 * the recording is discarded.
 *
 * Android does not let an app record from the background, so a recording also ends (and is
 * kept) when the user leaves Elnor or the page is closed, and after [VoiceClip.MAX_DURATION_MS].
 */
@Stable
internal class VoiceRecordingState(private val appContext: Context) {
    var isRecording by mutableStateOf(false)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set

    /** The note the recording goes to, and how many voice notes it has. Set by the page. */
    var noteId: Long? = null
    var audioCount: Int = 0

    /** Opens the permission question of Android. Set by [rememberVoiceRecording]. */
    var requestPermission: () -> Unit = {}

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var noteIdAtStart: Long? = null

    /** Keeps music of other apps out of the recording. */
    private val audioFocus = VoiceAudioFocus(appContext, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)

    /** The record button was pressed. */
    fun start() {
        if (isRecording) return
        if (noteId == null) {
            voiceToast(appContext, "Could not start recording")
            return
        }
        if (audioCount >= NoteAudios.MAX_PER_NOTE) {
            voiceToast(appContext, "A note can have up to ${NoteAudios.MAX_PER_NOTE} voice notes")
            return
        }
        val granted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) begin() else requestPermission()
    }

    /** The answer of the permission question. */
    fun onPermissionResult(granted: Boolean) {
        if (granted) begin()
        else voiceToast(appContext, "To record voice notes, allow the microphone for Elnor in the phone's Settings")
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(appContext) else MediaRecorder()

    private fun begin() {
        val id = noteId ?: return
        if (isRecording) return
        val out = AudioStore.newRecordingFile(appContext)
        val r = newRecorder()
        // Recorded also when the focus is refused: the recorder itself fails if the microphone is taken
        audioFocus.request()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setMaxDuration(VoiceClip.MAX_DURATION_MS)
            r.setOutputFile(out.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    finish(save = true, announce = true)
                }
            }
            r.prepare()
            r.start()
        } catch (_: Exception) {
            // The microphone is in use (a call, another recorder) or not there
            runCatching { r.release() }
            audioFocus.abandon()
            out.delete()
            voiceToast(appContext, "Could not start recording. Is the microphone in use?")
            return
        }
        recorder = r
        file = out
        noteIdAtStart = id
        startedAt = SystemClock.elapsedRealtime()
        elapsedMs = 0L
        isRecording = true
    }

    /** Updates [elapsedMs] (the dialog calls it a few times a second). */
    fun tick() {
        if (isRecording) elapsedMs = SystemClock.elapsedRealtime() - startedAt
    }

    /**
     * Ends the recording. [save] false throws it away. [announce] says it ended by itself (the user
     * left, or it got too long) and not by the button, so a message tells that it was kept.
     */
    fun finish(save: Boolean, announce: Boolean = false) {
        val r = recorder ?: return
        val out = file
        val id = noteIdAtStart
        recorder = null
        file = null
        noteIdAtStart = null
        isRecording = false
        val durationMs = SystemClock.elapsedRealtime() - startedAt

        var stopped = true
        try {
            r.stop()
        } catch (_: RuntimeException) {
            stopped = false // nothing was recorded yet
        }
        runCatching { r.release() }
        audioFocus.abandon()
        if (out == null) return

        if (!save) {
            out.delete()
            return
        }
        if (!stopped || id == null || !VoiceClip.isLongEnough(durationMs)) {
            out.delete()
            voiceToast(appContext, "Too short, not saved")
            return
        }
        val clipMs = durationMs.coerceAtMost(VoiceClip.MAX_DURATION_MS.toLong())
        // The application scope: the saving must finish even if the page is closed meanwhile
        ApplicationScope.scope.launch {
            val message = when (NoteAudios.add(appContext, id, out, clipMs)) {
                is AddAudioResult.Added -> if (announce) "Recording stopped and saved as a voice note" else null
                AddAudioResult.TooMany -> "A note can have up to ${NoteAudios.MAX_PER_NOTE} voice notes"
                AddAudioResult.Failed -> "Could not save the voice note"
            }
            if (message != null) withContext(Dispatchers.Main) { voiceToast(appContext, message) }
        }
    }
}

/** Holds the recording of the activity, so it outlives a turn of the phone. */
internal class VoiceRecordingViewModel(application: Application) : AndroidViewModel(application) {
    val state = VoiceRecordingState(application)

    override fun onCleared() {
        state.finish(save = true, announce = true)
    }
}

/**
 * The recording state of the note page. [noteId] and [audioCount] are the note the voice notes go
 * to, and how many it has. Ends (and keeps) a recording when the app goes to the background or the
 * page is closed.
 */
@Composable
internal fun rememberVoiceRecording(noteId: Long?, audioCount: Int): VoiceRecordingState {
    val context = LocalContext.current
    // Kept in a ViewModel, so a recording goes on while the phone is turned
    val activity = context.findFragmentActivity()
    val state = remember {
        activity?.let { ViewModelProvider(it)[VoiceRecordingViewModel::class.java].state }
            ?: VoiceRecordingState(context.applicationContext)
    }
    SideEffect {
        state.noteId = noteId
        state.audioCount = audioCount
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> state.onPermissionResult(granted) }
    SideEffect {
        state.requestPermission = {
            AppLock.expectExternalScreen() // the permission question is not "leaving" Elnor
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(state) {
        val owner = context.findLifecycleOwner()
        // Turning the phone rebuilds the page: that is not leaving it
        fun leave() {
            if (activity?.isChangingConfigurations != true) state.finish(save = true, announce = true)
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) leave()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            leave()
        }
    }
    return state
}

/** The window shown while recording: a red dot, the time, and the buttons to keep or throw it away. */
@Composable
internal fun VoiceRecordingDialog(state: VoiceRecordingState) {
    if (!state.isRecording) return
    LaunchedEffect(Unit) {
        while (isActive) {
            state.tick()
            delay(200)
        }
    }
    LockAwareAlertDialog(
        // Back and a tap outside do nothing: a recording is only ended with a button
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Recording voice note") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(Color(0xFFD32F2F), CircleShape))
                Spacer(Modifier.width(12.dp))
                Text(
                    "${VoiceClip.formatTime(state.elapsedMs)} / ${VoiceClip.formatTime(VoiceClip.MAX_DURATION_MS.toLong())}",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        },
        confirmButton = {
            MorphButton(onClick = { state.finish(save = true) }) {
                Icon(StopIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stop and save")
            }
        },
        dismissButton = {
            TextButton(onClick = { state.finish(save = false) }) { Text("Discard") }
        }
    )
}

// ----------------------------- Playing -----------------------------

/** A MediaPlayer source over sound that is in memory, so the decrypted sound is never written to a file. */
private class BytesDataSource(private val data: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
        VoiceClip.readAt(data, position, buffer, offset, size)

    override fun getSize(): Long = data.size.toLong()

    override fun close() {}
}

/**
 * Plays one voice note at a time. The sound is decrypted into memory and played from there.
 * [currentId] is the voice note that is loaded (playing or paused), null when none is.
 */
@Stable
internal class VoicePlayer(private val appContext: Context, private val scope: CoroutineScope) {
    var currentId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set

    private var player: MediaPlayer? = null
    private var loading: Job? = null
    private var ticker: Job? = null
    private val audioFocus =
        VoiceAudioFocus(appContext, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) { pauseIfPlaying() }

    /** The play button of a voice note: starts it, or pauses / continues it when it is the current one. */
    fun toggle(audioId: String) {
        if (currentId == audioId) {
            val p = player ?: return // still loading
            if (isPlaying) pause(p) else resume(p)
            return
        }
        play(audioId)
    }

    private fun play(audioId: String) {
        stop()
        currentId = audioId
        loading = scope.launch {
            val bytes = withContext(Dispatchers.IO) { AudioStore.load(appContext, audioId) }
            if (bytes == null || currentId != audioId) {
                if (bytes == null) fail()
                return@launch
            }
            val p = MediaPlayer()
            player = p
            try {
                p.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                p.setDataSource(BytesDataSource(bytes))
                p.setOnPreparedListener {
                    if (player === it) resume(it)
                }
                p.setOnCompletionListener { if (player === it) stop() }
                p.setOnErrorListener { mp, _, _ ->
                    if (player === mp) fail()
                    true
                }
                p.prepareAsync()
            } catch (_: Exception) {
                fail()
            }
        }
    }

    private fun pause(p: MediaPlayer) {
        runCatching { p.pause() }
        isPlaying = false
        ticker?.cancel()
        audioFocus.abandon()
    }

    private fun resume(p: MediaPlayer) {
        if (!audioFocus.request()) {
            voiceToast(appContext, "Cannot play now. Is a call in progress?")
            return
        }
        runCatching { p.start() }
        isPlaying = true
        startTicker()
    }

    /** Pauses when the app goes to the background. */
    fun pauseIfPlaying() {
        val p = player ?: return
        if (isPlaying) pause(p)
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                positionMs = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L
                delay(150)
            }
        }
    }

    /** Stops and forgets the current voice note (also when it was played to its end). */
    fun stop() {
        loading?.cancel()
        ticker?.cancel()
        loading = null
        ticker = null
        player?.let { p ->
            p.setOnPreparedListener(null)
            p.setOnCompletionListener(null)
            p.setOnErrorListener(null)
            runCatching { p.release() }
        }
        player = null
        audioFocus.abandon()
        isPlaying = false
        positionMs = 0L
        currentId = null
    }

    /** Stops [audioId] if it is the current one (it is about to be deleted). */
    fun stopIfCurrent(audioId: String) {
        if (currentId == audioId) stop()
    }

    private fun fail() {
        stop()
        voiceToast(appContext, "Could not play this voice note")
    }
}

@Composable
internal fun rememberVoicePlayer(): VoicePlayer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { VoicePlayer(context.applicationContext, scope) }
    DisposableEffect(player) {
        val owner = context.findLifecycleOwner()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pauseIfPlaying()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            player.stop()
        }
    }
    return player
}

/**
 * The voice notes of a note as one group of rows under the text: a play / pause button (it goes
 * squared while it plays), a wave that shows the progress, the time, and a bin button that asks
 * before it calls [onRemove].
 */
@Composable
internal fun NoteAudiosList(
    audios: List<NoteAudioEntity>,
    player: VoicePlayer,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        audios.forEachIndexed { index, audio ->
            androidx.compose.runtime.key(audio.audioId) {
                val current = player.currentId == audio.audioId
                val playing = current && player.isPlaying
                val position = if (current) player.positionMs else 0L
                Surface(
                    shape = segmentShape(index, audios.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Surface(
                            onClick = { player.toggle(audio.audioId) },
                            shape = morphShape(playing),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (playing) PauseIcon else PlayIcon,
                                    contentDescription = if (playing) "Pause voice note" else "Play voice note"
                                )
                            }
                        }
                        // A wave that moves while the note plays and is a flat line when it is not
                        val waveHeight by animateFloatAsState(
                            targetValue = if (playing) 1f else 0f,
                            animationSpec = Motion.effects(),
                            label = "voiceWave"
                        )
                        LinearWavyProgressIndicator(
                            progress = { VoiceClip.progress(position, audio.durationMs) },
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            amplitude = { waveHeight }
                        )
                        Text(
                            "${VoiceClip.formatTime(position)} / ${VoiceClip.formatTime(audio.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                        IconButton(onClick = { removeId = audio.audioId }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete voice note",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }

    val asking = removeId
    if (asking != null) {
        LockAwareAlertDialog(
            onDismissRequest = { removeId = null },
            title = { Text("Delete this voice note?") },
            text = { Text("The recording is removed from this note for good.") },
            confirmButton = {
                TextButton(onClick = {
                    removeId = null
                    onRemove(asking)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removeId = null }) { Text("Cancel") } }
        )
    }
}
