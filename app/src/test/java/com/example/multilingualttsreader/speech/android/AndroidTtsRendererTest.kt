package com.example.multilingualttsreader.speech.android

import android.text.Spanned
import android.text.style.LocaleSpan
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.analysis.SpeechChunker
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidTtsRendererTest {
    @Test
    fun `renders exact text with Russian and Ukrainian locale spans`() {
        val text = "Я настроил. Я налаштував доступ."
        val document = DeterministicLanguageSegmenter().segment(text)
        val chunk = SpeechChunker().chunk(document, 100).single()

        val rendered = AndroidTtsRenderer().render(document, chunk, speakEmoji = false)

        assertEquals(text, rendered.plainText)
        assertEquals(text, rendered.spannedText.toString())
        val spans = rendered.spannedText.getSpans(0, text.length, LocaleSpan::class.java)
        assertEquals(listOf("ru-RU", "uk-UA"), spans.map { requireNotNull(it.locale).toLanguageTag() })
        spans.forEachIndexed { index, span ->
            assertEquals(document.segments[index].range.start, rendered.spannedText.getSpanStart(span))
            assertEquals(document.segments[index].range.end, rendered.spannedText.getSpanEnd(span))
            assertEquals(Spanned.SPAN_EXCLUSIVE_EXCLUSIVE, rendered.spannedText.getSpanFlags(span))
        }
    }

    @Test
    fun `keeps source offsets while suppressing emoji by default`() {
        val text = "Hello 🙂 world!"
        val document = DeterministicLanguageSegmenter().segment(text)
        val chunk = SpeechChunker().chunk(document, 100).single()

        val silentEmoji = AndroidTtsRenderer().render(document, chunk, speakEmoji = false)
        val spokenEmoji = AndroidTtsRenderer().render(document, chunk, speakEmoji = true)

        assertEquals("Hello    world!", silentEmoji.plainText)
        assertEquals(text.length, silentEmoji.plainText.length)
        assertEquals(text, spokenEmoji.plainText)
    }
}
