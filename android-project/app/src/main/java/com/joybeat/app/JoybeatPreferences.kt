package com.joybeat.app

import android.content.Context
import android.content.SharedPreferences

enum class ThemeMode(val label: String) {
    DAY("Day"),
    NIGHT("Night"),
    DARK("Dark")
}

data class ActiveSessionSnapshot(
    val sessionId: Long,
    val deviceKey: String,
    val deviceName: String,
    val deviceMac: String,
    val connectionType: String,
    val isUnknown: Boolean,
    val macMasked: Boolean,
    val startWallMs: Long,
    val startElapsedMs: Long,
    val lastCheckpointWallMs: Long,
    val lastCheckpointElapsedMs: Long,
    val batteryPct: Int?,
    val gameModeActive: Boolean
)

class JoybeatPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.DAY.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.DAY.name) }
            .getOrDefault(ThemeMode.DAY)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun isAutoSlideEnabled(): Boolean {
        return prefs.getBoolean(KEY_AUTO_SLIDE, true)
    }

    fun setAutoSlideEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SLIDE, enabled).apply()
    }

    fun isVerticalDeviceLayout(): Boolean {
        return prefs.getBoolean(KEY_VERTICAL_DECK, false)
    }

    fun setVerticalDeviceLayout(vertical: Boolean) {
        prefs.edit().putBoolean(KEY_VERTICAL_DECK, vertical).apply()
    }

    fun saveCustomAlias(deviceKey: String, alias: String) {
        prefs.edit().putString("alias_$deviceKey", alias.trim()).apply()
    }

    fun getCustomAlias(deviceKey: String): String {
        return prefs.getString("alias_$deviceKey", "").orEmpty()
    }

    /**
     * Per-device Game Mode persistence keyed internally by both deviceKey and
     * valid non-masked MAC address (raw MACs are never exposed in UI).
     */
    fun isGameModeEnabled(deviceKey: String, macAddress: String = ""): Boolean {
        val cleanMac = normalizeMacForPref(macAddress)
        if (cleanMac.isNotEmpty() && prefs.contains("$KEY_GAME_MAC_PREFIX$cleanMac")) {
            return prefs.getBoolean("$KEY_GAME_MAC_PREFIX$cleanMac", false)
        }
        return prefs.getBoolean("$KEY_GAME_KEY_PREFIX$deviceKey", false)
    }

    fun setGameModeEnabled(deviceKey: String, macAddress: String, enabled: Boolean) {
        val editor = prefs.edit().putBoolean("$KEY_GAME_KEY_PREFIX$deviceKey", enabled)
        val cleanMac = normalizeMacForPref(macAddress)
        if (cleanMac.isNotEmpty()) {
            editor.putBoolean("$KEY_GAME_MAC_PREFIX$cleanMac", enabled)
        }
        editor.apply()
    }

    fun getGameModeEnabledKeys(devices: List<DeviceConfig>): Set<String> {
        val result = mutableSetOf<String>()
        for (d in devices) {
            if (isGameModeEnabled(d.deviceKey, d.macAddress)) {
                result.add(d.deviceKey)
            }
        }
        // Also check unknown / generic BT fallback key
        if (prefs.getBoolean("${KEY_GAME_KEY_PREFIX}${AudioLogDb.KEY_UNKNOWN}", false)) {
            result.add(AudioLogDb.KEY_UNKNOWN)
        }
        return result
    }

    /**
     * Persists the active session monotonic SystemClock.elapsedRealtime() anchor
     * and periodic checkpoints so START_STICKY restarts never truncate or reset duration.
     */
    fun saveActiveSessionSnapshot(snapshot: ActiveSessionSnapshot) {
        prefs.edit()
            .putBoolean(KEY_ACTIVE_PRESENT, true)
            .putLong(KEY_ACTIVE_SESSION_ID, snapshot.sessionId)
            .putString(KEY_ACTIVE_DEVICE_KEY, snapshot.deviceKey)
            .putString(KEY_ACTIVE_DEVICE_NAME, snapshot.deviceName)
            .putString(KEY_ACTIVE_DEVICE_MAC, snapshot.deviceMac)
            .putString(KEY_ACTIVE_CONN_TYPE, snapshot.connectionType)
            .putBoolean(KEY_ACTIVE_IS_UNKNOWN, snapshot.isUnknown)
            .putBoolean(KEY_ACTIVE_MAC_MASKED, snapshot.macMasked)
            .putLong(KEY_ACTIVE_START_WALL_MS, snapshot.startWallMs)
            .putLong(KEY_ACTIVE_START_ELAPSED_MS, snapshot.startElapsedMs)
            .putLong(KEY_ACTIVE_CP_WALL_MS, snapshot.lastCheckpointWallMs)
            .putLong(KEY_ACTIVE_CP_ELAPSED_MS, snapshot.lastCheckpointElapsedMs)
            .putInt(KEY_ACTIVE_BATTERY_PCT, snapshot.batteryPct ?: -1)
            .putBoolean(KEY_ACTIVE_GAME_MODE, snapshot.gameModeActive)
            .apply()
    }

    fun updateActiveSessionCheckpoint(
        checkpointWallMs: Long,
        checkpointElapsedMs: Long,
        batteryPct: Int? = null,
        gameModeActive: Boolean? = null
    ) {
        if (!prefs.getBoolean(KEY_ACTIVE_PRESENT, false)) return
        val editor = prefs.edit()
            .putLong(KEY_ACTIVE_CP_WALL_MS, checkpointWallMs)
            .putLong(KEY_ACTIVE_CP_ELAPSED_MS, checkpointElapsedMs)
        if (batteryPct != null && batteryPct in 0..100) {
            editor.putInt(KEY_ACTIVE_BATTERY_PCT, batteryPct)
        }
        if (gameModeActive != null) {
            editor.putBoolean(KEY_ACTIVE_GAME_MODE, gameModeActive)
        }
        editor.apply()
    }

    fun getActiveSessionSnapshot(): ActiveSessionSnapshot? {
        if (!prefs.getBoolean(KEY_ACTIVE_PRESENT, false)) return null
        val key = prefs.getString(KEY_ACTIVE_DEVICE_KEY, "").orEmpty()
        if (key.isEmpty()) return null
        val startWall = prefs.getLong(KEY_ACTIVE_START_WALL_MS, 0L)
        if (startWall <= 0L) return null
        val batteryRaw = prefs.getInt(KEY_ACTIVE_BATTERY_PCT, -1)
        return ActiveSessionSnapshot(
            sessionId = prefs.getLong(KEY_ACTIVE_SESSION_ID, -1L),
            deviceKey = key,
            deviceName = prefs.getString(KEY_ACTIVE_DEVICE_NAME, "").orEmpty(),
            deviceMac = prefs.getString(KEY_ACTIVE_DEVICE_MAC, "").orEmpty(),
            connectionType = prefs.getString(KEY_ACTIVE_CONN_TYPE, AudioLogDb.CONN_BLUETOOTH)
                ?: AudioLogDb.CONN_BLUETOOTH,
            isUnknown = prefs.getBoolean(KEY_ACTIVE_IS_UNKNOWN, false),
            macMasked = prefs.getBoolean(KEY_ACTIVE_MAC_MASKED, false),
            startWallMs = startWall,
            startElapsedMs = prefs.getLong(KEY_ACTIVE_START_ELAPSED_MS, 0L),
            lastCheckpointWallMs = prefs.getLong(KEY_ACTIVE_CP_WALL_MS, startWall),
            lastCheckpointElapsedMs = prefs.getLong(KEY_ACTIVE_CP_ELAPSED_MS, 0L),
            batteryPct = batteryRaw.takeIf { it in 0..100 },
            gameModeActive = prefs.getBoolean(KEY_ACTIVE_GAME_MODE, false)
        )
    }

    fun clearActiveSessionSnapshot() {
        prefs.edit()
            .putBoolean(KEY_ACTIVE_PRESENT, false)
            .remove(KEY_ACTIVE_SESSION_ID)
            .remove(KEY_ACTIVE_DEVICE_KEY)
            .remove(KEY_ACTIVE_DEVICE_NAME)
            .remove(KEY_ACTIVE_DEVICE_MAC)
            .remove(KEY_ACTIVE_CONN_TYPE)
            .remove(KEY_ACTIVE_IS_UNKNOWN)
            .remove(KEY_ACTIVE_MAC_MASKED)
            .remove(KEY_ACTIVE_START_WALL_MS)
            .remove(KEY_ACTIVE_START_ELAPSED_MS)
            .remove(KEY_ACTIVE_CP_WALL_MS)
            .remove(KEY_ACTIVE_CP_ELAPSED_MS)
            .remove(KEY_ACTIVE_BATTERY_PCT)
            .remove(KEY_ACTIVE_GAME_MODE)
            .apply()
    }

    private fun normalizeMacForPref(mac: String): String {
        if (AudioTelemetryEngine.isMaskedMacAddress(mac)) return ""
        return mac.trim().uppercase(java.util.Locale.US)
    }

    companion object {
        private const val PREFS_NAME = "joybeat_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_SLIDE = "auto_slide_enabled"
        private const val KEY_VERTICAL_DECK = "vertical_device_layout"

        private const val KEY_GAME_KEY_PREFIX = "game_mode_key_"
        private const val KEY_GAME_MAC_PREFIX = "game_mode_mac_"

        private const val KEY_ACTIVE_PRESENT = "active_session_present"
        private const val KEY_ACTIVE_SESSION_ID = "active_session_id"
        private const val KEY_ACTIVE_DEVICE_KEY = "active_device_key"
        private const val KEY_ACTIVE_DEVICE_NAME = "active_device_name"
        private const val KEY_ACTIVE_DEVICE_MAC = "active_device_mac"
        private const val KEY_ACTIVE_CONN_TYPE = "active_conn_type"
        private const val KEY_ACTIVE_IS_UNKNOWN = "active_is_unknown"
        private const val KEY_ACTIVE_MAC_MASKED = "active_mac_masked"
        private const val KEY_ACTIVE_START_WALL_MS = "active_start_wall_ms"
        private const val KEY_ACTIVE_START_ELAPSED_MS = "active_start_elapsed_ms"
        private const val KEY_ACTIVE_CP_WALL_MS = "active_cp_wall_ms"
        private const val KEY_ACTIVE_CP_ELAPSED_MS = "active_cp_elapsed_ms"
        private const val KEY_ACTIVE_BATTERY_PCT = "active_battery_pct"
        private const val KEY_ACTIVE_GAME_MODE = "active_game_mode"
    }
}
