package com.example.multilingualttsreader.playback.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.multilingualttsreader.R
import com.example.multilingualttsreader.analysis.MlLanguageAnalyzer
import com.example.multilingualttsreader.analysis.mlkit.MlKitLanguageDetector
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.intake.SharedTextResult
import com.example.multilingualttsreader.playback.PlaybackError
import com.example.multilingualttsreader.playback.SpeechPlaybackController
import com.example.multilingualttsreader.playback.SpeechPlaybackState
import com.example.multilingualttsreader.speech.SpeechPhase
import com.example.multilingualttsreader.speech.android.AndroidTextToSpeechProvider
import com.example.multilingualttsreader.speech.android.PlatformAndroidTtsEngineFactory
import com.example.multilingualttsreader.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

open class SpeechPlaybackService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val binder = LocalBinder()
    private lateinit var controller: SpeechPlaybackController
    private lateinit var audioFocus: PlaybackAudioFocus
    private var isForeground = false
    private var foregroundStartPending = false
    private var resumeAfterTransientFocusLoss = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        controller = createPlaybackController(serviceScope)
        audioFocus = createAudioFocus(::handleAudioFocusChange)
        serviceScope.launch {
            controller.state.collectLatest(::handleState)
        }
    }

    protected open fun createPlaybackController(scope: CoroutineScope): SpeechPlaybackController =
        SpeechPlaybackController(
            provider =
                AndroidTextToSpeechProvider(
                    PlatformAndroidTtsEngineFactory(applicationContext),
                ),
            scope = scope,
            languageAnalyzer = MlLanguageAnalyzer(MlKitLanguageDetector()),
            diagnosticStore = AndroidFailureDiagnosticStore(applicationContext, scope),
        )

    protected open fun createAudioFocus(onChange: (PlaybackAudioFocusChange) -> Unit): PlaybackAudioFocus =
        AndroidPlaybackAudioFocus(applicationContext, onChange)

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_SPEAK -> {
                foregroundStartPending = true
                enterForeground(controller.state.value)
                val text = intent.safeTextExtra()
                val result =
                    when {
                        text == null -> SharedTextResult.Invalid(SharedTextError.MISSING_TEXT)
                        text.isBlank() -> SharedTextResult.Invalid(SharedTextError.EMPTY_TEXT)
                        else -> SharedTextResult.Valid(text)
                    }
                if (result is SharedTextResult.Valid && !audioFocus.request()) {
                    controller.reject(result, PlaybackError.AUDIO_FOCUS_UNAVAILABLE)
                } else {
                    controller.accept(result)
                }
            }
            ACTION_TOGGLE_STOP_CONTINUE -> {
                if (controller.state.value.speech.phase == SpeechPhase.STOPPED) {
                    foregroundStartPending = true
                    enterForeground(controller.state.value)
                    if (!audioFocus.request()) {
                        controller.reject(null, PlaybackError.AUDIO_FOCUS_UNAVAILABLE)
                        return START_NOT_STICKY
                    }
                } else {
                    resumeAfterTransientFocusLoss = false
                }
                controller.toggleStopContinue()
            }
            ACTION_REPLAY -> {
                foregroundStartPending = true
                enterForeground(controller.state.value)
                if (audioFocus.request()) {
                    controller.replay()
                } else {
                    controller.reject(null, PlaybackError.AUDIO_FOCUS_UNAVAILABLE)
                }
            }
            ACTION_STOP -> {
                resumeAfterTransientFocusLoss = false
                controller.stop()
            }
            else -> Unit
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (::controller.isInitialized) controller.close()
        if (::audioFocus.isInitialized) audioFocus.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleState(state: SpeechPlaybackState) {
        if (
            foregroundStartPending &&
            (
                state.inputError != null ||
                    state.playbackError != null ||
                    state.isAnalyzing ||
                    state.speech.phase != SpeechPhase.NO_TEXT
            )
        ) {
            foregroundStartPending = false
        }
        if (
            resumeAfterTransientFocusLoss &&
            (
                state.speech.phase == SpeechPhase.INITIALIZING ||
                    state.speech.phase == SpeechPhase.SPEAKING
            )
        ) {
            controller.stop()
            return
        }
        if (state.speech.phase == SpeechPhase.STOPPED && !resumeAfterTransientFocusLoss) {
            audioFocus.abandon()
        }
        val shouldRemainForeground =
            foregroundStartPending ||
                state.inputError == null &&
                state.playbackError == null &&
                (
                    state.isAnalyzing ||
                        state.speech.phase == SpeechPhase.INITIALIZING ||
                        state.speech.phase == SpeechPhase.SPEAKING ||
                        state.speech.phase == SpeechPhase.STOPPED
                )
        if (shouldRemainForeground) {
            enterForeground(state)
        } else if (isForeground) {
            audioFocus.abandon()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForeground = false
            stopSelf()
        }
    }

    private fun handleAudioFocusChange(change: PlaybackAudioFocusChange) {
        when (change) {
            PlaybackAudioFocusChange.GAINED -> {
                val state = controller.state.value
                if (resumeAfterTransientFocusLoss && state.isAnalyzing) {
                    resumeAfterTransientFocusLoss = false
                } else if (resumeAfterTransientFocusLoss && state.speech.phase == SpeechPhase.STOPPED) {
                    resumeAfterTransientFocusLoss = false
                    foregroundStartPending = true
                    enterForeground(state)
                    controller.continueAfterAudioFocus()
                }
            }
            PlaybackAudioFocusChange.LOST_TRANSIENT -> {
                val state = controller.state.value
                resumeAfterTransientFocusLoss =
                    state.isAnalyzing ||
                    state.speech.phase == SpeechPhase.INITIALIZING ||
                    state.speech.phase == SpeechPhase.SPEAKING
                if (state.speech.phase == SpeechPhase.INITIALIZING || state.speech.phase == SpeechPhase.SPEAKING) {
                    controller.stop()
                }
            }
            PlaybackAudioFocusChange.LOST -> {
                resumeAfterTransientFocusLoss = false
                if (controller.state.value.isAnalyzing) {
                    controller.reject(null, PlaybackError.AUDIO_FOCUS_UNAVAILABLE)
                } else {
                    controller.stop()
                }
                audioFocus.abandon()
            }
        }
    }

    private fun enterForeground(state: SpeechPlaybackState) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(state),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            },
        )
        isForeground = true
    }

    private fun buildNotification(state: SpeechPlaybackState): Notification {
        val stopped = state.speech.phase == SpeechPhase.STOPPED
        val toggleLabel = if (stopped) R.string.notification_continue else R.string.notification_stop
        val toggleIcon = if (stopped) R.drawable.ic_play else R.drawable.ic_stop
        return NotificationCompat
            .Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speech_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(notificationStateText(state)))
            .setContentIntent(contentPendingIntent())
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(toggleIcon, getString(toggleLabel), servicePendingIntent(ACTION_TOGGLE_STOP_CONTINUE, 1))
            .addAction(R.drawable.ic_replay, getString(R.string.replay), servicePendingIntent(ACTION_REPLAY, 2))
            .build()
    }

    private fun notificationStateText(state: SpeechPlaybackState): Int =
        when {
            state.isAnalyzing -> R.string.state_analyzing
            state.speech.phase == SpeechPhase.SPEAKING -> R.string.state_speaking
            state.speech.phase == SpeechPhase.STOPPED -> R.string.state_stopped
            else -> R.string.state_initializing
        }

    private fun contentPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun servicePendingIntent(
        action: String,
        requestCode: Int,
    ): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, SpeechPlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun createNotificationChannel() {
        val channel =
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    private fun Intent.safeTextExtra(): String? =
        try {
            extras?.get(EXTRA_TEXT) as? String
        } catch (_: RuntimeException) {
            null
        }

    inner class LocalBinder : Binder() {
        val playbackController: SpeechPlaybackController
            get() = controller
    }

    companion object {
        const val ACTION_SPEAK = "com.example.multilingualttsreader.action.SPEAK"
        const val ACTION_TOGGLE_STOP_CONTINUE =
            "com.example.multilingualttsreader.action.TOGGLE_STOP_CONTINUE"
        const val ACTION_REPLAY = "com.example.multilingualttsreader.action.REPLAY"
        const val ACTION_STOP = "com.example.multilingualttsreader.action.STOP"
        const val EXTRA_TEXT = "com.example.multilingualttsreader.extra.TEXT"
        const val NOTIFICATION_CHANNEL_ID = "speech_playback"
        const val NOTIFICATION_ID = 1001
    }
}
