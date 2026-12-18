package com.universalpos.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat

internal fun roundApproximateCoordinate(value: Double): Double =
    kotlin.math.round(value * 100.0) / 100.0

object ApproximateLocationProvider {
    private const val MAX_LOCATION_AGE_MS = 10 * 60 * 1000L

    fun read(context: Context): ApproximateLoginLocation? {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null
        val location = try {
            manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        } catch (_: SecurityException) {
            null
        } ?: return null

        val age = System.currentTimeMillis() - location.time
        if (age < 0 || age > MAX_LOCATION_AGE_MS) return null

        // Round to two decimal places (roughly kilometre-scale) before persistence.
        return ApproximateLoginLocation(
            latitude = roundApproximateCoordinate(location.latitude),
            longitude = roundApproximateCoordinate(location.longitude),
            accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() }
        )
    }
}
