package com.example.multilingualttsreader.analysis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.multilingualttsreader.analysis.mlkit.MlKitLanguageDetector
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
