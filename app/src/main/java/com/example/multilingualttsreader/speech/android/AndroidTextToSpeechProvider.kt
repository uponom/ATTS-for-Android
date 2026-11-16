package com.example.multilingualttsreader.speech.android

import android.speech.tts.TextToSpeech
import com.example.multilingualttsreader.analysis.SpeechChunk
import com.example.multilingualttsreader.analysis.SpeechChunker
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderCapabilities
import com.example.multilingualttsreader.speech.provider.ProviderDescriptor
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderId
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import com.example.multilingualttsreader.speech.provider.ProviderStartResult
import com.example.multilingualttsreader.speech.provider.ProviderVoice
import com.example.multilingualttsreader.speech.provider.ProviderVoiceId
import com.example.multilingualttsreader.speech.provider.ProviderWarning
import com.example.multilingualttsreader.speech.provider.SpeechControl
import com.example.multilingualttsreader.speech.provider.SpeechDeliveryMode
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import com.example.multilingualttsreader.speech.provider.SpeechRequest
import com.example.multilingualttsreader.speech.provider.SpeechSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.Locale

class AndroidTextToSpeechProvider(
    private val engineFactory: AndroidTtsEngineFactory,
    private val chunker: SpeechChunker = SpeechChunker(),
    private val renderer: AndroidTtsRenderer = AndroidTtsRenderer(),
) : SpeechProvider {
    override val descriptor =
        ProviderDescriptor(
            id = ProviderId("android-local"),
            displayName = "Android Text-to-Speech",
        )
    override val capabilities =
        ProviderCapabilities(
            deliveryMode = SpeechDeliveryMode.DIRECT_PLAYBACK,
            supportsMultilingualInput = true,
            supportsSsml = false,
            supportsStreaming = false,
            controls = setOf(SpeechControl.STOP),
        )

    private var engine: AndroidTtsEngine? = null
    private var initialization: CompletableDeferred<Boolean>? = null
    private var initializationFailed = false
    private var activeSession: AndroidTtsSession? = null
    private var nextSessionId = 0L
    private var closed = false
    private val verifiedLocales = linkedSetOf<LocaleTag>()
    private var cachedVoices = emptyList<ProviderVoice>()
    private val selectedLocalVoices = linkedMapOf<LocaleTag, AndroidTtsVoice>()

    override suspend fun prepare(requestedLocales: Set<LocaleTag>): ProviderAvailability = prepareWithRecovery(requestedLocales)

    override suspend fun start(request: SpeechRequest): ProviderStartResult {
        val firstResult = startOnce(request)
        if (!firstResult.isServiceUnavailable()) return firstResult

        val requestedLocales = request.remainingLocales()
        delay(RETRY_DELAY_MILLIS)
        val existingEngine = engine
        if (existingEngine != null) {
            when (val retryPreparation = prepareOnce(existingEngine, requestedLocales, forceRefresh = true)) {
                is PreparationAttempt.Available -> {
                    val retryResult = startOnce(request)
                    if (!retryResult.isServiceUnavailable()) return retryResult.withRecoveryAttempts(1)
                }
                is PreparationAttempt.Failed -> return ProviderStartResult.Failed(retryPreparation.error.withAttempts(1))
                is PreparationAttempt.TransientFailure -> Unit
            }
        }

        resetEngine()
        delay(RECREATE_DELAY_MILLIS)
        val initializedEngine =
            initializedEngine()
                ?: return ProviderStartResult.Failed(serviceUnavailableError(requestedLocales, 2))
        when (val preparation = prepareOnce(initializedEngine, requestedLocales, forceRefresh = true)) {
            is PreparationAttempt.Available -> Unit
            is PreparationAttempt.Failed -> return ProviderStartResult.Failed(preparation.error.withAttempts(2))
            is PreparationAttempt.TransientFailure -> {
                return ProviderStartResult.Failed(serviceUnavailableError(preparation.locales, 2))
            }
        }
        return startOnce(request).withRecoveryAttempts(2)
    }

    override fun close() {
        if (closed) return
        closed = true
        disposeEngine()
    }

    private suspend fun prepareWithRecovery(requestedLocales: Set<LocaleTag>): ProviderAvailability {
        val previouslyVerified = requestedLocales.any { it in verifiedLocales }
        val initializedEngine =
            initializedEngine()
                ?: return ProviderAvailability.Unavailable(initializationError())
        when (val firstAttempt = prepareOnce(initializedEngine, requestedLocales, forceRefresh = false)) {
            is PreparationAttempt.Available -> return firstAttempt.availability
            is PreparationAttempt.Failed -> return ProviderAvailability.Unavailable(firstAttempt.error)
            is PreparationAttempt.TransientFailure -> Unit
        }

        delay(RETRY_DELAY_MILLIS)
        when (val retry = prepareOnce(initializedEngine, requestedLocales, forceRefresh = true)) {
            is PreparationAttempt.Available -> return retry.availability
            is PreparationAttempt.Failed -> return ProviderAvailability.Unavailable(retry.error.withAttempts(1))
            is PreparationAttempt.TransientFailure -> Unit
        }

        resetEngine()
        delay(RECREATE_DELAY_MILLIS)
        val recreatedEngine =
            initializedEngine()
                ?: return ProviderAvailability.Unavailable(serviceUnavailableError(requestedLocales, 2))
        return when (val recreated = prepareOnce(recreatedEngine, requestedLocales, forceRefresh = true)) {
            is PreparationAttempt.Available -> recreated.availability
            is PreparationAttempt.Failed -> ProviderAvailability.Unavailable(recreated.error.withAttempts(2))
            is PreparationAttempt.TransientFailure -> {
                val error =
                    if (previouslyVerified) {
                        serviceUnavailableError(recreated.locales, 2)
                    } else {
                        ProviderError(
                            code = ProviderErrorCode.LOCALE_NOT_SUPPORTED,
                            affectedLocales = recreated.locales,
                            operation = ProviderOperation.LANGUAGE_CHECK,
                            diagnosticCode = "LANG_NOT_SUPPORTED",
                            recoveryAttempts = 2,
                        )
                    }
                ProviderAvailability.Unavailable(error)
            }
        }
    }

    private fun prepareOnce(
        initializedEngine: AndroidTtsEngine,
        requestedLocales: Set<LocaleTag>,
        forceRefresh: Boolean,
    ): PreparationAttempt {
        val localesToCheck =
            if (forceRefresh) {
                requestedLocales
            } else {
                requestedLocales - verifiedLocales
            }
        if (localesToCheck.isEmpty()) {
            return PreparationAttempt.Available(
                ProviderAvailability.Available(requestedLocales, cachedVoices),
            )
        }

        val results =
            localesToCheck.associateWith { locale ->
                initializedEngine.isLanguageAvailable(locale.toJavaLocale())
            }
        val missingData = results.negativeLocales(TextToSpeech.LANG_MISSING_DATA)
        if (missingData.isNotEmpty()) {
            return PreparationAttempt.Failed(
                ProviderError(
                    code = ProviderErrorCode.LANGUAGE_DATA_MISSING,
                    affectedLocales = missingData,
                    operation = ProviderOperation.LANGUAGE_CHECK,
                    diagnosticCode = "LANG_MISSING_DATA",
                ),
            )
        }

        val unsupported = results.negativeLocales(TextToSpeech.LANG_NOT_SUPPORTED)
        val otherFailures = results.filterValues { it < TextToSpeech.LANG_NOT_SUPPORTED }.keys
        if (otherFailures.isNotEmpty()) {
            return PreparationAttempt.TransientFailure(otherFailures)
        }
        if (unsupported.isNotEmpty()) {
            val knownLocaleStillWorks =
                verifiedLocales
                    .firstOrNull { it !in localesToCheck }
                    ?.let { initializedEngine.isLanguageAvailable(it.toJavaLocale()) >= TextToSpeech.LANG_AVAILABLE }
            return if (unsupported.size == localesToCheck.size && knownLocaleStillWorks != true) {
                PreparationAttempt.TransientFailure(unsupported)
            } else {
                PreparationAttempt.Failed(
                    ProviderError(
                        code = ProviderErrorCode.LOCALE_NOT_SUPPORTED,
                        affectedLocales = unsupported,
                        operation = ProviderOperation.LANGUAGE_CHECK,
                        diagnosticCode = "LANG_NOT_SUPPORTED",
                    ),
                )
            }
        }

        val allVoices = initializedEngine.voices
        val localVoices = allVoices.filterNot(AndroidTtsVoice::requiresNetwork)
        val selectedVoices =
            requestedLocales.mapNotNull { requested ->
                selectLocalVoice(localVoices, requested)?.let { requested to it }
            }
        val missingVoices = requestedLocales - selectedVoices.mapTo(linkedSetOf(), Pair<LocaleTag, AndroidTtsVoice>::first)
        if (missingVoices.isNotEmpty()) {
            return PreparationAttempt.Failed(
                ProviderError(
                    code = ProviderErrorCode.VOICE_UNAVAILABLE,
                    affectedLocales = missingVoices,
                    operation = ProviderOperation.VOICE_CHECK,
                    diagnosticCode = if (allVoices.isEmpty()) "VOICE_INVENTORY_EMPTY" else "LOCAL_VOICE_MISSING",
                ),
            )
        }

        verifiedLocales += requestedLocales
        selectedLocalVoices.putAll(selectedVoices)
        cachedVoices = localVoices.mapNotNull { voice -> voice.toProviderVoiceOrNull() }
        return PreparationAttempt.Available(
            ProviderAvailability.Available(
                supportedLocales = requestedLocales,
                voices = cachedVoices,
            ),
        )
    }

    private suspend fun startOnce(request: SpeechRequest): ProviderStartResult {
        val initializedEngine =
            initializedEngine()
                ?: return ProviderStartResult.Failed(initializationError())
        val requestedLocales = request.remainingLocales()
        when (val preparation = prepareOnce(initializedEngine, requestedLocales, forceRefresh = false)) {
            is PreparationAttempt.Available -> Unit
            is PreparationAttempt.Failed -> return ProviderStartResult.Failed(preparation.error)
            is PreparationAttempt.TransientFailure -> {
                return ProviderStartResult.Failed(serviceUnavailableError(preparation.locales, 0))
            }
        }
        activeSession?.stop()
        if (initializedEngine.setSpeechRate(request.rate) != TextToSpeech.SUCCESS) {
            return ProviderStartResult.Failed(
                ProviderError(
                    code = ProviderErrorCode.REQUEST_REJECTED,
                    operation = ProviderOperation.START,
                    diagnosticCode = "SET_RATE_REJECTED",
                ),
            )
        }
        val chunks =
            splitAtLocaleBoundaries(
                chunker.chunk(
                    document = request.document,
                    maxLength = initializedEngine.maxSpeechInputLength,
                    startOffset = request.startOffset,
                ),
            )
        val session =
            AndroidTtsSession(
                id = "android-${nextSessionId++}",
                request = request,
                chunks = chunks,
                engine = initializedEngine,
                renderer = renderer,
                languageError = ::languageError,
                localVoices = selectedLocalVoices.toMap(),
                onTerminal = { terminalSession ->
                    if (activeSession === terminalSession) activeSession = null
                },
            )
        activeSession = session
        initializedEngine.setProgressListener(session)
        val submissionError = session.start()
        if (submissionError != null) {
            session.stop()
            return ProviderStartResult.Failed(submissionError)
        }
        return ProviderStartResult.Started(session)
    }

    private fun resetEngine() {
        if (closed) return
        disposeEngine()
        initializationFailed = false
    }

    private fun disposeEngine() {
        activeSession?.stop()
        activeSession = null
        initialization?.complete(false)
        initialization = null
        engine?.shutdown()
        engine = null
        verifiedLocales.clear()
        cachedVoices = emptyList()
        selectedLocalVoices.clear()
    }

    private suspend fun initializedEngine(): AndroidTtsEngine? {
        if (closed || initializationFailed) return null
        engine?.let { existing ->
            val existingInitialization = initialization
            if (existingInitialization == null || existingInitialization.await()) return existing
            return null
        }

        val deferred = CompletableDeferred<Boolean>()
        initialization = deferred
        return try {
            val createdEngine =
                engineFactory.create { status ->
                    deferred.complete(status == TextToSpeech.SUCCESS)
                }
            engine = createdEngine
            if (deferred.await()) {
                createdEngine
            } else {
                initializationFailed = true
                createdEngine.shutdown()
                engine = null
                null
            }
        } catch (_: RuntimeException) {
            initializationFailed = true
            deferred.complete(false)
            engine?.shutdown()
            engine = null
            null
        }
    }

    private fun initializationError(): ProviderError =
        ProviderError(
            code = if (closed) ProviderErrorCode.PROVIDER_CLOSED else ProviderErrorCode.INITIALIZATION_FAILED,
            operation = ProviderOperation.INITIALIZATION,
            diagnosticCode = if (closed) "PROVIDER_CLOSED" else "TTS_INIT_FAILED",
        )

    private fun languageError(
        locale: LocaleTag,
        result: Int,
    ): ProviderError =
        when (result) {
            TextToSpeech.LANG_MISSING_DATA ->
                ProviderError(
                    code = ProviderErrorCode.LANGUAGE_DATA_MISSING,
                    affectedLocales = setOf(locale),
                    operation = ProviderOperation.START,
                    diagnosticCode = "LANG_MISSING_DATA",
                )
            TextToSpeech.LANG_NOT_SUPPORTED ->
                ProviderError(
                    code = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
                    affectedLocales = setOf(locale),
                    operation = ProviderOperation.START,
                    diagnosticCode = "SET_LANGUAGE_NOT_SUPPORTED_AFTER_PREFLIGHT",
                )
            else ->
                ProviderError(
                    code = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
                    affectedLocales = setOf(locale),
                    operation = ProviderOperation.START,
                    diagnosticCode = "SET_LANGUAGE_ERROR",
                )
        }

    private fun serviceUnavailableError(
        locales: Set<LocaleTag>,
        attempts: Int,
    ): ProviderError =
        ProviderError(
            code = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
            affectedLocales = locales,
            operation = ProviderOperation.LANGUAGE_CHECK,
            diagnosticCode = "TTS_CONNECTION_UNAVAILABLE",
            recoveryAttempts = attempts,
        )

    private fun LocaleTag.toJavaLocale(): Locale = Locale.forLanguageTag(value)

    private fun Locale.matches(requested: Locale): Boolean =
        language == requested.language && (country.isEmpty() || country == requested.country)

    private fun selectLocalVoice(
        localVoices: List<AndroidTtsVoice>,
        requested: LocaleTag,
    ): AndroidTtsVoice? {
        val requestedLocale = requested.toJavaLocale()
        return localVoices
            .asSequence()
            .filter { voice -> voice.locale.matches(requestedLocale) }
            .sortedWith(
                compareByDescending<AndroidTtsVoice> { voice -> voice.locale.country == requestedLocale.country }
                    .thenBy(AndroidTtsVoice::id),
            ).firstOrNull()
    }

    private fun AndroidTtsVoice.toProviderVoiceOrNull(): ProviderVoice? =
        runCatching {
            ProviderVoice(
                id = ProviderVoiceId(id),
                displayName = displayName,
                locale = LocaleTag(locale.toLanguageTag()),
            )
        }.getOrNull()

    private fun splitAtLocaleBoundaries(chunks: List<SpeechChunk>): List<SpeechChunk> =
        chunks.flatMap { chunk ->
            // Engines vary in LocaleSpan support, so every detected switch also changes setLanguage explicitly.
            chunk.segments.map { segment ->
                SpeechChunk(
                    sourceRange = segment.range,
                    segments = listOf(segment),
                )
            }
        }

    private fun SpeechRequest.remainingLocales(): Set<LocaleTag> =
        document.segments
            .asSequence()
            .filter { segment -> segment.range.end > startOffset }
            .mapTo(linkedSetOf()) { segment -> segment.locale }

    private fun ProviderStartResult.isServiceUnavailable(): Boolean =
        this is ProviderStartResult.Failed && error.code == ProviderErrorCode.TTS_SERVICE_UNAVAILABLE

    private fun ProviderStartResult.withRecoveryAttempts(attempts: Int): ProviderStartResult =
        if (this is ProviderStartResult.Failed) {
            ProviderStartResult.Failed(error.withAttempts(attempts))
        } else {
            this
        }

    private fun ProviderError.withAttempts(attempts: Int): ProviderError = copy(recoveryAttempts = maxOf(recoveryAttempts, attempts))

    private sealed interface PreparationAttempt {
        data class Available(
            val availability: ProviderAvailability.Available,
        ) : PreparationAttempt

        data class Failed(
            val error: ProviderError,
        ) : PreparationAttempt

        data class TransientFailure(
            val locales: Set<LocaleTag>,
        ) : PreparationAttempt
    }

    private companion object {
        const val RETRY_DELAY_MILLIS = 200L
        const val RECREATE_DELAY_MILLIS = 500L
    }
}

