package com.example.multilingualttsreader.speech.android

import android.speech.tts.TextToSpeech
import java.util.ArrayDeque
import java.util.Locale

class FakeAndroidTtsEngineFactory(
    private val initializationStatus: Int = TextToSpeech.SUCCESS,
    val engine: FakeAndroidTtsEngine = FakeAndroidTtsEngine(),
) : AndroidTtsEngineFactory {
    var createCount = 0
        private set

    override fun create(onInitialized: (status: Int) -> Unit): AndroidTtsEngine {
        createCount++
        onInitialized(initializationStatus)
        return engine
    }
}

data class FakeSpokenItem(
    val text: CharSequence,
    override val queueMode: Int,
    override val utteranceId: String,
    val language: Locale?,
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
    val setLanguageResults = mutableMapOf<String, Int>()
    val speakResults = ArrayDeque<Int>()
    val silentResults = ArrayDeque<Int>()
    val spokenItems = mutableListOf<FakeSpokenItem>()
    val silentItems = mutableListOf<FakeSilentItem>()
    val queuedItems = mutableListOf<FakeQueuedItem>()
    var currentLanguage: Locale? = null
    var speechRate: Float? = null
    var setSpeechRateResult = TextToSpeech.SUCCESS
    var stopCount = 0
    var shutdownCount = 0
    private var listener: AndroidTtsProgressListener? = null

    override fun setProgressListener(listener: AndroidTtsProgressListener) {
        this.listener = listener
    }

    override fun isLanguageAvailable(locale: Locale): Int =
        languageAvailability[locale.toLanguageTag()] ?: TextToSpeech.LANG_COUNTRY_AVAILABLE

    override fun setLanguage(locale: Locale): Int {
        currentLanguage = locale
        return setLanguageResults[locale.toLanguageTag()] ?: TextToSpeech.LANG_COUNTRY_AVAILABLE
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
        val item = FakeSpokenItem(text, queueMode, utteranceId, currentLanguage)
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

    fun emitError(utteranceId: String = spokenItems.last().utteranceId) {
        listener?.onError(utteranceId)
    }

    fun emitStop(utteranceId: String = spokenItems.last().utteranceId) {
        listener?.onStop(utteranceId)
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
