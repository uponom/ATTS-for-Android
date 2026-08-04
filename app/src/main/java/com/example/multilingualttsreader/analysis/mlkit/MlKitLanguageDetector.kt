package com.example.multilingualttsreader.analysis.mlkit

import com.example.multilingualttsreader.analysis.LanguageDetector
import com.example.multilingualttsreader.analysis.LanguagePrediction
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MlKitLanguageDetector(
    private val identifier: LanguageIdentifier = createIdentifier(),
) : LanguageDetector {
    override suspend fun identifyPossibleLanguages(text: String): List<LanguagePrediction> =
        suspendCancellableCoroutine { continuation ->
            identifier
                .identifyPossibleLanguages(text)
                .addOnSuccessListener { languages ->
                    if (continuation.isActive) {
                        continuation.resume(
                            languages.map { language ->
                                LanguagePrediction(language.languageTag, language.confidence)
                            },
                        )
                    }
                }.addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }

    override fun close() = identifier.close()

    private companion object {
        const val ML_KIT_RESULT_THRESHOLD = 0.01f

        fun createIdentifier(): LanguageIdentifier =
            LanguageIdentification.getClient(
                LanguageIdentificationOptions
                    .Builder()
                    .setConfidenceThreshold(ML_KIT_RESULT_THRESHOLD)
                    .build(),
            )
    }
}
