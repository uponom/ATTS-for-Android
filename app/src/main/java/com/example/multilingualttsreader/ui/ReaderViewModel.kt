package com.example.multilingualttsreader.ui

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.multilingualttsreader.analysis.DeterministicLanguageAnalyzer
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.analysis.LanguageAnalyzer
import com.example.multilingualttsreader.analysis.MlLanguageAnalyzer
import com.example.multilingualttsreader.analysis.mlkit.MlKitLanguageDetector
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReaderUiState(
    val speech: SpeechCoordinatorState = SpeechCoordinatorState(),
    val inputError: SharedTextError? = null,
    val receivedText: String? = null,
    val isAnalyzing: Boolean = false,
)

class ReaderViewModel internal constructor(
    provider: SpeechProvider,
    private val extractor: SharedTextExtractor = SharedTextExtractor(),
    private val languageAnalyzer: LanguageAnalyzer = DeterministicLanguageAnalyzer(),
    private val fallbackSegmenter: DeterministicLanguageSegmenter = DeterministicLanguageSegmenter(),
) : ViewModel() {
    private val coordinator = SpeechCoordinator(provider, viewModelScope)
    private val inputError = MutableStateFlow<SharedTextError?>(null)
    private val receivedText = MutableStateFlow<String?>(null)
    private val isAnalyzing = MutableStateFlow(false)
    private var analysisGeneration = 0L
    private var analysisJob: Job? = null

    val uiState: StateFlow<ReaderUiState> =
        combine(coordinator.state, inputError, receivedText, isAnalyzing, ::ReaderUiState)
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
                cancelAnalysis()
                coordinator.stop()
                inputError.value = result.error
            }
            is SharedTextResult.Valid -> {
                cancelAnalysis()
                coordinator.stop()
                inputError.value = null
                receivedText.value = result.text
                isAnalyzing.value = true
                val currentGeneration = ++analysisGeneration
                analysisJob =
                    viewModelScope.launch {
                        val document =
                            try {
                                languageAnalyzer.analyze(result.text)
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: RuntimeException) {
                                fallbackSegmenter.segment(result.text)
                            }
                        if (currentGeneration != analysisGeneration) return@launch
                        isAnalyzing.value = false
                        coordinator.speak(document)
                    }
            }
        }
    }

    fun toggleStopContinue() = coordinator.toggleStopContinue()

    fun replay() {
        if (isAnalyzing.value) return
        inputError.value = null
        coordinator.replay()
    }

    fun setRate(rate: Float) = coordinator.setRate(rate)

    override fun onCleared() {
        cancelAnalysis()
        languageAnalyzer.close()
        coordinator.close()
    }

    private fun cancelAnalysis() {
        analysisGeneration++
        analysisJob?.cancel()
        analysisJob = null
        isAnalyzing.value = false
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
                languageAnalyzer = MlLanguageAnalyzer(MlKitLanguageDetector()),
            ) as T
        }
    }
}
