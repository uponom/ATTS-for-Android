package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.DetectionConfidence
import com.example.multilingualttsreader.domain.DetectionReason
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SpeechDocument
import com.example.multilingualttsreader.domain.SpeechSegment
import com.example.multilingualttsreader.domain.SupportedLocales

class DeterministicLanguageSegmenter : LanguageSegmenter {
    override fun segment(text: String): SpeechDocument {
        require(text.isNotEmpty()) { "Text must not be empty" }
        val tokens = tokenize(text)
        classifyScriptTokens(text, tokens)
        resolveUnknownScriptTokens(tokens)
        resolveNeutralTokens(tokens)
        return SpeechDocument(text, merge(tokens))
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

    private fun classifyScriptTokens(
        text: String,
        tokens: List<Token>,
    ) {
        tokens.forEach { token ->
            val value = text.substring(token.range.start, token.range.end).lowercase()
            when (token.script) {
                ScriptGroup.CYRILLIC -> classifyCyrillic(value, token)
                ScriptGroup.LATIN -> classifyLatin(value, token)
                ScriptGroup.NEUTRAL -> Unit
            }
        }
    }

    private fun classifyCyrillic(
        value: String,
        token: Token,
    ) {
        when {
            value.any { it in UKRAINIAN_UNIQUE_CHARACTERS } ->
                token.classify(
                    SupportedLocales.Ukrainian,
                    DetectionConfidence.HIGH,
                    DetectionReason.UKRAINIAN_UNIQUE_CHARACTER,
                )
            value.any { it in RUSSIAN_UNIQUE_CHARACTERS } ->
                token.classify(
                    SupportedLocales.Russian,
                    DetectionConfidence.HIGH,
                    DetectionReason.RUSSIAN_UNIQUE_CHARACTER,
                )
            value in UKRAINIAN_WORDS ->
                token.classify(
                    SupportedLocales.Ukrainian,
                    DetectionConfidence.MEDIUM,
                    DetectionReason.UKRAINIAN_WORD,
                )
            value in RUSSIAN_WORDS ->
                token.classify(
                    SupportedLocales.Russian,
                    DetectionConfidence.MEDIUM,
                    DetectionReason.RUSSIAN_WORD,
                )
        }
    }

    private fun classifyLatin(
        value: String,
        token: Token,
    ) {
        when {
            value.any { it in GERMAN_UNIQUE_CHARACTERS } ->
                token.classify(
                    SupportedLocales.German,
                    DetectionConfidence.HIGH,
                    DetectionReason.GERMAN_UNIQUE_CHARACTER,
                )
            value in GERMAN_WORDS ->
                token.classify(
                    SupportedLocales.German,
                    DetectionConfidence.MEDIUM,
                    DetectionReason.GERMAN_WORD,
                )
            value in ENGLISH_WORDS ->
                token.classify(
                    SupportedLocales.EnglishUnitedStates,
                    DetectionConfidence.MEDIUM,
                    DetectionReason.ENGLISH_WORD,
                )
        }
    }

    private fun resolveUnknownScriptTokens(tokens: List<Token>) {
        val nearestRight = nearestInitiallyClassifiedToRight(tokens)
        val nearestLeft = mutableMapOf<ScriptGroup, Token>()
        tokens.forEachIndexed { index, token ->
            if (token.script == ScriptGroup.NEUTRAL) {
                return@forEachIndexed
            }
            if (token.locale != null) {
                nearestLeft[token.script] = token
                return@forEachIndexed
            }
            val inherited = nearestClassifiedToken(token, nearestLeft[token.script], nearestRight[index])
            if (inherited != null) {
                token.classify(
                    inherited.locale ?: error("Classified token requires locale"),
                    DetectionConfidence.LOW,
                    DetectionReason.CONTEXT_INHERITED,
                )
            } else if (token.script == ScriptGroup.CYRILLIC) {
                token.classify(
                    SupportedLocales.Russian,
                    DetectionConfidence.LOW,
                    DetectionReason.DEFAULT_RUSSIAN,
                )
            } else {
                token.classify(
                    SupportedLocales.EnglishUnitedStates,
                    DetectionConfidence.LOW,
                    DetectionReason.DEFAULT_ENGLISH,
                )
            }
            nearestLeft[token.script] = token
        }
    }

    private fun nearestInitiallyClassifiedToRight(tokens: List<Token>): Array<Token?> {
        val result = arrayOfNulls<Token>(tokens.size)
        val nearest = mutableMapOf<ScriptGroup, Token>()
        for (index in tokens.lastIndex downTo 0) {
            val token = tokens[index]
            result[index] = nearest[token.script]
            if (token.script != ScriptGroup.NEUTRAL && token.locale != null) {
                nearest[token.script] = token
            }
        }
        return result
    }

    private fun nearestClassifiedToken(
        current: Token,
        left: Token?,
        right: Token?,
    ): Token? {
        if (left == null) return right
        if (right == null) return left
        val leftDistance = current.range.start - left.range.end
        val rightDistance = right.range.start - current.range.end
        return if (leftDistance <= rightDistance) left else right
    }

    private fun nearestClassifiedLocalesToRight(tokens: List<Token>): Array<LocaleTag?> {
        val result = arrayOfNulls<LocaleTag>(tokens.size)
        var nearest: LocaleTag? = null
        for (index in tokens.lastIndex downTo 0) {
            val token = tokens[index]
            result[index] = nearest
            if (token.script != ScriptGroup.NEUTRAL) nearest = token.locale
        }
        return result
    }

    private fun resolveNeutralTokens(tokens: List<Token>) {
        val nearestRight = nearestClassifiedLocalesToRight(tokens)
        var previous: LocaleTag? = null
        tokens.forEachIndexed { index, token ->
            if (token.script != ScriptGroup.NEUTRAL) {
                previous = token.locale
                return@forEachIndexed
            }
            val next = nearestRight[index]
            token.classify(
                previous ?: next ?: SupportedLocales.EnglishUnitedStates,
                DetectionConfidence.LOW,
                if (previous != null || next != null) {
                    DetectionReason.NEUTRAL_INHERITED
                } else {
                    DetectionReason.DEFAULT_ENGLISH
                },
            )
            previous = token.locale
        }
    }

    private fun merge(tokens: List<Token>): List<SpeechSegment> {
        val result = mutableListOf<SpeechSegment>()
        tokens.forEach { token ->
            val locale = token.locale ?: error("Every token must resolve to a locale")
            val confidence = token.confidence ?: error("Every token must have confidence")
            val reason = token.reason ?: error("Every token must have a reason")
            val previous = result.lastOrNull()
            if (previous != null && previous.locale == locale) {
                result[result.lastIndex] =
                    previous.copy(
                        range = SourceRange(previous.range.start, token.range.end),
                        confidence = minOf(previous.confidence, confidence),
                        reasons = previous.reasons + reason,
                    )
            } else {
                result += SpeechSegment(token.range, locale, confidence, setOf(reason))
            }
        }
        return result
    }

    private data class Token(
        val range: SourceRange,
        val script: ScriptGroup,
        var locale: LocaleTag? = null,
        var confidence: DetectionConfidence? = null,
        var reason: DetectionReason? = null,
    ) {
        fun classify(
            locale: LocaleTag,
            confidence: DetectionConfidence,
            reason: DetectionReason,
        ) {
            this.locale = locale
            this.confidence = confidence
            this.reason = reason
        }
    }

    private enum class ScriptGroup {
        CYRILLIC,
        LATIN,
        NEUTRAL,
    }

    private companion object {
        val UKRAINIAN_UNIQUE_CHARACTERS = setOf('і', 'ї', 'є', 'ґ')
        val RUSSIAN_UNIQUE_CHARACTERS = setOf('ы', 'э', 'ё', 'ъ')
        val GERMAN_UNIQUE_CHARACTERS = setOf('ä', 'ö', 'ü', 'ß')

        val UKRAINIAN_WORDS =
            setOf(
                "і",
                "її",
                "це",
                "що",
                "як",
                "та",
                "або",
                "але",
                "чи",
                "цей",
                "ця",
                "ці",
                "користувач",
                "користувачі",
                "користувачів",
                "зовнішній",
                "зовнішні",
                "зовнішніх",
                "налаштував",
                "налаштувала",
                "доступу",
                "мовлення",
                "український",
            )

        val RUSSIAN_WORDS =
            setOf(
                "и",
                "это",
                "что",
                "как",
                "или",
                "но",
                "этот",
                "эта",
                "эти",
                "пользователь",
                "пользователи",
                "пользователей",
                "внешний",
                "внешние",
                "внешних",
                "настроил",
                "настроила",
                "доступа",
                "речь",
                "русский",
            )

        val GERMAN_WORDS =
            setOf(
                "der",
                "die",
                "das",
                "den",
                "dem",
                "des",
                "ein",
                "eine",
                "und",
                "oder",
                "aber",
                "nicht",
                "mit",
                "für",
                "von",
                "zu",
                "auf",
                "ist",
                "sind",
                "externe",
                "externen",
                "benutzer",
            )

        val ENGLISH_WORDS =
            setOf(
                "the",
                "a",
                "an",
                "and",
                "or",
                "but",
                "not",
                "with",
                "for",
                "from",
                "to",
                "on",
                "is",
                "are",
                "access",
                "policy",
                "user",
                "users",
                "conditional",
                "external",
            )
    }
}
