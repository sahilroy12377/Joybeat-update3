package com.joybeat.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class PermissionSnapshot(
    val bluetoothGranted: Boolean,
    val bluetoothScanGranted: Boolean,
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
    val bluetoothEnabled: Boolean
) {
    val allCoreGranted: Boolean
        get() = bluetoothGranted && notificationsGranted && overlayGranted
}

data class SolarArcState(
    val latitude: Double,
    val longitude: Double,
    val usingFallbackCoords: Boolean,
    val sunriseHourFloat: Double,
    val sunsetHourFloat: Double,
    val currentHourFloat: Double,
    val progress: Float,
    val isDaylight: Boolean,
    val sunriseLabel: String,
    val sunsetLabel: String,
    val currentTimeLabel: String
)

object AudioTelemetryEngine {

    private const val FALLBACK_LAT = 28.6139
    private const val FALLBACK_LON = 77.2090

    fun getRealMusicVolumePct(context: Context): Int {
        val audioManager: AudioManager? =
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        return runCatching {
            val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            val max = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 1)
                .coerceAtLeast(1)
            ((current * 100f) / max).toInt().coerceIn(0, 100)
        }.getOrDefault(0)
    }

    fun getBluetoothAdapter(context: Context): BluetoothAdapter? {
        val manager: BluetoothManager? =
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return runCatching { manager?.adapter }.getOrNull()
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        val adapter = getBluetoothAdapter(context)
        return runCatching { adapter?.isEnabled == true }.getOrDefault(false)
    }

    fun buildEnableBluetoothIntent(): Intent {
        return Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
    }

    fun readPermissionSnapshot(context: Context): PermissionSnapshot {
        val btConnectOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val btScanOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val overlayOk = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        val btEnabled = if (btConnectOk) isBluetoothEnabled(context) else false

        return PermissionSnapshot(
            bluetoothGranted = btConnectOk,
            bluetoothScanGranted = btScanOk,
            notificationsGranted = notifOk,
            overlayGranted = overlayOk,
            bluetoothEnabled = btEnabled
        )
    }

    /**
     * Resolves current coordinates with strictly null-safe LocationManager? calls,
     * permission guards, runCatching, and safe fallback coordinates.
     */
    fun computeSolarArc(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): SolarArcState {
        val coords = resolveSafeCoordinates(context)
        val lat = coords.first
        val lon = coords.second
        val isFallback = coords.third

        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val currentHourFloat = hour + (minute / 60.0)

        val tzOffsetHours =
            TimeZone.getDefault().getOffset(nowMs) / 3600000.0

        val solarTimes = calculateSunriseSunsetHours(
            dayOfYear = dayOfYear,
            latitudeDeg = lat,
            longitudeDeg = lon,
            tzOffsetHours = tzOffsetHours
        )

        val sunriseH = solarTimes.first.coerceIn(4.0, 9.0)
        val sunsetH = solarTimes.second.coerceIn(15.5, 21.5)
        val span = (sunsetH - sunriseH).coerceAtLeast(1.0)
        val isDaylight = currentHourFloat in sunriseH..sunsetH
        val progress = when {
            currentHourFloat <= sunriseH -> 0f
            currentHourFloat >= sunsetH -> 1f
            else -> ((currentHourFloat - sunriseH) / span).toFloat().coerceIn(0f, 1f)
        }

        return SolarArcState(
            latitude = lat,
            longitude = lon,
            usingFallbackCoords = isFallback,
            sunriseHourFloat = sunriseH,
            sunsetHourFloat = sunsetH,
            currentHourFloat = currentHourFloat,
            progress = progress,
            isDaylight = isDaylight,
            sunriseLabel = formatHourFloat(sunriseH),
            sunsetLabel = formatHourFloat(sunsetH),
            currentTimeLabel = formatHourFloat(currentHourFloat)
        )
    }

    private fun resolveSafeCoordinates(context: Context): Triple<Double, Double, Boolean> {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            return Triple(FALLBACK_LAT, FALLBACK_LON, true)
        }

        val locationManager: LocationManager? =
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        val bestLocation: Location? = runCatching {
            val providers = locationManager?.getProviders(true).orEmpty()
            var candidate: Location? = null
            for (provider in providers) {
                val loc: Location? = runCatching {
                    locationManager?.getLastKnownLocation(provider)
                }.getOrNull()
                if (loc != null && (candidate == null || loc.accuracy < candidate.accuracy)) {
                    candidate = loc
                }
            }
            candidate
        }.getOrNull()

        return if (bestLocation != null) {
            Triple(bestLocation.latitude, bestLocation.longitude, false)
        } else {
            Triple(FALLBACK_LAT, FALLBACK_LON, true)
        }
    }

    private fun calculateSunriseSunsetHours(
        dayOfYear: Int,
        latitudeDeg: Double,
        longitudeDeg: Double,
        tzOffsetHours: Double
    ): Pair<Double, Double> {
        return runCatching {
            val declRad = Math.toRadians(
                23.45 * sin(Math.toRadians((360.0 / 365.0) * (dayOfYear - 81)))
            )
            val latRad = Math.toRadians(latitudeDeg.coerceIn(-66.0, 66.0))
            val cosHourAngle = (-tan(latRad) * tan(declRad)).coerceIn(-0.99, 0.99)
            val hourAngleDeg = Math.toDegrees(acos(cosHourAngle))
            val bRad = Math.toRadians((360.0 / 365.0) * (dayOfYear - 81))
            val eotMinutes = 9.87 * sin(2 * bRad) - 7.53 * cos(bRad) - 1.5 * sin(bRad)
            val solarNoon = 12.0 + tzOffsetHours - (longitudeDeg / 15.0) - (eotMinutes / 60.0)
            val halfDayHours = hourAngleDeg / 15.0
            Pair(solarNoon - halfDayHours, solarNoon + halfDayHours)
        }.getOrDefault(Pair(6.25, 18.25))
    }

    private fun formatHourFloat(hourFloat: Double): String {
        val totalMinutes = ((hourFloat * 60.0).toInt()).coerceIn(0, 23 * 60 + 59)
        val h24 = totalMinutes / 60
        val min = totalMinutes % 60
        val amPm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, min, amPm)
    }

    fun isMaskedMacAddress(mac: String?): Boolean {
        val clean = mac?.trim()?.uppercase(Locale.US).orEmpty()
        return clean.isEmpty() ||
            clean == "02:00:00:00:00:00" ||
            clean == "00:00:00:00:00:00"
    }
}
