package com.example.multilingualttsreader.speech

import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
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

data class SpeechCoordinatorState(
    val document: SpeechDocument? = null,
    val phase: SpeechPhase = SpeechPhase.NO_TEXT,
    val rate: Float = SpeechRequest.DEFAULT_RATE,
    val warning: ProviderWarning? = null,
    val error: ProviderError? = null,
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
        if (closed) {
            mutableState.value =
                mutableState.value.copy(
                    document = document,
                    phase = SpeechPhase.ERROR,
                    error = ProviderError(ProviderErrorCode.PROVIDER_CLOSED),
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
            )
        activeJob = scope.launch { startAndCollect(document, currentGeneration) }
    }

    fun stop() {
        if (mutableState.value.document == null) return
        generation++
        stopActiveSession()
        mutableState.value =
            mutableState.value.copy(
                phase = SpeechPhase.STOPPED,
                warning = null,
                error = null,
            )
    }

    fun replay() {
        mutableState.value.document?.let(::speak)
    }

    fun setRate(rate: Float) {
        val normalizedRate = normalizeRate(rate)
        val restart = mutableState.value.phase == SpeechPhase.SPEAKING
        mutableState.value = mutableState.value.copy(rate = normalizedRate)
        if (restart) {
            mutableState.value.document?.let(::speak)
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
        currentGeneration: Long,
    ) {
        try {
            val requestedLocales = document.segments.mapTo(linkedSetOf()) { it.locale }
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
                            ProviderError(ProviderErrorCode.LOCALE_UNAVAILABLE, missing),
                        )
                        return
                    }
                }
            }

            val request = SpeechRequest(document, mutableState.value.rate)
            when (val result = provider.start(request)) {
                is ProviderStartResult.Failed -> failIfCurrent(currentGeneration, result.error)
                is ProviderStartResult.Started -> {
                    if (!currentCoroutineContext().isActive || currentGeneration != generation) {
                        result.session.stop()
                        return
                    }
                    activeSession = result.session
                    collectSession(result.session, currentGeneration)
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: RuntimeException) {
            failIfCurrent(
                currentGeneration,
                ProviderError(ProviderErrorCode.SYNTHESIS_FAILED),
            )
        }
    }

    private suspend fun collectSession(
        session: SpeechSession,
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
                is SpeechEvent.Warning -> {
                    mutableState.value = mutableState.value.copy(warning = event.warning)
                }
                SpeechEvent.Completed -> {
                    terminalEventReceived = true
                    activeSession = null
                    mutableState.value = mutableState.value.copy(phase = SpeechPhase.COMPLETED)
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
                ProviderError(ProviderErrorCode.SYNTHESIS_FAILED),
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

    private companion object {
        const val RATE_STEPS_PER_UNIT = 10f
    }
}
