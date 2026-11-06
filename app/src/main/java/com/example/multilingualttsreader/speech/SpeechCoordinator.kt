package com.example.multilingualttsreader.speech

import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import com.example.multilingualttsreader.speech.provider.ProviderStartResult
import com.example.multilingualttsreader.speech.provider.ProviderWarning
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import com.example.multilingualttsreader.speech.provider.SpeechRequest
import com.example.multilingualttsreader.speech.provider.SpeechSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class SpeechPhase {
    NO_TEXT,
    INITIALIZING,
    SPEAKING,
    COMPLETED,
    STOPPED,
    ERROR,
}

enum class SpeechStartReason {
    NEW_SHARE,
    CONTINUE,
    REPLAY,
    RATE_CHANGE,
    AUDIO_FOCUS_RECOVERY,
}

data class SpeechCoordinatorState(
    val document: SpeechDocument? = null,
    val phase: SpeechPhase = SpeechPhase.NO_TEXT,
    val rate: Float = SpeechRequest.DEFAULT_RATE,
    val position: Int = 0,
    val warning: ProviderWarning? = null,
    val error: ProviderError? = null,
    val startReason: SpeechStartReason? = null,
)

class SpeechCoordinator(
    private val provider: SpeechProvider,
    private val scope: CoroutineScope,
) : AutoCloseable {
    private val mutableState = MutableStateFlow(SpeechCoordinatorState())
    val state: StateFlow<SpeechCoordinatorState> = mutableState.asStateFlow()

    private var generation = 0L
    private var activeJob: Job? = null
    private var activeSession: SpeechSession? = null
    private var closed = false

    fun speak(document: SpeechDocument) {
        start(document, startOffset = 0, reason = SpeechStartReason.NEW_SHARE)
    }

    private fun start(
        document: SpeechDocument,
        startOffset: Int,
        reason: SpeechStartReason,
    ) {
        if (closed) {
            mutableState.value =
                mutableState.value.copy(
                    document = document,
                    phase = SpeechPhase.ERROR,
                    error =
                        ProviderError(
                            code = ProviderErrorCode.PROVIDER_CLOSED,
                            operation = ProviderOperation.INITIALIZATION,
                            diagnosticCode = "PROVIDER_CLOSED",
                        ),
                )
            return
        }
        stopActiveSession()
        val currentGeneration = ++generation
        mutableState.value =
            SpeechCoordinatorState(
                document = document,
                phase = SpeechPhase.INITIALIZING,
                rate = mutableState.value.rate,
                position = startOffset,
                startReason = reason,
            )
        activeJob = scope.launch { startAndCollect(document, startOffset, currentGeneration) }
    }

    fun stop() {
        if (mutableState.value.phase != SpeechPhase.INITIALIZING && mutableState.value.phase != SpeechPhase.SPEAKING) {
            return
        }
        generation++
        stopActiveSession()
        mutableState.value =
            mutableState.value.copy(
                phase = SpeechPhase.STOPPED,
                warning = null,
                error = null,
            )
    }

    fun continueSpeech(reason: SpeechStartReason = SpeechStartReason.CONTINUE) {
        val state = mutableState.value
        val document = state.document ?: return
        if (state.phase != SpeechPhase.STOPPED || state.position !in document.originalText.indices) return
        start(document, state.position, reason)
    }

    fun toggleStopContinue() {
        if (mutableState.value.phase == SpeechPhase.STOPPED) {
            continueSpeech()
        } else {
            stop()
        }
    }

    fun replay() {
        mutableState.value.document?.let { document ->
            start(document, startOffset = 0, reason = SpeechStartReason.REPLAY)
        }
    }

    fun setRate(rate: Float) {
        val normalizedRate = normalizeRate(rate)
        val restart = mutableState.value.phase == SpeechPhase.SPEAKING
        mutableState.value = mutableState.value.copy(rate = normalizedRate)
        if (restart) {
            val state = mutableState.value
            state.document?.let { document ->
                start(document, state.position, SpeechStartReason.RATE_CHANGE)
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        generation++
        stopActiveSession()
        provider.close()
    }

    private suspend fun startAndCollect(
        document: SpeechDocument,
        startOffset: Int,
        currentGeneration: Long,
    ) {
        try {
            val requestedLocales =
                document.segments
                    .asSequence()
                    .filter { segment -> segment.range.end > startOffset }
                    .mapTo(linkedSetOf()) { segment -> segment.locale }
            when (val availability = provider.prepare(requestedLocales)) {
                is ProviderAvailability.Unavailable -> {
                    failIfCurrent(currentGeneration, availability.error)
                    return
                }
                is ProviderAvailability.Available -> {
                    val missing = requestedLocales - availability.supportedLocales
                    if (missing.isNotEmpty()) {
                        failIfCurrent(
                            currentGeneration,
                            ProviderError(
                                code = ProviderErrorCode.LOCALE_NOT_SUPPORTED,
                                affectedLocales = missing,
                                operation = ProviderOperation.LANGUAGE_CHECK,
                                diagnosticCode = "PROVIDER_CAPABILITY_MISMATCH",
                            ),
                        )
                        return
                    }
                }
            }

            val request = SpeechRequest(document, mutableState.value.rate, startOffset)
            when (val result = provider.start(request)) {
                is ProviderStartResult.Failed -> failIfCurrent(currentGeneration, result.error)
                is ProviderStartResult.Started -> {
                    if (!currentCoroutineContext().isActive || currentGeneration != generation) {
                        result.session.stop()
                        return
                    }
                    activeSession = result.session
                    collectSession(result.session, document, currentGeneration)
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: RuntimeException) {
            failIfCurrent(
                currentGeneration,
                ProviderError(
                    code = ProviderErrorCode.SYNTHESIS_FAILED,
                    operation = ProviderOperation.SYNTHESIS,
                    diagnosticCode = "COORDINATOR_RUNTIME_ERROR",
                ),
            )
        }
    }

    private suspend fun collectSession(
        session: SpeechSession,
        document: SpeechDocument,
        currentGeneration: Long,
    ) {
        var terminalEventReceived = false
        session.events.collect { event ->
            if (currentGeneration != generation) return@collect
            when (event) {
                SpeechEvent.Started -> {
                    mutableState.value =
                        mutableState.value.copy(
                            phase = SpeechPhase.SPEAKING,
                            error = null,
                        )
                }
                is SpeechEvent.Progress -> {
                    if (
                        event.sourceRange.start in document.originalText.indices &&
                        event.sourceRange.end <= document.originalText.length &&
                        isCodePointBoundary(document.originalText, event.sourceRange.start)
                    ) {
                        mutableState.value = mutableState.value.copy(position = event.sourceRange.start)
                    }
                }
                is SpeechEvent.Warning -> {
                    mutableState.value = mutableState.value.copy(warning = event.warning)
                }
                SpeechEvent.Completed -> {
                    terminalEventReceived = true
                    activeSession = null
                    mutableState.value =
                        mutableState.value.copy(
                            phase = SpeechPhase.COMPLETED,
                            position = document.originalText.length,
                        )
                }
                SpeechEvent.Stopped -> {
                    terminalEventReceived = true
                    activeSession = null
                    mutableState.value = mutableState.value.copy(phase = SpeechPhase.STOPPED)
                }
                is SpeechEvent.Failed -> {
                    terminalEventReceived = true
                    activeSession = null
                    mutableState.value =
                        mutableState.value.copy(
                            phase = SpeechPhase.ERROR,
                            error = event.error,
                        )
                }
            }
        }
        if (!terminalEventReceived) {
            failIfCurrent(
                currentGeneration,
                ProviderError(
                    code = ProviderErrorCode.SYNTHESIS_FAILED,
                    operation = ProviderOperation.SYNTHESIS,
                    diagnosticCode = "SESSION_ENDED_WITHOUT_TERMINAL_EVENT",
                ),
            )
        }
    }

    private fun failIfCurrent(
        currentGeneration: Long,
        error: ProviderError,
    ) {
        if (currentGeneration != generation) return
        activeSession = null
        mutableState.value =
            mutableState.value.copy(
                phase = SpeechPhase.ERROR,
                error = error,
            )
    }

    private fun stopActiveSession() {
        activeJob?.cancel()
        activeJob = null
        activeSession?.stop()
        activeSession = null
    }

    private fun normalizeRate(rate: Float): Float {
        val clamped = rate.coerceIn(SpeechRequest.MIN_RATE, SpeechRequest.MAX_RATE)
        return (clamped * RATE_STEPS_PER_UNIT).roundToInt() / RATE_STEPS_PER_UNIT
    }

    private fun isCodePointBoundary(
        text: String,
        offset: Int,
    ): Boolean =
        offset == 0 ||
            !(
                Character.isHighSurrogate(text[offset - 1]) &&
                    Character.isLowSurrogate(text[offset])
            )

    private companion object {
        const val RATE_STEPS_PER_UNIT = 10f
    }
}
