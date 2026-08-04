package com.example.multilingualttsreader.domain

data class SourceRange(
    val start: Int,
    val end: Int,
) {
    init {
        require(start >= 0) { "Range start must be non-negative" }
        require(end >= start) { "Range end must not precede start" }
    }

    val length: Int = end - start

    fun intersection(other: SourceRange): SourceRange? {
        val intersectionStart = maxOf(start, other.start)
        val intersectionEnd = minOf(end, other.end)
        return if (intersectionStart < intersectionEnd) {
            SourceRange(intersectionStart, intersectionEnd)
        } else {
            null
        }
    }
}
