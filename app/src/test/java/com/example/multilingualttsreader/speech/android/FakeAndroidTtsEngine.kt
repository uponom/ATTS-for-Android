package com.example.multilingualttsreader.speech.android

import android.speech.tts.TextToSpeech
import java.util.ArrayDeque
import java.util.Locale

class FakeAndroidTtsEngineFactory(
    private val initializationStatus: Int = TextToSpeech.SUCCESS,
    val engine: FakeAndroidTtsEngine = FakeAndroidTtsEngine(),
) : AndroidTtsEngineFactory {
    private val replacementEngines = ArrayDeque<FakeAndroidTtsEngine>()
    var createCount = 0
        private set
    val createdEngines = mutableListOf<FakeAndroidTtsEngine>()

    override fun create(onInitialized: (status: Int) -> Unit): AndroidTtsEngine {
        val created = if (createCount == 0) engine else replacementEngines.pollFirst() ?: engine
        createCount++
        onInitialized(initializationStatus)
        createdEngines += created
        return created
    }

    fun enqueueReplacement(engine: FakeAndroidTtsEngine) {
        replacementEngines += engine
    }
}

data class FakeSpokenItem(
    val text: CharSequence,
    override val queueMode: Int,
    override val utteranceId: String,
    val language: Locale?,
    val voiceId: String?,
) : FakeQueuedItem

data class FakeSilentItem(
    val durationMillis: Long,
    override val queueMode: Int,
    override val utteranceId: String,
) : FakeQueuedItem

sealed interface FakeQueuedItem {
    val queueMode: Int
    val utteranceId: String
}

class FakeAndroidTtsEngine : AndroidTtsEngine {
    override var maxSpeechInputLength: Int = 4_000
    override var voices: List<AndroidTtsVoice> = defaultVoices()
    val languageAvailability = mutableMapOf<String, Int>()
    val languageAvailabilityResults = mutableMapOf<String, ArrayDeque<Int>>()
    val languageAvailabilityCalls = mutableMapOf<String, Int>()
    val setLanguageResults = mutableMapOf<String, Int>()
    val setVoiceResults = mutableMapOf<String, Int>()
    val speakResults = ArrayDeque<Int>()
    val silentResults = ArrayDeque<Int>()
    val spokenItems = mutableListOf<FakeSpokenItem>()
    val silentItems = mutableListOf<FakeSilentItem>()
    val queuedItems = mutableListOf<FakeQueuedItem>()
    var currentLanguage: Locale? = null
    var currentVoice: AndroidTtsVoice? = null
    val selectedVoiceIds = mutableListOf<String>()
    var speechRate: Float? = null
    var setSpeechRateResult = TextToSpeech.SUCCESS
    var stopCount = 0
    var shutdownCount = 0
    private var listener: AndroidTtsProgressListener? = null

    override fun setProgressListener(listener: AndroidTtsProgressListener) {
        this.listener = listener
    }

    override fun isLanguageAvailable(locale: Locale): Int {
        val tag = locale.toLanguageTag()
        languageAvailabilityCalls[tag] = languageAvailabilityCalls.getOrDefault(tag, 0) + 1
        return languageAvailabilityResults[tag]?.pollFirst()
            ?: languageAvailability[tag]
            ?: TextToSpeech.LANG_COUNTRY_AVAILABLE
    }

    override fun setLanguage(locale: Locale): Int {
        currentLanguage = locale
        return setLanguageResults[locale.toLanguageTag()] ?: TextToSpeech.LANG_COUNTRY_AVAILABLE
    }

    override fun setVoice(voice: AndroidTtsVoice): Int {
        selectedVoiceIds += voice.id
        val result = setVoiceResults[voice.id] ?: TextToSpeech.SUCCESS
        if (result == TextToSpeech.SUCCESS) currentVoice = voice
        return result
    }

    override fun setSpeechRate(rate: Float): Int {
        speechRate = rate
        return setSpeechRateResult
    }

    override fun speak(
        text: CharSequence,
        queueMode: Int,
        utteranceId: String,
    ): Int {
        val item = FakeSpokenItem(text, queueMode, utteranceId, currentLanguage, currentVoice?.id)
        spokenItems += item
        queuedItems += item
        return speakResults.pollFirst() ?: TextToSpeech.SUCCESS
    }

    override fun playSilentUtterance(
        durationMillis: Long,
        queueMode: Int,
        utteranceId: String,
    ): Int {
        val item = FakeSilentItem(durationMillis, queueMode, utteranceId)
        silentItems += item
        queuedItems += item
        return silentResults.pollFirst() ?: TextToSpeech.SUCCESS
    }

    override fun stop(): Int {
        stopCount++
        return TextToSpeech.SUCCESS
    }

    override fun shutdown() {
        shutdownCount++
    }

    fun emitStart(utteranceId: String = spokenItems.last().utteranceId) {
        listener?.onStart(utteranceId)
    }

    fun emitRangeStart(
        start: Int,
        end: Int,
        utteranceId: String = spokenItems.last().utteranceId,
    ) {
        listener?.onRangeStart(utteranceId, start, end)
    }

    fun emitDone(utteranceId: String = spokenItems.last().utteranceId) {
        listener?.onDone(utteranceId)
    }

    fun emitError(
        errorCode: Int? = null,
        utteranceId: String = spokenItems.last().utteranceId,
    ) {
        listener?.onError(utteranceId, errorCode)
    }

    fun emitStop(utteranceId: String = spokenItems.last().utteranceId) {
        listener?.onStop(utteranceId)
    }

    fun enqueueLanguageAvailability(
        tag: String,
        vararg results: Int,
    ) {
        languageAvailabilityResults.getOrPut(tag, ::ArrayDeque).addAll(results.toList())
    }

    companion object {
        fun defaultVoices(): List<AndroidTtsVoice> =
            listOf("ru-RU", "uk-UA", "en-US", "de-DE").map { tag ->
                AndroidTtsVoice(
                    id = "voice-$tag",
                    displayName = "Voice $tag",
                    locale = Locale.forLanguageTag(tag),
                    requiresNetwork = false,
                )
            }
    }
}
