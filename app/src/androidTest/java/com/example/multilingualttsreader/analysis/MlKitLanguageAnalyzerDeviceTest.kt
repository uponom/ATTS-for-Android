package com.example.multilingualttsreader.analysis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.multilingualttsreader.analysis.mlkit.MlKitLanguageDetector
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MlKitLanguageAnalyzerDeviceTest {
    @Test
    fun detectsEnglishTechnicalPhrasesInsideRussianText() =
        runBlocking {
            val source =
                "После создания открыть проект в Android Studio и проверить сборку и Share Sheet"
            val analyzer = MlLanguageAnalyzer(MlKitLanguageDetector())

            try {
                val document = analyzer.analyze(source)

                assertEquals(
                    listOf("Android Studio", "Share Sheet"),
                    document.segments
                        .filter { it.locale.value == "en-US" }
                        .map { source.substring(it.range.start, it.range.end).trim() },
                )
                assertEquals(source, document.originalText)
                assertEquals(
                    source.length,
                    document.segments
                        .last()
                        .range.end,
                )
            } finally {
                analyzer.close()
            }
        }

    @Test
    fun keepsAmbiguousRussianWordsInTheirRussianContext() =
        runBlocking {
            val source =
                "Assassin's Creed IV Black Flag Resynced получила крупный патч: " +
                    "Ubisoft добавила функцию, о которой просили многие игроки"
            val russianTailStart = source.indexOf("добавила")
            val analyzer = MlLanguageAnalyzer(MlKitLanguageDetector())

            try {
                val document = analyzer.analyze(source)

                assertEquals(
                    listOf("ru-RU"),
                    document.segments
                        .filter { it.range.end > russianTailStart }
                        .map { it.locale.value }
                        .distinct(),
                )
                assertEquals(source, document.originalText)
            } finally {
                analyzer.close()
            }
        }

    @Test
    fun keepsAnAmbiguousCyrillicSentenceRussian() =
        runBlocking {
            val source = "После создания открыть проект и проверить сборку приложения"
            val analyzer = MlLanguageAnalyzer(MlKitLanguageDetector())

            try {
                val document = analyzer.analyze(source)

                assertEquals(listOf("ru-RU"), document.segments.map { it.locale.value })
                assertEquals(source, document.originalText)
                assertEquals(
                    source.length,
                    document.segments
                        .last()
                        .range.end,
                )
            } finally {
                analyzer.close()
            }
        }

    @Test
    fun keepsAnAmbiguousCyrillicSentenceUkrainian() =
        runBlocking {
            val source = "Це новий проект, але його треба перевірити перед запуском"
            val analyzer = MlLanguageAnalyzer(MlKitLanguageDetector())

            try {
                val document = analyzer.analyze(source)

                assertEquals(listOf("uk-UA"), document.segments.map { it.locale.value })
                assertEquals(source, document.originalText)
                assertEquals(
                    source.length,
                    document.segments
                        .last()
                        .range.end,
                )
            } finally {
                analyzer.close()
            }
        }

    @Test
    fun preservesASupportedUkrainianPhraseAtQuoteBoundaries() =
        runBlocking {
            val source = "Это фраза: «перша мова»; потом текст"
            val analyzer = MlLanguageAnalyzer(MlKitLanguageDetector())

            try {
                val document = analyzer.analyze(source)

                assertEquals(
                    listOf("ru-RU", "uk-UA", "ru-RU"),
                    document.segments.map { it.locale.value },
                )
                val ukrainianSegment = document.segments.single { it.locale.value == "uk-UA" }
                assertTrue(
                    source
                        .substring(ukrainianSegment.range.start, ukrainianSegment.range.end)
                        .contains("перша мова"),
                )
                assertEquals(source, document.originalText)
            } finally {
                analyzer.close()
            }
        }

    @Test
    fun identifiesTheQuotedUkrainianPhraseAsUkrainianEvidence() =
        runBlocking {
            val detector = MlKitLanguageDetector()

            try {
                val prediction =
                    detector
                        .identifyPossibleLanguages("перша мова")
                        .maxBy { it.confidence }

                assertEquals("uk", prediction.languageTag.substringBefore('-'))
            } finally {
                detector.close()
            }
        }
}
