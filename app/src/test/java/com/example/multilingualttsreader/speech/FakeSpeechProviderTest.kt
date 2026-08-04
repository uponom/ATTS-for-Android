package com.example.multilingualttsreader.speech

import com.example.multilingualttsreader.speech.provider.SpeechEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class FakeSpeechProviderTest {
    @Test
    fun `fake session stop is idempotent`() {
        val session = FakeSpeechSession("session")

        session.stop()
        session.stop()

        assertEquals(1, session.stopCount)
    }

    @Test(expected = IllegalStateException::class)
    fun `fake session rejects events after terminal event`() {
        val session = FakeSpeechSession("session")
        session.emit(SpeechEvent.Completed)

        session.emit(SpeechEvent.Started)
    }
}
