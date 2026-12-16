package com.mohitkyadav.whybvg.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.Instant
import java.time.OffsetDateTime

// Shapes of the transport.rest (VBB/BVG HAFAS) API — only the fields the app
// reads; unknown keys are ignored. Mirrors whybvg-ios Models.swift.

/** ISO-8601 with offset ("2026-12-14T17:35:00+01:00") ⇄ Instant. */
object IsoInstant : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("IsoInstant", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Instant = OffsetDateTime.parse(decoder.decodeString()).toInstant()
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
}

internal fun parseInstant(iso: String?): Instant? =
    if (iso.isNullOrEmpty()) null else runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()

@Serializable
data class Coordinate(val latitude: Double, val longitude: Double)

@Serializable
data class Products(
    val subway: Boolean? = null,
    val suburban: Boolean? = null,
    val regional: Boolean? = null,
    val express: Boolean? = null,
    val tram: Boolean? = null,
    val bus: Boolean? = null,
    val ferry: Boolean? = null,
)

/** A stop or station. `distance` is only set by the nearby lookup. */
@Serializable
data class Stop(
    val id: String = "",
    val name: String = "",
    val type: String = "stop",
    val location: Coordinate? = null,
    val distance: Int? = null,
    val products: Products? = null,
) {
    val isStop: Boolean get() = (type == "stop" || type == "station") && id.isNotEmpty()

    /** The stop's most significant mode (U > S/regional > tram > bus > ferry). */
    val mainProduct: String?
        get() {
            val p = products ?: return null
            return when {
                p.subway == true -> "subway"
                p.suburban == true -> "suburban"
                p.regional == true || p.express == true -> "regional"
                p.tram == true -> "tram"
                p.bus == true -> "bus"
                p.ferry == true -> "ferry"
                else -> null
            }
        }
}

@Serializable
data class LineColor(val fg: String? = null, val bg: String? = null)

@Serializable
data class Line(
    val name: String? = null,
    /** suburban, subway, tram, bus, ferry, express, regional */
    val product: String? = null,
    val color: LineColor? = null,
) {
    /** The API sometimes sends an S5 as just "5"; this puts the letter back. */
    fun withFullName(): Line {
        val prefix = when (product) {
            "suburban" -> "S"
            "subway" -> "U"
            else -> return this
        }
        return if (!name.isNullOrEmpty() && name.all { it in '0'..'9' }) copy(name = prefix + name) else this
    }
}

/** A note on a departure or trip; only `warning`s (disruptions) are shown. */
@Serializable
data class Remark(
    val id: String? = null,
    val type: String? = null,
    val summary: String? = null,
    val text: String? = null,
    val validFrom: String? = null,
    val validUntil: String? = null,
) {
    val isWarning: Boolean get() = type == "warning" && (body.isNotEmpty() || !summary.isNullOrBlank())
    val key: String get() = id ?: "${summary.orEmpty()}|${text.orEmpty()}"
    val validUntilInstant: Instant? get() = parseInstant(validUntil)

    /** The text without the HTML bits BVG sometimes includes. */
    val body: String
        get() {
            var s = text ?: return ""
            s = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            s = s.replace(Regex("<[^>]+>"), "")
            s = s.replace("&nbsp;", " ").replace("&amp;", "&")
            return s.trim()
        }

    /** A summary worth showing, without the trailing full stop. */
    val title: String?
        get() {
            val s = summary?.trim().orEmpty()
            if (s.isEmpty()) return null
            return s.removeSuffix(".")
        }
}

@Serializable
data class Departure(
    val tripId: String,
    /** Real-time departure (null when cancelled or unknown). */
    @SerialName("when") @Serializable(with = IsoInstant::class) val realtime: Instant? = null,
    @Serializable(with = IsoInstant::class) val plannedWhen: Instant? = null,
    /** Delay in seconds (null without real-time data). */
    val delay: Int? = null,
    val platform: String? = null,
    val plannedPlatform: String? = null,
    val direction: String? = null,
    val line: Line = Line(),
    val cancelled: Boolean = false,
    val remarks: List<Remark>? = null,
) {
    val time: Instant? get() = realtime ?: plannedWhen
    val warnings: List<Remark> get() = remarks.orEmpty().filter { it.isWarning }
    val delayMinutes: Int get() = Math.round((delay ?: 0) / 60.0).toInt()

    /** Countdown target: planned time when showing scheduled data. */
    fun time(scheduled: Boolean): Instant? = if (scheduled) plannedWhen else time
}

