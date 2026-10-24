package com.example.multilingualttsreader.playback.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

enum class PlaybackAudioFocusChange {
    GAINED,
    LOST,
    LOST_TRANSIENT,
}

interface PlaybackAudioFocus : AutoCloseable {
    fun request(): Boolean

    fun abandon()
}

class AndroidPlaybackAudioFocus(
    context: Context,
    onChange: (PlaybackAudioFocusChange) -> Unit,
) : PlaybackAudioFocus {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val request =
        AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            ).setOnAudioFocusChangeListener(
                { change ->
                    when (change) {
                        AudioManager.AUDIOFOCUS_GAIN -> onChange(PlaybackAudioFocusChange.GAINED)
                        AudioManager.AUDIOFOCUS_LOSS -> onChange(PlaybackAudioFocusChange.LOST)
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
                        -> onChange(PlaybackAudioFocusChange.LOST_TRANSIENT)
                    }
                },
                Handler(Looper.getMainLooper()),
            ).build()
    private var held = false

    override fun request(): Boolean {
        if (held) return true
        held = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return held
    }

    override fun abandon() {
        if (!held) return
        audioManager.abandonAudioFocusRequest(request)
        held = false
    }

    override fun close() = abandon()
}
