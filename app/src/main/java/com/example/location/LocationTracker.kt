package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.example.data.model.GpsTelemetry
import com.example.data.model.HazardStatus
import com.example.data.model.ImminentAlert
import com.example.data.model.RoadHazard
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class LocationTracker(context: Context) {
    private val fusedClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(intervalMs: Long = 2000L): Flow<GpsTelemetry> = callbackFlow {
        // Emit last known location immediately if available
        fusedClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                trySend(
                    GpsTelemetry(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        speedKmh = (location.speed * 3.6f).coerceAtLeast(0f),
                        accuracyMeters = location.accuracy,
                        bearingDegrees = location.bearing,
                        hasLiveFix = true,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(1000L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                trySend(
                    GpsTelemetry(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        speedKmh = (loc.speed * 3.6f).coerceAtLeast(0f),
                        accuracyMeters = loc.accuracy,
                        bearingDegrees = loc.bearing,
                        hasLiveFix = true,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            close()
            return@callbackFlow
        }

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}

object GeoUtils {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (EARTH_RADIUS_M * c).roundToInt()
    }

    fun findImminentHazards(
        currentLat: Double,
        currentLng: Double,
        hazards: List<RoadHazard>,
        radiusMeters: Int
    ): List<ImminentAlert> {
        return hazards
            .filter { it.hazardStatus == HazardStatus.ACTIVE }
            .map { hazard ->
                ImminentAlert(
                    hazard = hazard,
                    distanceMeters = distanceMeters(currentLat, currentLng, hazard.latitude, hazard.longitude)
                )
            }
            .filter { it.distanceMeters <= radiusMeters }
            .sortedBy { it.distanceMeters }
    }
}
