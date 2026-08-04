package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.SpeechDocument

fun interface LanguageAnalyzer : AutoCloseable {
    suspend fun analyze(text: String): SpeechDocument

    override fun close() = Unit
}

class DeterministicLanguageAnalyzer(
    private val segmenter: DeterministicLanguageSegmenter = DeterministicLanguageSegmenter(),
) : LanguageAnalyzer {
    override suspend fun analyze(text: String): SpeechDocument = segmenter.segment(text)
}
