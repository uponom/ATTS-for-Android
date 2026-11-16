package com.example.multilingualttsreader.speech.android

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

data class AndroidTtsVoice(
    val id: String,
    val displayName: String,
    val locale: Locale,
    val requiresNetwork: Boolean,
)

interface AndroidTtsProgressListener {
    fun onStart(utteranceId: String)

    fun onRangeStart(
        utteranceId: String,
        start: Int,
        end: Int,
    )

    fun onDone(utteranceId: String)

    fun onError(
        utteranceId: String,
        errorCode: Int?,
    )

    fun onStop(utteranceId: String)
}

interface AndroidTtsEngine {
    val maxSpeechInputLength: Int
    val voices: List<AndroidTtsVoice>

    fun setProgressListener(listener: AndroidTtsProgressListener)

    fun isLanguageAvailable(locale: Locale): Int

    fun setLanguage(locale: Locale): Int

    fun setVoice(voice: AndroidTtsVoice): Int

    fun setSpeechRate(rate: Float): Int

    fun speak(
        text: CharSequence,
        queueMode: Int,
        utteranceId: String,
    ): Int

    fun playSilentUtterance(
        durationMillis: Long,
        queueMode: Int,
        utteranceId: String,
    ): Int

    fun stop(): Int

    fun shutdown()
}

fun interface AndroidTtsEngineFactory {
    fun create(onInitialized: (status: Int) -> Unit): AndroidTtsEngine
}

class PlatformAndroidTtsEngineFactory(
    context: Context,
) : AndroidTtsEngineFactory {
    private val applicationContext = context.applicationContext

    override fun create(onInitialized: (status: Int) -> Unit): AndroidTtsEngine =
        PlatformAndroidTtsEngine(applicationContext, onInitialized)
}

private class PlatformAndroidTtsEngine(
    context: Context,
    onInitialized: (status: Int) -> Unit,
) : AndroidTtsEngine {
    private val textToSpeech = TextToSpeech(context, onInitialized)

    override val maxSpeechInputLength: Int
        get() = TextToSpeech.getMaxSpeechInputLength()

    override val voices: List<AndroidTtsVoice>
        get() =
            textToSpeech.voices
                ?.map { voice ->
                    AndroidTtsVoice(
                        id = voice.name,
                        displayName = voice.name,
                        locale = voice.locale,
                        requiresNetwork = voice.isNetworkConnectionRequired,
                    )
                }.orEmpty()

    override fun setProgressListener(listener: AndroidTtsProgressListener) {
        textToSpeech.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) = listener.onStart(utteranceId)

                override fun onRangeStart(
                    utteranceId: String,
                    start: Int,
                    end: Int,
                    frame: Int,
                ) = listener.onRangeStart(utteranceId, start, end)

                override fun onDone(utteranceId: String) = listener.onDone(utteranceId)

                @Deprecated("Deprecated by Android")
                override fun onError(utteranceId: String) = listener.onError(utteranceId, null)

                override fun onError(
                    utteranceId: String,
                    errorCode: Int,
                ) = listener.onError(utteranceId, errorCode)

                override fun onStop(
                    utteranceId: String,
                    interrupted: Boolean,
                ) = listener.onStop(utteranceId)
            },
        )
    }

    override fun isLanguageAvailable(locale: Locale): Int = textToSpeech.isLanguageAvailable(locale)

    override fun setLanguage(locale: Locale): Int = textToSpeech.setLanguage(locale)

    override fun setVoice(voice: AndroidTtsVoice): Int {
        val platformVoice =
            textToSpeech.voices
                ?.firstOrNull { candidate ->
                    candidate.name == voice.id && !candidate.isNetworkConnectionRequired
                } ?: return TextToSpeech.ERROR
        return textToSpeech.setVoice(platformVoice)
    }

    override fun setSpeechRate(rate: Float): Int = textToSpeech.setSpeechRate(rate)

    override fun speak(
        text: CharSequence,
        queueMode: Int,
        utteranceId: String,
    ): Int = textToSpeech.speak(text, queueMode, Bundle(), utteranceId)

    override fun playSilentUtterance(
        durationMillis: Long,
        queueMode: Int,
        utteranceId: String,
    ): Int = textToSpeech.playSilentUtterance(durationMillis, queueMode, utteranceId)

    override fun stop(): Int = textToSpeech.stop()

    override fun shutdown() = textToSpeech.shutdown()
}
