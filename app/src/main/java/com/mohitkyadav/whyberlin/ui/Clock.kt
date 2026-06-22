package com.mohitkyadav.whyberlin.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import java.time.Instant

// A single 1-second "now" clock the UI observes (mirrors Clock.swift §11.4), so
// countdowns and "updated Xs ago" stay live. Read it inside small composables
// (rows / freshness) so only those re-render each second, not the whole grid.

// Per-second "now" — read ONLY by the small "updated Xs ago" label.
val LocalClock = compositionLocalOf { Instant.now() }

// Changes only when the minute rolls over — read by countdowns and the pipeline,
// so cards/rows don't recompose every second (keeps scrolling smooth).
val LocalMinute = compositionLocalOf { Instant.now() }

@Composable
fun rememberNowTicker(): State<Instant> = produceState(initialValue = Instant.now()) {
    while (true) {
        delay(1000)
        value = Instant.now()
    }
}
