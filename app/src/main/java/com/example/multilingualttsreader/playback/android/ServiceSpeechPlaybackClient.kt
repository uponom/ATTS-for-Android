package com.example.multilingualttsreader.playback.android

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.multilingualttsreader.intake.SharedTextEnvelope
import com.example.multilingualttsreader.intake.SharedTextExtractor
import com.example.multilingualttsreader.intake.SharedTextResult
import com.example.multilingualttsreader.playback.PlaybackError
import com.example.multilingualttsreader.playback.SpeechPlaybackClient
import com.example.multilingualttsreader.playback.SpeechPlaybackController
import com.example.multilingualttsreader.playback.SpeechPlaybackState
import com.example.multilingualttsreader.speech.SpeechPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ServiceSpeechPlaybackClient(
    context: Context,
    private val extractor: SharedTextExtractor = SharedTextExtractor(),
) : SpeechPlaybackClient {
    private val applicationContext = context.applicationContext
    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(SpeechPlaybackState())
    private val pendingResults = ArrayDeque<SharedTextResult>()
    private var pendingRate: Float? = null
    private var pendingStartFailure: SharedTextResult.Valid? = null
    private var controller: SpeechPlaybackController? = null
    private var stateJob: Job? = null
    private var bound = false
    private var closed = false

    override val state: StateFlow<SpeechPlaybackState> = mutableState.asStateFlow()

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName,
                service: IBinder,
            ) {
                if (closed) return
                val localBinder = service as? SpeechPlaybackService.LocalBinder ?: return
                controller = localBinder.playbackController
                stateJob?.cancel()
                stateJob =
                    clientScope.launch {
                        localBinder.playbackController.state.collect { mutableState.value = it }
                    }
                while (pendingResults.isNotEmpty()) {
                    localBinder.playbackController.accept(pendingResults.removeFirst())
                }
                pendingStartFailure?.let { failedResult ->
                    localBinder.playbackController.reject(
                        failedResult,
                        PlaybackError.FOREGROUND_SERVICE_UNAVAILABLE,
                    )
                }
                pendingStartFailure = null
                pendingRate?.let(localBinder.playbackController::setRate)
                pendingRate = null
            }

            override fun onServiceDisconnected(name: ComponentName) {
                stateJob?.cancel()
                stateJob = null
                controller = null
            }
        }

    init {
        bound =
            applicationContext.bindService(
                Intent(applicationContext, SpeechPlaybackService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
    }

    override fun accept(envelope: SharedTextEnvelope) {
        when (val result = extractor.extract(envelope)) {
            SharedTextResult.NotShared -> Unit
            is SharedTextResult.Invalid -> dispatchOrQueue(result)
            is SharedTextResult.Valid -> startForegroundCommand(SpeechPlaybackService.ACTION_SPEAK, result.text)
        }
    }

    override fun toggleStopContinue() {
        val action = SpeechPlaybackService.ACTION_TOGGLE_STOP_CONTINUE
        if (state.value.speech.phase == SpeechPhase.STOPPED) {
            startForegroundCommand(action)
        } else {
            applicationContext.startService(serviceIntent(action))
        }
    }

    override fun replay() {
        startForegroundCommand(SpeechPlaybackService.ACTION_REPLAY)
    }

    override fun setRate(rate: Float) {
        val currentController = controller
        if (currentController == null) {
            pendingRate = rate
        } else {
            currentController.setRate(rate)
        }
    }

    override fun clearDiagnostic() {
        controller?.clearDiagnostic()
        mutableState.value = mutableState.value.copy(lastDiagnostic = null)
    }

    override fun close() {
        if (closed) return
        closed = true
        stateJob?.cancel()
        controller = null
        pendingResults.clear()
        pendingStartFailure = null
        if (bound) applicationContext.unbindService(connection)
        clientScope.cancel()
    }

    private fun dispatchOrQueue(result: SharedTextResult) {
        val currentController = controller
        if (currentController == null) {
            pendingResults += result
        } else {
            currentController.accept(result)
        }
    }

    private fun startForegroundCommand(
        action: String,
        text: String? = null,
    ) {
        try {
            ContextCompat.startForegroundService(applicationContext, serviceIntent(action, text))
        } catch (_: RuntimeException) {
            pendingStartFailure = text?.let(SharedTextResult::Valid)
            mutableState.value =
                SpeechPlaybackState(
                    playbackError = PlaybackError.FOREGROUND_SERVICE_UNAVAILABLE,
                    receivedText = text ?: mutableState.value.receivedText,
                )
        }
    }

    private fun serviceIntent(
        action: String,
        text: String? = null,
    ): Intent =
        Intent(applicationContext, SpeechPlaybackService::class.java)
            .setAction(action)
            .apply { if (text != null) putExtra(SpeechPlaybackService.EXTRA_TEXT, text) }
}
