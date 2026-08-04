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

    private fun envelope(extra: SharedTextExtra) =
        SharedTextEnvelope(
            action = ShareContract.ACTION_SEND,
            mimeType = ShareContract.PLAIN_TEXT_MIME_TYPE,
            extraText = extra,
        )
}
