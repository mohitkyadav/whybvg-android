package com.mohitkyadav.whybvg.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One location fix through the platform's LocationManager (no Google Play
 * services needed). Asks every enabled provider at once and takes the first
 * answer; falls back to the newest last-known fix, so a phone indoors without
 * GPS still gets a position.
 */
object LocationProvider {
    class Denied : Exception("location permission denied")
    class Disabled : Exception("location is off")
    class Unavailable : Exception("no location fix")

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Last known fix from any provider, without asking for a new one. */
    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return lm.allProviders.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
    }

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context, timeoutMs: Long = 12_000): Location {
        if (!hasPermission(context)) throw Denied()
        val lm = context.getSystemService(LocationManager::class.java) ?: throw Unavailable()
        if (!LocationManagerCompat.isLocationEnabled(lm)) throw Disabled()

        val providers = listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { it in lm.allProviders && runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        val fresh = if (providers.isEmpty()) null else withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val requests = providers.map { p -> async { request(context, lm, p) } }
                // The first provider that answers with a fix wins.
                var found: Location? = null
                val pending = requests.toMutableList()
                while (found == null && pending.isNotEmpty()) {
                    val (done, result) = select {
                        pending.forEach { d -> d.onAwait { d to it } }
                    }
                    pending.remove(done)
                    found = result
                }
                pending.forEach { it.cancel() }
                found
            }
        }
        return fresh ?: lastKnown(context) ?: throw Unavailable()
    }

    @SuppressLint("MissingPermission")
    private suspend fun request(context: Context, lm: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(lm, provider, signal, ContextCompat.getMainExecutor(context)) {
                    if (cont.isActive) cont.resume(it)
                }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
}

fun Location.toCoordinate() = Coordinate(latitude, longitude)
