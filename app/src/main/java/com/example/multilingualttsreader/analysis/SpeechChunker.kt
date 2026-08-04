package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.domain.SpeechSegment

data class SpeechChunk(
    val sourceRange: SourceRange,
    val segments: List<SpeechSegment>,
)

class SpeechChunker {
    fun chunk(
        document: SpeechDocument,
        maxLength: Int,
        startOffset: Int = 0,
    ): List<SpeechChunk> {
        require(maxLength > 0) { "Maximum chunk length must be positive" }
        require(startOffset in document.originalText.indices) {
            "Chunk start must be inside the source text"
        }
        require(
            startOffset == 0 ||
                !(
                    Character.isHighSurrogate(document.originalText[startOffset - 1]) &&
                        Character.isLowSurrogate(document.originalText[startOffset])
                ),
        ) { "Chunk start must not split a Unicode code point" }
        val result = mutableListOf<SpeechChunk>()
        var start = startOffset
        while (start < document.originalText.length) {
            val end = chooseEnd(document.originalText, start, maxLength)
            val range = SourceRange(start, end)
            val segments =
                document.segments.mapNotNull { segment ->
                    segment.range.intersection(range)?.let { intersection ->
                        segment.copy(range = intersection)
                    }
                }
            result += SpeechChunk(range, segments)
            start = end
        }
        return result
    }

    private fun chooseEnd(
        text: String,
        start: Int,
        maxLength: Int,
    ): Int {
        val hardLimit = minOf(start + maxLength, text.length)
        if (hardLimit == text.length) return hardLimit

        paragraphBoundary(text, start, hardLimit)?.let { return it }
        characterBoundary(text, start, hardLimit, '\n')?.let { return it }
        sentenceBoundary(text, start, hardLimit)?.let { return it }
        whitespaceBoundary(text, start, hardLimit)?.let { return it }
        return safeHardBoundary(text, start, hardLimit)
    }

    private fun paragraphBoundary(
        text: String,
        start: Int,
        limit: Int,
    ): Int? {
        val index = text.lastIndexOf("\n\n", startIndex = limit - 2)
        return (index + 2).takeIf { index >= start && it > start && it <= limit }
    }

    private fun characterBoundary(
        text: String,
        start: Int,
        limit: Int,
        boundaryCharacter: Char,
    ): Int? {
        val index = text.lastIndexOf(boundaryCharacter, startIndex = limit - 1)
        return (index + 1).takeIf { index >= start && it > start }
    }

    private fun sentenceBoundary(
        text: String,
        start: Int,
        limit: Int,
    ): Int? {
        for (index in limit - 1 downTo start) {
            if (text[index] in SENTENCE_ENDINGS) {
                var end = index + 1
                while (end < limit && (text[end] in CLOSING_PUNCTUATION || text[end].isWhitespace())) {
                    end++
                }
                return end
            }
        }
        return null
    }

    private fun whitespaceBoundary(
        text: String,
        start: Int,
        limit: Int,
    ): Int? {
        for (index in limit - 1 downTo start) {
            if (text[index].isWhitespace()) return index + 1
        }
        return null
    }

    private fun safeHardBoundary(
        text: String,
        start: Int,
        limit: Int,
    ): Int {
        var boundary = limit
        if (
            boundary < text.length &&
            boundary > start &&
            Character.isHighSurrogate(text[boundary - 1]) &&
            Character.isLowSurrogate(text[boundary])
        ) {
            boundary--
        }
        if (boundary > start && boundary < text.length && text[boundary - 1] == '\r' && text[boundary] == '\n') {
            boundary--
        }
        return if (boundary > start) boundary else limit
    }

    private companion object {
        val SENTENCE_ENDINGS = setOf('.', '!', '?', '。', '！', '？')
        val CLOSING_PUNCTUATION = setOf('"', '\'', '”', '’', ')', ']', '}')
    }
}
