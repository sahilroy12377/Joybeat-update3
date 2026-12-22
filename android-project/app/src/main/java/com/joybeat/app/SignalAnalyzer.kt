package com.joybeat.app

import android.bluetooth.BluetoothDevice
import android.content.Intent

enum class SignalBucket(val label: String) {
    STRONG("Strong"),
    GOOD("Good"),
    FAIR("Fair"),
    WEAK("Weak"),
    UNKNOWN("Unavailable")
}

data class SignalSnapshot(
    val rssiDbm: Int,
    val scorePct: Int,
    val bucket: SignalBucket,
    val isWeak: Boolean
)

object SignalAnalyzer {

    const val STRONG_MIN_DBM = -60
    const val GOOD_MIN_DBM = -70
    const val FAIR_MIN_DBM = -80
    const val WEAK_MAX_DBM = -81

    private const val SCORE_MIN_DBM = -100
    private const val SCORE_MAX_DBM = -40
    private const val TREND_DELTA_THRESHOLD_DBM = 3

    const val REASON_RANGE_DROP = "range_drop"
    const val REASON_SUDDEN_DROP = "sudden_drop"
    const val REASON_MANUAL_DISCONNECT = "manual_disconnect"
    const val REASON_INTERRUPTED = "interrupted_recovery"
    const val REASON_OUTPUT_SWITCHED = "output_switched"
    const val REASON_AUDIO_NOISY = "audio_noisy"
    const val REASON_BT_OFF = "bt_off"
    const val REASON_SERVICE_PAUSED = "service_paused"
    const val REASON_UNKNOWN = "unknown"

    const val TREND_CLOSER = "Getting closer"
    const val TREND_AWAY = "Moving away"
    const val TREND_STEADY = "Steady"
    const val TREND_UNAVAILABLE = "Signal unavailable"
    const val NOT_CONNECTED_LABEL = "Not connected"
    const val RSSI_UNAVAILABLE_OEM = "RSSI unavailable (OEM)"

    const val WIRED_LABEL = "Wired / N/A"

    fun scoreFromRssi(rssiDbm: Int): Int {
        val clamped = rssiDbm.coerceIn(SCORE_MIN_DBM, SCORE_MAX_DBM)
        return (((clamped - SCORE_MIN_DBM) * 100f) / (SCORE_MAX_DBM - SCORE_MIN_DBM))
            .toInt()
            .coerceIn(0, 100)
    }

    fun bucketFromRssi(rssiDbm: Int): SignalBucket {
        return when {
            rssiDbm >= STRONG_MIN_DBM -> SignalBucket.STRONG
            rssiDbm >= GOOD_MIN_DBM -> SignalBucket.GOOD
            rssiDbm >= FAIR_MIN_DBM -> SignalBucket.FAIR
            else -> SignalBucket.WEAK
        }
    }

    fun analyze(rssiDbm: Int): SignalSnapshot {
        val bucket = bucketFromRssi(rssiDbm)
        return SignalSnapshot(
            rssiDbm = rssiDbm,
            scorePct = scoreFromRssi(rssiDbm),
            bucket = bucket,
            isWeak = rssiDbm <= WEAK_MAX_DBM
        )
    }

    fun computeProximityTrend(recentSamples: List<Int>): String {
        if (recentSamples.isEmpty()) return TREND_UNAVAILABLE
        if (recentSamples.size == 1) return TREND_STEADY
        val latest = recentSamples.last()
        val earlier = recentSamples.dropLast(1)
        val delta = latest - earlier.average()
        return when {
            delta >= TREND_DELTA_THRESHOLD_DBM -> TREND_CLOSER
            delta <= -TREND_DELTA_THRESHOLD_DBM -> TREND_AWAY
            else -> TREND_STEADY
        }
    }

    fun classifyDisconnectReason(
        lastRssiDbm: Int?,
        weakSignalEvents: Int,
        manualTrigger: Boolean = false
    ): String {
        if (manualTrigger) return REASON_MANUAL_DISCONNECT
        if (lastRssiDbm == null) return REASON_UNKNOWN
        return if (lastRssiDbm <= WEAK_MAX_DBM || (weakSignalEvents > 0 && lastRssiDbm <= -74)) {
            REASON_RANGE_DROP
        } else {
            REASON_SUDDEN_DROP
        }
    }

    fun formatSignalLabel(
        rssiDbm: Int?,
        isWired: Boolean = false,
        isConnected: Boolean = true
    ): String {
        if (isWired) return if (isConnected) WIRED_LABEL else NOT_CONNECTED_LABEL
        if (!isConnected) return NOT_CONNECTED_LABEL
        if (rssiDbm == null) return RSSI_UNAVAILABLE_OEM
        val snap = analyze(rssiDbm)
        return "${snap.bucket.label} (${snap.scorePct}%)"
    }

    fun formatSignalDetailed(
        rssiDbm: Int?,
        trend: String?,
        isWired: Boolean = false,
        isConnected: Boolean = true
    ): String {
        if (isWired) return if (isConnected) WIRED_LABEL else NOT_CONNECTED_LABEL
        if (!isConnected) return NOT_CONNECTED_LABEL
        if (rssiDbm == null) return RSSI_UNAVAILABLE_OEM
        val snap = analyze(rssiDbm)
        val cleanTrend = trend?.takeIf {
            it.isNotBlank() && it != TREND_UNAVAILABLE && it != NOT_CONNECTED_LABEL && it != RSSI_UNAVAILABLE_OEM
        }
        return if (cleanTrend != null) {
            "${snap.bucket.label} · ${snap.scorePct}% ($rssiDbm dBm) · $cleanTrend"
        } else {
            "${snap.bucket.label} · ${snap.scorePct}% ($rssiDbm dBm)"
        }
    }

    fun formatDropReasonLabel(reason: String?): String {
        return when (reason) {
            REASON_RANGE_DROP -> "Range drop"
            REASON_SUDDEN_DROP -> "Sudden drop"
            REASON_MANUAL_DISCONNECT -> "Manual disconnect"
            REASON_INTERRUPTED -> "Ended on restart"
            REASON_OUTPUT_SWITCHED -> "Switched output"
            REASON_AUDIO_NOISY -> "Audio paused (noisy)"
            REASON_BT_OFF -> "Bluetooth turned off"
            REASON_SERVICE_PAUSED -> "Monitoring paused"
            else -> "Manual disconnect"
        }
    }

    fun readRssiFromIntent(intent: Intent?): Int? {
        if (intent == null || !intent.hasExtra(BluetoothDevice.EXTRA_RSSI)) return null
        val shortVal = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
        if (shortVal == Short.MIN_VALUE) return null
        return shortVal.toInt().takeIf { it in -120..10 && it != 0 }
    }

    fun tryReadDeviceRssi(device: BluetoothDevice?): Int? {
        if (device == null) return null
        val direct = runCatching {
            val method = device.javaClass.getMethod("getRssi")
            val result = method.invoke(device) as? Number ?: return@runCatching null
            result.toInt().takeIf { it in -120..10 && it != 0 }
        }.getOrNull()
        if (direct != null) return direct
        return null
    }
}
