package com.example.multilingualttsreader.playback

import com.example.multilingualttsreader.analysis.DeterministicLanguageAnalyzer
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.analysis.LanguageAnalyzer
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.intake.SharedTextResult
import com.example.multilingualttsreader.speech.SpeechCoordinator
import com.example.multilingualttsreader.speech.SpeechCoordinatorState
import com.example.multilingualttsreader.speech.SpeechStartReason
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SpeechPlaybackState(
    val speech: SpeechCoordinatorState = SpeechCoordinatorState(),
    val inputError: SharedTextError? = null,
    val playbackError: PlaybackError? = null,
    val receivedText: String? = null,
    val isAnalyzing: Boolean = false,
    val lastDiagnostic: FailureDiagnostic? = null,
)

enum class PlaybackError {
    AUDIO_FOCUS_UNAVAILABLE,
    FOREGROUND_SERVICE_UNAVAILABLE,
}

/** Owns the complete speech pipeline independently of any Activity or ViewModel. */
class SpeechPlaybackController(
    provider: SpeechProvider,
    private val scope: CoroutineScope,
    private val languageAnalyzer: LanguageAnalyzer = DeterministicLanguageAnalyzer(),
    private val fallbackSegmenter: DeterministicLanguageSegmenter = DeterministicLanguageSegmenter(),
    private val diagnosticStore: FailureDiagnosticStore = InMemoryFailureDiagnosticStore(),
    private val now: () -> Long = System::currentTimeMillis,
    private val analysisDispatcher: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : AutoCloseable {
    private val providerDescriptor = provider.descriptor
    private val coordinator = SpeechCoordinator(provider, scope)
    private val inputError = MutableStateFlow<SharedTextError?>(null)
    private val playbackError = MutableStateFlow<PlaybackError?>(null)
    private val receivedText = MutableStateFlow<String?>(null)
    private val isAnalyzing = MutableStateFlow(false)
    private var analysisGeneration = 0L
    private var analysisJob: Job? = null
    private var closed = false

    private val playbackState =
        combine(
            coordinator.state,
            inputError,
            playbackError,
            receivedText,
            isAnalyzing,
        ) { speech, input, playback, text, analyzing ->
            SpeechPlaybackState(
                speech = speech,
                inputError = input,
                playbackError = playback,
                receivedText = text,
                isAnalyzing = analyzing,
            )
        }

    val state: StateFlow<SpeechPlaybackState> =
        combine(playbackState, diagnosticStore.latest) { playback, diagnostic ->
            playback.copy(lastDiagnostic = diagnostic)
        }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = SpeechPlaybackState(),
        )

    init {
        scope.launch {
            coordinator.state
                .distinctUntilChangedBy { coordinatorState ->
                    coordinatorState.error to coordinatorState.startReason
                }.collect { coordinatorState ->
                    val error = coordinatorState.error ?: return@collect
                    diagnosticStore.record(
                        FailureDiagnostic(
                            timestampEpochMillis = now(),
                            providerId = providerDescriptor.id.value,
                            providerName = providerDescriptor.displayName,
                            errorCode = error.code,
                            operation = error.operation,
                            diagnosticCode = error.diagnosticCode,
                            affectedLocales = error.affectedLocales,
                            startReason = coordinatorState.startReason,
                            recoveryAttempts = error.recoveryAttempts,
                        ),
                    )
                }
        }
    }

    fun accept(result: SharedTextResult) {
        if (closed) return
        when (result) {
            SharedTextResult.NotShared -> Unit
            is SharedTextResult.Invalid -> {
                cancelAnalysis()
                coordinator.stop()
                playbackError.value = null
                inputError.value = result.error
            }
            is SharedTextResult.Valid -> {
                cancelAnalysis()
                coordinator.stop()
                inputError.value = null
                playbackError.value = null
                receivedText.value = result.text
                isAnalyzing.value = true
                val currentGeneration = ++analysisGeneration
                analysisJob =
                    scope.launch {
                        val document =
                            try {
                                withContext(analysisDispatcher) {
                                    languageAnalyzer.analyze(result.text)
                                }
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: RuntimeException) {
                                withContext(analysisDispatcher) {
                                    fallbackSegmenter.segment(result.text)
                                }
                            }
                        if (currentGeneration != analysisGeneration) return@launch
                        isAnalyzing.value = false
                        coordinator.speak(document)
                    }
            }
        }
    }

    fun toggleStopContinue() = coordinator.toggleStopContinue()

    fun continueAfterAudioFocus() = coordinator.continueSpeech(SpeechStartReason.AUDIO_FOCUS_RECOVERY)

    fun stop() = coordinator.stop()

    fun reject(
        result: SharedTextResult.Valid?,
        error: PlaybackError,
    ) {
        if (closed) return
        cancelAnalysis()
        coordinator.stop()
        inputError.value = null
        result?.let { receivedText.value = it.text }
        playbackError.value = error
    }

    fun replay() {
        if (isAnalyzing.value || closed) return
        inputError.value = null
        playbackError.value = null
        coordinator.replay()
    }

    fun setRate(rate: Float) {
        if (!closed) coordinator.setRate(rate)
    }

    fun clearDiagnostic() = diagnosticStore.clear()

    override fun close() {
        if (closed) return
        closed = true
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
}
