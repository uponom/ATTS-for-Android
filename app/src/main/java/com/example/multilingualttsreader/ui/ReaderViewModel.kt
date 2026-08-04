package com.example.multilingualttsreader.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.analysis.LanguageSegmenter
import com.example.multilingualttsreader.intake.AndroidShareIntentAdapter
import com.example.multilingualttsreader.intake.SharedTextEnvelope
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.intake.SharedTextExtractor
import com.example.multilingualttsreader.intake.SharedTextResult
import com.example.multilingualttsreader.speech.SpeechCoordinator
import com.example.multilingualttsreader.speech.SpeechCoordinatorState
import com.example.multilingualttsreader.speech.android.AndroidTextToSpeechProvider
import com.example.multilingualttsreader.speech.android.PlatformAndroidTtsEngineFactory
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ReaderUiState(
    val speech: SpeechCoordinatorState = SpeechCoordinatorState(),
    val inputError: SharedTextError? = null,
)

class ReaderViewModel internal constructor(
    provider: SpeechProvider,
    private val extractor: SharedTextExtractor = SharedTextExtractor(),
    private val segmenter: LanguageSegmenter = DeterministicLanguageSegmenter(),
) : ViewModel() {
    private val coordinator = SpeechCoordinator(provider, viewModelScope)
    private val inputError = MutableStateFlow<SharedTextError?>(null)

    val uiState: StateFlow<ReaderUiState> =
        combine(coordinator.state, inputError, ::ReaderUiState)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = ReaderUiState(),
            )

    fun acceptIntent(intent: Intent) {
        acceptEnvelope(AndroidShareIntentAdapter.from(intent))
    }

    internal fun acceptEnvelope(envelope: SharedTextEnvelope) {
        when (val result = extractor.extract(envelope)) {
            SharedTextResult.NotShared -> Unit
            is SharedTextResult.Invalid -> {
                coordinator.stop()
                inputError.value = result.error
            }
            is SharedTextResult.Valid -> {
                inputError.value = null
                coordinator.speak(segmenter.segment(result.text))
            }
        }
    }

    fun toggleStopContinue() = coordinator.toggleStopContinue()

    fun replay() {
        inputError.value = null
        coordinator.replay()
    }

    fun setRate(rate: Float) = coordinator.setRate(rate)

    override fun onCleared() {
        coordinator.close()
    }

    class Factory(
        context: Context,
    ) : ViewModelProvider.Factory {
        private val applicationContext = context.applicationContext

        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ReaderViewModel::class.java))
            @Suppress("UNCHECKED_CAST")
            return ReaderViewModel(
                AndroidTextToSpeechProvider(
                    PlatformAndroidTtsEngineFactory(applicationContext),
                ),
            ) as T
        }
    }
}
