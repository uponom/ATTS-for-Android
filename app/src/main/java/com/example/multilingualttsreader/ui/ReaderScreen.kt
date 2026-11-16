package com.example.multilingualttsreader.ui

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.multilingualttsreader.R
import com.example.multilingualttsreader.config.AppDefaults
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.playback.FailureDiagnostic
import com.example.multilingualttsreader.playback.PlaybackError
import com.example.multilingualttsreader.speech.SpeechPhase
import com.example.multilingualttsreader.speech.provider.ProviderError
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderWarning
import com.example.multilingualttsreader.speech.provider.SpeechRequest
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
@Suppress("FunctionName")
internal fun ReaderScreen(
    state: ReaderUiState,
    onStopContinue: () -> Unit,
    onReplay: () -> Unit,
    onRateChange: (Float) -> Unit,
    onClearDiagnostic: () -> Unit,
) {
    val speech = state.speech
    val displayText = state.receivedText ?: speech.document?.originalText
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(16.dp))
            if (displayText == null) {
                EmptyReaderContent(
                    inputError = state.inputError,
                    diagnostic = state.lastDiagnostic,
                    onClearDiagnostic = onClearDiagnostic,
                )
            } else {
                Text(
                    text =
                        if (state.isAnalyzing) {
                            stringResource(R.string.state_analyzing)
                        } else {
                            phaseLabel(speech.phase)
                        },
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(12.dp))
                SelectionContainer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    Text(
                        text = displayText,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                ReaderMessage(
                    inputError = state.inputError,
                    playbackError = state.playbackError,
                    providerError = speech.error,
                    warning = speech.warning,
                )
                state.lastDiagnostic?.let { diagnostic ->
                    DiagnosticSection(
                        diagnostic = diagnostic,
                        initiallyExpanded = speech.error != null,
                        onClear = onClearDiagnostic,
                    )
                }
                RateControl(speech.rate, enabled = !state.isAnalyzing, onRateChange)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    OutlinedButton(
                        onClick = onStopContinue,
                        enabled =
                            !state.isAnalyzing &&
                                (
                                    speech.phase == SpeechPhase.INITIALIZING ||
                                        speech.phase == SpeechPhase.SPEAKING ||
                                        speech.phase == SpeechPhase.STOPPED
                                ),
                    ) {
                        Text(
                            stringResource(
                                if (speech.phase == SpeechPhase.STOPPED) {
                                    R.string.continue_speech
                                } else {
                                    R.string.stop
                                },
                            ),
                        )
                    }
                    Button(
                        onClick = onReplay,
                        enabled = !state.isAnalyzing && speech.document != null,
                    ) {
                        Text(stringResource(R.string.replay))
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun DiagnosticSection(
    diagnostic: FailureDiagnostic,
    initiallyExpanded: Boolean,
    onClear: () -> Unit,
) {
    var expanded by remember(diagnostic.timestampEpochMillis) { mutableStateOf(initiallyExpanded) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Text(stringResource(if (expanded) R.string.hide_technical_details else R.string.technical_details))
    }
    if (expanded) {
        Text(
            text = diagnostic.asPlainText(),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(
                            ClipEntry(ClipData.newPlainText("TTS diagnostics", diagnostic.asPlainText())),
                        )
                    }
                },
            ) {
                Text(stringResource(R.string.copy_diagnostics))
            }
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.clear_diagnostics))
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun EmptyReaderContent(
    inputError: SharedTextError?,
    diagnostic: FailureDiagnostic?,
    onClearDiagnostic: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.share_explanation),
            style = MaterialTheme.typography.bodyLarge,
        )
        inputError?.let { error ->
            Text(
                text = inputErrorLabel(error),
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.error,
            )
        }
        diagnostic?.let {
            DiagnosticSection(
                diagnostic = it,
                initiallyExpanded = false,
                onClear = onClearDiagnostic,
            )
        }
    }
}

