package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant

data class SleepSession(
    val id: String,
    val start: Instant,
    val end: Instant,
    val source: Source,
) {
    enum class Source { AUTO, MANUAL, EDITED }

    init {
        require(end.isAfter(start)) { "end must be after start" }
    }

    val duration: Duration get() = Duration.between(start, end)
}
