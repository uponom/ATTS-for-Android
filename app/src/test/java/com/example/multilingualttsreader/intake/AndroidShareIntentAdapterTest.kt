package com.example.multilingualttsreader.intake

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidShareIntentAdapterTest {
    @Test
    fun `adapts a char sequence without changing it`() {
        val intent =
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "  exact text\n")

        assertEquals(
            SharedTextExtra.Value("  exact text\n"),
            AndroidShareIntentAdapter.from(intent).extraText,
        )
    }

    @Test
    fun `distinguishes missing and invalid extra`() {
        val missing = Intent(Intent.ACTION_SEND).setType("text/plain")
        val invalid = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, 42)

        assertSame(SharedTextExtra.Missing, AndroidShareIntentAdapter.from(missing).extraText)
        assertSame(SharedTextExtra.InvalidType, AndroidShareIntentAdapter.from(invalid).extraText)
    }
}
