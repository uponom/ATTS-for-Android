package com.example.multilingualttsreader.intake

object ShareContract {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val PLAIN_TEXT_MIME_TYPE = "text/plain"
}

sealed interface SharedTextExtra {
    data object Missing : SharedTextExtra

    data object InvalidType : SharedTextExtra

    data class Value(
        val value: CharSequence,
    ) : SharedTextExtra
}

data class SharedTextEnvelope(
    val action: String?,
    val mimeType: String?,
    val extraText: SharedTextExtra,
)

enum class SharedTextError {
    UNSUPPORTED_MIME_TYPE,
    MISSING_TEXT,
    INVALID_TEXT_TYPE,
    EMPTY_TEXT,
    TEXT_TOO_LARGE,
    TEXT_TOO_COMPLEX,
}

sealed interface SharedTextResult {
    data object NotShared : SharedTextResult

    data class Valid(
        val text: String,
    ) : SharedTextResult

    data class Invalid(
        val error: SharedTextError,
    ) : SharedTextResult
}

class SharedTextValidator(
    private val maxUtf16Length: Int = DEFAULT_MAX_UTF16_LENGTH,
    private val maxScriptRuns: Int = DEFAULT_MAX_SCRIPT_RUNS,
) {
    init {
        require(maxUtf16Length > 0) { "Shared-text length limit must be positive" }
        require(maxScriptRuns > 0) { "Shared-text script-run limit must be positive" }
    }

    fun validate(value: CharSequence): SharedTextResult {
        if (value.length > maxUtf16Length) {
            return SharedTextResult.Invalid(SharedTextError.TEXT_TOO_LARGE)
        }
        val exactText = value.toString()
        if (exactText.isBlank()) {
            return SharedTextResult.Invalid(SharedTextError.EMPTY_TEXT)
        }
        if (countScriptRunsUntilLimit(exactText) > maxScriptRuns) {
            return SharedTextResult.Invalid(SharedTextError.TEXT_TOO_COMPLEX)
        }
        return SharedTextResult.Valid(exactText)
    }

    private fun countScriptRunsUntilLimit(text: String): Int {
        var runs = 1
        var currentScript = scriptOf(text.codePointAt(0))
        var index = Character.charCount(text.codePointAt(0))
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val script = scriptOf(codePoint)
            if (script != currentScript) {
                runs++
                if (runs > maxScriptRuns) return runs
                currentScript = script
            }
            index += Character.charCount(codePoint)
        }
        return runs
    }

    private fun scriptOf(codePoint: Int): ScriptGroup =
        when (Character.UnicodeScript.of(codePoint)) {
            Character.UnicodeScript.CYRILLIC -> ScriptGroup.CYRILLIC
            Character.UnicodeScript.LATIN -> ScriptGroup.LATIN
            else -> ScriptGroup.NEUTRAL
        }

    private enum class ScriptGroup {
        CYRILLIC,
        LATIN,
        NEUTRAL,
    }

    companion object {
        const val DEFAULT_MAX_UTF16_LENGTH = 100_000
        const val DEFAULT_MAX_SCRIPT_RUNS = 20_000
    }
}

class SharedTextExtractor(
    private val validator: SharedTextValidator = SharedTextValidator(),
) {
    fun extract(envelope: SharedTextEnvelope): SharedTextResult {
        if (envelope.action != ShareContract.ACTION_SEND) {
            return SharedTextResult.NotShared
        }
        if (envelope.mimeType != ShareContract.PLAIN_TEXT_MIME_TYPE) {
            return SharedTextResult.Invalid(SharedTextError.UNSUPPORTED_MIME_TYPE)
        }
        return when (val extra = envelope.extraText) {
            SharedTextExtra.Missing -> SharedTextResult.Invalid(SharedTextError.MISSING_TEXT)
            SharedTextExtra.InvalidType -> SharedTextResult.Invalid(SharedTextError.INVALID_TEXT_TYPE)
            is SharedTextExtra.Value -> validator.validate(extra.value)
        }
    }
}
