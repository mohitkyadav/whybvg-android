package com.mohitkyadav.whyberlin.core

import java.time.Instant
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

// Per-board logic (mirrors DeparturePipeline.swift §11). All pure & synchronous.

/** One rendered row: soonest departure of a line+direction + the following one. */
data class BoardRow(val departure: Departure, val next: Departure?) {
    val id: String get() = departure.tripId
}

object DeparturePipeline {
    /** keep-upcoming → mode filter → group by line+direction → slice to maxRows. */
    fun boardRows(
        departures: List<Departure>,
        now: Instant,
        modes: List<TransitProduct> = emptyList(),
        maxRows: Int,
    ): List<BoardRow> {
        val upcoming = departures.filter { keepUpcoming(it, now) }

        val filtered = if (modes.isEmpty()) {
            upcoming
        } else {
            val set = modes.map { it.raw }.toSet()
            upcoming.filter { it.line.product?.let(set::contains) ?: false }
        }

        // Group by name|direction, preserving first-seen (= time) order.
        val order = ArrayList<String>()
        val groups = HashMap<String, MutableList<Departure>>()
        for (dep in filtered) {
            val key = "${dep.line.name ?: ""}|${dep.direction ?: ""}"
            if (groups[key] == null) order.add(key)
            groups.getOrPut(key) { ArrayList() }.add(dep)
        }

        val rows = order.map { key ->
            val group = groups.getValue(key)
            BoardRow(departure = group[0], next = group.getOrNull(1))
        }
        return rows.take(maxOf(0, maxRows))
    }

    /** Keep if cancelled, time-less, or no more than a minute past (§11.1). */
    private fun keepUpcoming(dep: Departure, now: Instant): Boolean {
        if (dep.cancelled) return true
        val t = dep.effectiveTime ?: return true
        return (t.toEpochMilli() - now.toEpochMilli()) / 1000.0 > -60
    }
}

sealed interface Countdown {
    data object Cancelled : Countdown
    data object Now : Countdown
    data class Minutes(val value: Int) : Countdown
}

enum class DelayClass { NONE, EARLY, LATE_SOFT, LATE_HARD }

object Departures {
    /** JS Math.round (half toward +∞) so countdowns match the web app exactly. */
    private fun jsRound(x: Double): Int = floor(x + 0.5).toInt()

    fun minutesUntil(target: Instant?, now: Instant): Int? {
        if (target == null) return null
        val secs = (target.toEpochMilli() - now.toEpochMilli()) / 1000.0
        return jsRound(secs / 60.0)
    }

    fun countdown(dep: Departure, now: Instant): Countdown {
        if (dep.cancelled) return Countdown.Cancelled
        val m = minutesUntil(dep.effectiveTime, now) ?: return Countdown.Cancelled
        return if (m <= 0) Countdown.Now else Countdown.Minutes(m)
    }

    fun nextHintMinutes(next: Departure?, now: Instant): Int? {
        if (next == null || next.cancelled) return null
        val m = minutesUntil(next.effectiveTime, now) ?: return null
        return if (m > 0) m else null
    }

    fun delayMinutes(delaySeconds: Int?): Int {
        val s = delaySeconds ?: return 0
        return jsRound(s / 60.0)
    }

    fun delayClass(delaySeconds: Int?, cancelled: Boolean): DelayClass {
        if (cancelled) return DelayClass.NONE
        val m = delayMinutes(delaySeconds)
        if (m == 0) return DelayClass.NONE
        if (m < 0) return DelayClass.EARLY
        return if (m >= 5) DelayClass.LATE_HARD else DelayClass.LATE_SOFT
    }
}

object Format {
    /** 24-hour HH:MM in the device time zone (transit convention, §11.4). */
    fun clock(instant: Instant): String {
        val zoned = instant.atZone(java.time.ZoneId.systemDefault())
        return String.format(Locale.US, "%02d:%02d", zoned.hour, zoned.minute)
    }

    /** Numeric platform → localized "Pl./Gl./Plat. {p}"; else raw verbatim. */
    fun platformLabel(platform: String?, language: AppLanguage): String? {
        if (platform.isNullOrEmpty()) return null
        return if (platform.all { it.isDigit() }) {
            L.t(L.Key.PLATFORM, mapOf("p" to platform), language)
        } else {
            platform
        }
    }

    /** Distance: < 1000 → "{m} m", else "{km, 1 decimal} km" (§11.5). */
    fun distance(meters: Int?): String? {
        if (meters == null) return null
        return if (meters < 1000) "$meters m"
        else String.format(Locale.US, "%.1f km", meters / 1000.0)
    }
}
