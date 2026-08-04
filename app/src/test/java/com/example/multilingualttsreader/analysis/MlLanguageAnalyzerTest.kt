package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.DetectionReason
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MlLanguageAnalyzerTest {
    @Test
    fun `uses ML predictions for exact mixed language ranges`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "привет" to predictions("ru", 0.91f),
                            "hello" to predictions("en", 0.95f),
                            "hallo" to predictions("de", 0.88f),
                        ),
                )
            val source = "привет hello hallo вітаю"

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(source, document.originalText)
            assertEquals(
                listOf("ru-RU", "en-US", "de-DE", "uk-UA"),
                document.segments.map { it.locale.value },
            )
            assertEquals(
                source.indices.last + 1,
                document.segments
                    .last()
                    .range.end,
            )
            assertTrue(document.segments.take(3).all { DetectionReason.ML_LANGUAGE_ID in it.reasons })
            assertEquals(listOf("привет", "hello", "hallo"), detector.calls)
        }

    @Test
    fun `rejects unsupported and low confidence results in favor of deterministic fallback`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "policy" to predictions("es", 0.92f),
                            "benutzer" to predictions("de", 0.20f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze("policy Benutzer")

            assertEquals(listOf("en-US", "de-DE"), document.segments.map { it.locale.value })
            assertTrue(document.segments.all { DetectionReason.ML_FALLBACK in it.reasons })
        }

    @Test
    fun `uses nearby same script context for an ambiguous short token`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "the" to predictions("en", 0.9f),
                            "und" to predictions("und", 1f),
                            "the und policy" to predictions("de", 0.8f),
                            "policy" to predictions("en", 0.9f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze("the und policy")

            assertEquals(listOf("en-US", "de-DE", "en-US"), document.segments.map { it.locale.value })
            assertTrue("the und policy" in detector.calls)
        }

    @Test
    fun `uses a same script phrase to resolve ambiguous technical terms`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "share sheet" to predictions("en", 0.91f),
                        ),
                )
            val source =
                "После создания открыть проект в Android Studio и проверить сборку и Share Sheet"

            val document = MlLanguageAnalyzer(detector).analyze(source)

            val englishRanges =
                document.segments
                    .filter { it.locale.value == "en-US" }
                    .map { source.substring(it.range.start, it.range.end).trim() }
            assertEquals(listOf("Android Studio", "Share Sheet"), englishRanges)
            assertEquals(1, detector.calls.count { it.equals("Share Sheet", ignoreCase = true) })
            assertEquals(source, document.originalText)
            assertEquals(
                source.length,
                document.segments
                    .last()
                    .range.end,
            )
        }

    @Test
    fun `caches repeated token inference`() =
        runTest {
            val detector = FakeLanguageDetector(mapOf("hello" to predictions("en", 0.9f)))

            MlLanguageAnalyzer(detector).analyze("hello hello hello")

            assertEquals(1, detector.calls.count { it == "hello" })
        }

    @Test
    fun `falls back after detector failure and closes detector`() =
        runTest {
            val detector = FakeLanguageDetector(failure = IllegalStateException("sanitized test failure"))
            val analyzer = MlLanguageAnalyzer(detector)

            val document = analyzer.analyze("Conditional policy für Benutzer")
            analyzer.close()

            assertEquals(listOf("en-US", "de-DE"), document.segments.map { it.locale.value })
            assertEquals(1, detector.calls.size)
            assertEquals(1, detector.closeCount)
        }

    private fun predictions(
        languageTag: String,
        confidence: Float,
    ) = listOf(LanguagePrediction(languageTag, confidence))
}

private class FakeLanguageDetector(
    private val predictions: Map<String, List<LanguagePrediction>> = emptyMap(),
    private val failure: RuntimeException? = null,
) : LanguageDetector {
    val calls = mutableListOf<String>()
    var closeCount = 0

    override suspend fun identifyPossibleLanguages(text: String): List<LanguagePrediction> {
        calls += text
        failure?.let { throw it }
        return predictions[text.lowercase()] ?: listOf(LanguagePrediction("und", 1f))
    }

    override fun close() {
        closeCount++
    }
}
