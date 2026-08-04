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
}
