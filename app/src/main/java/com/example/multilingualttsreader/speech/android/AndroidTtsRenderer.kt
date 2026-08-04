package com.example.multilingualttsreader.speech.android

import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import android.text.style.TtsSpan
import com.example.multilingualttsreader.analysis.SpeechChunk
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.speech.EmojiSpeechFilter
import java.util.Locale

data class RenderedSpeechChunk(
    val spannedText: SpannableString,
    val plainText: String,
    val dominantLocale: LocaleTag,
)

class AndroidTtsRenderer(
    private val emojiSpeechFilter: EmojiSpeechFilter = EmojiSpeechFilter(),
) {
    fun render(
        document: SpeechDocument,
        chunk: SpeechChunk,
        speakEmoji: Boolean,
    ): RenderedSpeechChunk {
        val sourceText =
            document.originalText.substring(
                chunk.sourceRange.start,
                chunk.sourceRange.end,
            )
        val plainText = if (speakEmoji) sourceText else emojiSpeechFilter.filter(sourceText)
        val spannedText = SpannableString(plainText)
        chunk.segments.forEach { segment ->
            spannedText.setSpan(
                LocaleSpan(Locale.forLanguageTag(segment.locale.value)),
                segment.range.start - chunk.sourceRange.start,
                segment.range.end - chunk.sourceRange.start,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        addDecimalSpans(spannedText)
        val dominantSegment =
            chunk.segments.maxBy { segment ->
                document.originalText
                    .substring(segment.range.start, segment.range.end)
                    .count(Char::isLetter)
            }
        return RenderedSpeechChunk(spannedText, plainText, dominantSegment.locale)
    }

    private fun addDecimalSpans(text: SpannableString) {
        DECIMAL_PATTERN.findAll(text).forEach { match ->
            if (match.isPartOfLongerSeparatedNumber(text)) return@forEach
            text.setSpan(
                TtsSpan
                    .DecimalBuilder(
                        match.groupValues[1],
                        match.groupValues[2],
                    ).build(),
                match.range.first,
                match.range.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    private fun MatchResult.isPartOfLongerSeparatedNumber(text: CharSequence): Boolean {
        val before = range.first - 1
        if (before > 0 && text[before] in DECIMAL_SEPARATORS && text[before - 1].isDigit()) return true
        val after = range.last + 1
        return after + 1 < text.length &&
            text[after] in DECIMAL_SEPARATORS &&
            text[after + 1].isDigit()
    }

    private companion object {
        val DECIMAL_PATTERN = Regex("(?<![\\p{L}\\p{N}.,])([+-]?\\d+)[,.](\\d+)(?![\\p{L}\\p{N}])")
        val DECIMAL_SEPARATORS = setOf('.', ',')
    }
}
