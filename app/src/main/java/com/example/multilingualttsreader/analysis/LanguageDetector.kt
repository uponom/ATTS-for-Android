package com.example.multilingualttsreader.analysis

data class LanguagePrediction(
    val languageTag: String,
    val confidence: Float,
) {
    init {
        require(languageTag.isNotBlank()) { "Language tag must not be blank" }
        require(confidence in 0f..1f) { "Language confidence must be between zero and one" }
    }
}

interface LanguageDetector : AutoCloseable {
    suspend fun identifyPossibleLanguages(text: String): List<LanguagePrediction>

    override fun close() = Unit
}
