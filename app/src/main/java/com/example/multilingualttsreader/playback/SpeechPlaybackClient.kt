package com.example.multilingualttsreader.playback

import com.example.multilingualttsreader.intake.SharedTextEnvelope
import kotlinx.coroutines.flow.StateFlow

interface SpeechPlaybackClient : AutoCloseable {
    val state: StateFlow<SpeechPlaybackState>

    fun accept(envelope: SharedTextEnvelope)

    fun toggleStopContinue()

    fun replay()

    fun setRate(rate: Float)

    fun clearDiagnostic()
}
