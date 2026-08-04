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

    override suspend fun prepare(requestedLocales: Set<LocaleTag>): ProviderAvailability {
        val initializedEngine =
            initializedEngine()
                ?: return ProviderAvailability.Unavailable(initializationError())
        val unavailableLocales =
            requestedLocales.filterTo(linkedSetOf()) { locale ->
                initializedEngine.isLanguageAvailable(locale.toJavaLocale()) < TextToSpeech.LANG_AVAILABLE
            }
        if (unavailableLocales.isNotEmpty()) {
            return ProviderAvailability.Unavailable(
                ProviderError(ProviderErrorCode.LOCALE_UNAVAILABLE, unavailableLocales),
            )
        }

        val localVoices = initializedEngine.voices.filterNot(AndroidTtsVoice::requiresNetwork)
        if (initializedEngine.voices.isNotEmpty()) {
            val missingVoices =
                requestedLocales.filterTo(linkedSetOf()) { requested ->
                    localVoices.none { voice -> voice.locale.matches(requested.toJavaLocale()) }
                }
            if (missingVoices.isNotEmpty()) {
                return ProviderAvailability.Unavailable(
                    ProviderError(ProviderErrorCode.VOICE_UNAVAILABLE, missingVoices),
                )
            }
        }

        return ProviderAvailability.Available(
            supportedLocales = requestedLocales,
            voices = localVoices.mapNotNull { voice -> voice.toProviderVoiceOrNull() },
        )
    }

    override suspend fun start(request: SpeechRequest): ProviderStartResult {
        val initializedEngine =
            initializedEngine()
                ?: return ProviderStartResult.Failed(initializationError())
        activeSession?.stop()
        if (initializedEngine.setSpeechRate(request.rate) != TextToSpeech.SUCCESS) {
            return ProviderStartResult.Failed(ProviderError(ProviderErrorCode.REQUEST_REJECTED))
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

    override fun close() {
        if (closed) return
        closed = true
        activeSession?.stop()
        activeSession = null
        initialization?.complete(false)
        initialization = null
        engine?.shutdown()
        engine = null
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
            if (closed) ProviderErrorCode.PROVIDER_CLOSED else ProviderErrorCode.INITIALIZATION_FAILED,
        )

    private fun LocaleTag.toJavaLocale(): Locale = Locale.forLanguageTag(value)

    private fun Locale.matches(requested: Locale): Boolean =
        language == requested.language && (country.isEmpty() || country == requested.country)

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
}

private class AndroidTtsSession(
    override val id: String,
    request: SpeechRequest,
    chunks: List<SpeechChunk>,
    private val engine: AndroidTtsEngine,
    renderer: AndroidTtsRenderer,
    private val onTerminal: (AndroidTtsSession) -> Unit,
) : SpeechSession,
    AndroidTtsProgressListener {
    private val units =
        chunks.mapNotNull { chunk ->
            val rendered =
                renderer.render(
                    document = request.document,
                    chunk = chunk,
                    speakEmoji = request.speakEmoji,
                )
            AndroidTtsUnit(chunk, rendered).takeUnless { rendered.plainText.isBlank() }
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
        eventChannel.trySend(SpeechEvent.Progress(units[chunkIndex].chunk.sourceRange))
    }

    override fun onRangeStart(
        utteranceId: String,
        start: Int,
        end: Int,
    ) {
        if (!isExpected(utteranceId) || terminal) return
        val chunkRange = units[chunkIndex].chunk.sourceRange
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

    override fun onError(utteranceId: String) {
        if (!isExpected(utteranceId) || terminal) return
        fail(ProviderError(ProviderErrorCode.SYNTHESIS_FAILED))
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
        val rendered = unit.rendered
        if (engine.setLanguage(Locale.forLanguageTag(rendered.dominantLocale.value)) < TextToSpeech.LANG_AVAILABLE) {
            return ProviderError(
                ProviderErrorCode.LOCALE_UNAVAILABLE,
                setOf(rendered.dominantLocale),
            )
        }
        val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "$id:$index"
        if (engine.speak(rendered.spannedText, queueMode, utteranceId) == TextToSpeech.SUCCESS) {
            return null
        }
        if (!degradedWarningSent) {
            degradedWarningSent = true
            eventChannel.trySend(SpeechEvent.Warning(ProviderWarning.DEGRADED_TO_SINGLE_LOCALE))
        }
        return if (engine.speak(rendered.plainText, queueMode, utteranceId) == TextToSpeech.SUCCESS) {
            null
        } else {
            ProviderError(ProviderErrorCode.REQUEST_REJECTED)
        }
    }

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
}

private data class AndroidTtsUnit(
    val chunk: SpeechChunk,
    val rendered: RenderedSpeechChunk,
)
