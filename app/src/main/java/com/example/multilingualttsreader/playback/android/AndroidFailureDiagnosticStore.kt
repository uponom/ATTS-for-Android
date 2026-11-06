package com.example.multilingualttsreader.playback.android

import android.content.Context
import androidx.core.content.edit
import com.example.multilingualttsreader.domain.LocaleTag
import com.example.multilingualttsreader.playback.FailureDiagnostic
import com.example.multilingualttsreader.playback.FailureDiagnosticStore
import com.example.multilingualttsreader.speech.SpeechStartReason
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AndroidFailureDiagnosticStore(
    context: Context,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : FailureDiagnosticStore {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val mutableLatest = MutableStateFlow(readStored())
    private var expiryJob: Job? = null

    override val latest: StateFlow<FailureDiagnostic?> = mutableLatest.asStateFlow()

    init {
        scheduleExpiry(mutableLatest.value)
    }

    override fun record(diagnostic: FailureDiagnostic) {
        preferences.edit {
            clear()
            putLong(KEY_TIMESTAMP, diagnostic.timestampEpochMillis)
            putString(KEY_PROVIDER_ID, diagnostic.providerId)
            putString(KEY_PROVIDER_NAME, diagnostic.providerName)
            putString(KEY_ERROR_CODE, diagnostic.errorCode.name)
            putString(KEY_OPERATION, diagnostic.operation?.name)
            putString(KEY_DIAGNOSTIC_CODE, diagnostic.diagnosticCode)
            putStringSet(KEY_LOCALES, diagnostic.affectedLocales.mapTo(linkedSetOf()) { it.value })
            putString(KEY_START_REASON, diagnostic.startReason?.name)
            putInt(KEY_RECOVERY_ATTEMPTS, diagnostic.recoveryAttempts)
        }
        mutableLatest.value = diagnostic
        scheduleExpiry(diagnostic)
    }

    override fun clear() {
        expiryJob?.cancel()
        expiryJob = null
        preferences.edit { clear() }
        mutableLatest.value = null
    }

    private fun readStored(): FailureDiagnostic? {
        if (!preferences.contains(KEY_TIMESTAMP)) return null
        val timestamp = preferences.getLong(KEY_TIMESTAMP, -1L)
        if (timestamp < 0L || now() - timestamp >= RETENTION_MILLIS) {
            preferences.edit { clear() }
            return null
        }
        return runCatching {
            FailureDiagnostic(
                timestampEpochMillis = timestamp,
                providerId = checkNotNull(preferences.getString(KEY_PROVIDER_ID, null)),
                providerName = checkNotNull(preferences.getString(KEY_PROVIDER_NAME, null)),
                errorCode = ProviderErrorCode.valueOf(checkNotNull(preferences.getString(KEY_ERROR_CODE, null))),
                operation = preferences.getString(KEY_OPERATION, null)?.let(ProviderOperation::valueOf),
                diagnosticCode = preferences.getString(KEY_DIAGNOSTIC_CODE, null),
                affectedLocales =
                    preferences
                        .getStringSet(KEY_LOCALES, emptySet())
                        .orEmpty()
                        .mapTo(linkedSetOf(), ::LocaleTag),
                startReason = preferences.getString(KEY_START_REASON, null)?.let(SpeechStartReason::valueOf),
                recoveryAttempts = preferences.getInt(KEY_RECOVERY_ATTEMPTS, 0),
            )
        }.getOrElse {
            preferences.edit { clear() }
            null
        }
    }

    private fun scheduleExpiry(diagnostic: FailureDiagnostic?) {
        expiryJob?.cancel()
        expiryJob = null
        diagnostic ?: return
        val remaining = RETENTION_MILLIS - (now() - diagnostic.timestampEpochMillis)
        if (remaining <= 0L) {
            clear()
            return
        }
        expiryJob =
            scope.launch {
                delay(remaining)
                if (mutableLatest.value?.timestampEpochMillis == diagnostic.timestampEpochMillis) clear()
            }
    }

    companion object {
        const val RETENTION_MILLIS = 7L * 24L * 60L * 60L * 1_000L
        private const val PREFERENCES_NAME = "failure_diagnostics"
        private const val KEY_TIMESTAMP = "timestamp"
        private const val KEY_PROVIDER_ID = "provider_id"
        private const val KEY_PROVIDER_NAME = "provider_name"
        private const val KEY_ERROR_CODE = "error_code"
        private const val KEY_OPERATION = "operation"
        private const val KEY_DIAGNOSTIC_CODE = "diagnostic_code"
        private const val KEY_LOCALES = "locales"
        private const val KEY_START_REASON = "start_reason"
        private const val KEY_RECOVERY_ATTEMPTS = "recovery_attempts"
    }
}
