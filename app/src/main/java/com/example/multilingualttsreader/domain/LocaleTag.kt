package com.example.multilingualttsreader.domain

@JvmInline
value class LocaleTag(
    val value: String,
) {
    init {
        require(TAG_PATTERN.matches(value)) { "Invalid BCP-47 locale tag" }
    }

    companion object {
        private val TAG_PATTERN = Regex("^[a-z]{2,3}(?:-[A-Z]{2})?$")
    }
}

object SupportedLocales {
    val Russian = LocaleTag("ru-RU")
    val Ukrainian = LocaleTag("uk-UA")
    val EnglishUnitedStates = LocaleTag("en-US")
    val German = LocaleTag("de-DE")

    val all = setOf(Russian, Ukrainian, EnglishUnitedStates, German)
}
