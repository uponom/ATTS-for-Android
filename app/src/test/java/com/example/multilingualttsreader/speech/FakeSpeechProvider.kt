package com.example.multilingualttsreader.speech

import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SupportedLocales
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderCapabilities
import com.example.multilingualttsreader.speech.provider.ProviderDescriptor
import com.example.multilingualttsreader.speech.provider.ProviderId
import com.example.multilingualttsreader.speech.provider.ProviderStartResult
import com.example.multilingualttsreader.speech.provider.SpeechControl
import com.example.multilingualttsreader.speech.provider.SpeechDeliveryMode
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import com.example.multilingualttsreader.speech.provider.SpeechRequest
import com.example.multilingualttsreader.speech.provider.SpeechSession
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

class FakeSpeechProvider : SpeechProvider {
    override val descriptor = ProviderDescriptor(ProviderId("fake"), "Fake provider")
    override val capabilities =
        ProviderCapabilities(
            deliveryMode = SpeechDeliveryMode.DIRECT_PLAYBACK,
            supportsMultilingualInput = true,
            supportsSsml = false,
            supportsStreaming = false,
            controls = setOf(SpeechControl.STOP),
        )

    var availability: ProviderAvailability =
        ProviderAvailability.Available(SupportedLocales.all, emptyList())
    var startFailure: ProviderStartResult.Failed? = null
    val preparedLocaleRequests = mutableListOf<Set<LocaleTag>>()
    val requests = mutableListOf<SpeechRequest>()
    val sessions = mutableListOf<FakeSpeechSession>()
    var closeCount = 0

    override suspend fun prepare(requestedLocales: Set<LocaleTag>): ProviderAvailability {
        preparedLocaleRequests += requestedLocales
        return availability
    }

    override suspend fun start(request: SpeechRequest): ProviderStartResult {
        requests += request
        startFailure?.let { return it }
        val session = FakeSpeechSession("fake-${sessions.size}")
        sessions += session
        return ProviderStartResult.Started(session)
    }

    override fun close() {
        closeCount++
    }
}

class FakeSpeechSession(
    override val id: String,
) : SpeechSession {
    private val eventChannel = Channel<SpeechEvent>(Channel.UNLIMITED)
    override val events: Flow<SpeechEvent> = eventChannel.receiveAsFlow()
    var stopCount = 0
        private set
    private var stopped = false

    fun emit(event: SpeechEvent) {
        eventChannel.trySend(event).getOrThrow()
        if (event is SpeechEvent.Completed || event is SpeechEvent.Failed || event is SpeechEvent.Stopped) {
            eventChannel.close()
        }
    }

    override fun stop() {
        if (stopped) return
        stopped = true
        stopCount++
        eventChannel.trySend(SpeechEvent.Stopped)
        eventChannel.close()
    }
}
