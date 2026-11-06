package com.example.multilingualttsreader.playback

import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.speech.SpeechStartReason
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

data class FailureDiagnostic(
    val timestampEpochMillis: Long,
    val providerId: String,
    val providerName: String,
    val errorCode: ProviderErrorCode,
    val operation: ProviderOperation?,
    val diagnosticCode: String?,
    val affectedLocales: Set<LocaleTag>,
    val startReason: SpeechStartReason?,
    val recoveryAttempts: Int,
) {
    init {
        require(timestampEpochMillis >= 0L) { "Diagnostic timestamp must not be negative" }
        require(providerId.isNotBlank()) { "Diagnostic provider ID must not be blank" }
        require(providerName.isNotBlank()) { "Diagnostic provider name must not be blank" }
        require(recoveryAttempts >= 0) { "Diagnostic recovery count must not be negative" }
    }

    fun asPlainText(): String =
        buildList {
            add("Time: ${Instant.ofEpochMilli(timestampEpochMillis)}")
            add("Provider: $providerName ($providerId)")
            add("Operation: ${operation?.name ?: "UNKNOWN"}")
            add("Error: ${errorCode.name}")
            add("Technical code: ${diagnosticCode ?: "NONE"}")
            add("Languages: ${affectedLocales.sortedBy { it.value }.joinToString { it.value }.ifEmpty { "NONE" }}")
            add("Start reason: ${startReason?.name ?: "UNKNOWN"}")
            add("Recovery attempts: $recoveryAttempts")
        }.joinToString(separator = "\n")
}

interface FailureDiagnosticStore {
    val latest: StateFlow<FailureDiagnostic?>

    fun record(diagnostic: FailureDiagnostic)

    fun clear()
}

class InMemoryFailureDiagnosticStore : FailureDiagnosticStore {
    private val mutableLatest = MutableStateFlow<FailureDiagnostic?>(null)
    override val latest: StateFlow<FailureDiagnostic?> = mutableLatest.asStateFlow()

    override fun record(diagnostic: FailureDiagnostic) {
        mutableLatest.value = diagnostic
    }

    override fun clear() {
        mutableLatest.value = null
    }
}
