package com.example.multilingualttsreader.domain

enum class DetectionConfidence {
    LOW,
    MEDIUM,
    HIGH,
}

enum class DetectionReason {
    UKRAINIAN_UNIQUE_CHARACTER,
    RUSSIAN_UNIQUE_CHARACTER,
    UKRAINIAN_WORD,
    RUSSIAN_WORD,
    GERMAN_UNIQUE_CHARACTER,
    GERMAN_WORD,
    ENGLISH_WORD,
    CONTEXT_INHERITED,
    NEUTRAL_INHERITED,
    DEFAULT_RUSSIAN,
    DEFAULT_ENGLISH,
    ML_LANGUAGE_ID,
    ML_FALLBACK,
    SENTENCE_CONTEXT_SMOOTHED,
}

data class SpeechSegment(
    val range: SourceRange,
    val locale: LocaleTag,
    val confidence: DetectionConfidence,
    val reasons: Set<DetectionReason>,
) {
    init {
        require(range.length > 0) { "Speech segment must not be empty" }
        require(reasons.isNotEmpty()) { "Speech segment requires detection evidence" }
    }
}

data class SpeechDocument(
    val originalText: String,
    val segments: List<SpeechSegment>,
) {
    init {
        require(originalText.isNotEmpty()) { "Speech document must not be empty" }
        require(segments.isNotEmpty()) { "Speech document requires segments" }
        require(segments.first().range.start == 0) { "Segments must start at zero" }
        require(segments.last().range.end == originalText.length) {
            "Segments must cover the complete source"
        }
        segments.forEachIndexed { index, segment ->
            require(segment.range.end <= originalText.length) {
                "Segment exceeds source length"
            }
            if (index > 0) {
                require(segments[index - 1].range.end == segment.range.start) {
                    "Segments must be ordered and contiguous"
                }
            }
        }
    }
}
