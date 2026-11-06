package com.example.multilingualttsreader.speech

import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SupportedLocales
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderStartResult
import com.example.multilingualttsreader.speech.provider.ProviderWarning
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechCoordinatorTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val provider = FakeSpeechProvider()
    private val coordinator = SpeechCoordinator(provider, scope)
    private val segmenter = DeterministicLanguageSegmenter()

    @Test
    fun `starts automatically and completes from provider events`() {
        coordinator.speak(segmenter.segment("Hello world"))
        scope.advanceUntilIdle()

        assertEquals(SpeechPhase.INITIALIZING, coordinator.state.value.phase)
        provider.sessions.single().emit(SpeechEvent.Started)
        scope.advanceUntilIdle()
        assertEquals(SpeechPhase.SPEAKING, coordinator.state.value.phase)

        provider.sessions.single().emit(SpeechEvent.Completed)
        scope.advanceUntilIdle()
        assertEquals(SpeechPhase.COMPLETED, coordinator.state.value.phase)
        assertEquals("Hello world".length, coordinator.state.value.position)
        assertNull(coordinator.state.value.error)
    }

    @Test
    fun `reports provider preparation start and missing locale errors`() {
        provider.availability =
            ProviderAvailability.Unavailable(ProviderError(ProviderErrorCode.INITIALIZATION_FAILED))
        coordinator.speak(segmenter.segment("Hello"))
        scope.advanceUntilIdle()
        assertEquals(
            ProviderErrorCode.INITIALIZATION_FAILED,
            coordinator.state.value.error
                ?.code,
        )

        provider.availability = ProviderAvailability.Available(setOf(SupportedLocales.Russian), emptyList())
        coordinator.speak(segmenter.segment("Hello"))
        scope.advanceUntilIdle()
        assertEquals(
            ProviderErrorCode.LOCALE_NOT_SUPPORTED,
            coordinator.state.value.error
                ?.code,
        )

        provider.availability = ProviderAvailability.Available(SupportedLocales.all, emptyList())
        provider.startFailure = ProviderStartResult.Failed(ProviderError(ProviderErrorCode.REQUEST_REJECTED))
        coordinator.speak(segmenter.segment("Hello"))
        scope.advanceUntilIdle()
        assertEquals(
            ProviderErrorCode.REQUEST_REJECTED,
            coordinator.state.value.error
                ?.code,
        )
    }

    @Test
    fun `reports missing Ukrainian locale explicitly`() {
        provider.availability =
            ProviderAvailability.Available(SupportedLocales.all - SupportedLocales.Ukrainian, emptyList())

        coordinator.speak(segmenter.segment("Український користувач"))
        scope.advanceUntilIdle()

        assertEquals(
            setOf(SupportedLocales.Ukrainian),
            coordinator.state.value.error
                ?.affectedLocales,
        )
    }

    @Test
    fun `stop is idempotent and retains document`() {
        val document = segmenter.segment("Hello")
        coordinator.speak(document)
        scope.advanceUntilIdle()
        val session = provider.sessions.single()

        coordinator.stop()
        coordinator.stop()
        scope.advanceUntilIdle()

        assertEquals(1, session.stopCount)
        assertEquals(SpeechPhase.STOPPED, coordinator.state.value.phase)
        assertEquals(document, coordinator.state.value.document)
    }

    @Test
    fun `replay starts a new session with the same document`() {
        val document = segmenter.segment("Hello")
        coordinator.speak(document)
        scope.advanceUntilIdle()
        coordinator.stop()

        coordinator.replay()
        scope.advanceUntilIdle()

        assertEquals(2, provider.requests.size)
        assertEquals(document, provider.requests.last().document)
        assertEquals(0, provider.requests.last().startOffset)
    }

    @Test
    fun `rate is clamped rounded and restarts from current range`() {
        coordinator.speak(segmenter.segment("Hello world"))
        scope.advanceUntilIdle()
        provider.sessions.single().emit(SpeechEvent.Started)
        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(6, 11)))
        scope.advanceUntilIdle()

        coordinator.setRate(1.56f)
        scope.advanceUntilIdle()

        assertEquals(1.6f, coordinator.state.value.rate)
        assertEquals(1, provider.sessions.first().stopCount)
        assertEquals(1.6f, provider.requests.last().rate)
        assertEquals(6, provider.requests.last().startOffset)

        coordinator.setRate(9f)
        scope.advanceUntilIdle()
        assertEquals(2f, coordinator.state.value.rate)
    }

    @Test
    fun `stop and continue resume from current range while replay resets`() {
        val document = segmenter.segment("First second third")
        coordinator.speak(document)
        scope.advanceUntilIdle()
        provider.sessions.single().emit(SpeechEvent.Started)
        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(6, 12)))
        scope.advanceUntilIdle()

        coordinator.toggleStopContinue()
        scope.advanceUntilIdle()
        assertEquals(SpeechPhase.STOPPED, coordinator.state.value.phase)
        assertEquals(6, coordinator.state.value.position)

        coordinator.toggleStopContinue()
        scope.advanceUntilIdle()
        assertEquals(6, provider.requests.last().startOffset)

        coordinator.replay()
        scope.advanceUntilIdle()
        assertEquals(0, provider.requests.last().startOffset)
    }

    @Test
    fun `continue prepares only locales that remain after the retained position`() {
        val document = segmenter.segment("English text. Русский текст.")
        val russianStart = document.originalText.indexOf("Русский")
        coordinator.speak(document)
        scope.advanceUntilIdle()
        provider.sessions.single().emit(SpeechEvent.Started)
        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(russianStart, document.originalText.length)))
        scope.advanceUntilIdle()

        coordinator.stop()
        coordinator.continueSpeech()
        scope.advanceUntilIdle()

        assertEquals(
            setOf(SupportedLocales.EnglishUnitedStates, SupportedLocales.Russian),
            provider.preparedLocaleRequests.first(),
        )
        assertEquals(setOf(SupportedLocales.Russian), provider.preparedLocaleRequests.last())
        assertEquals(SpeechStartReason.CONTINUE, coordinator.state.value.startReason)
    }

    @Test
    fun `replacement ignores stale events and keeps latest document`() {
        val first = segmenter.segment("Hello")
        val second = segmenter.segment("Налаштував доступ")
        coordinator.speak(first)
        scope.advanceUntilIdle()
        val oldSession = provider.sessions.single()
        oldSession.emit(SpeechEvent.Progress(SourceRange(1, 3)))
        oldSession.emit(SpeechEvent.Completed)

        coordinator.speak(second)
        scope.advanceUntilIdle()

        assertEquals(second, coordinator.state.value.document)
        assertEquals(SpeechPhase.INITIALIZING, coordinator.state.value.phase)
        assertEquals(0, coordinator.state.value.position)
    }

    @Test
    fun `invalid provider progress cannot create a surrogate split resume offset`() {
        coordinator.speak(segmenter.segment("A🙂B"))
        scope.advanceUntilIdle()

        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(2, 3)))
        scope.advanceUntilIdle()

        assertEquals(0, coordinator.state.value.position)
    }

    @Test
    fun `warning and failure update current state`() {
        coordinator.speak(segmenter.segment("Hello"))
        scope.advanceUntilIdle()
        val session = provider.sessions.single()

        session.emit(SpeechEvent.Warning(ProviderWarning.DEGRADED_TO_SINGLE_LOCALE))
        session.emit(SpeechEvent.Failed(ProviderError(ProviderErrorCode.SYNTHESIS_FAILED)))
        scope.advanceUntilIdle()

        assertEquals(ProviderWarning.DEGRADED_TO_SINGLE_LOCALE, coordinator.state.value.warning)
        assertEquals(SpeechPhase.ERROR, coordinator.state.value.phase)
    }

    @Test
    fun `close stops current session and closes provider once`() {
        coordinator.speak(segmenter.segment("Hello"))
        scope.advanceUntilIdle()

        coordinator.close()
        coordinator.close()

        assertEquals(1, provider.sessions.single().stopCount)
        assertEquals(1, provider.closeCount)
    }
}
