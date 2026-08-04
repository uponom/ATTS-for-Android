package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.SourceRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechChunkerTest {
    private val segmenter = DeterministicLanguageSegmenter()
    private val chunker = SpeechChunker()

    @Test
    fun `short document remains one exact chunk`() {
        val document = segmenter.segment("Hello, світ!")

        val chunks = chunker.chunk(document, 100)

        assertEquals(listOf(SourceRange(0, document.originalText.length)), chunks.map { it.sourceRange })
    }

    @Test
    fun `prefers paragraph sentence and whitespace boundaries`() {
        assertEquals("One.\n\n", firstChunk("One.\n\nTwo three", 9))
        assertEquals("One. ", firstChunk("One. Two three", 8))
        assertEquals("One ", firstChunk("One two three", 7))
    }

    @Test
    fun `paragraph marker crossing limit does not hide an earlier boundary`() {
        assertEquals("A\n\n", firstChunk("A\n\n123\n\nrest", 7))
    }

    @Test
    fun `hard split never divides a surrogate pair`() {
        val text = "abc🙂def"
        val document = segmenter.segment(text)
        val chunks = chunker.chunk(document, 4)

        assertEquals("abc", text.substring(chunks.first().sourceRange.start, chunks.first().sourceRange.end))
        assertEquals(text, concatenate(text, chunks))
    }

    @Test
    fun `chunks preserve order limits exact text and segment coverage`() {
        val text = "Я настроил policy.\n\nЯ налаштував доступ für Benutzer. ".repeat(40)
        val document = segmenter.segment(text)
        val chunks = chunker.chunk(document, 80)

        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.sourceRange.length <= 80 })
        assertEquals(text, concatenate(text, chunks))
        chunks.forEach { chunk ->
            assertEquals(
                chunk.sourceRange.start,
                chunk.segments
                    .first()
                    .range.start,
            )
            assertEquals(
                chunk.sourceRange.end,
                chunk.segments
                    .last()
                    .range.end,
            )
            chunk.segments.zipWithNext().forEach { (left, right) ->
                assertEquals(left.range.end, right.range.start)
            }
        }
    }

    @Test
    fun `chunks from a source offset preserve the exact remaining suffix`() {
        val text = "First sentence. Second sentence."
        val startOffset = text.indexOf("Second")
        val chunks = chunker.chunk(segmenter.segment(text), 10, startOffset)

        assertEquals(startOffset, chunks.first().sourceRange.start)
        assertEquals(text.substring(startOffset), concatenate(text, chunks))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `resume offset cannot split a surrogate pair`() {
        val text = "A🙂B"
        chunker.chunk(segmenter.segment(text), 10, startOffset = 2)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects nonpositive maximum`() {
        chunker.chunk(segmenter.segment("text"), 0)
    }

    private fun firstChunk(
        text: String,
        maxLength: Int,
    ): String {
        val range = chunker.chunk(segmenter.segment(text), maxLength).first().sourceRange
        return text.substring(range.start, range.end)
    }

    private fun concatenate(
        text: String,
        chunks: List<SpeechChunk>,
    ): String = chunks.joinToString("") { text.substring(it.sourceRange.start, it.sourceRange.end) }
}
