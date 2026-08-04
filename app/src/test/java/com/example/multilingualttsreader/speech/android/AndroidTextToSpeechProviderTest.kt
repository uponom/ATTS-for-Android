package com.example.multilingualttsreader.speech.android

import android.speech.tts.TextToSpeech
import android.text.SpannableString
import com.example.multilingualttsreader.analysis.DeterministicLanguageSegmenter
import com.example.multilingualttsreader.domain.SourceRange
import com.example.multilingualttsreader.domain.SupportedLocales
import com.example.multilingualttsreader.speech.provider.ProviderAvailability
import com.example.multilingualttsreader.speech.provider.ProviderErrorCode
import com.example.multilingualttsreader.speech.provider.ProviderStartResult
import com.example.multilingualttsreader.speech.provider.ProviderWarning
import com.example.multilingualttsreader.speech.provider.SpeechEvent
import com.example.multilingualttsreader.speech.provider.SpeechRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidTextToSpeechProviderTest {
    private val segmenter = DeterministicLanguageSegmenter()

    @Test
    fun `prepares all requested local voices`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)

            val availability = provider.prepare(SupportedLocales.all)

            assertTrue(availability is ProviderAvailability.Available)
            assertEquals(4, (availability as ProviderAvailability.Available).voices.size)
            assertTrue(availability.voices.all { voice -> voice.locale in SupportedLocales.all })
            assertEquals(1, factory.createCount)
        }

    @Test
    fun `reports unavailable Ukrainian locale`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.languageAvailability["uk-UA"] = TextToSpeech.LANG_MISSING_DATA
            val provider = AndroidTextToSpeechProvider(factory)

            val availability = provider.prepare(setOf(SupportedLocales.Ukrainian))

            assertEquals(
                ProviderErrorCode.LOCALE_UNAVAILABLE,
                (availability as ProviderAvailability.Unavailable).error.code,
            )
            assertEquals(setOf(SupportedLocales.Ukrainian), availability.error.affectedLocales)
        }

    @Test
    fun `reports missing local voice and ignores network voice`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.voices =
                listOf(
                    AndroidTtsVoice(
                        id = "network-uk",
                        displayName = "Network Ukrainian",
                        locale = Locale.forLanguageTag("uk-UA"),
                        requiresNetwork = true,
                    ),
                )
            val provider = AndroidTextToSpeechProvider(factory)

            val availability = provider.prepare(setOf(SupportedLocales.Ukrainian))

            assertEquals(
                ProviderErrorCode.VOICE_UNAVAILABLE,
                (availability as ProviderAvailability.Unavailable).error.code,
            )
        }

    @Test
    fun `reports initialization failure and closes failed engine`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory(TextToSpeech.ERROR)
            val provider = AndroidTextToSpeechProvider(factory)

            val availability = provider.prepare(setOf(SupportedLocales.EnglishUnitedStates))

            assertEquals(
                ProviderErrorCode.INITIALIZATION_FAILED,
                (availability as ProviderAvailability.Unavailable).error.code,
            )
            assertEquals(1, factory.engine.shutdownCount)
        }

    @Test
    fun `speaks long input as ordered chunks and completes`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.maxSpeechInputLength = 14
            val provider = AndroidTextToSpeechProvider(factory)
            val request = SpeechRequest(segmenter.segment("One sentence. Two sentence."), 1.2f)

            val result = provider.start(request) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }
            assertEquals(2, factory.engine.spokenItems.size)
            val first = factory.engine.spokenItems.first()
            val second = factory.engine.spokenItems.last()
            assertTrue(first.text is SpannableString)
            assertEquals(TextToSpeech.QUEUE_FLUSH, first.queueMode)
            assertEquals(TextToSpeech.QUEUE_ADD, second.queueMode)
            assertEquals(1.2f, factory.engine.speechRate)

            factory.engine.emitStart(first.utteranceId)
            factory.engine.emitDone(first.utteranceId)
            factory.engine.emitStart(second.utteranceId)
            factory.engine.emitDone(second.utteranceId)

            assertEquals(
                listOf(
                    SpeechEvent.Started,
                    SpeechEvent.Progress(SourceRange(0, 14)),
                    SpeechEvent.Progress(SourceRange(14, request.document.originalText.length)),
                    SpeechEvent.Completed,
                ),
                collectedEvents.await(),
            )
            assertEquals(
                request.document.originalText,
                factory.engine.spokenItems.joinToString("") { it.text.toString() },
            )
        }

    @Test
    fun `sets language explicitly for every mixed language range`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)
            val source =
                "После создания открыть проект в Android Studio и проверить сборку и Share Sheet"
            val request = SpeechRequest(segmenter.segment(source), 1f)

            val result = provider.start(request) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }
            assertEquals(request.document.segments.size, factory.engine.spokenItems.size)
            factory.engine.spokenItems.forEach { item ->
                factory.engine.emitStart(item.utteranceId)
                factory.engine.emitDone(item.utteranceId)
            }

            assertEquals(
                listOf("ru-RU", "en-US", "ru-RU", "en-US"),
                factory.engine.spokenItems.map { it.language?.toLanguageTag() },
            )
            assertEquals(source, factory.engine.spokenItems.joinToString("") { it.text.toString() })
            assertEquals(
                listOf(SpeechEvent.Started) +
                    request.document.segments.map { SpeechEvent.Progress(it.range) } +
                    SpeechEvent.Completed,
                collectedEvents.await(),
            )
        }

    @Test
    fun `prequeues mixed language ranges before the first callback`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)
            val source = "Русский English снова Deutsch"

            provider.start(SpeechRequest(segmenter.segment(source), 1f))

            assertEquals(4, factory.engine.spokenItems.size)
            assertEquals(
                listOf(
                    TextToSpeech.QUEUE_FLUSH,
                    TextToSpeech.QUEUE_ADD,
                    TextToSpeech.QUEUE_ADD,
                    TextToSpeech.QUEUE_ADD,
                ),
                factory.engine.spokenItems.map { it.queueMode },
            )
            assertEquals(source, factory.engine.spokenItems.joinToString("") { it.text.toString() })
        }

    @Test
    fun `queues a noticeable pause for long dashes without speaking them`() =
        runTest {
            listOf('—', '–').forEach { dash ->
                val factory = FakeAndroidTtsEngineFactory()
                val provider = AndroidTextToSpeechProvider(factory)
                val source = "PlayStation 5 $dash 5,03 ГБ"

                val result =
                    provider.start(SpeechRequest(segmenter.segment(source), 1f)) as ProviderStartResult.Started
                val collectedEvents = async { result.session.events.toList() }

                assertEquals(1, factory.engine.silentItems.size)
                assertEquals(
                    300L,
                    factory.engine.silentItems
                        .single()
                        .durationMillis,
                )
                assertEquals(
                    listOf(
                        TextToSpeech.QUEUE_FLUSH,
                        TextToSpeech.QUEUE_ADD,
                        TextToSpeech.QUEUE_ADD,
                        TextToSpeech.QUEUE_ADD,
                    ),
                    factory.engine.queuedItems.map { it.queueMode },
                )
                assertEquals(
                    listOf("PlayStation 5 ", " 5,03 ", "ГБ"),
                    factory.engine.spokenItems.map { it.text.toString() },
                )

                factory.engine.queuedItems.forEach { item ->
                    factory.engine.emitStart(item.utteranceId)
                    factory.engine.emitDone(item.utteranceId)
                }
                val dashStart = source.indexOf(dash)
                val russianStart = source.indexOf("ГБ")
                assertEquals(
                    listOf(
                        SpeechEvent.Started,
                        SpeechEvent.Progress(SourceRange(0, dashStart)),
                        SpeechEvent.Progress(SourceRange(dashStart, dashStart + 1)),
                        SpeechEvent.Progress(SourceRange(dashStart + 1, russianStart)),
                        SpeechEvent.Progress(SourceRange(russianStart, source.length)),
                        SpeechEvent.Completed,
                    ),
                    collectedEvents.await(),
                )
            }
        }

    @Test
    fun `starts at requested source offset and maps engine progress to source`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)
            val document = segmenter.segment("Hello world again")
            val request = SpeechRequest(document, 1f, startOffset = 6)

            val result = provider.start(request) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }
            val spoken = factory.engine.spokenItems.single()
            assertEquals("world again", spoken.text.toString())

            factory.engine.emitStart()
            factory.engine.emitRangeStart(start = 0, end = 5)
            factory.engine.emitDone()

            assertEquals(
                listOf(
                    SpeechEvent.Started,
                    SpeechEvent.Progress(SourceRange(6, document.originalText.length)),
                    SpeechEvent.Progress(SourceRange(6, 11)),
                    SpeechEvent.Completed,
                ),
                collectedEvents.await(),
            )
        }

    @Test
    fun `falls back once to exact plain text after spanned rejection`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.speakResults += TextToSpeech.ERROR
            factory.engine.speakResults += TextToSpeech.SUCCESS
            val provider = AndroidTextToSpeechProvider(factory)
            val request = SpeechRequest(segmenter.segment("Hello"), 1f)

            val result = provider.start(request) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }
            assertTrue(
                factory.engine.spokenItems
                    .first()
                    .text is SpannableString,
            )
            assertTrue(
                factory.engine.spokenItems
                    .last()
                    .text is String,
            )
            assertEquals(
                "Hello",
                factory.engine.spokenItems
                    .last()
                    .text,
            )

            factory.engine.emitDone()
            assertEquals(
                listOf(
                    SpeechEvent.Warning(ProviderWarning.DEGRADED_TO_SINGLE_LOCALE),
                    SpeechEvent.Completed,
                ),
                collectedEvents.await(),
            )
        }

    @Test
    fun `returns request error when spanned and plain submissions fail`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.speakResults += TextToSpeech.ERROR
            factory.engine.speakResults += TextToSpeech.ERROR
            val provider = AndroidTextToSpeechProvider(factory)

            val result = provider.start(SpeechRequest(segmenter.segment("Hello"), 1f))

            assertEquals(
                ProviderErrorCode.REQUEST_REJECTED,
                (result as ProviderStartResult.Failed).error.code,
            )
            assertEquals(1, factory.engine.stopCount)
        }

    @Test
    fun `returns request error when a semantic pause is rejected`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.silentResults += TextToSpeech.ERROR
            val provider = AndroidTextToSpeechProvider(factory)

            val result = provider.start(SpeechRequest(segmenter.segment("one — two"), 1f))

            assertEquals(
                ProviderErrorCode.REQUEST_REJECTED,
                (result as ProviderStartResult.Failed).error.code,
            )
            assertEquals(1, factory.engine.stopCount)
        }

    @Test
    fun `callback error fails session without exposing engine details`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)
            val result =
                provider.start(SpeechRequest(segmenter.segment("Hello"), 1f)) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }

            factory.engine.emitError()

            assertEquals(
                listOf(
                    SpeechEvent.Failed(
                        com.example.multilingualttsreader.speech.provider
                            .ProviderError(ProviderErrorCode.SYNTHESIS_FAILED),
                    ),
                ),
                collectedEvents.await(),
            )
        }

    @Test
    fun `stop and close are idempotent at their boundaries`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)
            val result =
                provider.start(SpeechRequest(segmenter.segment("Hello"), 1f)) as ProviderStartResult.Started
            val collectedEvents = async { result.session.events.toList() }

            result.session.stop()
            result.session.stop()
            provider.close()
            provider.close()

            assertEquals(listOf(SpeechEvent.Stopped), collectedEvents.await())
            assertEquals(1, factory.engine.stopCount)
            assertEquals(1, factory.engine.shutdownCount)
        }

    @Test
    fun `empty voice inventory relies on language availability`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            factory.engine.voices = emptyList()
            val provider = AndroidTextToSpeechProvider(factory)

            val availability = provider.prepare(SupportedLocales.all)

            assertTrue(availability is ProviderAvailability.Available)
            assertTrue((availability as ProviderAvailability.Available).voices.isEmpty())
            assertFalse(availability.supportedLocales.isEmpty())
        }

    @Test
    fun `emoji only request completes without submitting speech`() =
        runTest {
            val factory = FakeAndroidTtsEngineFactory()
            val provider = AndroidTextToSpeechProvider(factory)

            val result =
                provider.start(SpeechRequest(segmenter.segment("🙂 👨‍👩‍👧‍👦"), 1f)) as ProviderStartResult.Started

            assertEquals(listOf(SpeechEvent.Completed), result.session.events.toList())
            assertTrue(factory.engine.spokenItems.isEmpty())
        }
}
