package com.example.multilingualttsreader.intake

import android.content.Intent

object AndroidShareIntentAdapter {
    fun from(intent: Intent): SharedTextEnvelope =
        SharedTextEnvelope(
            action = intent.action,
            mimeType = intent.type,
            extraText = readExtraText(intent),
        )

    @Suppress("DEPRECATION")
    private fun readExtraText(intent: Intent): SharedTextExtra =
        try {
            val extras = intent.extras ?: return SharedTextExtra.Missing
            if (!extras.containsKey(Intent.EXTRA_TEXT)) {
                SharedTextExtra.Missing
            } else {
                when (val value = extras.get(Intent.EXTRA_TEXT)) {
                    is CharSequence -> SharedTextExtra.Value(value)
                    else -> SharedTextExtra.InvalidType
                }
            }
        } catch (_: RuntimeException) {
            SharedTextExtra.InvalidType
        }
}
