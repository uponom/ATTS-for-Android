package com.example.multilingualttsreader.speech.provider

import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SpeechDocument
import kotlinx.coroutines.flow.Flow

@JvmInline
value class ProviderId(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "Provider ID must not be blank" }
    }
}

@JvmInline
value class ProviderVoiceId(
    val value: String,
) {
    init {
        require(value.isNotBlank()) { "Voice ID must not be blank" }
    }
}

data class ProviderDescriptor(
    val id: ProviderId,
    val displayName: String,
)

enum class SpeechDeliveryMode {
    DIRECT_PLAYBACK,
    AUDIO_RESOURCE,
}

enum class SpeechControl {
    STOP,
    PAUSE,
    RESUME,
}

data class ProviderCapabilities(
    val deliveryMode: SpeechDeliveryMode,
    val supportsMultilingualInput: Boolean,
    val supportsSsml: Boolean,
    val supportsStreaming: Boolean,
    val controls: Set<SpeechControl>,
)

data class ProviderVoice(
    val id: ProviderVoiceId,
    val displayName: String,
    val locale: LocaleTag,
)

enum class ProviderErrorCode {
    INITIALIZATION_FAILED,
    LANGUAGE_DATA_MISSING,
    LOCALE_NOT_SUPPORTED,
    TTS_SERVICE_UNAVAILABLE,
    VOICE_UNAVAILABLE,
    REQUEST_REJECTED,
    SYNTHESIS_FAILED,
    PROVIDER_CLOSED,
}

enum class ProviderOperation {
    INITIALIZATION,
    LANGUAGE_CHECK,
    VOICE_CHECK,
    START,
    SYNTHESIS,
}

data class ProviderError(
    val code: ProviderErrorCode,
    val affectedLocales: Set<LocaleTag> = emptySet(),
    val operation: ProviderOperation? = null,
    val diagnosticCode: String? = null,
    val recoveryAttempts: Int = 0,
) {
    init {
        require(diagnosticCode == null || diagnosticCode.matches(DIAGNOSTIC_CODE_PATTERN)) {
            "Provider diagnostic code must be a short sanitized identifier"
        }
        require(recoveryAttempts >= 0) { "Recovery attempts must not be negative" }
    }

    private companion object {
        val DIAGNOSTIC_CODE_PATTERN = Regex("[A-Z0-9_:-]{1,64}")
    }
}

enum class ProviderWarning {
    DEGRADED_TO_SINGLE_LOCALE,
}

sealed interface ProviderAvailability {
    data class Available(
        val supportedLocales: Set<LocaleTag>,
        val voices: List<ProviderVoice>,
    ) : ProviderAvailability

    data class Unavailable(
        val error: ProviderError,
    ) : ProviderAvailability
}

data class SpeechRequest(
    val document: SpeechDocument,
    val rate: Float,
    val startOffset: Int = 0,
    val speakEmoji: Boolean = DEFAULT_SPEAK_EMOJI,
) {
    init {
        require(rate in MIN_RATE..MAX_RATE) { "Speech rate is outside the supported range" }
        require(startOffset in document.originalText.indices) {
            "Speech start must be inside the source text"
        }
        require(
            startOffset == 0 ||
                !(
                    Character.isHighSurrogate(document.originalText[startOffset - 1]) &&
                        Character.isLowSurrogate(document.originalText[startOffset])
                ),
        ) { "Speech start must not split a Unicode code point" }
    }

    companion object {
        const val MIN_RATE = 0.5f
        const val MAX_RATE = 2.0f
        const val DEFAULT_RATE = 1.0f
        const val DEFAULT_SPEAK_EMOJI = false
    }
}

sealed interface SpeechEvent {
    data object Started : SpeechEvent

    data class Progress(
        val sourceRange: SourceRange,
    ) : SpeechEvent {
        init {
            require(sourceRange.length > 0) { "Speech progress range must not be empty" }
        }
    }

    data class Warning(
        val warning: ProviderWarning,
    ) : SpeechEvent

    data object Completed : SpeechEvent

    data object Stopped : SpeechEvent

    data class Failed(
        val error: ProviderError,
    ) : SpeechEvent
}

interface SpeechSession {
    val id: String
    val events: Flow<SpeechEvent>

    fun stop()
}

sealed interface ProviderStartResult {
    data class Started(
        val session: SpeechSession,
    ) : ProviderStartResult

    data class Failed(
        val error: ProviderError,
    ) : ProviderStartResult
}

interface SpeechProvider : AutoCloseable {
    val descriptor: ProviderDescriptor
    val capabilities: ProviderCapabilities

    suspend fun prepare(requestedLocales: Set<LocaleTag>): ProviderAvailability

    suspend fun start(request: SpeechRequest): ProviderStartResult
}