@Composable
@Suppress("FunctionName")
private fun ReaderMessage(
    inputError: SharedTextError?,
    playbackError: PlaybackError?,
    providerError: ProviderError?,
    warning: ProviderWarning?,
) {
    val message =
        when {
            inputError != null -> inputErrorLabel(inputError)
            playbackError != null -> playbackErrorLabel(playbackError)
            providerError != null -> providerErrorLabel(providerError)
            warning != null -> warningLabel(warning)
            else -> null
        }
    message?.let {
        Text(
            text = it,
            modifier = Modifier.padding(top = 12.dp),
            color =
                if (inputError != null || playbackError != null || providerError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.secondary
                },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun playbackErrorLabel(error: PlaybackError): String =
    stringResource(
        when (error) {
            PlaybackError.AUDIO_FOCUS_UNAVAILABLE -> R.string.error_audio_focus_unavailable
            PlaybackError.FOREGROUND_SERVICE_UNAVAILABLE -> R.string.error_foreground_service_unavailable
        },
    )

@Composable
@Suppress("FunctionName")
private fun RateControl(
    rate: Float,
    enabled: Boolean,
    onRateChange: (Float) -> Unit,
) {
    var pendingRate by remember(rate) { mutableFloatStateOf(rate) }
    Text(
        text = stringResource(R.string.speech_rate, String.format(Locale.ROOT, "%.1f", pendingRate)),
        modifier = Modifier.padding(top = 16.dp),
        style = MaterialTheme.typography.labelLarge,
    )
    Slider(
        value = pendingRate,
        enabled = enabled,
        onValueChange = { pendingRate = it },
        onValueChangeFinished = { onRateChange(pendingRate) },
        valueRange = SpeechRequest.MIN_RATE..SpeechRequest.MAX_RATE,
        steps = 14,
    )
}

@Composable
private fun phaseLabel(phase: SpeechPhase): String =
    stringResource(
        when (phase) {
            SpeechPhase.NO_TEXT -> R.string.state_no_text
            SpeechPhase.INITIALIZING -> R.string.state_initializing
            SpeechPhase.SPEAKING -> R.string.state_speaking
            SpeechPhase.COMPLETED -> R.string.state_completed
            SpeechPhase.STOPPED -> R.string.state_stopped
            SpeechPhase.ERROR -> R.string.state_error
        },
    )

@Composable
private fun inputErrorLabel(error: SharedTextError): String =
    stringResource(
        when (error) {
            SharedTextError.UNSUPPORTED_MIME_TYPE -> R.string.error_unsupported_share
            SharedTextError.MISSING_TEXT -> R.string.error_missing_text
            SharedTextError.INVALID_TEXT_TYPE -> R.string.error_invalid_text
            SharedTextError.EMPTY_TEXT -> R.string.error_empty_text
            SharedTextError.TEXT_TOO_LARGE -> R.string.error_text_too_large
            SharedTextError.TEXT_TOO_COMPLEX -> R.string.error_text_too_complex
        },
    )

@Composable
private fun providerErrorLabel(error: ProviderError): String {
    val resource =
        when (error.code) {
            ProviderErrorCode.INITIALIZATION_FAILED -> R.string.error_tts_initialization
            ProviderErrorCode.LANGUAGE_DATA_MISSING -> R.string.error_language_data_missing
            ProviderErrorCode.LOCALE_NOT_SUPPORTED -> R.string.error_locale_not_supported
            ProviderErrorCode.TTS_SERVICE_UNAVAILABLE -> R.string.error_tts_service_unavailable
            ProviderErrorCode.VOICE_UNAVAILABLE -> R.string.error_voice_unavailable
            ProviderErrorCode.REQUEST_REJECTED -> R.string.error_request_rejected
            ProviderErrorCode.SYNTHESIS_FAILED -> R.string.error_synthesis_failed
            ProviderErrorCode.PROVIDER_CLOSED -> R.string.error_provider_closed
        }
    val localeSuffix =
        error.affectedLocales
            .map { it.value }
            .sorted()
            .joinToString()
    return if (localeSuffix.isEmpty()) {
        stringResource(resource)
    } else {
        stringResource(R.string.error_with_locales, stringResource(resource), localeSuffix)
    }
}

@Composable
private fun warningLabel(warning: ProviderWarning): String =
    stringResource(
        when (warning) {
            ProviderWarning.DEGRADED_TO_SINGLE_LOCALE -> R.string.warning_degraded_locale
        },
    )

@Composable
@Suppress("FunctionName")
internal fun MultilingualTtsReaderTheme(
    useDarkTheme: Boolean = AppDefaults.USE_DARK_THEME,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (useDarkTheme) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}
