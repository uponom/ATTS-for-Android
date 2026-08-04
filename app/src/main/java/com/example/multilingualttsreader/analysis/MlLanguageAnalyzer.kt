package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.DetectionConfidence
import com.example.multilingualttsreader.domain.DetectionReason
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.domain.SpeechSegment
import com.example.multilingualttsreader.domain.SupportedLocales
import kotlinx.coroutines.CancellationException

class MlLanguageAnalyzer(
    private val detector: LanguageDetector,
    private val fallback: DeterministicLanguageSegmenter = DeterministicLanguageSegmenter(),
    private val minimumConfidence: Float = DEFAULT_MINIMUM_CONFIDENCE,
) : LanguageAnalyzer {
    init {
        require(minimumConfidence in 0f..1f) { "ML confidence threshold must be between zero and one" }
    }

    override suspend fun analyze(text: String): SpeechDocument {
        require(text.isNotEmpty()) { "Text must not be empty" }
        val fallbackDocument = fallback.segment(text)
        val tokens = tokenize(text)
        val predictionCache = mutableMapOf<String, List<LanguagePrediction>>()
        var detectorAvailable = true

        tokens.forEachIndexed { index, token ->
            if (token.script == ScriptGroup.NEUTRAL) return@forEachIndexed
            val tokenText = text.substring(token.range.start, token.range.end)
            val strongDecision = strongScriptDecision(tokenText, token.script)
            if (strongDecision != null) {
                token.decision = strongDecision
                return@forEachIndexed
            }

            val mlDecision =
                if (detectorAvailable) {
                    try {
                        detect(tokenText, token.script, predictionCache)
                            ?: contextualSample(text, tokens, index)?.let { sample ->
                                detect(sample, token.script, predictionCache)
                            }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        detectorAvailable = false
                        null
                    }
                } else {
                    null
                }
            token.decision = mlDecision ?: fallbackDecision(fallbackDocument, token.range.start)
        }

        resolveIsolatedMlSwitches(text, tokens, fallbackDocument)
        resolveNeutralTokens(tokens)
        return SpeechDocument(text, merge(tokens))
    }

    override fun close() = detector.close()

    private suspend fun detect(
        sample: String,
        script: ScriptGroup,
        predictionCache: MutableMap<String, List<LanguagePrediction>>,
    ): Decision? {
        val cacheKey = sample.lowercase()
        val predictions =
            predictionCache[cacheKey]
                ?: detector.identifyPossibleLanguages(sample).also { predictionCache[cacheKey] = it }
        val best =
            predictions
                .mapNotNull { prediction ->
                    localeFor(prediction.languageTag, script)?.let { locale -> locale to prediction.confidence }
                }.maxByOrNull { it.second }
                ?: return null
        if (best.second < minimumConfidence) return null
        return Decision(
            locale = best.first,
            confidence = confidenceFor(best.second),
            reasons = setOf(DetectionReason.ML_LANGUAGE_ID),
        )
    }

    private fun localeFor(
        languageTag: String,
        script: ScriptGroup,
    ): LocaleTag? {
        val language = languageTag.substringBefore('-').lowercase()
        return when (script) {
            ScriptGroup.CYRILLIC ->
                when (language) {
                    "ru" -> SupportedLocales.Russian
                    "uk" -> SupportedLocales.Ukrainian
                    else -> null
                }
            ScriptGroup.LATIN ->
                when (language) {
                    "en" -> SupportedLocales.EnglishUnitedStates
                    "de" -> SupportedLocales.German
                    else -> null
                }
            ScriptGroup.NEUTRAL -> null
        }
    }

    private fun confidenceFor(confidence: Float): DetectionConfidence =
        when {
            confidence >= HIGH_CONFIDENCE -> DetectionConfidence.HIGH
            confidence >= MEDIUM_CONFIDENCE -> DetectionConfidence.MEDIUM
            else -> DetectionConfidence.LOW
        }

    private fun strongScriptDecision(
        value: String,
        script: ScriptGroup,
    ): Decision? {
        val lowercase = value.lowercase()
        return when {
            script == ScriptGroup.CYRILLIC && lowercase.any { it in UKRAINIAN_UNIQUE_CHARACTERS } ->
                Decision(
                    SupportedLocales.Ukrainian,
                    DetectionConfidence.HIGH,
                    setOf(DetectionReason.UKRAINIAN_UNIQUE_CHARACTER),
                )
            script == ScriptGroup.CYRILLIC && lowercase.any { it in RUSSIAN_UNIQUE_CHARACTERS } ->
                Decision(
                    SupportedLocales.Russian,
                    DetectionConfidence.HIGH,
                    setOf(DetectionReason.RUSSIAN_UNIQUE_CHARACTER),
                )
            script == ScriptGroup.LATIN && lowercase.any { it in GERMAN_UNIQUE_CHARACTERS } ->
                Decision(
                    SupportedLocales.German,
                    DetectionConfidence.HIGH,
                    setOf(DetectionReason.GERMAN_UNIQUE_CHARACTER),
                )
            else -> null
        }
    }

    private fun fallbackDecision(
        document: SpeechDocument,
        offset: Int,
    ): Decision {
        val segment = document.segments.first { offset in it.range.start until it.range.end }
        return Decision(
            locale = segment.locale,
            confidence = segment.confidence,
            reasons = segment.reasons + DetectionReason.ML_FALLBACK,
        )
    }

    private fun contextualSample(
        text: String,
        tokens: List<Token>,
        index: Int,
    ): String? {
        val current = tokens[index]
        val context =
            (maxOf(0, index - CONTEXT_RADIUS)..minOf(tokens.lastIndex, index + CONTEXT_RADIUS))
                .map { tokens[it] }
                .filter { it.script == current.script }
                .joinToString(" ") { text.substring(it.range.start, it.range.end) }
        return context.takeIf { it != text.substring(current.range.start, current.range.end) }
    }

    private fun tokenize(text: String): MutableList<Token> {
        val result = mutableListOf<Token>()
        var start = 0
        var currentScript = scriptOf(text.codePointAt(0))
        var index = Character.charCount(text.codePointAt(0))
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val script = scriptOf(codePoint)
            if (script != currentScript) {
                result += Token(SourceRange(start, index), currentScript)
                start = index
                currentScript = script
            }
            index += Character.charCount(codePoint)
        }
        result += Token(SourceRange(start, text.length), currentScript)
        return result
    }

    private fun scriptOf(codePoint: Int): ScriptGroup =
        when (Character.UnicodeScript.of(codePoint)) {
            Character.UnicodeScript.CYRILLIC -> ScriptGroup.CYRILLIC
            Character.UnicodeScript.LATIN -> ScriptGroup.LATIN
            else -> ScriptGroup.NEUTRAL
        }

    private fun resolveNeutralTokens(tokens: List<Token>) {
        tokens.forEachIndexed { index, token ->
            if (token.script != ScriptGroup.NEUTRAL) return@forEachIndexed
            val previous = (index - 1 downTo 0).firstNotNullOfOrNull { tokens[it].decision }
            val next = (index + 1 until tokens.size).firstNotNullOfOrNull { tokens[it].decision }
            val inherited = previous ?: next ?: defaultEnglishDecision()
            token.decision =
                inherited.copy(
                    confidence = DetectionConfidence.LOW,
                    reasons =
                        setOf(
                            if (previous != null || next != null) {
                                DetectionReason.NEUTRAL_INHERITED
                            } else {
                                DetectionReason.DEFAULT_ENGLISH
                            },
                        ),
                )
        }
    }

    private fun resolveIsolatedMlSwitches(
        text: String,
        tokens: List<Token>,
        fallbackDocument: SpeechDocument,
    ) {
        val replacements =
            tokens.mapIndexedNotNull { index, token ->
                val current = token.decision ?: return@mapIndexedNotNull null
                if (DetectionReason.ML_LANGUAGE_ID !in current.reasons) return@mapIndexedNotNull null

                val deterministic = fallbackDecision(fallbackDocument, token.range.start)
                if (
                    deterministic.locale == current.locale &&
                    deterministic.reasons.any { it in DETERMINISTIC_LANGUAGE_EVIDENCE }
                ) {
                    return@mapIndexedNotNull null
                }

                val previous = adjacentDecision(text, tokens, index, step = -1)
                val next = adjacentDecision(text, tokens, index, step = 1)
                if (previous == null || next == null || previous.locale != next.locale) {
                    return@mapIndexedNotNull null
                }
                if (previous.locale == current.locale) return@mapIndexedNotNull null

                index to
                    Decision(
                        locale = previous.locale,
                        confidence = DetectionConfidence.LOW,
                        reasons = setOf(DetectionReason.ISOLATED_SWITCH_SMOOTHED),
                    )
            }
        replacements.forEach { (index, decision) -> tokens[index].decision = decision }
    }

    private fun adjacentDecision(
        text: String,
        tokens: List<Token>,
        index: Int,
        step: Int,
    ): Decision? {
        val script = tokens[index].script
        var candidateIndex = index + step
        while (candidateIndex in tokens.indices) {
            val candidate = tokens[candidateIndex]
            if (candidate.script == ScriptGroup.NEUTRAL) {
                val neutralText = text.substring(candidate.range.start, candidate.range.end)
                if (neutralText.any { it in CONTEXT_BOUNDARIES }) return null
                candidateIndex += step
                continue
            }
            return candidate.decision.takeIf { candidate.script == script }
        }
        return null
    }

    private fun merge(tokens: List<Token>): List<SpeechSegment> {
        val result = mutableListOf<SpeechSegment>()
        tokens.forEach { token ->
            val decision = checkNotNull(token.decision) { "Every token must resolve to a locale" }
            val previous = result.lastOrNull()
            if (previous != null && previous.locale == decision.locale) {
                result[result.lastIndex] =
                    previous.copy(
                        range = SourceRange(previous.range.start, token.range.end),
                        confidence = minOf(previous.confidence, decision.confidence),
                        reasons = previous.reasons + decision.reasons,
                    )
            } else {
                result += SpeechSegment(token.range, decision.locale, decision.confidence, decision.reasons)
            }
        }
        return result
    }

    private fun defaultEnglishDecision() =
        Decision(
            SupportedLocales.EnglishUnitedStates,
            DetectionConfidence.LOW,
            setOf(DetectionReason.DEFAULT_ENGLISH),
        )

    private data class Token(
        val range: SourceRange,
        val script: ScriptGroup,
        var decision: Decision? = null,
    )

    private data class Decision(
        val locale: LocaleTag,
        val confidence: DetectionConfidence,
        val reasons: Set<DetectionReason>,
    )

    private enum class ScriptGroup {
        CYRILLIC,
        LATIN,
        NEUTRAL,
    }

    private companion object {
        const val DEFAULT_MINIMUM_CONFIDENCE = 0.35f
        const val MEDIUM_CONFIDENCE = 0.5f
        const val HIGH_CONFIDENCE = 0.75f
        const val CONTEXT_RADIUS = 2
        val CONTEXT_BOUNDARIES = setOf('.', '!', '?', '\n', '。', '！', '？')
        val DETERMINISTIC_LANGUAGE_EVIDENCE =
            setOf(
                DetectionReason.UKRAINIAN_UNIQUE_CHARACTER,
                DetectionReason.RUSSIAN_UNIQUE_CHARACTER,
                DetectionReason.UKRAINIAN_WORD,
                DetectionReason.RUSSIAN_WORD,
                DetectionReason.GERMAN_UNIQUE_CHARACTER,
                DetectionReason.GERMAN_WORD,
                DetectionReason.ENGLISH_WORD,
            )
        val UKRAINIAN_UNIQUE_CHARACTERS = setOf('і', 'ї', 'є', 'ґ')
        val RUSSIAN_UNIQUE_CHARACTERS = setOf('ы', 'э', 'ё', 'ъ')
        val GERMAN_UNIQUE_CHARACTERS = setOf('ä', 'ö', 'ü', 'ß')
    }
}
