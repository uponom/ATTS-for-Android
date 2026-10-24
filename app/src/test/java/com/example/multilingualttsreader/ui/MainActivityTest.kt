package com.example.multilingualttsreader.ui

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.multilingualttsreader.speech.FakeSpeechProvider
import com.example.multilingualttsreader.speech.SpeechPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {
    private lateinit var provider: FakeSpeechProvider
    private var controller: ActivityController<TestMainActivity>? = null

    @Before
    fun setUp() {
        provider = FakeSpeechProvider()
        TestMainActivity.provider = provider
    }

    @After
    fun tearDown() {
        controller?.close()
        controller = null
    }

    @Test
    fun `direct cold start shows no text state`() {
        val activity = launch(Intent(Intent.ACTION_MAIN))
        idleMainLooper()

        assertEquals(SpeechPhase.NO_TEXT, activity.readerViewModel.uiState.value.speech.phase)
        assertNull(activity.readerViewModel.uiState.value.speech.document)
        assertEquals(0, provider.requests.size)
    }

    @Test
    fun `shared cold start keeps exact text and starts automatically`() {
        val exactText = "  Привіт, world!\n"
        val activity = launch(sharedIntent(exactText))
        idleMainLooper()

        assertEquals(
            exactText,
            activity.readerViewModel.uiState.value.speech.document
                ?.originalText,
        )
        assertEquals(
            exactText,
            provider.requests
                .single()
                .document.originalText,
        )
    }

    @Test
    fun `new intent replaces text in existing activity`() {
        val activity = launch(sharedIntent("Hello"))
        idleMainLooper()
        val firstSession = provider.sessions.single()

        controller?.newIntent(sharedIntent("Налаштував Zugriff"))
        idleMainLooper()

        assertEquals(1, firstSession.stopCount)
        assertEquals("Налаштував Zugriff", activity.intent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(
            "Налаштував Zugriff",
            activity.readerViewModel.uiState.value.speech.document
                ?.originalText,
        )
    }

    @Test
    fun `configuration change retains ViewModel and speech session`() {
        val activity = launch(sharedIntent("Hello"))
        idleMainLooper()
        val originalViewModel = activity.readerViewModel
        val originalSession = provider.sessions.single()

        controller?.configurationChange()
        idleMainLooper()
        val recreatedActivity = checkNotNull(controller).get()

        assertSame(originalViewModel, recreatedActivity.readerViewModel)
        assertEquals(0, originalSession.stopCount)
        assertEquals(1, provider.requests.size)
    }

    @Test
    fun `process restoration does not replay the old share intent`() {
        launch(sharedIntent("Hello"))
        idleMainLooper()
        val savedState = Bundle()
        checkNotNull(controller)
            .pause()
            .saveInstanceState(savedState)
            .stop()
            .destroy()
        controller = null

        provider = FakeSpeechProvider()
        TestMainActivity.provider = provider
        val restored =
            Robolectric
                .buildActivity(TestMainActivity::class.java, sharedIntent("Hello"))
                .setup(savedState)
        controller = restored
        idleMainLooper()

        assertNull(
            restored
                .get()
                .readerViewModel.uiState.value.speech.document,
        )
        assertEquals(0, provider.requests.size)
    }

    private fun launch(intent: Intent): TestMainActivity {
        val built = Robolectric.buildActivity(TestMainActivity::class.java, intent).setup()
        controller = built
        return built.get()
    }

    private fun sharedIntent(text: String): Intent =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)

    private fun idleMainLooper() {
        shadowOf(Looper.getMainLooper()).idle()
    }
}

class TestMainActivity : MainActivity() {
    override fun createReaderViewModelFactory(): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ReaderViewModel(TestSpeechPlaybackClient(provider)) as T
            }
        }

    companion object {
        lateinit var provider: FakeSpeechProvider
    }
}
