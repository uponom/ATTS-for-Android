package com.example.multilingualttsreader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.example.multilingualttsreader.analysis.DeterministicLanguageAnalyzer
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.analysis.LanguageAnalyzer
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.intake.ShareContract
import com.example.multilingualttsreader.intake.SharedTextEnvelope
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.intake.SharedTextExtra
import com.example.multilingualttsreader.speech.FakeSpeechProvider
import com.example.multilingualttsreader.speech.SpeechPhase
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `direct launch remains in no text state`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            harness.viewModel.acceptEnvelope(
                envelope(SharedTextExtra.Missing).copy(action = "android.intent.action.MAIN"),
            )
            advanceUntilIdle()

            assertEquals(SpeechPhase.NO_TEXT, harness.viewModel.uiState.value.speech.phase)
            assertNull(harness.viewModel.uiState.value.speech.document)
            assertNull(harness.viewModel.uiState.value.inputError)
            assertEquals(0, harness.provider.requests.size)
            harness.close()
        }

    @Test
    fun `valid share preserves text and starts speech automatically`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            val exactText = "  Я налаштував policy für Benutzer.\n"

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value(exactText)))
            advanceUntilIdle()

            assertEquals(
                exactText,
                harness.viewModel.uiState.value.speech.document
                    ?.originalText,
            )
            assertEquals(SpeechPhase.INITIALIZING, harness.viewModel.uiState.value.speech.phase)
            assertEquals(
                exactText,
                harness.provider.requests
                    .single()
                    .document.originalText,
            )
            assertNull(harness.viewModel.uiState.value.inputError)
            harness.close()
        }

    @Test
    fun `invalid replacement stops speech and exposes safe input error`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Hello")))
            advanceUntilIdle()
            val firstSession = harness.provider.sessions.single()

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value(" \n\t")))
            advanceUntilIdle()

            assertEquals(1, firstSession.stopCount)
            assertEquals(SharedTextError.EMPTY_TEXT, harness.viewModel.uiState.value.inputError)
            assertEquals(SpeechPhase.STOPPED, harness.viewModel.uiState.value.speech.phase)
            harness.close()
        }

    @Test
    fun `new share replaces the active document and stale session`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Hello")))
            advanceUntilIdle()
            val firstSession = harness.provider.sessions.single()

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Український користувач")))
            advanceUntilIdle()

            assertEquals(1, firstSession.stopCount)
            assertEquals(
                "Український користувач",
                harness.provider.requests
                    .last()
                    .document.originalText,
            )
            assertEquals(
                "Український користувач",
                harness.viewModel.uiState.value.speech.document
                    ?.originalText,
            )
            harness.close()
        }

    @Test
    fun `stop replay and rate actions delegate to coordinator`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Hello")))
            advanceUntilIdle()
            harness.provider.sessions
                .single()
                .emit(SpeechEvent.Started)
            harness.provider.sessions
                .single()
                .emit(SpeechEvent.Progress(SourceRange(2, 5)))
            advanceUntilIdle()

            harness.viewModel.setRate(1.56f)
            advanceUntilIdle()
            assertEquals(
                1.6f,
                harness.provider.requests
                    .last()
                    .rate,
            )
            assertEquals(2, harness.provider.requests.size)
            assertEquals(
                2,
                harness.provider.requests
                    .last()
                    .startOffset,
            )

            harness.viewModel.toggleStopContinue()
            advanceUntilIdle()
            assertEquals(SpeechPhase.STOPPED, harness.viewModel.uiState.value.speech.phase)

            harness.viewModel.toggleStopContinue()
            advanceUntilIdle()
            assertEquals(3, harness.provider.requests.size)
            assertEquals(
                2,
                harness.provider.requests
                    .last()
                    .startOffset,
            )

            harness.viewModel.replay()
            advanceUntilIdle()
            assertEquals(4, harness.provider.requests.size)
            assertEquals(
                0,
                harness.provider.requests
                    .last()
                    .startOffset,
            )
            assertEquals(
                1.6f,
                harness.provider.requests
                    .last()
                    .rate,
            )
            harness.close()
        }

    @Test
    fun `clearing ViewModel closes provider`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Hello")))
            advanceUntilIdle()

            harness.close()

            assertEquals(1, harness.provider.closeCount)
        }

    @Test
    fun `provider failure exposes sanitized clearable diagnostic without source text`() =
        runTest(dispatcher.scheduler) {
            val harness = Harness()
            val privateText = "Private shared text that must not enter diagnostics"
            harness.provider.availability =
                ProviderAvailability.Unavailable(
                    ProviderError(
                        code = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
                        operation = ProviderOperation.LANGUAGE_CHECK,
                        diagnosticCode = "TTS_CONNECTION_UNAVAILABLE",
                        recoveryAttempts = 2,
                    ),
                )

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value(privateText)))
            advanceUntilIdle()

            val diagnostic = checkNotNull(harness.viewModel.uiState.value.lastDiagnostic)
            assertEquals(ProviderErrorCode.TTS_SERVICE_UNAVAILABLE, diagnostic.errorCode)
            assertEquals(2, diagnostic.recoveryAttempts)
            assertEquals(false, diagnostic.asPlainText().contains(privateText))

            harness.viewModel.clearDiagnostic()
            advanceUntilIdle()
            assertNull(harness.viewModel.uiState.value.lastDiagnostic)
            harness.close()
        }

    @Test
    fun `new share replaces pending ML analysis and keeps exact received text visible`() =
        runTest(dispatcher.scheduler) {
            val analyzer = ControlledLanguageAnalyzer()
            val harness = Harness(analyzer)

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("First text")))
            advanceUntilIdle()
            assertEquals("First text", harness.viewModel.uiState.value.receivedText)
            assertEquals(true, harness.viewModel.uiState.value.isAnalyzing)
            assertEquals(0, harness.provider.requests.size)

            harness.viewModel.acceptEnvelope(envelope(SharedTextExtra.Value("Second text")))
            advanceUntilIdle()
            analyzer.complete("Second text")
            advanceUntilIdle()

            assertEquals("Second text", harness.viewModel.uiState.value.receivedText)
            assertEquals(false, harness.viewModel.uiState.value.isAnalyzing)
            assertEquals(
                listOf("Second text"),
                harness.provider.requests.map { it.document.originalText },
            )

            analyzer.complete("First text")
            advanceUntilIdle()
            assertEquals(1, harness.provider.requests.size)
            harness.close()
            assertEquals(1, analyzer.closeCount)
        }

    private fun envelope(extra: SharedTextExtra) =
        SharedTextEnvelope(
            action = ShareContract.ACTION_SEND,
            mimeType = ShareContract.PLAIN_TEXT_MIME_TYPE,
            extraText = extra,
        )

    private class Harness(
        languageAnalyzer: LanguageAnalyzer? = null,
    ) {
        val provider = FakeSpeechProvider()
        val client =
            TestSpeechPlaybackClient(
                provider = provider,
                languageAnalyzer = languageAnalyzer ?: DeterministicLanguageAnalyzer(),
            )
        private val store = ViewModelStore()
        val viewModel =
            ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return ReaderViewModel(client) as T
                    }
                },
            )[ReaderViewModel::class.java]

        fun close() = store.clear()
    }

    private class ControlledLanguageAnalyzer : LanguageAnalyzer {
        private val segmenter = DeterministicLanguageSegmenter()
        private val pending = mutableMapOf<String, CompletableDeferred<SpeechDocument>>()
        var closeCount = 0

        override suspend fun analyze(text: String): SpeechDocument = pending.getOrPut(text) { CompletableDeferred() }.await()

        fun complete(text: String) {
            pending.getOrPut(text) { CompletableDeferred() }.complete(segmenter.segment(text))
        }

        override fun close() {
            closeCount++
        }
    }
}
