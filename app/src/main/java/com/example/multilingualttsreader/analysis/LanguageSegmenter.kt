package com.example.multilingualttsreader.analysis

import com.example.multilingualttsreader.domain.SpeechDocument

fun interface LanguageSegmenter {
    fun segment(text: String): SpeechDocument
}
