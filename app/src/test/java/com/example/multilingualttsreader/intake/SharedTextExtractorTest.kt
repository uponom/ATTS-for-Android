package com.example.multilingualttsreader.intake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SharedTextExtractorTest {
    private val extractor = SharedTextExtractor()

    @Test
    fun `returns exact valid text`() {
        val text = "  Hello,  світ!\n"
        val result = extractor.extract(envelope(SharedTextExtra.Value(text)))

        assertEquals(SharedTextResult.Valid(text), result)
    }

    @Test
    fun `direct launch is not treated as invalid share`() {
        val result =
            extractor.extract(
                envelope(SharedTextExtra.Missing).copy(action = "android.intent.action.MAIN"),
            )

        assertSame(SharedTextResult.NotShared, result)
    }

    @Test
    fun `rejects unsupported mime type`() {
        val result =
            extractor.extract(
                envelope(SharedTextExtra.Value("text")).copy(mimeType = "text/html"),
            )

        assertEquals(SharedTextResult.Invalid(SharedTextError.UNSUPPORTED_MIME_TYPE), result)
    }

    @Test
    fun `rejects missing invalid and blank extras`() {
        assertEquals(
            SharedTextResult.Invalid(SharedTextError.MISSING_TEXT),
            extractor.extract(envelope(SharedTextExtra.Missing)),
        )
        assertEquals(
            SharedTextResult.Invalid(SharedTextError.INVALID_TEXT_TYPE),
            extractor.extract(envelope(SharedTextExtra.InvalidType)),
        )
        assertEquals(
            SharedTextResult.Invalid(SharedTextError.EMPTY_TEXT),
            extractor.extract(envelope(SharedTextExtra.Value(" \n\t"))),
        )
    }

    @Test
    fun `accepts the exact UTF-16 limit and rejects the next code unit`() {
        val limited = SharedTextExtractor(SharedTextValidator(maxUtf16Length = 5, maxScriptRuns = 10))
        val exactLimit = "abcde"

        val accepted = limited.extract(envelope(SharedTextExtra.Value(exactLimit)))
        val rejected = limited.extract(envelope(SharedTextExtra.Value("abcdef")))

        assertEquals(SharedTextResult.Valid(exactLimit), accepted)
        assertEquals(SharedTextResult.Invalid(SharedTextError.TEXT_TOO_LARGE), rejected)
    }

    @Test
    fun `rejects adversarial script transitions without changing accepted text`() {
        val limited = SharedTextExtractor(SharedTextValidator(maxUtf16Length = 100, maxScriptRuns = 3))
        val rejected = limited.extract(envelope(SharedTextExtra.Value("aбaб")))
        val acceptedText = "aбa"
        val accepted = limited.extract(envelope(SharedTextExtra.Value(acceptedText)))

        assertEquals(SharedTextResult.Invalid(SharedTextError.TEXT_TOO_COMPLEX), rejected)
        assertEquals(SharedTextResult.Valid(acceptedText), accepted)
    }

    private fun envelope(extra: SharedTextExtra) =
        SharedTextEnvelope(
            action = ShareContract.ACTION_SEND,
            mimeType = ShareContract.PLAIN_TEXT_MIME_TYPE,
            extraText = extra,
        )
}