/** One row on a board: the next departure of a line in one direction, plus the one after it. */
data class DepartureGroup(val lead: Departure, val next: Departure?)

/** What a departure links to: the whole trip of that vehicle. */
data class TripRef(
    val id: String,
    val line: Line,
    val direction: String?,
    /** The stop it was opened from (highlighted in the stop list). */
    val stopId: String? = null,
)

@Serializable
data class Stopover(
    val stop: Stop = Stop(),
    @Serializable(with = IsoInstant::class) val arrival: Instant? = null,
    @Serializable(with = IsoInstant::class) val plannedArrival: Instant? = null,
    val arrivalDelay: Int? = null,
    @Serializable(with = IsoInstant::class) val departure: Instant? = null,
    @Serializable(with = IsoInstant::class) val plannedDeparture: Instant? = null,
    val departureDelay: Int? = null,
    val arrivalPlatform: String? = null,
    val plannedArrivalPlatform: String? = null,
    val departurePlatform: String? = null,
    val plannedDeparturePlatform: String? = null,
    val cancelled: Boolean = false,
) {
    val plannedTime: Instant? get() = plannedDeparture ?: plannedArrival
    val time: Instant? get() = departure ?: arrival ?: plannedTime
    val delayMinutes: Int get() = Math.round((departureDelay ?: arrivalDelay ?: 0) / 60.0).toInt()
    val platform: String?
        get() = departurePlatform ?: arrivalPlatform ?: plannedDeparturePlatform ?: plannedArrivalPlatform
    val arrivalTime: Instant? get() = arrival ?: plannedArrival ?: departure ?: plannedDeparture
    val departureTime: Instant? get() = departure ?: plannedDeparture ?: arrival ?: plannedArrival
}

@Serializable
data class PointGeometry(val coordinates: List<Double> = emptyList())

@Serializable
data class PointFeature(val geometry: PointGeometry = PointGeometry())

@Serializable
data class FeatureCollectionDto(val features: List<PointFeature> = emptyList())

/** One vehicle's journey: every stop with planned and live times, and its route. */
@Serializable
data class Trip(
    val id: String,
    val line: Line = Line(),
    val direction: String? = null,
    val cancelled: Boolean = false,
    val stopovers: List<Stopover> = emptyList(),
    val polyline: FeatureCollectionDto? = null,
    val currentLocation: Coordinate? = null,
    val remarks: List<Remark>? = null,
) {
    /** Route points as (lat, lon). */
    val path: List<Coordinate>
        get() = polyline?.features.orEmpty().mapNotNull { f ->
            val c = f.geometry.coordinates
            if (c.size >= 2) Coordinate(latitude = c[1], longitude = c[0]) else null
        }
}

/** A vehicle on the move (`/radar`). */
@Serializable
data class Movement(
    val tripId: String,
    val direction: String? = null,
    val line: Line = Line(),
    val location: Coordinate? = null,
    val nextStopovers: List<Stopover>? = null,
)

@Serializable
internal data class DeparturesResponse(val departures: List<Departure> = emptyList())

@Serializable
internal data class TripResponse(val trip: Trip)

@Serializable
internal data class RadarResponse(val movements: List<Movement> = emptyList())

/** Strip the "(Berlin)" tag the API adds to most stop names. */
fun displayName(name: String): String =
    displayNames.getOrPut(name) {
        name.replace(Regex("\\s*\\((Berlin|bei Berlin|b\\.? ?Berlin)\\)"), "").trim()
    }

private val displayNames = java.util.concurrent.ConcurrentHashMap<String, String>()
