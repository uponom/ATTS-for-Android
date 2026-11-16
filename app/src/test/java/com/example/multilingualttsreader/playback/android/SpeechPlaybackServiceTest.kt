package com.example.multilingualttsreader.playback.android

import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import com.example.multilingualttsreader.analysis.DeterministicLanguageAnalyzer
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.intake.SharedTextError
import com.example.multilingualttsreader.intake.SharedTextValidator
import com.example.multilingualttsreader.playback.SpeechPlaybackController
import com.example.multilingualttsreader.speech.FakeSpeechProvider
import com.example.multilingualttsreader.speech.SpeechPhase
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeechPlaybackServiceTest {
    private lateinit var serviceController: ServiceController<TestSpeechPlaybackService>
    private lateinit var service: TestSpeechPlaybackService
    private lateinit var provider: FakeSpeechProvider
    private lateinit var audioFocus: FakePlaybackAudioFocus
    private var destroyed = false

    @Before
    fun setUp() {
        provider = FakeSpeechProvider()
        audioFocus = FakePlaybackAudioFocus()
        TestSpeechPlaybackService.provider = provider
        TestSpeechPlaybackService.audioFocus = audioFocus
        serviceController = Robolectric.buildService(TestSpeechPlaybackService::class.java).create()
        service = serviceController.get()
    }

    @After
    fun tearDown() {
        if (!destroyed) serviceController.destroy()
    }

    @Test
    fun `valid command starts speech in foreground without exposing source text`() {
        val exactText = "Private shared text Привіт"

        start(SpeechPlaybackService.ACTION_SPEAK, exactText)

        assertEquals(1, audioFocus.requestCount)
        assertEquals(
            exactText,
            provider.requests
                .single()
                .document.originalText,
        )
        assertFalse(shadowOf(service).isStoppedBySelf)
        val notification = currentNotification()
        val visiblePayload =
            notification.extras
                .keySet()
                .mapNotNull { key -> notification.extras.getCharSequence(key)?.toString() }
                .joinToString()
        assertFalse(visiblePayload.contains(exactText))
        assertEquals(listOf("Stop", "Replay"), notification.actions.map { it.title.toString() })
        notification.actions.forEach { action ->
            assertFalse(
                shadowOf(action.actionIntent)
                    .savedIntent
                    .hasExtra(SpeechPlaybackService.EXTRA_TEXT),
            )
        }
    }

    @Test
    fun `stop retains service controller and continue resumes from latest source range`() {
        start(SpeechPlaybackService.ACTION_SPEAK, "Hello world")
        provider.sessions.single().emit(SpeechEvent.Started)
        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(6, 11)))
        idleMainLooper()

        start(SpeechPlaybackService.ACTION_TOGGLE_STOP_CONTINUE)

        assertEquals(SpeechPhase.STOPPED, service.playbackState().speech.phase)
        assertEquals(
            "Continue",
            currentNotification()
                .actions
                .first()
                .title
                .toString(),
        )
        assertEquals(1, audioFocus.abandonCount)

        start(SpeechPlaybackService.ACTION_TOGGLE_STOP_CONTINUE)

        assertEquals(2, provider.requests.size)
        assertEquals(6, provider.requests.last().startOffset)
        assertEquals(2, audioFocus.requestCount)
    }

    @Test
    fun `transient audio focus loss stops and gain continues from retained position`() {
        start(SpeechPlaybackService.ACTION_SPEAK, "Hello world")
        provider.sessions.single().emit(SpeechEvent.Started)
        provider.sessions.single().emit(SpeechEvent.Progress(SourceRange(6, 11)))
        idleMainLooper()

        audioFocus.emit(PlaybackAudioFocusChange.LOST_TRANSIENT)
        idleMainLooper()
        assertEquals(SpeechPhase.STOPPED, service.playbackState().speech.phase)

        audioFocus.emit(PlaybackAudioFocusChange.GAINED)
        idleMainLooper()

        assertEquals(2, provider.requests.size)
        assertEquals(6, provider.requests.last().startOffset)
        assertEquals(
            com.example.multilingualttsreader.speech.SpeechStartReason.AUDIO_FOCUS_RECOVERY,
            service.playbackState().speech.startReason,
        )
    }

    @Test
    fun `service destruction is the owner that closes provider and audio focus`() {
        start(SpeechPlaybackService.ACTION_SPEAK, "Hello")

        serviceController.destroy()
        destroyed = true

        assertEquals(1, provider.closeCount)
        assertEquals(1, audioFocus.closeCount)
    }

    @Test
    fun `denied audio focus reports safe playback error and does not synthesize`() {
        audioFocus.requestGranted = false

        start(SpeechPlaybackService.ACTION_SPEAK, "Do not disclose this text")

        assertTrue(provider.requests.isEmpty())
        assertEquals(SpeechPhase.NO_TEXT, service.playbackState().speech.phase)
        assertEquals(
            com.example.multilingualttsreader.playback.PlaybackError.AUDIO_FOCUS_UNAVAILABLE,
            service.playbackState().playbackError,
        )
    }

    @Test
    fun `service command rejects oversized text before focus or synthesis`() {
        val oversized = "a".repeat(SharedTextValidator.DEFAULT_MAX_UTF16_LENGTH + 1)

        start(SpeechPlaybackService.ACTION_SPEAK, oversized)

        assertEquals(0, audioFocus.requestCount)
        assertTrue(provider.requests.isEmpty())
        assertEquals(SharedTextError.TEXT_TOO_LARGE, service.playbackState().inputError)
    }

    private fun start(
        action: String,
        text: String? = null,
    ) {
        val intent =
            Intent(service, TestSpeechPlaybackService::class.java)
                .setAction(action)
                .apply { if (text != null) putExtra(SpeechPlaybackService.EXTRA_TEXT, text) }
        service.onStartCommand(intent, 0, 1)
        idleMainLooper()
    }

    private fun currentNotification() =
        shadowOf(service.getSystemService(NotificationManager::class.java))
            .allNotifications
            .single()

    private fun idleMainLooper() {
        shadowOf(Looper.getMainLooper()).idle()
    }
}

class TestSpeechPlaybackService : SpeechPlaybackService() {
    override fun createPlaybackController(scope: CoroutineScope): SpeechPlaybackController =
        SpeechPlaybackController(
            provider = provider,
            scope = scope,
            languageAnalyzer = DeterministicLanguageAnalyzer(),
            analysisDispatcher = Dispatchers.Main.immediate,
        )

    override fun createAudioFocus(onChange: (PlaybackAudioFocusChange) -> Unit): PlaybackAudioFocus {
        audioFocus.listener = onChange
        return audioFocus
    }

    fun playbackState() =
        (onBind(null) as LocalBinder)
            .playbackController.state.value

    companion object {
        lateinit var provider: FakeSpeechProvider
        lateinit var audioFocus: FakePlaybackAudioFocus
    }
}

class FakePlaybackAudioFocus : PlaybackAudioFocus {
    lateinit var listener: (PlaybackAudioFocusChange) -> Unit
    var requestGranted = true
    var requestCount = 0
    var abandonCount = 0
    var closeCount = 0
    private var held = false

    override fun request(): Boolean {
        requestCount++
        held = requestGranted
        return held
    }

    override fun abandon() {
        if (!held) return
        held = false
        abandonCount++
    }

    override fun close() {
        closeCount++
    }

    fun emit(change: PlaybackAudioFocusChange) = listener(change)
}