private fun Map<LocaleTag, Int>.negativeLocales(resultCode: Int): Set<LocaleTag> = filterValues { it == resultCode }.keys

private class AndroidTtsSession(
    override val id: String,
    request: SpeechRequest,
    chunks: List<SpeechChunk>,
    private val engine: AndroidTtsEngine,
    renderer: AndroidTtsRenderer,
    private val languageError: (LocaleTag, Int) -> ProviderError,
    private val localVoices: Map<LocaleTag, AndroidTtsVoice>,
    private val onTerminal: (AndroidTtsSession) -> Unit,
) : SpeechSession,
    AndroidTtsProgressListener {
    private val units =
        chunks.flatMap { chunk ->
            planUnits(
                request = request,
                chunk = chunk,
                renderer = renderer,
            )
        }
    private val eventChannel = Channel<SpeechEvent>(Channel.UNLIMITED)
    override val events: Flow<SpeechEvent> = eventChannel.receiveAsFlow()
    private var chunkIndex = 0
    private var started = false
    private var terminal = false
    private var degradedWarningSent = false

    fun start(): ProviderError? {
        if (units.isEmpty()) {
            complete()
            return null
        }
        units.forEachIndexed { index, unit ->
            submit(unit, index)?.let { return it }
        }
        return null
    }

    override fun stop() {
        if (terminal) return
        terminal = true
        engine.stop()
        eventChannel.trySend(SpeechEvent.Stopped)
        eventChannel.close()
        onTerminal(this)
    }

    override fun onStart(utteranceId: String) {
        if (!isExpected(utteranceId) || terminal) return
        if (!started) {
            started = true
            eventChannel.trySend(SpeechEvent.Started)
        }
        eventChannel.trySend(SpeechEvent.Progress(units[chunkIndex].sourceRange))
    }

    override fun onRangeStart(
        utteranceId: String,
        start: Int,
        end: Int,
    ) {
        if (!isExpected(utteranceId) || terminal) return
        val currentUnit = units[chunkIndex]
        if (currentUnit !is AndroidTtsUnit.Speech) return
        val chunkRange = currentUnit.sourceRange
        if (start < 0 || end <= start || end > chunkRange.length) return
        eventChannel.trySend(
            SpeechEvent.Progress(
                SourceRange(
                    start = chunkRange.start + start,
                    end = chunkRange.start + end,
                ),
            ),
        )
    }

    override fun onDone(utteranceId: String) {
        if (!isExpected(utteranceId) || terminal) return
        if (chunkIndex == units.lastIndex) {
            terminal = true
            eventChannel.trySend(SpeechEvent.Completed)
            eventChannel.close()
            onTerminal(this)
        } else {
            chunkIndex++
        }
    }

    override fun onError(
        utteranceId: String,
        errorCode: Int?,
    ) {
        if (!isExpected(utteranceId) || terminal) return
        fail(errorCode.toProviderError())
    }

    override fun onStop(utteranceId: String) {
        if (!isExpected(utteranceId) || terminal) return
        terminal = true
        eventChannel.trySend(SpeechEvent.Stopped)
        eventChannel.close()
        onTerminal(this)
    }

    private fun submit(
        unit: AndroidTtsUnit,
        index: Int,
    ): ProviderError? {
        val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "$id:$index"
        return when (unit) {
            is AndroidTtsUnit.Silence ->
                if (
                    engine.playSilentUtterance(
                        unit.durationMillis,
                        queueMode,
                        utteranceId,
                    ) == TextToSpeech.SUCCESS
                ) {
                    null
                } else {
                    ProviderError(
                        code = ProviderErrorCode.REQUEST_REJECTED,
                        operation = ProviderOperation.START,
                        diagnosticCode = "SILENCE_REJECTED",
                    )
                }
            is AndroidTtsUnit.Speech -> submitSpeech(unit, queueMode, utteranceId)
        }
    }

    private fun submitSpeech(
        unit: AndroidTtsUnit.Speech,
        queueMode: Int,
        utteranceId: String,
    ): ProviderError? {
        val rendered = unit.rendered
        val languageResult = engine.setLanguage(Locale.forLanguageTag(rendered.dominantLocale.value))
        if (languageResult < TextToSpeech.LANG_AVAILABLE) {
            return languageError(rendered.dominantLocale, languageResult)
        }
        val localVoice =
            localVoices[rendered.dominantLocale]
                ?: return localVoiceError(rendered.dominantLocale, "LOCAL_VOICE_NOT_PREPARED")
        if (engine.setVoice(localVoice) != TextToSpeech.SUCCESS) {
            return localVoiceError(rendered.dominantLocale, "SET_LOCAL_VOICE_REJECTED")
        }
        if (engine.speak(rendered.spannedText, queueMode, utteranceId) == TextToSpeech.SUCCESS) return null
        if (!degradedWarningSent) {
            degradedWarningSent = true
            eventChannel.trySend(SpeechEvent.Warning(ProviderWarning.DEGRADED_TO_SINGLE_LOCALE))
        }
        return if (engine.speak(rendered.plainText, queueMode, utteranceId) == TextToSpeech.SUCCESS) {
            null
        } else {
            ProviderError(
                code = ProviderErrorCode.REQUEST_REJECTED,
                affectedLocales = setOf(rendered.dominantLocale),
                operation = ProviderOperation.START,
                diagnosticCode = "SPEAK_REJECTED",
            )
        }
    }

    private fun localVoiceError(
        locale: LocaleTag,
        diagnosticCode: String,
    ): ProviderError =
        ProviderError(
            code = ProviderErrorCode.VOICE_UNAVAILABLE,
            affectedLocales = setOf(locale),
            operation = ProviderOperation.START,
            diagnosticCode = diagnosticCode,
        )

    private fun complete() {
        terminal = true
        eventChannel.trySend(SpeechEvent.Completed)
        eventChannel.close()
        onTerminal(this)
    }

    private fun fail(error: ProviderError) {
        if (terminal) return
        terminal = true
        engine.stop()
        eventChannel.trySend(SpeechEvent.Failed(error))
        eventChannel.close()
        onTerminal(this)
    }

    private fun isExpected(utteranceId: String): Boolean = utteranceId == expectedUtteranceId()

    private fun expectedUtteranceId(): String = "$id:$chunkIndex"

    private fun Int?.toProviderError(): ProviderError =
        when (this) {
            TextToSpeech.ERROR_SERVICE ->
                ProviderError(
                    code = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
                    operation = ProviderOperation.SYNTHESIS,
                    diagnosticCode = "ERROR_SERVICE",
                )
            TextToSpeech.ERROR_NOT_INSTALLED_YET ->
                ProviderError(
                    code = ProviderErrorCode.LANGUAGE_DATA_MISSING,
                    operation = ProviderOperation.SYNTHESIS,
                    diagnosticCode = "ERROR_NOT_INSTALLED_YET",
                )
            else ->
                ProviderError(
                    code = ProviderErrorCode.SYNTHESIS_FAILED,
                    operation = ProviderOperation.SYNTHESIS,
                    diagnosticCode = this?.let { "TTS_ERROR_$it" } ?: "TTS_ERROR_UNKNOWN",
                )
        }
}

