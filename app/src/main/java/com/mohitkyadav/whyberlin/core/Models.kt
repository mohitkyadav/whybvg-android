package com.mohitkyadav.whyberlin.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.OffsetDateTime

// Codable shapes for the VBB transport.rest API — only the fields the app reads
// (mirrors WhyberlinKit/Models.swift §3). Unknown JSON keys are ignored by the
// lenient decoder in Api.kt.

@Serializable
data class LineColor(val fg: String? = null, val bg: String? = null)

@Serializable
data class Line(
    val name: String? = null,
    val product: String? = null,
    val color: LineColor? = null,
)

@Serializable
data class Remark(
    val type: String? = null,
    val summary: String? = null,
    val text: String? = null,
)

@Serializable
data class Departure(
    val tripId: String,
    @SerialName("when") val whenIso: String? = null,
    val plannedWhen: String? = null,
    val delay: Int? = null,
    val platform: String? = null,
    val plannedPlatform: String? = null,
    val direction: String? = null,
    val cancelled: Boolean = false,
    val line: Line = Line(),
    val remarks: List<Remark>? = null,
) {
    /** Effective departure instant: realtime if present, else scheduled. */
    val effectiveTime: Instant?
        get() = parseInstant(whenIso) ?: parseInstant(plannedWhen)
}

@Serializable
data class Stop(
    val id: String,
    val name: String,
    val distance: Int? = null,
)

/** Parse ISO-8601 with offset ("2026-06-12T23:11:00+02:00"); null on failure. */
internal fun parseInstant(iso: String?): Instant? {
    if (iso.isNullOrEmpty()) return null
    return try {
        OffsetDateTime.parse(iso).toInstant()
    } catch (e: Exception) {
        null
    }
}

// MARK: wire DTOs

@Serializable
internal data class DeparturesResponse(val departures: List<Departure> = emptyList())

/** One /locations or /locations/nearby item; also decodes a single /stops/{id}. */
@Serializable
internal data class LocationDTO(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val distance: Int? = null,
) {
    val isStop: Boolean get() = type == "stop" || type == "station"

    fun toStop(): Stop? {
        val i = id ?: return null
        val n = name ?: return null
        return Stop(id = i, name = n, distance = distance)
    }
}
