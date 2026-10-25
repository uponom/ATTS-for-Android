package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SupportedLocales

internal data class CyrillicLanguageScores(
    val russian: Float = 0f,
    val ukrainian: Float = 0f,
) {
    init {
        require(russian >= 0f && ukrainian >= 0f) { "Language scores must not be negative" }
    }

    fun score(locale: LocaleTag): Float =
        when (locale) {
            SupportedLocales.Russian -> russian
            SupportedLocales.Ukrainian -> ukrainian
            else -> error("Cyrillic sequence supports only Russian and Ukrainian")
        }
}

internal data class CyrillicTokenEvidence(
    val scores: CyrillicLanguageScores,
    val localContextScores: CyrillicLanguageScores? = null,
    val forcedLocale: LocaleTag? = null,
    val softBoundaryBefore: Boolean = false,
) {
    init {
        require(
            forcedLocale == null ||
                forcedLocale == SupportedLocales.Russian ||
                forcedLocale == SupportedLocales.Ukrainian,
        ) { "Forced Cyrillic locale must be Russian or Ukrainian" }
    }
}

internal class CyrillicSequenceDecoder {
    fun decode(
        tokens: List<CyrillicTokenEvidence>,
        sentenceScores: CyrillicLanguageScores?,
    ): List<LocaleTag> {
        require(tokens.isNotEmpty()) { "Cyrillic sequence must not be empty" }
        val scores = Array(tokens.size) { FloatArray(LOCALES.size) }
        val previousStates = Array(tokens.size) { IntArray(LOCALES.size) { NO_PREVIOUS_STATE } }

        LOCALES.indices.forEach { state ->
            scores[0][state] = emission(tokens[0], LOCALES[state], sentenceScores)
        }

        for (index in 1 until tokens.size) {
            LOCALES.indices.forEach { state ->
                var bestScore = Float.NEGATIVE_INFINITY
                var bestPreviousState = NO_PREVIOUS_STATE
                LOCALES.indices.forEach { previousState ->
                    val switchPenalty =
                        if (state == previousState) {
                            0f
                        } else if (tokens[index].softBoundaryBefore) {
                            SOFT_BOUNDARY_SWITCH_PENALTY
                        } else {
                            SWITCH_PENALTY
                        }
                    val candidate = scores[index - 1][previousState] - switchPenalty
                    if (candidate > bestScore) {
                        bestScore = candidate
                        bestPreviousState = previousState
                    }
                }
                scores[index][state] =
                    bestScore + emission(tokens[index], LOCALES[state], sentenceScores)
                previousStates[index][state] = bestPreviousState
            }
        }

        val result = MutableList(tokens.size) { SupportedLocales.Russian }
        var state = scores.last().indices.maxBy { scores.last()[it] }
        for (index in tokens.lastIndex downTo 0) {
            result[index] = LOCALES[state]
            if (index > 0) state = previousStates[index][state]
        }
        return result
    }

    private fun emission(
        token: CyrillicTokenEvidence,
        locale: LocaleTag,
        sentenceScores: CyrillicLanguageScores?,
    ): Float {
        if (token.forcedLocale != null && token.forcedLocale != locale) {
            return FORBIDDEN_SCORE
        }
        return token.scores.score(locale) +
            LOCAL_CONTEXT_PRIOR_WEIGHT * (token.localContextScores?.score(locale) ?: 0f) +
            SENTENCE_PRIOR_WEIGHT * (sentenceScores?.score(locale) ?: 0f)
    }

    private companion object {
        const val SWITCH_PENALTY = 2.5f
        const val SOFT_BOUNDARY_SWITCH_PENALTY = 0.75f
        const val LOCAL_CONTEXT_PRIOR_WEIGHT = 6f
        const val SENTENCE_PRIOR_WEIGHT = 1.25f
        const val FORBIDDEN_SCORE = -10_000f
        const val NO_PREVIOUS_STATE = -1

        val LOCALES = listOf(SupportedLocales.Russian, SupportedLocales.Ukrainian)
    }
}
