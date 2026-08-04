package com.example.multilingualttsreader.speech.android

import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import com.example.multilingualttsreader.analysis.SpeechChunk
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SpeechDocument
import java.util.Locale

data class RenderedSpeechChunk(
    val spannedText: SpannableString,
    val plainText: String,
    val dominantLocale: LocaleTag,
)

class AndroidTtsRenderer {
    fun render(
        document: SpeechDocument,
        chunk: SpeechChunk,
    ): RenderedSpeechChunk {
        val plainText =
            document.originalText.substring(
                chunk.sourceRange.start,
                chunk.sourceRange.end,
            )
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
