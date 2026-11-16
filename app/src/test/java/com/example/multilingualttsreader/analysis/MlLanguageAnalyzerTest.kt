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
            assertEquals(listOf("привет", "hello", "hallo"), detector.calls.take(3))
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
    fun `smooths an isolated ambiguous Ukrainian prediction inside Russian context`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "добавила" to predictions("ru", 0.91f),
                            "функцию" to predictions("ru", 0.93f),
                            "о" to predictions("ru", 0.72f),
                            "которой" to predictions("ru", 0.9f),
                            "просили" to predictions("uk", 0.88f),
                            "многие" to predictions("ru", 0.94f),
                            "игроки" to predictions("ru", 0.9f),
                            sourceCyrillic("добавила функцию, о которой просили многие игроки") to
                                predictions("ru", 0.96f),
                        ),
                )
            val source = "добавила функцию, о которой просили многие игроки"

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
            assertEquals(source, document.originalText)
        }

    @Test
    fun `suppresses an isolated dictionary marker inside a Russian sentence`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "это" to predictions("ru", 0.95f),
                            "але" to predictions("uk", 0.91f),
                            "потом" to predictions("ru", 0.92f),
                            "это але потом" to predictions("ru", 0.95f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze("это але потом")

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
        }

    @Test
    fun `preserves an isolated switch with unique character evidence`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "это" to predictions("ru", 0.95f),
                            "слово" to predictions("ru", 0.9f),
                            "потом" to predictions("ru", 0.92f),
                            "это слово українське потом" to predictions("ru", 0.93f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze("это слово українське потом")

            assertEquals(listOf("ru-RU", "uk-UA", "ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.UKRAINIAN_UNIQUE_CHARACTER in document.segments[1].reasons)
        }

    @Test
    fun `preserves a strongly supported multiword island at quote boundaries`() =
        runTest {
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "это" to predictions("ru", 0.95f),
                            "перша" to predictions("uk", 0.87f),
                            "мова" to predictions("uk", 0.89f),
                            "потом" to predictions("ru", 0.92f),
                            "текст" to predictions("ru", 0.9f),
                            "это перша мова потом текст" to predictions("ru", 0.93f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze("это: «перша мова»; потом текст")

            assertEquals(listOf("ru-RU", "uk-UA", "ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.ML_LANGUAGE_ID in document.segments[1].reasons)
        }

    @Test
    fun `uses quote phrase evidence when isolated token predictions are wrong`() =
        runTest {
            val source = "Это фраза: «перша мова»; потом текст"
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "это" to predictions("ru", 0.95f),
                            "фраза" to predictions("ru", 0.9f),
                            "перша" to predictions("ru", 0.62f),
                            "мова" to predictions("ru", 0.64f),
                            "потом" to predictions("ru", 0.92f),
                            "текст" to predictions("ru", 0.9f),
                            "перша мова" to predictions("uk", 0.9f),
                            sourceCyrillic(source) to predictions("ru", 0.94f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU", "uk-UA", "ru-RU"), document.segments.map { it.locale.value })
            assertTrue("перша мова" in detector.calls)
            assertEquals(source, document.originalText)
        }

    @Test
    fun `suppresses a two word Ukrainian ML island in a Russian sentence`() =
        runTest {
            val source = "Мы открыли проект и проверили готовую сборку"
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "мы" to predictions("ru", 0.92f),
                            "открыли" to predictions("ru", 0.91f),
                            "проект" to predictions("ru", 0.9f),
                            "и" to predictions("ru", 0.98f),
                            "проверили" to predictions("uk", 0.88f),
                            "готовую" to predictions("uk", 0.86f),
                            "сборку" to predictions("ru", 0.9f),
                            sourceCyrillic(source) to predictions("ru", 0.97f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
            assertEquals(source, document.originalText)
        }

    @Test
    fun `suppresses a three word Ukrainian ML island in a Russian sentence`() =
        runTest {
            val source = "Мы проверили новую готовую версию приложения сегодня"
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "проверили" to predictions("ru", 0.91f),
                            "новую" to predictions("uk", 0.88f),
                            "готовую" to predictions("uk", 0.87f),
                            "версию" to predictions("uk", 0.86f),
                            "приложения" to predictions("ru", 0.92f),
                            "сегодня" to predictions("ru", 0.9f),
                            sourceCyrillic(source) to predictions("ru", 0.97f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
            assertEquals(source, document.originalText)
        }

    @Test
    fun `suppresses a two word Russian ML island in a Ukrainian sentence`() =
        runTest {
            val source = "Це новий проект але його треба перевірити"
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "це" to predictions("uk", 0.94f),
                            "новий" to predictions("uk", 0.9f),
                            "проект" to predictions("uk", 0.87f),
                            "але" to predictions("uk", 0.96f),
                            "його" to predictions("ru", 0.86f),
                            "треба" to predictions("ru", 0.85f),
                            sourceCyrillic(source) to predictions("uk", 0.97f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("uk-UA"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
            assertEquals(source, document.originalText)
        }

    @Test
    fun `uses sentence context when token Russian and Ukrainian scores are close`() =
        runTest {
            val source = "Мы закончили работу сегодня"
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "мы" to predictions("ru", 0.9f),
                            "закончили" to predictions("ru", 0.88f),
                            "работу" to
                                predictions(
                                    "uk" to 0.51f,
                                    "ru" to 0.49f,
                                ),
                            "сегодня" to predictions("ru", 0.91f),
                            sourceCyrillic(source) to predictions("ru", 0.96f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(DetectionReason.SENTENCE_CONTEXT_SMOOTHED in document.segments.single().reasons)
        }

    @Test
    fun `resets Cyrillic context at a sentence boundary`() =
        runTest {
            val source = "Это полностью русский текст. Це повністю український текст."
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "это" to predictions("ru", 0.98f),
                            "полностью" to predictions("ru", 0.91f),
                            "русский" to predictions("ru", 0.95f),
                            "текст" to predictions("ru", 0.7f),
                            "это полностью русский текст" to predictions("ru", 0.98f),
                            "це" to predictions("uk", 0.98f),
                            "повністю" to predictions("uk", 0.95f),
                            "український" to predictions("uk", 0.99f),
                            "це повністю український текст" to predictions("uk", 0.98f),
                        ),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU", "uk-UA"), document.segments.map { it.locale.value })
            assertEquals(source, document.originalText)
        }

    @Test
    fun `caches repeated token inference`() =
        runTest {
            val detector = FakeLanguageDetector(mapOf("hello" to predictions("en", 0.9f)))

            MlLanguageAnalyzer(detector).analyze("hello hello hello")

            assertEquals(1, detector.calls.count { it == "hello" })
        }

    @Test
    fun `bounds unique ML requests and falls back for the remainder`() =
        runTest {
            val detector = FakeLanguageDetector()
            val analyzer = MlLanguageAnalyzer(detector, maxPredictionCacheEntries = 2)
            val source = "alpha beta gamma delta"

            val document = analyzer.analyze(source)

            assertEquals(2, detector.calls.size)
            assertEquals(source, document.originalText)
            assertEquals(
                source.length,
                document.segments
                    .last()
                    .range.end,
            )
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

    @Test
    fun `keeps token decisions when sentence prior detection fails`() =
        runTest {
            val source = "Мы закончили работу"
            val sentenceSample = sourceCyrillic(source)
            val detector =
                FakeLanguageDetector(
                    predictions =
                        mapOf(
                            "закончили" to predictions("ru", 0.91f),
                            "работу" to predictions("ru", 0.9f),
                        ),
                    failingSamples = setOf(sentenceSample),
                )

            val document = MlLanguageAnalyzer(detector).analyze(source)

            assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
            assertTrue(sentenceSample in detector.calls)
            assertEquals(source, document.originalText)
        }

    private fun predictions(
        languageTag: String,
        confidence: Float,
    ) = predictions(languageTag to confidence)

    private fun predictions(vararg values: Pair<String, Float>) =
        values.map { (languageTag, confidence) -> LanguagePrediction(languageTag, confidence) }

    private fun sourceCyrillic(source: String): String =
        source
            .split(Regex("[^\\p{IsCyrillic}]+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

private class FakeLanguageDetector(
    private val predictions: Map<String, List<LanguagePrediction>> = emptyMap(),
    private val failure: RuntimeException? = null,
    private val failingSamples: Set<String> = emptySet(),
) : LanguageDetector {
    val calls = mutableListOf<String>()
    var closeCount = 0

    override suspend fun identifyPossibleLanguages(text: String): List<LanguagePrediction> {
        calls += text
        failure?.let { throw it }
        if (failingSamples.any { it.equals(text, ignoreCase = true) }) {
            throw IllegalStateException("Sanitized sample-specific failure")
        }
        return predictions.entries
            .firstOrNull { (sample) -> sample.equals(text, ignoreCase = true) }
            ?.value
            ?: listOf(LanguagePrediction("und", 1f))
    }

    override fun close() {
        closeCount++
    }
}
