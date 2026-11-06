package com.example.multilingualttsreader.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.multilingualttsreader.intake.AndroidShareIntentAdapter
import com.example.multilingualttsreader.intake.SharedTextEnvelope
import com.example.multilingualttsreader.playback.SpeechPlaybackClient
import com.example.multilingualttsreader.playback.SpeechPlaybackState
import com.example.multilingualttsreader.playback.android.ServiceSpeechPlaybackClient
import kotlinx.coroutines.flow.StateFlow

typealias ReaderUiState = SpeechPlaybackState

class ReaderViewModel internal constructor(
    private val playbackClient: SpeechPlaybackClient,
) : ViewModel() {
    val uiState: StateFlow<ReaderUiState> = playbackClient.state

    fun acceptIntent(intent: Intent) {
        acceptEnvelope(AndroidShareIntentAdapter.from(intent))
    }

    internal fun acceptEnvelope(envelope: SharedTextEnvelope) = playbackClient.accept(envelope)

    fun toggleStopContinue() = playbackClient.toggleStopContinue()

    fun replay() = playbackClient.replay()

    fun setRate(rate: Float) = playbackClient.setRate(rate)

    fun clearDiagnostic() = playbackClient.clearDiagnostic()

    override fun onCleared() {
        playbackClient.close()
    }

    class Factory(
        context: Context,
    ) : ViewModelProvider.Factory {
        private val applicationContext = context.applicationContext

        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ReaderViewModel::class.java))
            @Suppress("UNCHECKED_CAST")
            return ReaderViewModel(ServiceSpeechPlaybackClient(applicationContext)) as T
        }
    }
}
