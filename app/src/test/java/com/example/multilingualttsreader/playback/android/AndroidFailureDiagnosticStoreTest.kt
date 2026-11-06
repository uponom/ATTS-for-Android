package com.example.multilingualttsreader.playback.android

import androidx.test.core.app.ApplicationProvider
import com.example.multilingualttsreader.domain.SupportedLocales
import com.example.multilingualttsreader.playback.FailureDiagnostic
import com.example.multilingualttsreader.speech.SpeechStartReason
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderOperation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidFailureDiagnosticStoreTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before
    fun clearPreferences() {
        context
            .getSharedPreferences("failure_diagnostics", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `stores only the latest diagnostic and reloads it`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        var now = 1_000L
        val store = AndroidFailureDiagnosticStore(context, scope) { now }

        store.record(diagnostic(timestamp = now, code = "FIRST"))
        now++
        val latest = diagnostic(timestamp = now, code = "SECOND")
        store.record(latest)

        val reloaded = AndroidFailureDiagnosticStore(context, scope) { now }
        assertEquals(latest, reloaded.latest.value)
        scope.cancel()
    }

    @Test
    fun `automatically clears the diagnostic after seven days`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val store = AndroidFailureDiagnosticStore(context, scope) { 0L }
        store.record(diagnostic(timestamp = 0L, code = "EXPIRES"))

        scope.advanceTimeBy(AndroidFailureDiagnosticStore.RETENTION_MILLIS)
        dispatcher.scheduler.runCurrent()

        assertNull(store.latest.value)
        scope.cancel()
    }

    private fun diagnostic(
        timestamp: Long,
        code: String,
    ) = FailureDiagnostic(
        timestampEpochMillis = timestamp,
        providerId = "android-local",
        providerName = "Android Text-to-Speech",
        errorCode = ProviderErrorCode.TTS_SERVICE_UNAVAILABLE,
        operation = ProviderOperation.LANGUAGE_CHECK,
        diagnosticCode = code,
        affectedLocales = setOf(SupportedLocales.Russian),
        startReason = SpeechStartReason.AUDIO_FOCUS_RECOVERY,
        recoveryAttempts = 2,
    )
}