private sealed interface AndroidTtsUnit {
    val sourceRange: SourceRange

    data class Speech(
        val chunk: SpeechChunk,
        val rendered: RenderedSpeechChunk,
    ) : AndroidTtsUnit {
        override val sourceRange: SourceRange = chunk.sourceRange
    }

    data class Silence(
        override val sourceRange: SourceRange,
        val durationMillis: Long,
    ) : AndroidTtsUnit
}

private fun planUnits(
    request: SpeechRequest,
    chunk: SpeechChunk,
    renderer: AndroidTtsRenderer,
): List<AndroidTtsUnit> {
    val units = mutableListOf<AndroidTtsUnit>()
    var speechStart = chunk.sourceRange.start
    for (index in chunk.sourceRange.start until chunk.sourceRange.end) {
        if (request.document.originalText[index] !in LONG_DASHES) continue
        addSpeechUnit(units, request, chunk, SourceRange(speechStart, index), renderer)
        units += AndroidTtsUnit.Silence(SourceRange(index, index + 1), LONG_DASH_PAUSE_MILLIS)
        speechStart = index + 1
    }
    addSpeechUnit(units, request, chunk, SourceRange(speechStart, chunk.sourceRange.end), renderer)
    return units
}

private fun addSpeechUnit(
    units: MutableList<AndroidTtsUnit>,
    request: SpeechRequest,
    parentChunk: SpeechChunk,
    sourceRange: SourceRange,
    renderer: AndroidTtsRenderer,
) {
    if (sourceRange.length == 0) return
    val chunk =
        SpeechChunk(
            sourceRange = sourceRange,
            segments =
                parentChunk.segments.mapNotNull { segment ->
                    segment.range.intersection(sourceRange)?.let { intersection ->
                        segment.copy(range = intersection)
                    }
                },
        )
    val rendered =
        renderer.render(
            document = request.document,
            chunk = chunk,
            speakEmoji = request.speakEmoji,
        )
    if (!rendered.plainText.isBlank()) units += AndroidTtsUnit.Speech(chunk, rendered)
}

private const val LONG_DASH_PAUSE_MILLIS = 300L
private val LONG_DASHES = setOf('—', '–')
