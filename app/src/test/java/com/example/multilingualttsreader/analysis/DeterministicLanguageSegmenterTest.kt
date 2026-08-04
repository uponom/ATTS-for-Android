package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.DetectionReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeterministicLanguageSegmenterTest {
    private val segmenter = DeterministicLanguageSegmenter()

    @Test
    fun `detects pure Russian and Ukrainian`() {
        assertLocales("Я настроил доступа для пользователей.", "ru-RU")
        assertLocales("Я налаштував доступу для користувачів.", "uk-UA")
    }

    @Test
    fun `unique Cyrillic characters distinguish Ukrainian and Russian`() {
        val document = segmenter.segment("їжак ёлка")

        assertEquals(listOf("uk-UA", "ru-RU"), document.segments.map { it.locale.value })
        assertTrue(document.segments[0].reasons.contains(DetectionReason.UKRAINIAN_UNIQUE_CHARACTER))
        assertTrue(document.segments[1].reasons.contains(DetectionReason.RUSSIAN_UNIQUE_CHARACTER))
    }

    @Test
    fun `ambiguous Cyrillic words inherit nearest context preferring left`() {
        val document = segmenter.segment("налаштував політика настроил")

        assertEquals(
            "uk-UA",
            document.segments
                .first()
                .locale.value,
        )
        assertEquals(
            "ru-RU",
            document.segments
                .last()
                .locale.value,
        )
        assertEquals(
            "налаштував політика ",
            document.originalText.substring(
                document.segments
                    .first()
                    .range.start,
                document.segments
                    .first()
                    .range.end,
            ),
        )
    }

    @Test
    fun `detects English and German context without splitting punctuation`() {
        val document = segmenter.segment("Conditional Access policy für externe Benutzer.")

        assertEquals(listOf("en-US", "de-DE"), document.segments.map { it.locale.value })
        assertEquals("Conditional Access policy ", source(document, 0))
        assertEquals("für externe Benutzer.", source(document, 1))
    }

    @Test
    fun `four language example preserves exact text and offsets`() {
        val text = "Я настроил policy. Я налаштував доступ für Benutzer 🙂"
        val document = segmenter.segment(text)

        assertEquals(text, document.originalText)
        assertEquals(text, document.segments.joinToString("") { text.substring(it.range.start, it.range.end) })
        assertEquals(
            0,
            document.segments
                .first()
                .range.start,
        )
        assertEquals(
            text.length,
            document.segments
                .last()
                .range.end,
        )
        assertEquals(setOf("ru-RU", "uk-UA", "en-US", "de-DE"), document.segments.map { it.locale.value }.toSet())
    }

    @Test
    fun `unknown acronyms use nearby Latin language and default to English`() {
        assertLocales("API", "en-US")
        val document = segmenter.segment("für API Benutzer")
        assertEquals(listOf("de-DE"), document.segments.map { it.locale.value })
    }

    @Test
    fun `neutral-only input defaults to English and keeps emoji pair intact`() {
        val text = "123 🙂 !!!"
        val document = segmenter.segment(text)

        assertLocales(text, "en-US")
        assertEquals(
            text.length,
            document.segments
                .single()
                .range.end,
        )
    }

    private fun assertLocales(
        text: String,
        vararg expected: String,
    ) {
        assertEquals(expected.toList(), segmenter.segment(text).segments.map { it.locale.value })
    }

    private fun source(
        document: com.example.multilingualttsreader.domain.SpeechDocument,
        index: Int,
    ): String = document.originalText.substring(document.segments[index].range.start, document.segments[index].range.end)
}
