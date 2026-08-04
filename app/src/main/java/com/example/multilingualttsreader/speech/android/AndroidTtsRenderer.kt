package com.example.multilingualttsreader.speech.android

import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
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
        val dominantSegment =
            chunk.segments.maxBy { segment ->
                document.originalText
                    .substring(segment.range.start, segment.range.end)
                    .count(Char::isLetter)
            }
        return RenderedSpeechChunk(spannedText, plainText, dominantSegment.locale)
    }
}
