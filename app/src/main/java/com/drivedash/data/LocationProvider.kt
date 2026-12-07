package com.drivedash.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.drivedash.domain.Fix
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

object LocationProvider {
    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun gpsOn(ctx: Context): Boolean =
        ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled ?: false

    /** One-shot, balanced-power fix. No continuous tracking and nothing is stored beyond the latest snapshot. */
    @SuppressLint("MissingPermission")
    suspend fun current(ctx: Context): Fix? {
        if (!hasPermission(ctx) || !gpsOn(ctx)) return null
        val client = LocationServices.getFusedLocationProviderClient(ctx)
        val fresh = runCatching {
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token).await()
        }.getOrNull()
        val loc = fresh ?: runCatching { client.lastLocation.await() }.getOrNull()
            ?.takeIf { System.currentTimeMillis() - it.time < 30 * 60_000L }
        return loc?.let { Fix(it.latitude, it.longitude, it.accuracy) }
    }

    @Suppress("DEPRECATION")
    suspend fun reverseName(ctx: Context, lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lng, 1)?.firstOrNull()?.let {
                it.locality ?: it.subLocality ?: it.featureName ?: it.getAddressLine(0)
            }
        }.getOrNull()
    }
}
