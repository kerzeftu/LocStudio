package com.vincenthzr.locationspoofer.ui.screen.gps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat

internal data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracyMeters: Float,
    val provider: String,
    val isMock: Boolean
)

internal enum class GpsRecorderStartResult {
    STARTED,
    PERMISSION_MISSING,
    PROVIDER_DISABLED,
    FAILED
}

/**
 * 只监听系统 GPS_PROVIDER 的前台位置回调；不申请后台位置，也不伪造任何定位。
 */
internal class GpsLocationRecorder(context: Context) {
    private val appContext = context.applicationContext
    private var listener: LocationListener? = null

    var isRunning: Boolean = false
        private set

    fun start(onReading: (GpsReading) -> Unit): GpsRecorderStartResult {
        if (isRunning) return GpsRecorderStartResult.STARTED
        if (ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return GpsRecorderStartResult.PERMISSION_MISSING
        }
        val manager = locationManager() ?: return GpsRecorderStartResult.FAILED
        val providerEnabled = try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (e: Exception) {
            false
        }
        if (!providerEnabled) return GpsRecorderStartResult.PROVIDER_DISABLED

        val created = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onReading(location.toReading())
            }

            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit
        }
        return try {
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_TIME_MS,
                MIN_DISTANCE_M,
                created,
                Looper.getMainLooper()
            )
            listener = created
            isRunning = true
            GpsRecorderStartResult.STARTED
        } catch (e: SecurityException) {
            GpsRecorderStartResult.PERMISSION_MISSING
        } catch (e: Exception) {
            GpsRecorderStartResult.FAILED
        }
    }

    fun stop() {
        val current = listener ?: return
        listener = null
        isRunning = false
        try {
            locationManager()?.removeUpdates(current)
        } catch (e: Exception) {
            // 监听已经随进程/系统失效，忽略。
        }
    }

    fun isGpsProviderEnabled(): Boolean {
        val manager = locationManager() ?: return false
        return try {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (e: Exception) {
            false
        }
    }

    private fun locationManager(): LocationManager? {
        return appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    private fun Location.toReading(): GpsReading {
        val mocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isMock
        } else {
            @Suppress("DEPRECATION")
            isFromMockProvider
        }
        return GpsReading(
            latitude = latitude,
            longitude = longitude,
            timestampMs = time,
            accuracyMeters = if (hasAccuracy()) accuracy else UNAVAILABLE_ACCURACY_METERS,
            provider = provider ?: "",
            isMock = mocked
        )
    }

    private companion object {
        const val MIN_TIME_MS = 1_000L
        const val MIN_DISTANCE_M = 0f
        const val UNAVAILABLE_ACCURACY_METERS = 9_999f
    }
}
