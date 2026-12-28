package com.elnor.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Audio focus for voice notes: asks other apps (music, video) to be quiet while a voice note is
 * recorded or played, and lets them go on afterwards. [onLoss] is called when another app or a
 * call takes the focus away.
 */
internal class VoiceAudioFocus(
    context: Context,
    gain: Int,
    onLoss: () -> Unit = {}
) {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val request = AudioFocusRequest.Builder(gain)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        // Speech is not to be played quietly under another sound: pause instead
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { change -> if (change < 0) onLoss() }
        .build()

    /** True when the focus was given (it is refused during a phone call, for example). */
    fun request(): Boolean =
        manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun abandon() {
        manager.abandonAudioFocusRequest(request)
    }
}
