package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import androidx.core.location.LocationManagerCompat
import com.example.data.CrashReporter
import com.example.domain.DesiredLocationAccuracy
import com.example.domain.LocationSample
import com.example.domain.TimeProvider
import com.example.model.BusStop
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

interface LocationSource {
    fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample>
}

object DeviceLocationHelpers {
    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return try {
            LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: Exception) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return try {
            pm.isIgnoringBatteryOptimizations(context.applicationContext.packageName)
        } catch (_: Exception) {
            false
        }
    }
}

class PlayServicesLocationSource(
    context: Context,
    private val timeProvider: TimeProvider
) : LocationSource {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    @SuppressLint("MissingPermission")
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> =
        callbackFlow {
            // 1. Seed promptly with a single current location lookup so Start Trip locks quickly
            val cts = CancellationTokenSource()
            try {
                val currentReq = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMaxUpdateAgeMillis(15_000L)
                    .build()
                fusedClient.getCurrentLocation(currentReq, cts.token)
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            trySend(loc.toSample(timeProvider.nowMs()))
                        }
                    }
                    .addOnFailureListener { e ->
                        CrashReporter.recordNonFatal(
                            context = appContext,
                            tag = "LocationSource",
                            errorCode = "LOCATION_REQUEST_FAILED",
                            operation = "location",
                            rawPathOrHint = "location",
                            throwable = e
                        )
                    }
            } catch (e: SecurityException) {
                CrashReporter.recordNonFatal(
                    context = appContext,
                    tag = "LocationSource",
                    errorCode = "LOCATION_PERMISSION_REVOKED",
                    operation = "location",
                    rawPathOrHint = "location",
                    throwable = e
                )
                close(e)
                return@callbackFlow
            } catch (e: Exception) {
                CrashReporter.recordNonFatal(
                    context = appContext,
                    tag = "LocationSource",
                    errorCode = "LOCATION_REQUEST_FAILED",
                    operation = "location",
                    rawPathOrHint = "location",
                    throwable = e
                )
                // Continue to location updates
            }

            var activeCallback: LocationCallback? = null

            val collectorJob = launch {
                desiredAccuracy
                    .distinctUntilChanged()
                    .collectLatest { mode ->
                        activeCallback?.let { cb ->
                            try {
                                fusedClient.removeLocationUpdates(cb)
                            } catch (_: Exception) {
                                // Ignore removal errors during mode switch
                            }
                        }
                        val priority = when (mode) {
                            DesiredLocationAccuracy.HIGH_ACCURACY -> Priority.PRIORITY_HIGH_ACCURACY
                            DesiredLocationAccuracy.BALANCED -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
                        }
                        val intervalMs = when (mode) {
                            DesiredLocationAccuracy.HIGH_ACCURACY -> 15_000L
                            DesiredLocationAccuracy.BALANCED -> 30_000L
                        }
                        val request = LocationRequest.Builder(priority, intervalMs)
                            .setMinUpdateIntervalMillis(10_000L)
                            .setMaxUpdateDelayMillis(intervalMs)
                            .build()

                        val callback = object : LocationCallback() {
                            override fun onLocationResult(result: LocationResult) {
                                val loc = result.lastLocation ?: return
                                trySend(loc.toSample(timeProvider.nowMs()))
                            }
                        }
                        activeCallback = callback
                        try {
                            fusedClient.requestLocationUpdates(
                                request,
                                callback,
                                Looper.getMainLooper()
                            ).addOnFailureListener { e ->
                                CrashReporter.recordNonFatal(
                                    context = appContext,
                                    tag = "LocationSource",
                                    errorCode = "LOCATION_REQUEST_FAILED",
                                    operation = "location",
                                    rawPathOrHint = "location",
                                    throwable = e
                                )
                            }
                        } catch (e: SecurityException) {
                            CrashReporter.recordNonFatal(
                                context = appContext,
                                tag = "LocationSource",
                                errorCode = "LOCATION_PERMISSION_REVOKED",
                                operation = "location",
                                rawPathOrHint = "location",
                                throwable = e
                            )
                            close(e)
                        } catch (e: Exception) {
                            CrashReporter.recordNonFatal(
                                context = appContext,
                                tag = "LocationSource",
                                errorCode = "LOCATION_REQUEST_FAILED",
                                operation = "location",
                                rawPathOrHint = "location",
                                throwable = e
                            )
                            close(e)
                        }
                    }
            }

            awaitClose {
                cts.cancel()
                collectorJob.cancel()
                activeCallback?.let { cb ->
                    try {
                        fusedClient.removeLocationUpdates(cb)
                    } catch (_: Exception) {
                        // Ignore removal errors on close
                    }
                }
            }
        }

    private fun android.location.Location.toSample(fallbackNowMs: Long): LocationSample =
        LocationSample(
            lat = latitude,
            lng = longitude,
            accuracyM = if (hasAccuracy()) accuracy.toDouble() else 25.0,
            speedMps = if (hasSpeed()) speed else null,
            bearingDeg = if (hasBearing()) bearing else null,
            timestampMs = fallbackNowMs
        )
}

/**
 * Demo Mode fake location walker that traverses demo route stops calmly for offline preview.
 * Never touches real GPS or Firestore.
 */
class DemoLocationWalkerSource(
    private val stops: List<BusStop>,
    private val timeProvider: TimeProvider,
    private val stepDelayMs: Long = 5_000L
) : LocationSource {
    override fun observeLocations(desiredAccuracy: Flow<DesiredLocationAccuracy>): Flow<LocationSample> = flow {
        val waypoints = stops.filter { it.hasCoordinates }
            .sortedBy { it.order }
            .mapNotNull { stop ->
                val lat = stop.lat
                val lng = stop.lng
                if (lat != null && lng != null) lat to lng else null
            }
            .ifEmpty {
                listOf(
                    28.6279 to 77.3649,
                    28.6422 to 77.3595,
                    28.6594 to 77.3632
                )
            }

        var idx = 0
        var subStep = 0
        val segments = 3
        while (true) {
            val from = waypoints[idx % waypoints.size]
            val to = waypoints[(idx + 1) % waypoints.size]
            val fraction = subStep.toDouble() / segments.toDouble()
            val lat = from.first + (to.first - from.first) * fraction
            val lng = from.second + (to.second - from.second) * fraction
            emit(
                LocationSample(
                    lat = lat,
                    lng = lng,
                    accuracyM = 12.0,
                    speedMps = if (subStep == 0) 0.2f else 8.5f,
                    bearingDeg = 45f,
                    timestampMs = timeProvider.nowMs()
                )
            )
            delay(stepDelayMs)
            subStep++
            if (subStep >= segments) {
                subStep = 0
                idx = (idx + 1) % waypoints.size
            }
        }
    }
}
