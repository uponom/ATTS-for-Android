package com.example.multilingualttsreader.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDefaultsTest {
    @Test
    fun `version 1 2 defaults to dark theme and silent emoji`() {
        assertTrue(AppDefaults.USE_DARK_THEME)
        assertFalse(AppDefaults.SPEAK_EMOJI)
    }
}
