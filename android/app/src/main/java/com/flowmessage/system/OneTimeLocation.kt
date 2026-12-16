package com.flowmessage.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationRequestCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val RECENT_FIX_MILLIS = 60_000L
private const val LOCATION_TIMEOUT_MILLIS = 30_000L

data class SharedLocation(val latitude: Double, val longitude: Double) {
    val coordinates: String
        get() = String.format(Locale.US, "%.6f, %.6f", latitude, longitude)

    fun mapsUrl(): String =
        "$MAPS_SEARCH${coordinates.replace(", ", "%2C")}"

    companion object {
        private const val MAPS_SEARCH = "https://www.google.com/maps/search/?api=1&query="

        fun fromMessage(body: String): SharedLocation? {
            val text = body.trim()
            if (!text.startsWith(MAPS_SEARCH)) return null
            val url = runCatching { URI(text) }.getOrNull() ?: return null
            if (url.scheme != "https" || url.authority != "www.google.com" ||
                url.path != "/maps/search/" || url.fragment != null
            ) return null
            val coordinates = url.query?.takeIf { it.startsWith("api=1&query=") }
                ?.removePrefix("api=1&query=")?.split(',') ?: return null
            if (coordinates.size != 2) return null
            val latitude = coordinates[0].toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
            val longitude = coordinates[1].toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
            return SharedLocation(latitude, longitude)
        }
    }
}

internal fun hasLocationPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

internal fun isDeviceLocationEnabled(context: Context): Boolean =
    context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == true

@SuppressLint("MissingPermission")
internal suspend fun currentSharedLocation(context: Context): SharedLocation = withContext(Dispatchers.IO) {
    check(hasLocationPermission(context)) { "Allow location access to share your location." }
    val manager = checkNotNull(context.getSystemService(LocationManager::class.java)) {
        "This device has no available location service."
    }
    check(LocationManagerCompat.isLocationEnabled(manager)) { "Turn on device location, then try again." }
    val precise = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    val candidates = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
    val providers = candidates.filter { provider ->
        provider in manager.allProviders && runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
    }
    val cachedFix = (providers + LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
        .filter(Location::isRecentFix)
        .maxByOrNull { it.elapsedRealtimeNanos }
    if (cachedFix != null) return@withContext SharedLocation(cachedFix.latitude, cachedFix.longitude)

    val hasPlayServices = runCatching {
        GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }.getOrDefault(false)
    check(providers.isNotEmpty() || hasPlayServices) { "No location provider is available." }
    val fix = withTimeoutOrNull(LOCATION_TIMEOUT_MILLIS) {
        callbackFlow {
            val executor = ContextCompat.getMainExecutor(context)
            val token = CancellationTokenSource()
            val platformRequest = LocationRequestCompat.Builder(1_000L)
                .setDurationMillis(LOCATION_TIMEOUT_MILLIS)
                .build()
            val listeners = providers.mapNotNull { provider ->
                val listener = LocationListenerCompat { location -> trySend(location) }
                runCatching {
                    LocationManagerCompat.requestLocationUpdates(manager, provider, platformRequest, executor, listener)
                    listener
                }.getOrNull()
            }
            val playRequest = if (hasPlayServices) runCatching {
                val request = CurrentLocationRequest.Builder()
                    .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
                    .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setMaxUpdateAgeMillis(RECENT_FIX_MILLIS)
                    .setDurationMillis(LOCATION_TIMEOUT_MILLIS)
                    .build()
                LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(request, token.token)
            }.getOrNull() else null

            if (playRequest != null) {
                playRequest.addOnCompleteListener(executor) { task ->
                    val location = if (task.isSuccessful) task.result else null
                    if (location != null && location.isRecentFix()) trySend(location)
                    if (listeners.isEmpty()) close()
                }
            } else if (listeners.isEmpty()) {
                close()
            }
            awaitClose {
                token.cancel()
                listeners.forEach { listener -> runCatching { LocationManagerCompat.removeUpdates(manager, listener) } }
            }
        }.firstOrNull(Location::isRecentFix)
    }
    checkNotNull(fix) { "No recent location fix yet. Try again near a window or outdoors." }
    SharedLocation(fix.latitude, fix.longitude)
}

private fun Location.isRecentFix(): Boolean =
    latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
        elapsedRealtimeNanos > 0 &&
        (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L in 0..RECENT_FIX_MILLIS

@Suppress("DEPRECATION")
internal suspend fun approximateAddress(context: Context, location: SharedLocation): String? {
    if (!Geocoder.isPresent()) return null
    return try {
        val geocoder = Geocoder(context)
        if (Build.VERSION.SDK_INT >= 33) {
            withTimeoutOrNull(4_000) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(location.latitude, location.longitude, 1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                if (continuation.isActive) {
                                    continuation.resume(addresses.firstOrNull()?.getAddressLine(0))
                                }
                            }

                            override fun onError(errorMessage: String?) {
                                if (continuation.isActive) continuation.resume(null)
                            }
                        })
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                geocoder.getFromLocation(location.latitude, location.longitude, 1)
                    ?.firstOrNull()?.getAddressLine(0)
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: java.io.IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
