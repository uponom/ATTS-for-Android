package com.example.multilingualttsreader.speech

/** Replaces emoji code units with spaces so speech offsets still match the exact source text. */
class EmojiSpeechFilter {
    fun filter(text: String): String {
        if (text.isEmpty()) return text
        val filtered = StringBuilder(text)
        var index = 0
        var emojiSequenceActive = false
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val codePointLength = Character.charCount(codePoint)
            val nextIndex = index + codePointLength
            val nextCodePoint = text.codePointAtOrNull(nextIndex)
            val isKeycapBase =
                isKeycapBase(codePoint) &&
                    (nextCodePoint == VARIATION_SELECTOR_16 || nextCodePoint == KEYCAP)
            val isEmoji = isEmojiBase(codePoint) || isKeycapBase || nextCodePoint == VARIATION_SELECTOR_16
            val isSequenceComponent =
                codePoint == VARIATION_SELECTOR_16 ||
                    codePoint == ZERO_WIDTH_JOINER ||
                    codePoint == KEYCAP ||
                    codePoint in EMOJI_MODIFIERS ||
                    codePoint in TAG_CHARACTERS
            val shouldFilter = isEmoji || (emojiSequenceActive && isSequenceComponent)

            if (shouldFilter) {
                for (charIndex in index until nextIndex) {
                    filtered.setCharAt(charIndex, ' ')
                }
            }

            emojiSequenceActive =
                when {
                    codePoint == ZERO_WIDTH_JOINER -> emojiSequenceActive
                    isEmoji -> true
                    emojiSequenceActive && isSequenceComponent -> true
                    else -> false
                }
            index = nextIndex
        }
        return filtered.toString()
    }

    private fun String.codePointAtOrNull(index: Int): Int? = if (index < length) codePointAt(index) else null

    private fun isKeycapBase(codePoint: Int): Boolean = codePoint == '#'.code || codePoint == '*'.code || codePoint in '0'.code..'9'.code

    private fun isEmojiBase(codePoint: Int): Boolean =
        codePoint in SUPPLEMENTARY_EMOJI ||
            codePoint in MISCELLANEOUS_SYMBOLS ||
            codePoint in DINGBATS

    private companion object {
        const val ZERO_WIDTH_JOINER = 0x200D
        const val VARIATION_SELECTOR_16 = 0xFE0F
        const val KEYCAP = 0x20E3
        val MISCELLANEOUS_SYMBOLS = 0x2600..0x26FF
        val DINGBATS = 0x2700..0x27BF
        val SUPPLEMENTARY_EMOJI = 0x1F000..0x1FAFF
        val EMOJI_MODIFIERS = 0x1F3FB..0x1F3FF
        val TAG_CHARACTERS = 0xE0020..0xE007F
    }
}
