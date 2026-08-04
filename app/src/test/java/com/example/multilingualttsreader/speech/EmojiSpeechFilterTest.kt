package com.example.multilingualttsreader.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSpeechFilterTest {
    private val filter = EmojiSpeechFilter()

    @Test
    fun `filters emoji while preserving exact UTF 16 length`() {
        val source = "Hello 🙂 world 🚀!"
        val filtered = filter.filter(source)

        assertEquals(source.length, filtered.length)
        assertEquals("Hello    world   !", filtered)
    }

    @Test
    fun `filters modifiers flags keycaps variation and ZWJ families`() {
        val source = "👍🏽 🇺🇦 1️⃣ ©️ 👨‍👩‍👧‍👦"
        val filtered = filter.filter(source)

        assertEquals(source.length, filtered.length)
        assertTrue(filtered.all { it == ' ' })
    }

    @Test
    fun `keeps ordinary digits punctuation copyright and line breaks`() {
        val source = "Room 101 #1 ©.\nNext line!"

        assertEquals(source, filter.filter(source))
    }
}
