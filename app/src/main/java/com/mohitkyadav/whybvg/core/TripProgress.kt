package com.mohitkyadav.whybvg.core

import java.time.Instant
import kotlin.math.cos
import kotlin.math.sqrt

/** Where a vehicle is along its stops at a moment (one rule for map, card and list). */
sealed interface TripProgress {
    /** Hasn't reached stop `index` yet. */
    data class NotStarted(val index: Int) : TripProgress
    /** At stop `index`, from just before its arrival until just after it leaves. */
    data class AtStop(val index: Int) : TripProgress
    /** Between `from` and `to`, `fraction` (0…1) of the way in time. */
    data class Between(val from: Int, val to: Int, val fraction: Double) : TripProgress
    data object Arrived : TripProgress

    /** The stop it's at or heading to; null once it has arrived. */
    val currentOrNext: Int?
        get() = when (this) {
            is NotStarted -> index
            is AtStop -> index
            is Between -> to
            Arrived -> null
        }

    fun firstUnpassed(count: Int): Int = currentOrNext ?: count
}

/** Counts as "at a stop" this long either side of it (times are whole minutes). */
private const val STOP_SLACK_S = 20L

fun List<Stopover>.progress(now: Instant): TripProgress? {
    var previous: Int? = null
    forEachIndexed { i, stop ->
        if (stop.cancelled) return@forEachIndexed
        val arrive = stop.arrivalTime ?: return@forEachIndexed
        val leave = stop.departureTime ?: return@forEachIndexed
        if (now.isBefore(arrive.minusSeconds(STOP_SLACK_S))) {
            val p = previous
            val prevLeave = p?.let { this[it].departureTime }
            if (p == null || prevLeave == null || !arrive.isAfter(prevLeave)) return TripProgress.NotStarted(i)
            val total = (arrive.toEpochMilli() - prevLeave.toEpochMilli()).toDouble()
            val f = (now.toEpochMilli() - prevLeave.toEpochMilli()) / total
            return TripProgress.Between(p, i, f.coerceIn(0.0, 1.0))
        }
        if (!now.isAfter(leave.plusSeconds(STOP_SLACK_S))) return TripProgress.AtStop(i)
        previous = i
    }
    return if (previous == null) null else TripProgress.Arrived
}

val List<Stopover>.lastServed: Int? get() = indexOfLast { !it.cancelled }.takeIf { it >= 0 }

fun Trip.hasArrived(now: Instant): Boolean = when (val p = stopovers.progress(now)) {
    TripProgress.Arrived -> true
    is TripProgress.AtStop -> p.index == stopovers.lastServed
    else -> false
}

/**
 * The two stops around a vehicle, for the small trip sheet: the one it's at
 * or just left ([top]) and the next ([bottom]), with the vehicle [fraction]
 * of the way between them.
 */
data class StopPair(val top: Int, val bottom: Int?, val fraction: Double, val topPassed: Boolean, val arrived: Boolean = false)

fun List<Stopover>.around(progress: TripProgress?): StopPair? {
    progress ?: return null
    val last = lastServed ?: return null
    if (progress is TripProgress.Between) return StopPair(progress.from, progress.to, progress.fraction, topPassed = true)
    val at = progress.currentOrNext
    if (at != null && (at != last || progress is TripProgress.NotStarted)) {
        return StopPair(at, (at + 1..lastIndex).firstOrNull { !this[it].cancelled }, 0.0, topPassed = false)
    }
    // the final stop: the one before it above, the vehicle on the last
    val previous = (last - 1 downTo 0).firstOrNull { !this[it].cancelled }
        ?: return StopPair(last, null, 0.0, topPassed = false, arrived = true)
    return StopPair(previous, last, 1.0, topPassed = true, arrived = true)
}

/**
 * A trip's route shape with each stop's place along it, so the vehicle can
 * be drawn on the track (not cutting corners) between two stops.
 */
class TripRoute(trip: Trip) {
    val points: List<Coordinate> = trip.path.ifEmpty { trip.stopovers.mapNotNull { it.stop.location } }
    private val cumulative: DoubleArray
    /** Distance along the route of each stopover (null without a location). */
    private val stopAt: List<Double?>

    init {
        cumulative = DoubleArray(points.size)
        for (i in 1 until points.size) cumulative[i] = cumulative[i - 1] + metres(points[i - 1], points[i])
        // Walk forward: each stop snaps to the nearest route point at or after the previous stop's.
        var from = 0
        stopAt = trip.stopovers.map { s ->
            val loc = s.stop.location ?: return@map null
            if (points.isEmpty()) return@map null
            var best = from
            var bestD = Double.MAX_VALUE
            // Look ahead a bounded window so loops don't snap to the far side.
            val end = minOf(points.size, from + 400)
            for (k in from until end) {
                val d = metres(points[k], loc)
                if (d < bestD) { bestD = d; best = k }
            }
            from = best
            cumulative[best]
        }
    }

    /** Where the vehicle is drawn, and the stop it's at or heading to. */
    fun locate(progress: TripProgress?, stopovers: List<Stopover>): Coordinate? {
        progress ?: return null
        return when (progress) {
            is TripProgress.NotStarted -> stopovers.getOrNull(progress.index)?.stop?.location
            is TripProgress.AtStop -> stopovers.getOrNull(progress.index)?.stop?.location
            TripProgress.Arrived -> stopovers.lastServed?.let { stopovers[it].stop.location }
            is TripProgress.Between -> {
                val a = stopAt.getOrNull(progress.from)
                val b = stopAt.getOrNull(progress.to)
                if (a == null || b == null || b <= a || points.size < 2) {
                    val pa = stopovers[progress.from].stop.location ?: return null
                    val pb = stopovers[progress.to].stop.location ?: return pa
                    lerp(pa, pb, progress.fraction)
                } else {
                    pointAt(a + (b - a) * progress.fraction)
                }
            }
        }
    }

    private fun pointAt(distance: Double): Coordinate {
        var i = cumulative.indexOfFirst { it >= distance }
        if (i <= 0) return points.first()
        val seg = cumulative[i] - cumulative[i - 1]
        val f = if (seg <= 0) 0.0 else (distance - cumulative[i - 1]) / seg
        return lerp(points[i - 1], points[i], f)
    }

    companion object {
        fun lerp(a: Coordinate, b: Coordinate, f: Double) = Coordinate(
            latitude = a.latitude + (b.latitude - a.latitude) * f,
            longitude = a.longitude + (b.longitude - a.longitude) * f,
        )

        /** Equirectangular distance — plenty for city scales. */
        fun metres(a: Coordinate, b: Coordinate): Double {
            val x = Math.toRadians(b.longitude - a.longitude) * cos(Math.toRadians((a.latitude + b.latitude) / 2))
            val y = Math.toRadians(b.latitude - a.latitude)
            return sqrt(x * x + y * y) * 6_371_000.0
        }
    }
}
