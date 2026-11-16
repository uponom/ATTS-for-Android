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
    private val maxPredictionCacheEntries: Int = DEFAULT_MAX_PREDICTION_CACHE_ENTRIES,
) : LanguageAnalyzer {
    private val cyrillicDecoder = CyrillicSequenceDecoder()

    init {
        require(minimumConfidence in 0f..1f) { "ML confidence threshold must be between zero and one" }
        require(maxPredictionCacheEntries > 0) { "ML prediction-cache limit must be positive" }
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

            val mlDetection =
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
            token.mlScores = mlDetection?.scores
            token.decision = mlDetection?.decision ?: fallbackDecision(fallbackDocument, token.range.start)
        }

        resolveCyrillicSequences(
            text = text,
            tokens = tokens,
            fallbackDocument = fallbackDocument,
            predictionCache = predictionCache,
            detectorAvailable = detectorAvailable,
        )
        resolveNeutralTokens(tokens)
        return SpeechDocument(text, merge(tokens))
    }

    override fun close() = detector.close()

    private suspend fun detect(
        sample: String,
        script: ScriptGroup,
        predictionCache: MutableMap<String, List<LanguagePrediction>>,
    ): MlDetection? {
        val cacheKey = sample.lowercase()
        val predictions =
            predictionCache[cacheKey]
                ?: if (predictionCache.size >= maxPredictionCacheEntries) {
                    return null
                } else {
                    detector.identifyPossibleLanguages(sample).also { predictionCache[cacheKey] = it }
                }
        val scores = mutableMapOf<LocaleTag, Float>()
        predictions.forEach { prediction ->
            val locale = localeFor(prediction.languageTag, script) ?: return@forEach
            scores[locale] = maxOf(scores[locale] ?: 0f, prediction.confidence)
        }
        val best = scores.maxByOrNull { it.value } ?: return null
        if (best.value < minimumConfidence) return null
        return MlDetection(
            decision =
                Decision(
                    locale = best.key,
                    confidence = confidenceFor(best.value),
                    reasons = setOf(DetectionReason.ML_LANGUAGE_ID),
                ),
            scores = scores,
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
        var low = 0
        var high = document.segments.lastIndex
        var segment: SpeechSegment? = null
        while (low <= high) {
            val middle = (low + high).ushr(1)
            val candidate = document.segments[middle]
            when {
                offset < candidate.range.start -> high = middle - 1
                offset >= candidate.range.end -> low = middle + 1
                else -> {
                    segment = candidate
                    break
                }
            }
        }
        val resolved = checkNotNull(segment) { "Fallback segments do not cover the requested offset" }
        return Decision(
            locale = resolved.locale,
            confidence = resolved.confidence,
            reasons = resolved.reasons + DetectionReason.ML_FALLBACK,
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
        val nearestRight = arrayOfNulls<Decision>(tokens.size)
        var next: Decision? = null
        for (index in tokens.lastIndex downTo 0) {
            val token = tokens[index]
            nearestRight[index] = next
            if (token.script != ScriptGroup.NEUTRAL) next = token.decision
        }
        var previous: Decision? = null
        tokens.forEachIndexed { index, token ->
            if (token.script != ScriptGroup.NEUTRAL) {
                previous = token.decision
                return@forEachIndexed
            }
            val following = nearestRight[index]
            val inherited = previous ?: following ?: defaultEnglishDecision()
            token.decision =
                inherited.copy(
                    confidence = DetectionConfidence.LOW,
                    reasons =
                        setOf(
                            if (previous != null || following != null) {
                                DetectionReason.NEUTRAL_INHERITED
                            } else {
                                DetectionReason.DEFAULT_ENGLISH
                            },
                        ),
                )
            previous = token.decision
        }
    }

    private suspend fun resolveCyrillicSequences(
        text: String,
        tokens: List<Token>,
        fallbackDocument: SpeechDocument,
        predictionCache: MutableMap<String, List<LanguagePrediction>>,
        detectorAvailable: Boolean,
    ) {
        var sentenceDetectorAvailable = detectorAvailable
        cyrillicSentenceGroups(text, tokens).forEach { tokenIndices ->
            val sentenceSample =
                tokenIndices.joinToString(" ") { index ->
                    text.substring(tokens[index].range.start, tokens[index].range.end)
                }
            val sentenceScores =
                if (sentenceDetectorAvailable && tokenIndices.size > 1) {
                    try {
                        detect(sentenceSample, ScriptGroup.CYRILLIC, predictionCache)
                            ?.scores
                            ?.toCyrillicScores()
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        sentenceDetectorAvailable = false
                        null
                    }
                } else {
                    null
                }
            val localContextScores = mutableMapOf<Int, CyrillicLanguageScores>()
            if (sentenceDetectorAvailable) {
                softBoundaryGroups(text, tokens, tokenIndices)
                    .filter { it.size > 1 && it.size < tokenIndices.size }
                    .forEach { group ->
                        if (!sentenceDetectorAvailable) return@forEach
                        val sample =
                            group.joinToString(" ") { index ->
                                text.substring(tokens[index].range.start, tokens[index].range.end)
                            }
                        val scores =
                            try {
                                detect(sample, ScriptGroup.CYRILLIC, predictionCache)
                                    ?.scores
                                    ?.toCyrillicScores()
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                sentenceDetectorAvailable = false
                                null
                            }
                        if (scores != null) {
                            group.forEach { index -> localContextScores[index] = scores }
                        }
                    }
            }

            val evidence =
                tokenIndices.mapIndexed { position, tokenIndex ->
                    val token = tokens[tokenIndex]
                    val deterministic = fallbackDecision(fallbackDocument, token.range.start)
                    val previousTokenIndex = tokenIndices.getOrNull(position - 1)
                    CyrillicTokenEvidence(
                        scores = tokenScores(token, deterministic),
                        localContextScores = localContextScores[tokenIndex],
                        forcedLocale = forcedCyrillicLocale(token.decision),
                        softBoundaryBefore =
                            previousTokenIndex != null &&
                                hasSoftBoundary(text, tokens[previousTokenIndex], token),
                    )
                }
            val decoded = cyrillicDecoder.decode(evidence, sentenceScores)
            tokenIndices.zip(decoded).forEach { (tokenIndex, locale) ->
                val current = checkNotNull(tokens[tokenIndex].decision)
                if (current.locale != locale) {
                    tokens[tokenIndex].decision =
                        current.copy(
                            locale = locale,
                            confidence = DetectionConfidence.LOW,
                            reasons = current.reasons + DetectionReason.SENTENCE_CONTEXT_SMOOTHED,
                        )
                }
            }
        }
    }

    private fun cyrillicSentenceGroups(
        text: String,
        tokens: List<Token>,
    ): List<List<Int>> {
        val result = mutableListOf<List<Int>>()
        var current = mutableListOf<Int>()
        tokens.forEachIndexed { index, token ->
            if (token.script == ScriptGroup.CYRILLIC) current += index
            if (
                token.script == ScriptGroup.NEUTRAL &&
                text.substring(token.range.start, token.range.end).any { it in SENTENCE_BOUNDARIES }
            ) {
                if (current.isNotEmpty()) result += current
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun softBoundaryGroups(
        text: String,
        tokens: List<Token>,
        tokenIndices: List<Int>,
    ): List<List<Int>> {
        val result = mutableListOf<List<Int>>()
        var current = mutableListOf<Int>()
        tokenIndices.forEach { tokenIndex ->
            val previousTokenIndex = current.lastOrNull()
            if (
                previousTokenIndex != null &&
                hasSoftBoundary(text, tokens[previousTokenIndex], tokens[tokenIndex])
            ) {
                result += current
                current = mutableListOf()
            }
            current += tokenIndex
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun tokenScores(
        token: Token,
        deterministic: Decision,
    ): CyrillicLanguageScores {
        var russian = TOKEN_ML_WEIGHT * (token.mlScores?.get(SupportedLocales.Russian) ?: 0f)
        var ukrainian = TOKEN_ML_WEIGHT * (token.mlScores?.get(SupportedLocales.Ukrainian) ?: 0f)

        when {
            DetectionReason.RUSSIAN_WORD in deterministic.reasons -> russian += DETERMINISTIC_WORD_WEIGHT
            DetectionReason.UKRAINIAN_WORD in deterministic.reasons -> ukrainian += DETERMINISTIC_WORD_WEIGHT
        }
        if (russian == 0f && ukrainian == 0f) {
            if (deterministic.locale == SupportedLocales.Russian) {
                russian += FALLBACK_WEIGHT
            } else if (deterministic.locale == SupportedLocales.Ukrainian) {
                ukrainian += FALLBACK_WEIGHT
            }
        }
        return CyrillicLanguageScores(russian, ukrainian)
    }

    private fun forcedCyrillicLocale(decision: Decision?): LocaleTag? =
        when {
            decision == null -> null
            DetectionReason.RUSSIAN_UNIQUE_CHARACTER in decision.reasons -> SupportedLocales.Russian
            DetectionReason.UKRAINIAN_UNIQUE_CHARACTER in decision.reasons -> SupportedLocales.Ukrainian
            else -> null
        }

    private fun Map<LocaleTag, Float>.toCyrillicScores() =
        CyrillicLanguageScores(
            russian = get(SupportedLocales.Russian) ?: 0f,
            ukrainian = get(SupportedLocales.Ukrainian) ?: 0f,
        )

    private fun hasSoftBoundary(
        text: String,
        previous: Token,
        current: Token,
    ): Boolean = text.substring(previous.range.end, current.range.start).any { it in SOFT_SWITCH_BOUNDARIES }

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
        var mlScores: Map<LocaleTag, Float>? = null,
    )

    private data class MlDetection(
        val decision: Decision,
        val scores: Map<LocaleTag, Float>,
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
        const val DEFAULT_MAX_PREDICTION_CACHE_ENTRIES = 2_048
        const val TOKEN_ML_WEIGHT = 3f
        const val DETERMINISTIC_WORD_WEIGHT = 1f
        const val FALLBACK_WEIGHT = 0.25f
        val SENTENCE_BOUNDARIES = setOf('.', '!', '?', '\n', '。', '！', '？')
        val SOFT_SWITCH_BOUNDARIES = setOf(':', ';', '—', '–', '"', '“', '”', '«', '»', '(', ')', '[', ']')
        val UKRAINIAN_UNIQUE_CHARACTERS = setOf('і', 'ї', 'є', 'ґ')
        val RUSSIAN_UNIQUE_CHARACTERS = setOf('ы', 'э', 'ё', 'ъ')
        val GERMAN_UNIQUE_CHARACTERS = setOf('ä', 'ö', 'ü', 'ß')
    }
}
