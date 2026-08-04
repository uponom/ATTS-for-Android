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

class SharedTextExtractor {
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
            is SharedTextExtra.Value -> {
                val exactText = extra.value.toString()
                if (exactText.isBlank()) {
                    SharedTextResult.Invalid(SharedTextError.EMPTY_TEXT)
                } else {
                    SharedTextResult.Valid(exactText)
                }
            }
        }
    }
}
