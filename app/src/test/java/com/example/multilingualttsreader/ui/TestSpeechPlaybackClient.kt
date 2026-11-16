package com.example.multilingualttsreader.ui

import com.example.multilingualttsreader.analysis.DeterministicLanguageAnalyzer
import com.example.multilingualttsreader.analysis.LanguageAnalyzer
import com.example.multilingualttsreader.intake.SharedTextEnvelope
import com.example.multilingualttsreader.intake.SharedTextExtractor
import com.example.multilingualttsreader.playback.SpeechPlaybackClient
import com.example.multilingualttsreader.playback.SpeechPlaybackController
import com.example.multilingualttsreader.playback.SpeechPlaybackState
import com.example.multilingualttsreader.speech.provider.SpeechProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow

internal class TestSpeechPlaybackClient(
    provider: SpeechProvider,
    languageAnalyzer: LanguageAnalyzer = DeterministicLanguageAnalyzer(),
) : SpeechPlaybackClient {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val extractor = SharedTextExtractor()
    private val controller =
        SpeechPlaybackController(
            provider = provider,
            scope = scope,
            languageAnalyzer = languageAnalyzer,
            analysisDispatcher = Dispatchers.Main.immediate,
        )
    var closeCount = 0
        private set

    override val state: StateFlow<SpeechPlaybackState> = controller.state

    override fun accept(envelope: SharedTextEnvelope) {
        controller.accept(extractor.extract(envelope))
    }

    override fun toggleStopContinue() = controller.toggleStopContinue()

    override fun replay() = controller.replay()

    override fun setRate(rate: Float) = controller.setRate(rate)

    override fun clearDiagnostic() = controller.clearDiagnostic()

    override fun close() {
        closeCount++
        controller.close()
        scope.cancel()
    }
}
