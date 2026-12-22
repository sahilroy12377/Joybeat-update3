package com.joybeat.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DeviceConfig(
    val deviceKey: String,
    val displayName: String,
    val subtitle: String,
    val macAddress: String,
    val connectionType: String,
    val drawableResId: Int,
    val drawableFileName: String,
    val lastBatteryPct: Int? = null,
    val lastHasMic: Boolean = false,
    val instanceId: String = deviceKey,
    val isActiveOutput: Boolean = false
)

data class DeviceMatchResult(
    val device: DeviceConfig,
    val isUnknown: Boolean,
    val autoBoundMac: Boolean,
    val macMaskedByAndroid: Boolean
)

data class SessionLog(
    val id: Long,
    val deviceKey: String,
    val deviceName: String,
    val deviceMac: String,
    val connectionType: String,
    val isKnown: Boolean,
    val startMs: Long,
    val endMs: Long?,
    val durationMs: Long,
    val disconnectCount: Int,
    val avgVolumePct: Int,
    val maxVolumePct: Int,
    val batteryPct: Int?,
    val hasMic: Boolean,
    val minRssiDbm: Int?,
    val avgRssiDbm: Int?,
    val maxRssiDbm: Int?,
    val lastRssiDbm: Int?,
    val weakSignalEvents: Int,
    val proximityTrend: String,
    val disconnectReasonProxy: String,
    val startElapsedMs: Long = 0L,
    val lastCheckpointMs: Long = startMs,
    val lastCheckpointElapsedMs: Long = startElapsedMs,
    val gameModeActive: Boolean = false,
    val connectedDurationMs: Long = 0L
)

data class OpenSessionInfo(
    val id: Long,
    val deviceKey: String,
    val deviceName: String,
    val deviceMac: String,
    val connectionType: String,
    val isKnown: Boolean,
    val startMs: Long,
    val startElapsedMs: Long,
    val lastCheckpointMs: Long,
    val lastCheckpointElapsedMs: Long,
    val storedDurationMs: Long,
    val batteryPct: Int?,
    val lastRssiDbm: Int?,
    val gameModeActive: Boolean
)

data class DeviceAggregate(
    val deviceKey: String,
    val connectCount: Int,
    val dropCount: Int,
    val sessionCount: Int,
    val firstSessionDurationMs: Long,
    val last24hDurationMs: Long,
    val todayDurationMs: Long,
    val totalDurationMs: Long,
    val avgVolumePct: Int,
    val maxVolumePct: Int,
    val lastRssiDbm: Int?,
    val avgRssiDbm: Int?,
    val lastProximityTrend: String,
    val rangeDrops: Int,
    val suddenDrops: Int,
    val manualDisconnects: Int
)

data class DashboardSnapshot(
    val devices: List<DeviceConfig>,
    val aggregates: Map<String, DeviceAggregate>,
    val logs: List<SessionLog>,
    val hourlyMinutes24h: List<Int>,
    val hourlyByDevice24h: Map<String, List<Int>>,
    val total24hDurationMs: Long,
    val totalConnects: Int,
    val totalDrops: Int,
    val mostUsedName: String?,
    val mostUsedDurationMs: Long,
    val lastRssiDbm: Int?,
    val lastProximityTrend: String,
    val unknownAlertCount: Int,
    val activeDeviceKey: String?,
    val activeVolumePct: Int,
    val activeDeviceBatteryPct: Int? = null,
    val activeDeviceConfig: DeviceConfig? = null,
    val connectedDeviceKeys: Set<String> = emptySet(),
    val connectedDevices: List<DeviceConfig> = emptyList(),
    val activeOutputId: String? = null,
    val activeSessionLiveMs: Long = 0L,
    val snapshotElapsedMs: Long = 0L,
    val deviceAccumulatedMs: Map<String, Long> = emptyMap(),
    val deviceConnectedLiveMs: Map<String, Long> = emptyMap(),
    val deviceTotalConnectedMs: Map<String, Long> = emptyMap(),
    val deviceGameConnectedMs: Map<String, Long> = emptyMap(),
    val deviceGameActiveMs: Map<String, Long> = emptyMap(),
    val totalConnected48hMs: Long = 0L,
    val totalGameConnected48hMs: Long = 0L,
    val hourlyTodayMinutes: List<Int> = List(24) { 0 },
    val hourlyTodayByDevice: Map<String, List<Int>> = emptyMap(),
    val todayDurationMs: Long = 0L,
    val hourlyYesterdayMinutes: List<Int> = List(24) { 0 },
    val hourlyYesterdayByDevice: Map<String, List<Int>> = emptyMap(),
    val yesterdayDurationMs: Long = 0L,
    val isPlaybackActive: Boolean = false,
    val rssiStatusLabel: String = SignalAnalyzer.NOT_CONNECTED_LABEL
)

class AudioLogDb(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_DEVICES (
                device_key TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                mac_address TEXT NOT NULL DEFAULT '',
                connection_type TEXT NOT NULL,
                drawable_file TEXT NOT NULL,
                last_battery_pct INTEGER,
                last_has_mic INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_SESSIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                device_key TEXT NOT NULL,
                device_name TEXT NOT NULL,
                device_mac TEXT NOT NULL DEFAULT '',
                connection_type TEXT NOT NULL,
                is_known INTEGER NOT NULL DEFAULT 1,
                start_ms INTEGER NOT NULL,
                end_ms INTEGER,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                disconnect_count INTEGER NOT NULL DEFAULT 0,
                avg_volume_pct INTEGER NOT NULL DEFAULT 0,
                max_volume_pct INTEGER NOT NULL DEFAULT 0,
                volume_sum INTEGER NOT NULL DEFAULT 0,
                volume_samples INTEGER NOT NULL DEFAULT 0,
                battery_pct INTEGER,
                has_mic INTEGER NOT NULL DEFAULT 0,
                min_rssi_dbm INTEGER,
                avg_rssi_dbm INTEGER,
                max_rssi_dbm INTEGER,
                last_rssi_dbm INTEGER,
                rssi_sum INTEGER NOT NULL DEFAULT 0,
                rssi_samples INTEGER NOT NULL DEFAULT 0,
                weak_signal_events INTEGER NOT NULL DEFAULT 0,
                proximity_trend TEXT NOT NULL DEFAULT '${SignalAnalyzer.TREND_UNAVAILABLE}',
                disconnect_reason_proxy TEXT NOT NULL DEFAULT '${SignalAnalyzer.REASON_UNKNOWN}',
                day_key TEXT NOT NULL,
                start_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                last_checkpoint_ms INTEGER NOT NULL DEFAULT 0,
                last_checkpoint_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                game_mode_active INTEGER NOT NULL DEFAULT 0,
                is_playback_active INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_sessions_device_day ON $TABLE_SESSIONS(device_key, day_key)")
        db.execSQL("CREATE INDEX idx_sessions_end_ms ON $TABLE_SESSIONS(end_ms)")
        createConnectionsTable(db)
        seedKnownDevices(db)
    }

    private fun createConnectionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CONNECTIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                instance_id TEXT NOT NULL,
                device_key TEXT NOT NULL,
                device_name TEXT NOT NULL,
                device_mac TEXT NOT NULL DEFAULT '',
                connection_type TEXT NOT NULL,
                is_known INTEGER NOT NULL DEFAULT 1,
                connected_at_ms INTEGER NOT NULL,
                disconnected_at_ms INTEGER,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                start_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                last_checkpoint_ms INTEGER NOT NULL DEFAULT 0,
                last_checkpoint_elapsed_ms INTEGER NOT NULL DEFAULT 0,
                game_mode_active INTEGER NOT NULL DEFAULT 0,
                day_key TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_conn_instance_open ON $TABLE_CONNECTIONS(instance_id, disconnected_at_ms)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_conn_disconnected ON $TABLE_CONNECTIONS(disconnected_at_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 4) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN is_known INTEGER NOT NULL DEFAULT 1")
            }
            runCatching {
                db.execSQL(
                    "ALTER TABLE $TABLE_SESSIONS ADD COLUMN proximity_trend TEXT NOT NULL DEFAULT '${SignalAnalyzer.TREND_UNAVAILABLE}'"
                )
            }
            runCatching {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_end_ms ON $TABLE_SESSIONS(end_ms)")
            }
            val cv = ContentValues().apply { put("drawable_file", "ic_device_makpower_premium.xml") }
            db.update(TABLE_DEVICES, cv, "device_key = ?", arrayOf(KEY_MAKPOWER))
        }
        if (oldVersion < 5) {
            val budsCv = ContentValues().apply { put("display_name", DISPLAY_NAME_ONEPLUS_BUDS) }
            db.update(TABLE_DEVICES, budsCv, "device_key = ?", arrayOf(KEY_NORD_BUDS))
        }
        if (oldVersion < 6) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN start_elapsed_ms INTEGER NOT NULL DEFAULT 0")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN last_checkpoint_ms INTEGER NOT NULL DEFAULT 0")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN last_checkpoint_elapsed_ms INTEGER NOT NULL DEFAULT 0")
            }
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN game_mode_active INTEGER NOT NULL DEFAULT 0")
            }
        }
        if (oldVersion < 7) {
            createConnectionsTable(db)
        }
        if (oldVersion < 8) {
            runCatching {
                db.execSQL("ALTER TABLE $TABLE_SESSIONS ADD COLUMN is_playback_active INTEGER NOT NULL DEFAULT 0")
            }
        }
        seedKnownDevices(db)
    }

    private fun seedKnownDevices(db: SQLiteDatabase) {
        val entries = listOf(
            arrayOf(KEY_ZEB_THUNDER, DISPLAY_NAME_ZEB_THUNDER, CONN_BLUETOOTH, "ic_device_zeb_thunder.png"),
            arrayOf(KEY_NORD_BUDS, DISPLAY_NAME_ONEPLUS_BUDS, CONN_BLUETOOTH, "ic_device_nord_buds.png"),
            arrayOf(KEY_MAKPOWER, DISPLAY_NAME_MAKPOWER, CONN_WIRED, "ic_device_makpower_premium.xml")
        )
        for (e in entries) {
            val cv = ContentValues().apply {
                put("device_key", e[0])
                put("display_name", e[1])
                put("mac_address", "")
                put("connection_type", e[2])
                put("drawable_file", e[3])
                putNull("last_battery_pct")
                put("last_has_mic", 0)
            }
            db.insertWithOnConflict(TABLE_DEVICES, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun purgeExpiredSessions(nowMs: Long = System.currentTimeMillis()): Int {
        val cutoffMs = nowMs - RETENTION_WINDOW_MS
        val deletedSessions = writableDatabase.delete(
            TABLE_SESSIONS,
            "end_ms IS NOT NULL AND end_ms < ?",
            arrayOf(cutoffMs.toString())
        )
        writableDatabase.delete(
            TABLE_CONNECTIONS,
            "disconnected_at_ms IS NOT NULL AND disconnected_at_ms < ?",
            arrayOf(cutoffMs.toString())
        )
        return deletedSessions
    }

    /**
     * Safely computes continuous elapsed duration using monotonic SystemClock.elapsedRealtime()
     * whenever the process is within the same boot cycle, falling back to persisted wall-clock
     * checkpoint delta if the phone rebooted.
     *
     * Caps unverified tail gaps since the last live checkpoint at MAX_STALE_GAP_MS so overnight
     * doze/sleep/process-kills NEVER fabricate phantom multi-hour durations, while continuously
     * checkpointed active sessions remain completely uncapped.
     */
    private fun computeBestElapsedDurationMs(
        startMs: Long,
        startElapsedMs: Long,
        storedDurationMs: Long,
        lastCheckpointMs: Long,
        lastCheckpointElapsedMs: Long,
        nowMs: Long,
        currentElapsedMs: Long,
        preferCheckpointOnly: Boolean = false
    ): Long {
        val safeStored = storedDurationMs.coerceAtLeast(0L)
        val sameBootLive = startElapsedMs > 0L && currentElapsedMs >= startElapsedMs
        val sameBootCheckpoint = startElapsedMs > 0L && lastCheckpointElapsedMs >= startElapsedMs

        val fromCheckpointElapsed = if (sameBootCheckpoint) {
            (lastCheckpointElapsedMs - startElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val fromCheckpointWall = if (lastCheckpointMs > startMs) {
            (lastCheckpointMs - startMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val baseVerified = maxOf(safeStored, fromCheckpointElapsed, fromCheckpointWall)

        if (preferCheckpointOnly) {
            return baseVerified
        }

        val tailElapsed = if (lastCheckpointElapsedMs > 0L && currentElapsedMs >= lastCheckpointElapsedMs) {
            (currentElapsedMs - lastCheckpointElapsedMs).coerceAtLeast(0L)
        } else if (sameBootLive && lastCheckpointElapsedMs == 0L) {
            (currentElapsedMs - startElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val tailWall = if (lastCheckpointMs > 0L && nowMs > lastCheckpointMs) {
            (nowMs - lastCheckpointMs).coerceAtLeast(0L)
        } else if (lastCheckpointMs == 0L && nowMs > startMs) {
            (nowMs - startMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val unverifiedTail = maxOf(tailElapsed, tailWall).coerceAtMost(MAX_STALE_GAP_MS)
        return (baseVerified + unverifiedTail).coerceAtLeast(0L)
    }

    /**
     * Computes verified Active Output duration by incrementing storedDurationMs ONLY while
     * playback/output is actually verified (isPlaybackActive == true), capping any stale tail
     * gap at MAX_STALE_GAP_MS. Never defaults Active duration equal to Connected duration.
     */
    private fun computeActiveSegmentDurationMs(
        storedDurationMs: Long,
        lastCheckpointMs: Long,
        lastCheckpointElapsedMs: Long,
        isPlaybackActive: Boolean,
        nowMs: Long,
        currentElapsedMs: Long,
        preferCheckpointOnly: Boolean = false
    ): Long {
        val safeStored = storedDurationMs.coerceAtLeast(0L)
        if (!isPlaybackActive || preferCheckpointOnly) {
            return safeStored
        }
        val tailElapsed = if (lastCheckpointElapsedMs > 0L && currentElapsedMs >= lastCheckpointElapsedMs) {
            (currentElapsedMs - lastCheckpointElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val tailWall = if (lastCheckpointMs > 0L && nowMs > lastCheckpointMs) {
            (nowMs - lastCheckpointMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val delta = maxOf(tailElapsed, tailWall).coerceAtMost(MAX_STALE_GAP_MS)
        return (safeStored + delta).coerceAtLeast(0L)
    }

    /**
     * Safely finalizes orphaned open rows on startup WITHOUT resetting duration to 0
     * and WITHOUT inflating overnight phantom durations.
     */
    fun finalizeOrphanedSessions(
        excludeDeviceKey: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Int {
        val db = writableDatabase
        val query = if (excludeDeviceKey != null) {
            """
            SELECT id, start_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS WHERE end_ms IS NULL AND device_key != ?
            """.trimIndent()
        } else {
            """
            SELECT id, start_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS WHERE end_ms IS NULL
            """.trimIndent()
        }
        val args = if (excludeDeviceKey != null) arrayOf(excludeDeviceKey) else null
        var closedCount = 0

        db.rawQuery(query, args).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val startMs = c.getLong(1)
                val storedDuration = c.getLong(2)
                val cpMs = c.getLong(4)
                val cpElapsed = c.getLong(5)
                val wasPlaying = c.getInt(6) == 1

                val recoveredDuration = computeActiveSegmentDurationMs(
                    storedDurationMs = storedDuration,
                    lastCheckpointMs = cpMs,
                    lastCheckpointElapsedMs = cpElapsed,
                    isPlaybackActive = wasPlaying,
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs,
                    preferCheckpointOnly = true
                )
                val endMs = if (cpMs >= startMs) cpMs.coerceAtMost(nowMs) else (startMs + recoveredDuration).coerceAtMost(nowMs)

                val cv = ContentValues().apply {
                    put("end_ms", endMs)
                    put("duration_ms", recoveredDuration)
                    put("is_playback_active", 0)
                    put("disconnect_count", if (recoveredDuration > 0L) 1 else 0)
                    put("disconnect_reason_proxy", SignalAnalyzer.REASON_INTERRUPTED)
                }
                closedCount += db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }

        // Safely finalize orphaned connection rows ONLY if they aren't the excluded active key.
        val connQuery = if (excludeDeviceKey != null) {
            """
            SELECT id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms
            FROM $TABLE_CONNECTIONS WHERE disconnected_at_ms IS NULL AND device_key != ?
            """.trimIndent()
        } else {
            """
            SELECT id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms
            FROM $TABLE_CONNECTIONS WHERE disconnected_at_ms IS NULL
            """.trimIndent()
        }
        db.rawQuery(connQuery, args).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val startMs = c.getLong(1)
                val storedDuration = c.getLong(2)
                val startElapsed = c.getLong(3)
                val cpMs = c.getLong(4)
                val cpElapsed = c.getLong(5)
                val recovered = computeBestElapsedDurationMs(
                    startMs = startMs,
                    startElapsedMs = startElapsed,
                    storedDurationMs = storedDuration,
                    lastCheckpointMs = cpMs,
                    lastCheckpointElapsedMs = cpElapsed,
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs,
                    preferCheckpointOnly = true
                )
                val endMs = (startMs + recovered).coerceAtMost(nowMs)
                val cv = ContentValues().apply {
                    put("disconnected_at_ms", endMs)
                    put("duration_ms", recovered)
                }
                db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
        return closedCount
    }

    /**
     * Dual-Timer: starts or seamlessly resumes a continuous Bluetooth/wired CONNECTED timer
     * (independent of whether the device is currently the active audio output).
     * Merges brief micro-disconnect glitches within MICRO_DISCONNECT_MERGE_MS.
     */
    fun startOrResumeConnection(
        instanceId: String,
        deviceKey: String,
        deviceName: String,
        deviceMac: String,
        connectionType: String,
        isKnown: Boolean,
        gameModeActive: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        startElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        val db = writableDatabase
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(deviceMac)) "" else deviceMac.uppercase(Locale.US)

        // 1) Already open connection for this device? Just checkpoint & keep ticking continuously!
        db.rawQuery(
            """
            SELECT id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, game_mode_active
            FROM $TABLE_CONNECTIONS
            WHERE disconnected_at_ms IS NULL AND instance_id = ?
            ORDER BY id DESC LIMIT 1
            """.trimIndent(),
            arrayOf(instanceId)
        ).use { c ->
            if (c.moveToFirst()) {
                val id = c.getLong(0)
                val existingDur = computeBestElapsedDurationMs(
                    startMs = c.getLong(1),
                    startElapsedMs = c.getLong(3),
                    storedDurationMs = c.getLong(2),
                    lastCheckpointMs = c.getLong(4),
                    lastCheckpointElapsedMs = c.getLong(5),
                    nowMs = nowMs,
                    currentElapsedMs = startElapsedMs
                )
                val existingGame = c.getInt(6) == 1
                val cv = ContentValues().apply {
                    put("duration_ms", existingDur)
                    put("last_checkpoint_ms", nowMs)
                    put("last_checkpoint_elapsed_ms", startElapsedMs)
                    if (gameModeActive || existingGame) put("game_mode_active", 1)
                    if (safeMac.isNotEmpty()) put("device_mac", safeMac)
                }
                db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(id.toString()))
                return id
            }
        }

        // 2) Reconnected quickly after a brief micro-glitch? Merge seamlessly without resetting to 0!
        val cutoffMs = nowMs - MICRO_DISCONNECT_MERGE_MS
        db.rawQuery(
            """
            SELECT id, game_mode_active
            FROM $TABLE_CONNECTIONS
            WHERE disconnected_at_ms IS NOT NULL AND disconnected_at_ms >= ? AND instance_id = ?
            ORDER BY disconnected_at_ms DESC LIMIT 1
            """.trimIndent(),
            arrayOf(cutoffMs.toString(), instanceId)
        ).use { c ->
            if (c.moveToFirst()) {
                val mergeId = c.getLong(0)
                val existingGame = c.getInt(1) == 1
                val cv = ContentValues().apply {
                    putNull("disconnected_at_ms")
                    put("last_checkpoint_ms", nowMs)
                    put("last_checkpoint_elapsed_ms", startElapsedMs)
                    if (gameModeActive || existingGame) put("game_mode_active", 1)
                }
                db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(mergeId.toString()))
                return mergeId
            }
        }

        // 3) Insert a fresh continuous Connected Timer row (no duration cap).
        val cv = ContentValues().apply {
            put("instance_id", instanceId)
            put("device_key", deviceKey)
            put("device_name", deviceName)
            put("device_mac", safeMac)
            put("connection_type", connectionType)
            put("is_known", if (isKnown) 1 else 0)
            put("connected_at_ms", nowMs)
            putNull("disconnected_at_ms")
            put("duration_ms", 0L)
            put("start_elapsed_ms", startElapsedMs)
            put("last_checkpoint_ms", nowMs)
            put("last_checkpoint_elapsed_ms", startElapsedMs)
            put("game_mode_active", if (gameModeActive) 1 else 0)
            put("day_key", dayKeyFor(nowMs))
        }
        return db.insert(TABLE_CONNECTIONS, null, cv)
    }

    /**
     * Checkpoints ALL currently open Connected Timer rows inside AudioForegroundService
     * every ~90 seconds so no connection duration is ever lost or capped.
     */
    fun checkpointAllOpenConnections(
        openInstanceIds: Collection<String>,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ) {
        if (openInstanceIds.isEmpty()) return
        val db = writableDatabase
        for (instanceId in openInstanceIds.distinct()) {
            db.rawQuery(
                """
                SELECT id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms
                FROM $TABLE_CONNECTIONS
                WHERE disconnected_at_ms IS NULL AND instance_id = ?
                ORDER BY id DESC LIMIT 1
                """.trimIndent(),
                arrayOf(instanceId)
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val elapsed = computeBestElapsedDurationMs(
                        startMs = c.getLong(1),
                        startElapsedMs = c.getLong(3),
                        storedDurationMs = c.getLong(2),
                        lastCheckpointMs = c.getLong(4),
                        lastCheckpointElapsedMs = c.getLong(5),
                        nowMs = nowMs,
                        currentElapsedMs = currentElapsedMs
                    )
                    val cv = ContentValues().apply {
                        put("duration_ms", elapsed)
                        put("last_checkpoint_ms", nowMs)
                        put("last_checkpoint_elapsed_ms", currentElapsedMs)
                    }
                    db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(id.toString()))
                }
            }
        }
    }

    fun endConnectionSession(
        instanceId: String,
        deviceKey: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        val db = writableDatabase
        var lastDuration = 0L
        val whereClause = if (deviceKey != null && deviceKey != KEY_UNKNOWN) {
            "disconnected_at_ms IS NULL AND (instance_id = ? OR device_key = ?)"
        } else {
            "disconnected_at_ms IS NULL AND instance_id = ?"
        }
        val whereArgs = if (deviceKey != null && deviceKey != KEY_UNKNOWN) {
            arrayOf(instanceId, deviceKey)
        } else {
            arrayOf(instanceId)
        }
        db.rawQuery(
            """
            SELECT id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms
            FROM $TABLE_CONNECTIONS
            WHERE $whereClause
            """.trimIndent(),
            whereArgs
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val duration = computeBestElapsedDurationMs(
                    startMs = c.getLong(1),
                    startElapsedMs = c.getLong(3),
                    storedDurationMs = c.getLong(2),
                    lastCheckpointMs = c.getLong(4),
                    lastCheckpointElapsedMs = c.getLong(5),
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs
                )
                lastDuration = maxOf(lastDuration, duration)
                val cv = ContentValues().apply {
                    put("disconnected_at_ms", nowMs)
                    put("duration_ms", duration)
                    put("last_checkpoint_ms", nowMs)
                    put("last_checkpoint_elapsed_ms", currentElapsedMs)
                }
                db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
        return lastDuration
    }

    fun closeStaleConnections(
        keepInstanceIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ) {
        val db = writableDatabase
        db.rawQuery(
            """
            SELECT id, instance_id, connected_at_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms
            FROM $TABLE_CONNECTIONS
            WHERE disconnected_at_ms IS NULL
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val instanceId = c.getString(1)
                if (keepInstanceIds.contains(instanceId)) continue
                val cpMs = c.getLong(5)
                val startMs = c.getLong(2)
                val duration = computeBestElapsedDurationMs(
                    startMs = startMs,
                    startElapsedMs = c.getLong(4),
                    storedDurationMs = c.getLong(3),
                    lastCheckpointMs = cpMs,
                    lastCheckpointElapsedMs = c.getLong(6),
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs,
                    preferCheckpointOnly = true
                )
                val endMs = if (cpMs >= startMs) cpMs.coerceAtMost(nowMs) else (startMs + duration).coerceAtMost(nowMs)
                val cv = ContentValues().apply {
                    put("disconnected_at_ms", endMs)
                    put("duration_ms", duration)
                }
                db.update(TABLE_CONNECTIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
    }

    fun updateConnectionGameMode(deviceKey: String, enabled: Boolean) {
        if (!enabled) return
        val cv = ContentValues().apply { put("game_mode_active", 1) }
        writableDatabase.update(
            TABLE_CONNECTIONS,
            cv,
            "disconnected_at_ms IS NULL AND device_key = ?",
            arrayOf(deviceKey)
        )
    }

    fun getOpenSession(deviceKey: String? = null): OpenSessionInfo? {
        val query = if (deviceKey != null) {
            """
            SELECT id, device_key, device_name, device_mac, connection_type, is_known,
                   start_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms,
                   duration_ms, battery_pct, last_rssi_dbm, game_mode_active
            FROM $TABLE_SESSIONS
            WHERE end_ms IS NULL AND device_key = ?
            ORDER BY id DESC LIMIT 1
            """.trimIndent()
        } else {
            """
            SELECT id, device_key, device_name, device_mac, connection_type, is_known,
                   start_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms,
                   duration_ms, battery_pct, last_rssi_dbm, game_mode_active
            FROM $TABLE_SESSIONS
            WHERE end_ms IS NULL
            ORDER BY id DESC LIMIT 1
            """.trimIndent()
        }
        val args = if (deviceKey != null) arrayOf(deviceKey) else null
        readableDatabase.rawQuery(query, args).use { c ->
            if (!c.moveToFirst()) return null
            return OpenSessionInfo(
                id = c.getLong(0),
                deviceKey = c.getString(1),
                deviceName = c.getString(2),
                deviceMac = c.getString(3),
                connectionType = c.getString(4),
                isKnown = c.getInt(5) == 1,
                startMs = c.getLong(6),
                startElapsedMs = c.getLong(7),
                lastCheckpointMs = c.getLong(8),
                lastCheckpointElapsedMs = c.getLong(9),
                storedDurationMs = c.getLong(10),
                batteryPct = if (c.isNull(11)) null else c.getInt(11).takeIf { it in 0..100 },
                lastRssiDbm = if (c.isNull(12)) null else c.getInt(12),
                gameModeActive = c.getInt(13) == 1
            )
        }
    }

    fun getKnownDevices(): List<DeviceConfig> {
        val result = mutableListOf<DeviceConfig>()
        readableDatabase.rawQuery(
            """
            SELECT device_key, display_name, mac_address,
                   connection_type, drawable_file, last_battery_pct, last_has_mic
            FROM $TABLE_DEVICES
            ORDER BY rowid ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                val battery = if (c.isNull(5)) null else c.getInt(5).takeIf { it in 0..100 }
                result.add(
                    DeviceConfig(
                        deviceKey = key,
                        displayName = c.getString(1),
                        subtitle = subtitleForKey(key),
                        macAddress = c.getString(2),
                        connectionType = c.getString(3),
                        drawableResId = drawableForKey(key),
                        drawableFileName = c.getString(4),
                        lastBatteryPct = battery,
                        lastHasMic = c.getInt(6) == 1
                    )
                )
            }
        }
        return result
    }

    fun getDeviceByKey(deviceKey: String): DeviceConfig? {
        return getKnownDevices().firstOrNull { it.deviceKey == deviceKey }
    }

    /**
     * Internal-only device recognition (MAC/IDs are never exposed in UI):
     * 1) Match by current device name/alias first ("Buds 3 Pro" -> OnePlus Buds Pro 3,
     *    "Zeb-Thunder" -> Zebronics Zeb-Thunder).
     * 2) If name doesn't match (e.g. renamed later), fall back to saved valid non-masked MAC/ID.
     * 3) Persist valid non-masked MAC/IDs internally when matched and not yet bound.
     */
    fun matchBluetoothDevice(
        deviceName: String?,
        macAddress: String?,
        autoBindMac: Boolean = true
    ): DeviceMatchResult {
        val knownBt = getKnownDevices().filter { it.connectionType == CONN_BLUETOOTH }
        val rawName = deviceName?.trim().orEmpty()
        val normalizedName = rawName.lowercase(Locale.US)
        val macMasked = AudioTelemetryEngine.isMaskedMacAddress(macAddress)
        val normalizedMac = if (macMasked) "" else macAddress?.trim()?.uppercase(Locale.US).orEmpty()

        // Step 1: Name / alias-first lookup
        var matched: DeviceConfig? = if (normalizedName.isNotEmpty()) {
            matchByAlias(knownBt, normalizedName)
        } else {
            null
        }

        // Step 2: Saved valid non-masked MAC/ID fallback (handles renamed devices)
        if (matched == null && normalizedMac.isNotEmpty()) {
            matched = knownBt.firstOrNull {
                val savedMac = it.macAddress.trim().uppercase(Locale.US)
                savedMac.isNotEmpty() &&
                    !AudioTelemetryEngine.isMaskedMacAddress(savedMac) &&
                    savedMac == normalizedMac
            }
        }

        // Persist valid non-masked MAC/ID internally when matched and not yet bound
        var didAutoBind = false
        if (matched != null && autoBindMac && normalizedMac.isNotEmpty()) {
            val existingMac = matched.macAddress.trim().uppercase(Locale.US)
            if (existingMac.isEmpty() || AudioTelemetryEngine.isMaskedMacAddress(existingMac)) {
                val cv = ContentValues().apply { put("mac_address", normalizedMac) }
                writableDatabase.update(TABLE_DEVICES, cv, "device_key = ?", arrayOf(matched.deviceKey))
                matched = matched.copy(macAddress = normalizedMac)
                didAutoBind = true
            }
        }

        if (matched != null) {
            return DeviceMatchResult(
                device = matched,
                isUnknown = false,
                autoBoundMac = didAutoBind,
                macMaskedByAndroid = macMasked
            )
        }

        val unknownConfig = DeviceConfig(
            deviceKey = KEY_UNKNOWN,
            displayName = rawName.ifEmpty { "Unknown Bluetooth device" },
            subtitle = "Unrecognized audio accessory",
            macAddress = normalizedMac,
            connectionType = CONN_BLUETOOTH,
            drawableResId = R.drawable.ic_device_unknown_animated,
            drawableFileName = "ic_device_unknown_animated.xml",
            lastBatteryPct = null,
            lastHasMic = false
        )
        return DeviceMatchResult(
            device = unknownConfig,
            isUnknown = true,
            autoBoundMac = false,
            macMaskedByAndroid = macMasked
        )
    }

    private fun matchByAlias(
        knownBt: List<DeviceConfig>,
        normalizedName: String
    ): DeviceConfig? {
        return when {
            normalizedName.contains("buds 3 pro") ||
                normalizedName.contains("buds pro 3") ||
                normalizedName.contains("nord buds 3r") ||
                normalizedName.contains("nord buds") ||
                normalizedName.contains("oneplus") ->
                knownBt.firstOrNull { it.deviceKey == KEY_NORD_BUDS }

            normalizedName.contains("zeb-thunder") ||
                normalizedName.contains("zeb thunder") ||
                normalizedName.contains("zebronics") ||
                normalizedName.contains("thunder") ->
                knownBt.firstOrNull { it.deviceKey == KEY_ZEB_THUNDER }

            else ->
                knownBt.firstOrNull { normalizedName.contains(it.displayName.lowercase(Locale.US)) }
        }
    }

    fun updateBattery(deviceKey: String, batteryPct: Int?) {
        if (deviceKey == KEY_UNKNOWN) return
        val cv = ContentValues().apply {
            if (batteryPct != null && batteryPct in 0..100) {
                put("last_battery_pct", batteryPct)
            } else {
                putNull("last_battery_pct")
            }
        }
        writableDatabase.update(TABLE_DEVICES, cv, "device_key = ?", arrayOf(deviceKey))
        if (batteryPct != null && batteryPct in 0..100) {
            val sessionCv = ContentValues().apply { put("battery_pct", batteryPct) }
            writableDatabase.update(
                TABLE_SESSIONS,
                sessionCv,
                "device_key = ? AND end_ms IS NULL",
                arrayOf(deviceKey)
            )
        }
    }

    /**
     * Starts a continuous session OR merges seamlessly back into the previous session if:
     * - An open session already exists for this device (service restart / duplicate connect), OR
     * - The device disconnected within MICRO_DISCONNECT_MERGE_MS (brief BT glitch / hiccup).
     */
    fun startRealSession(
        deviceKey: String,
        deviceName: String,
        deviceMac: String,
        connectionType: String,
        isKnown: Boolean,
        initialVolumePct: Int,
        batteryPct: Int?,
        hasMic: Boolean,
        initialRssiDbm: Int?,
        gameModeActive: Boolean = false,
        isPlaybackActive: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        startElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Pair<Long, Boolean> {
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(deviceMac)) {
            ""
        } else {
            deviceMac.uppercase(Locale.US)
        }

        // 1) If already open for this device, close any other active device timer and continue seamlessly.
        val existingOpen = getOpenSession(deviceKey)
        if (existingOpen != null && (deviceKey != KEY_UNKNOWN || existingOpen.deviceMac == safeMac)) {
            closeOtherOpenSessions(
                excludeDeviceKey = deviceKey,
                excludeDeviceMac = safeMac,
                nowMs = nowMs,
                currentElapsedMs = startElapsedMs,
                reasonOverride = SignalAnalyzer.REASON_OUTPUT_SWITCHED
            )
            val cv = ContentValues().apply {
                put("last_checkpoint_ms", nowMs)
                put("last_checkpoint_elapsed_ms", startElapsedMs)
                put("is_playback_active", if (isPlaybackActive) 1 else 0)
                if (batteryPct != null && batteryPct in 0..100) put("battery_pct", batteryPct)
                if (gameModeActive) put("game_mode_active", 1)
            }
            writableDatabase.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(existingOpen.id.toString()))
            return Pair(existingOpen.id, true)
        }

        // 2) Merge brief micro-disconnect glitches (reconnected within 25s of last close)
        //    after cleanly closing/checkpointing any other device currently holding the active timer.
        val mergeId = findRecentClosedSessionToMerge(deviceKey, safeMac, nowMs)
        if (mergeId != null) {
            closeOtherOpenSessions(
                excludeDeviceKey = deviceKey,
                excludeDeviceMac = safeMac,
                nowMs = nowMs,
                currentElapsedMs = startElapsedMs,
                reasonOverride = SignalAnalyzer.REASON_OUTPUT_SWITCHED
            )
            val cv = ContentValues().apply {
                putNull("end_ms")
                put("last_checkpoint_ms", nowMs)
                put("last_checkpoint_elapsed_ms", startElapsedMs)
                if (batteryPct != null && batteryPct in 0..100) put("battery_pct", batteryPct)
                if (gameModeActive) put("game_mode_active", 1)
                put("disconnect_reason_proxy", SignalAnalyzer.REASON_UNKNOWN)
            }
            writableDatabase.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(mergeId.toString()))
            if (isKnown && deviceKey != KEY_UNKNOWN && batteryPct != null && batteryPct in 0..100) {
                val devCv = ContentValues().apply { put("last_battery_pct", batteryPct) }
                writableDatabase.update(TABLE_DEVICES, devCv, "device_key = ?", arrayOf(deviceKey))
            }
            return Pair(mergeId, true)
        }

        // 3) Cleanly close/checkpoint any OTHER device's open session before starting this device's timer.
        closeOtherOpenSessions(
            excludeDeviceKey = deviceKey,
            excludeDeviceMac = safeMac,
            nowMs = nowMs,
            currentElapsedMs = startElapsedMs,
            reasonOverride = SignalAnalyzer.REASON_OUTPUT_SWITCHED
        )

        val weakEvent =
            if (initialRssiDbm != null && initialRssiDbm <= SignalAnalyzer.WEAK_MAX_DBM) 1 else 0
        val initTrend = when {
            connectionType == CONN_WIRED -> SignalAnalyzer.WIRED_LABEL
            initialRssiDbm != null -> SignalAnalyzer.TREND_STEADY
            else -> SignalAnalyzer.TREND_UNAVAILABLE
        }

        val cv = ContentValues().apply {
            put("device_key", deviceKey)
            put("device_name", deviceName)
            put("device_mac", safeMac)
            put("connection_type", connectionType)
            put("is_known", if (isKnown) 1 else 0)
            put("start_ms", nowMs)
            putNull("end_ms")
            put("duration_ms", 0L)
            put("disconnect_count", 0)
            put("avg_volume_pct", initialVolumePct)
            put("max_volume_pct", initialVolumePct)
            put("volume_sum", initialVolumePct.toLong())
            put("volume_samples", 1L)
            if (batteryPct != null && batteryPct in 0..100) {
                put("battery_pct", batteryPct)
            } else {
                putNull("battery_pct")
            }
            put("has_mic", if (hasMic) 1 else 0)
            if (initialRssiDbm != null) {
                put("min_rssi_dbm", initialRssiDbm)
                put("avg_rssi_dbm", initialRssiDbm)
                put("max_rssi_dbm", initialRssiDbm)
                put("last_rssi_dbm", initialRssiDbm)
                put("rssi_sum", initialRssiDbm.toLong())
                put("rssi_samples", 1L)
            } else {
                putNull("min_rssi_dbm")
                putNull("avg_rssi_dbm")
                putNull("max_rssi_dbm")
                putNull("last_rssi_dbm")
                put("rssi_sum", 0L)
                put("rssi_samples", 0L)
            }
            put("weak_signal_events", weakEvent)
            put("proximity_trend", initTrend)
            put("disconnect_reason_proxy", SignalAnalyzer.REASON_UNKNOWN)
            put("day_key", dayKeyFor(nowMs))
            put("start_elapsed_ms", startElapsedMs)
            put("last_checkpoint_ms", nowMs)
            put("last_checkpoint_elapsed_ms", startElapsedMs)
            put("game_mode_active", if (gameModeActive) 1 else 0)
            put("is_playback_active", if (isPlaybackActive) 1 else 0)
        }

        if (isKnown && deviceKey != KEY_UNKNOWN) {
            val devCv = ContentValues().apply {
                if (batteryPct != null && batteryPct in 0..100) {
                    put("last_battery_pct", batteryPct)
                }
                put("last_has_mic", if (hasMic) 1 else 0)
            }
            writableDatabase.update(TABLE_DEVICES, devCv, "device_key = ?", arrayOf(deviceKey))
        }

        val insertedId = writableDatabase.insert(TABLE_SESSIONS, null, cv)
        return Pair(insertedId, false)
    }

    private fun findRecentClosedSessionToMerge(
        deviceKey: String,
        safeMac: String,
        nowMs: Long
    ): Long? {
        val cutoff = nowMs - MICRO_DISCONNECT_MERGE_MS
        val query = if (deviceKey == KEY_UNKNOWN && safeMac.isNotEmpty()) {
            """
            SELECT id FROM $TABLE_SESSIONS
            WHERE device_key = ? AND device_mac = ? AND end_ms IS NOT NULL AND end_ms >= ?
            ORDER BY end_ms DESC LIMIT 1
            """.trimIndent()
        } else {
            """
            SELECT id FROM $TABLE_SESSIONS
            WHERE device_key = ? AND end_ms IS NOT NULL AND end_ms >= ?
            ORDER BY end_ms DESC LIMIT 1
            """.trimIndent()
        }
        val args = if (deviceKey == KEY_UNKNOWN && safeMac.isNotEmpty()) {
            arrayOf(deviceKey, safeMac, cutoff.toString())
        } else {
            arrayOf(deviceKey, cutoff.toString())
        }
        readableDatabase.rawQuery(query, args).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }

    /**
     * Periodic checkpoint persisting monotonic elapsedRealtime() delta ONLY while
     * playback/output is actually verified (isPlaybackActive == true). Any unverified
     * sleep/overnight gap is capped at MAX_STALE_GAP_MS.
     */
    fun checkpointActiveSession(
        deviceKey: String,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime(),
        batteryPct: Int? = null,
        gameModeActive: Boolean? = null,
        isPlaybackActive: Boolean? = null
    ) {
        val db = writableDatabase
        db.rawQuery(
            """
            SELECT id, start_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE device_key = ? AND end_ms IS NULL
            ORDER BY id DESC LIMIT 1
            """.trimIndent(),
            arrayOf(deviceKey)
        ).use { c ->
            if (!c.moveToFirst()) return
            val id = c.getLong(0)
            val storedDuration = c.getLong(2)
            val cpMs = c.getLong(4)
            val cpElapsed = c.getLong(5)
            val wasPlaying = c.getInt(6) == 1
            val nextPlaying = isPlaybackActive ?: wasPlaying

            val duration = computeActiveSegmentDurationMs(
                storedDurationMs = storedDuration,
                lastCheckpointMs = cpMs,
                lastCheckpointElapsedMs = cpElapsed,
                isPlaybackActive = wasPlaying,
                nowMs = nowMs,
                currentElapsedMs = currentElapsedMs
            )

            val cv = ContentValues().apply {
                put("duration_ms", duration)
                put("last_checkpoint_ms", nowMs)
                put("last_checkpoint_elapsed_ms", currentElapsedMs)
                put("is_playback_active", if (nextPlaying) 1 else 0)
                if (batteryPct != null && batteryPct in 0..100) put("battery_pct", batteryPct)
                if (gameModeActive == true) put("game_mode_active", 1)
            }
            db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
        }
    }

    fun setActiveSessionGameMode(deviceKey: String, enabled: Boolean) {
        if (!enabled) return
        val cv = ContentValues().apply { put("game_mode_active", 1) }
        writableDatabase.update(
            TABLE_SESSIONS,
            cv,
            "device_key = ? AND end_ms IS NULL",
            arrayOf(deviceKey)
        )
    }

    fun recordVolumeSnapshot(deviceKey: String, volumePct: Int) {
        val db = writableDatabase
        db.rawQuery(
            """
            SELECT id, volume_sum, volume_samples, max_volume_pct
            FROM $TABLE_SESSIONS
            WHERE device_key = ? AND end_ms IS NULL
            ORDER BY id DESC LIMIT 1
            """.trimIndent(),
            arrayOf(deviceKey)
        ).use { c ->
            if (c.moveToFirst()) {
                val id = c.getLong(0)
                val newSum = c.getLong(1) + volumePct
                val newSamples = c.getLong(2) + 1L
                val newAvg = (newSum / newSamples).toInt()
                val newMax = maxOf(c.getInt(3), volumePct)
                val cv = ContentValues().apply {
                    put("volume_sum", newSum)
                    put("volume_samples", newSamples)
                    put("avg_volume_pct", newAvg)
                    put("max_volume_pct", newMax)
                }
                db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
    }

    fun recordRssiSample(deviceKey: String, rssiDbm: Int, proximityTrend: String) {
        val db = writableDatabase
        db.rawQuery(
            """
            SELECT id, min_rssi_dbm, max_rssi_dbm, rssi_sum, rssi_samples, weak_signal_events
            FROM $TABLE_SESSIONS
            WHERE device_key = ? AND end_ms IS NULL
            ORDER BY id DESC LIMIT 1
            """.trimIndent(),
            arrayOf(deviceKey)
        ).use { c ->
            if (c.moveToFirst()) {
                val id = c.getLong(0)
                val prevSamples = c.getLong(4)
                val prevMin = if (c.isNull(1) || prevSamples == 0L) rssiDbm else c.getInt(1)
                val prevMax = if (c.isNull(2) || prevSamples == 0L) rssiDbm else c.getInt(2)
                val newSum = c.getLong(3) + rssiDbm
                val newSamples = prevSamples + 1L
                val newAvg = (newSum / newSamples).toInt()
                val newWeak = c.getInt(5) + if (rssiDbm <= SignalAnalyzer.WEAK_MAX_DBM) 1 else 0

                val cv = ContentValues().apply {
                    put("min_rssi_dbm", minOf(prevMin, rssiDbm))
                    put("avg_rssi_dbm", newAvg)
                    put("max_rssi_dbm", maxOf(prevMax, rssiDbm))
                    put("last_rssi_dbm", rssiDbm)
                    put("rssi_sum", newSum)
                    put("rssi_samples", newSamples)
                    put("weak_signal_events", newWeak)
                    put("proximity_trend", proximityTrend)
                }
                db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
    }

    fun endRealSession(
        deviceKey: String,
        deviceMac: String,
        finalRssiDbm: Int?,
        manualTrigger: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime(),
        reasonOverride: String? = null
    ): SessionLog? {
        closeOpenSessions(
            deviceKey = deviceKey,
            deviceMac = deviceMac,
            nowMs = nowMs,
            currentElapsedMs = currentElapsedMs,
            finalRssiDbm = finalRssiDbm,
            manualTrigger = manualTrigger,
            reasonOverride = reasonOverride
        )
        val latest = getRecentLogs(10, nowMs, currentElapsedMs).firstOrNull {
            it.deviceKey == deviceKey &&
                (deviceMac.isEmpty() ||
                    AudioTelemetryEngine.isMaskedMacAddress(deviceMac) ||
                    it.deviceMac.equals(deviceMac, ignoreCase = true))
        }
        purgeExpiredSessions(nowMs)
        return latest
    }

    /**
     * Atomically checkpoints and closes any open session belonging to a DIFFERENT device
     * when active audio output switches from Device A to Device B. Guarantees at most one
     * active open timer exists at any moment without miscounting output switches as drops.
     */
    fun closeOtherOpenSessions(
        excludeDeviceKey: String,
        excludeDeviceMac: String = "",
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime(),
        reasonOverride: String = SignalAnalyzer.REASON_OUTPUT_SWITCHED
    ): Int {
        val db = writableDatabase
        val safeExcludeMac = if (AudioTelemetryEngine.isMaskedMacAddress(excludeDeviceMac)) {
            ""
        } else {
            excludeDeviceMac.uppercase(Locale.US)
        }
        val query = if (excludeDeviceKey == KEY_UNKNOWN && safeExcludeMac.isNotEmpty()) {
            """
            SELECT id, start_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE end_ms IS NULL AND NOT (device_key = ? AND device_mac = ?)
            """.trimIndent()
        } else {
            """
            SELECT id, start_ms, duration_ms, start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE end_ms IS NULL AND device_key != ?
            """.trimIndent()
        }
        val args = if (excludeDeviceKey == KEY_UNKNOWN && safeExcludeMac.isNotEmpty()) {
            arrayOf(excludeDeviceKey, safeExcludeMac)
        } else {
            arrayOf(excludeDeviceKey)
        }
        var closedCount = 0
        db.rawQuery(query, args).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val storedDuration = c.getLong(2)
                val cpMs = c.getLong(4)
                val cpElapsed = c.getLong(5)
                val wasPlaying = c.getInt(6) == 1

                val durationMs = computeActiveSegmentDurationMs(
                    storedDurationMs = storedDuration,
                    lastCheckpointMs = cpMs,
                    lastCheckpointElapsedMs = cpElapsed,
                    isPlaybackActive = wasPlaying,
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs
                )
                val isOutputSwitch = reasonOverride == SignalAnalyzer.REASON_OUTPUT_SWITCHED
                if (isOutputSwitch && durationMs < FLAP_DISCARD_MS) {
                    // Discard transient <2s Bluetooth handshake flap rows instead of cluttering Logs with 0s entries.
                    closedCount += db.delete(TABLE_SESSIONS, "id = ?", arrayOf(id.toString()))
                } else {
                    val cv = ContentValues().apply {
                        put("end_ms", nowMs)
                        put("duration_ms", durationMs)
                        put("is_playback_active", 0)
                        put("disconnect_count", if (isOutputSwitch) 0 else 1)
                        put("last_checkpoint_ms", nowMs)
                        put("last_checkpoint_elapsed_ms", currentElapsedMs)
                        put("disconnect_reason_proxy", reasonOverride)
                    }
                    closedCount += db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
                }
            }
        }
        return closedCount
    }

    private fun closeOpenSessions(
        deviceKey: String,
        deviceMac: String,
        nowMs: Long,
        currentElapsedMs: Long,
        finalRssiDbm: Int?,
        manualTrigger: Boolean,
        reasonOverride: String? = null
    ) {
        val db = writableDatabase
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(deviceMac)) {
            ""
        } else {
            deviceMac.uppercase(Locale.US)
        }
        val query = if (deviceKey == KEY_UNKNOWN && safeMac.isNotEmpty()) {
            """
            SELECT id, start_ms, duration_ms, last_rssi_dbm, weak_signal_events,
                   start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE device_key = ? AND device_mac = ? AND end_ms IS NULL
            """.trimIndent()
        } else {
            """
            SELECT id, start_ms, duration_ms, last_rssi_dbm, weak_signal_events,
                   start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE device_key = ? AND end_ms IS NULL
            """.trimIndent()
        }
        val args = if (deviceKey == KEY_UNKNOWN && safeMac.isNotEmpty()) {
            arrayOf(deviceKey, safeMac)
        } else {
            arrayOf(deviceKey)
        }

        db.rawQuery(query, args).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val storedDuration = c.getLong(2)
                val lastRssi = finalRssiDbm ?: if (c.isNull(3)) null else c.getInt(3)
                val weakEvents = c.getInt(4)
                val cpMs = c.getLong(6)
                val cpElapsed = c.getLong(7)
                val wasPlaying = c.getInt(8) == 1

                val reason = reasonOverride ?: SignalAnalyzer.classifyDisconnectReason(
                    lastRssiDbm = lastRssi,
                    weakSignalEvents = weakEvents,
                    manualTrigger = manualTrigger
                )
                val isNonDrop = reason == SignalAnalyzer.REASON_OUTPUT_SWITCHED ||
                    reason == SignalAnalyzer.REASON_AUDIO_NOISY ||
                    reason == SignalAnalyzer.REASON_SERVICE_PAUSED
                val durationMs = computeActiveSegmentDurationMs(
                    storedDurationMs = storedDuration,
                    lastCheckpointMs = cpMs,
                    lastCheckpointElapsedMs = cpElapsed,
                    isPlaybackActive = wasPlaying,
                    nowMs = nowMs,
                    currentElapsedMs = currentElapsedMs
                )

                val cv = ContentValues().apply {
                    put("end_ms", nowMs)
                    put("duration_ms", durationMs)
                    put("is_playback_active", 0)
                    put("disconnect_count", if (isNonDrop) 0 else 1)
                    if (lastRssi != null) put("last_rssi_dbm", lastRssi)
                    put("last_checkpoint_ms", nowMs)
                    put("last_checkpoint_elapsed_ms", currentElapsedMs)
                    put("disconnect_reason_proxy", reason)
                }
                db.update(TABLE_SESSIONS, cv, "id = ?", arrayOf(id.toString()))
            }
        }
    }

    fun getDeviceAggregate(
        deviceKey: String,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ): DeviceAggregate {
        val today = dayKeyFor(nowMs)
        val cutoff24h = nowMs - DAY_MS
        var connects = 0
        var drops = 0
        var sessions = 0
        var firstSessionMs = 0L
        var last24hMs = 0L
        var todayMs = 0L
        var totalMs = 0L
        var volSum = 0L
        var volCount = 0L
        var maxVol = 0
        var lastRssi: Int? = null
        var lastTrend = SignalAnalyzer.TREND_UNAVAILABLE
        var rssiSum = 0L
        var rssiCount = 0L
        var rangeDrops = 0
        var suddenDrops = 0
        var manualDisconnects = 0

        readableDatabase.rawQuery(
            """
            SELECT start_ms, end_ms, duration_ms, disconnect_count, avg_volume_pct, max_volume_pct,
                   last_rssi_dbm, avg_rssi_dbm, proximity_trend, disconnect_reason_proxy, day_key,
                   start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms, is_playback_active
            FROM $TABLE_SESSIONS
            WHERE device_key = ?
            ORDER BY start_ms DESC
            """.trimIndent(),
            arrayOf(deviceKey)
        ).use { c ->
            while (c.moveToNext()) {
                val startMs = c.getLong(0)
                val endMs = if (c.isNull(1)) null else c.getLong(1)
                val storedDuration = c.getLong(2)
                val cpMs = c.getLong(12)
                val cpElapsed = c.getLong(13)
                val isPlaying = c.getInt(14) == 1

                val duration = if (endMs == null) {
                    computeActiveSegmentDurationMs(
                        storedDurationMs = storedDuration,
                        lastCheckpointMs = cpMs,
                        lastCheckpointElapsedMs = cpElapsed,
                        isPlaybackActive = isPlaying,
                        nowMs = nowMs,
                        currentElapsedMs = currentElapsedMs
                    )
                } else {
                    storedDuration.coerceAtLeast(0L)
                }

                connects++
                sessions++
                firstSessionMs = duration
                totalMs += duration

                val sessionEndEffective = endMs ?: minOf(nowMs, startMs + maxOf(duration, 0L))
                if (sessionEndEffective > cutoff24h) {
                    val overlapStart = maxOf(startMs, cutoff24h)
                    val overlapEnd = minOf(sessionEndEffective, nowMs)
                    if (overlapEnd > overlapStart) {
                        last24hMs += minOf(duration, overlapEnd - overlapStart)
                    }
                }
                if (c.getString(10) == today) todayMs += duration

                val disc = c.getInt(3)
                drops += disc
                val avgV = c.getInt(4)
                val maxV = c.getInt(5)
                if (avgV > 0) {
                    volSum += avgV
                    volCount++
                }
                if (maxV > maxVol) maxVol = maxV
                if (lastRssi == null && !c.isNull(6)) {
                    lastRssi = c.getInt(6)
                    lastTrend = c.getString(8) ?: SignalAnalyzer.TREND_UNAVAILABLE
                }
                if (!c.isNull(7)) {
                    rssiSum += c.getInt(7)
                    rssiCount++
                }
                when (c.getString(9)) {
                    SignalAnalyzer.REASON_RANGE_DROP -> rangeDrops++
                    SignalAnalyzer.REASON_SUDDEN_DROP -> suddenDrops++
                    SignalAnalyzer.REASON_MANUAL_DISCONNECT -> manualDisconnects++
                }
            }
        }

        return DeviceAggregate(
            deviceKey = deviceKey,
            connectCount = connects,
            dropCount = drops,
            sessionCount = sessions,
            firstSessionDurationMs = firstSessionMs,
            last24hDurationMs = last24hMs,
            todayDurationMs = todayMs,
            totalDurationMs = totalMs,
            avgVolumePct = if (volCount > 0) (volSum / volCount).toInt() else 0,
            maxVolumePct = maxVol,
            lastRssiDbm = lastRssi,
            avgRssiDbm = if (rssiCount > 0) (rssiSum / rssiCount).toInt() else null,
            lastProximityTrend = lastTrend,
            rangeDrops = rangeDrops,
            suddenDrops = suddenDrops,
            manualDisconnects = manualDisconnects
        )
    }

    fun buildDashboardSnapshot(
        context: Context,
        activeDeviceKey: String?,
        connectedDeviceKeys: Set<String> = emptySet(),
        connectedDeviceConfigs: List<DeviceConfig> = emptyList(),
        activeOutputId: String? = null,
        isPlaybackActive: Boolean = false,
        rssiStatusLabel: String = SignalAnalyzer.NOT_CONNECTED_LABEL,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ): DashboardSnapshot {
        val devices = getKnownDevices().distinctBy { it.deviceKey }
        val aggregates = devices.associate {
            it.deviceKey to getDeviceAggregate(it.deviceKey, nowMs, currentElapsedMs)
        }
        val logs = getRecentLogs(500, nowMs, currentElapsedMs)
        val cutoff24h = nowMs - DAY_MS
        val hourly = IntArray(24)
        val hourlyByDevice = mapOf(
            KEY_ZEB_THUNDER to IntArray(24),
            KEY_NORD_BUDS to IntArray(24),
            KEY_MAKPOWER to IntArray(24)
        )
        val hourlyToday = IntArray(24)
        val hourlyTodayByDevice = mapOf(
            KEY_ZEB_THUNDER to IntArray(24),
            KEY_NORD_BUDS to IntArray(24),
            KEY_MAKPOWER to IntArray(24)
        )
        val hourlyYesterday = IntArray(24)
        val hourlyYesterdayByDevice = mapOf(
            KEY_ZEB_THUNDER to IntArray(24),
            KEY_NORD_BUDS to IntArray(24),
            KEY_MAKPOWER to IntArray(24)
        )

        val dayCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMs = dayCal.timeInMillis
        val tomorrowStartMs = todayStartMs + DAY_MS
        val yesterdayStartMs = todayStartMs - DAY_MS

        var total24h = 0L
        var todayTotalMs = 0L
        var yesterdayTotalMs = 0L
        var totalConnects = 0
        var totalDrops = 0
        var unknownAlerts = 0
        var lastRssi: Int? = null
        var lastTrend = SignalAnalyzer.TREND_UNAVAILABLE

        val cal = Calendar.getInstance()
        fun addRangeToBuckets(
            rangeStart: Long,
            rangeEnd: Long,
            targetAll: IntArray,
            targetByDevice: Map<String, IntArray>,
            deviceKey: String
        ): Long {
            if (rangeEnd <= rangeStart) return 0L
            var cursor = rangeStart
            while (cursor < rangeEnd) {
                cal.timeInMillis = cursor
                val hourIdx = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                cal.set(Calendar.MINUTE, 59)
                cal.set(Calendar.SECOND, 59)
                cal.set(Calendar.MILLISECOND, 999)
                val hourEnd = minOf(rangeEnd, cal.timeInMillis + 1L)
                val chunkMs = (hourEnd - cursor).coerceAtLeast(0L)
                val mins = ((chunkMs / 60000L).toInt()).coerceAtLeast(if (chunkMs > 0L) 1 else 0)
                targetAll[hourIdx] = (targetAll[hourIdx] + mins).coerceAtMost(60)
                targetByDevice[deviceKey]?.let { arr ->
                    arr[hourIdx] = (arr[hourIdx] + mins).coerceAtMost(60)
                }
                cursor = hourEnd
            }
            return (rangeEnd - rangeStart).coerceAtLeast(0L)
        }

        for (log in logs) {
            if (!log.isKnown || log.deviceKey == KEY_UNKNOWN) {
                unknownAlerts++
                continue
            }
            totalConnects++
            totalDrops += log.disconnectCount
            if (lastRssi == null && log.lastRssiDbm != null) {
                lastRssi = log.lastRssiDbm
                lastTrend = log.proximityTrend
            }
            if (log.durationMs <= 0L) continue
            val sessionEndEffective = log.endMs ?: minOf(nowMs, log.startMs + log.durationMs)
            // Rolling 24h window
            if (sessionEndEffective > cutoff24h) {
                val overlapStart = maxOf(log.startMs, cutoff24h)
                val overlapEnd = minOf(sessionEndEffective, nowMs)
                total24h += minOf(
                    log.durationMs,
                    addRangeToBuckets(overlapStart, overlapEnd, hourly, hourlyByDevice, log.deviceKey)
                )
            }
            // Today (local 00:00–23:59)
            if (sessionEndEffective > todayStartMs && log.startMs < tomorrowStartMs) {
                val tStart = maxOf(log.startMs, todayStartMs)
                val tEnd = minOf(sessionEndEffective, tomorrowStartMs, nowMs)
                todayTotalMs += minOf(
                    log.durationMs,
                    addRangeToBuckets(tStart, tEnd, hourlyToday, hourlyTodayByDevice, log.deviceKey)
                )
            }
            // Yesterday (previous local 00:00–23:59)
            if (sessionEndEffective > yesterdayStartMs && log.startMs < todayStartMs) {
                val yStart = maxOf(log.startMs, yesterdayStartMs)
                val yEnd = minOf(sessionEndEffective, todayStartMs)
                yesterdayTotalMs += minOf(
                    log.durationMs,
                    addRangeToBuckets(yStart, yEnd, hourlyYesterday, hourlyYesterdayByDevice, log.deviceKey)
                )
            }
        }

        val mostUsed = devices
            .mapNotNull { d ->
                val total = aggregates[d.deviceKey]?.totalDurationMs ?: 0L
                if (total > 0L) Pair(d.displayName, total) else null
            }
            .maxByOrNull { it.second }

        val dedupedConnectedRaw = connectedDeviceConfigs.distinctBy { it.instanceId }
        val resolvedActiveOutputId = when {
            activeOutputId != null -> activeOutputId
            activeDeviceKey != null -> dedupedConnectedRaw.firstOrNull { it.deviceKey == activeDeviceKey }?.instanceId ?: activeDeviceKey
            else -> null
        }

        val activeLog = if (activeDeviceKey != null) {
            logs.firstOrNull { it.deviceKey == activeDeviceKey && it.endMs == null }
                ?: logs.firstOrNull { it.endMs == null }
        } else {
            null
        }
        val effectiveConnectedKeys = buildSet {
            addAll(connectedDeviceKeys)
            dedupedConnectedRaw.forEach { add(it.deviceKey) }
            if (activeDeviceKey != null) add(activeDeviceKey)
        }
        val activeConfig = when {
            activeDeviceKey == null -> null
            activeDeviceKey == KEY_UNKNOWN ->
                dedupedConnectedRaw.firstOrNull { it.instanceId == resolvedActiveOutputId }
                    ?: dedupedConnectedRaw.firstOrNull { it.deviceKey == KEY_UNKNOWN }
                    ?: activeLog?.let {
                        DeviceConfig(
                            deviceKey = KEY_UNKNOWN,
                            displayName = it.deviceName.ifBlank { "Unknown Bluetooth device" },
                            subtitle = "Connected audio accessory",
                            macAddress = it.deviceMac,
                            connectionType = CONN_BLUETOOTH,
                            drawableResId = R.drawable.ic_device_unknown_animated,
                            drawableFileName = "ic_device_unknown_animated.xml",
                            lastBatteryPct = it.batteryPct,
                            lastHasMic = it.hasMic,
                            instanceId = resolvedActiveOutputId ?: KEY_UNKNOWN
                        )
                    }
            else -> dedupedConnectedRaw.firstOrNull { it.instanceId == resolvedActiveOutputId }
                ?: devices.firstOrNull { it.deviceKey == activeDeviceKey }
                ?: dedupedConnectedRaw.firstOrNull { it.deviceKey == activeDeviceKey }
        }
        // Single-source-of-truth: explicitly clear isActiveOutput on every device except the single resolved active output.
        val dedupedConnectedConfigs = dedupedConnectedRaw.map { cfg ->
            cfg.copy(isActiveOutput = (resolvedActiveOutputId != null && cfg.instanceId == resolvedActiveOutputId))
        }
        val normalizedDevices = devices.map { d ->
            val matchActive = resolvedActiveOutputId != null &&
                (d.instanceId == resolvedActiveOutputId || (activeDeviceKey == d.deviceKey && activeDeviceKey != KEY_UNKNOWN))
            d.copy(isActiveOutput = matchActive)
        }
        val activeConfigMarked = activeConfig?.copy(isActiveOutput = true)

        // Compute uncapped accumulated session duration (Long ms) per known device & connected instance.
        val accumulatedMap = LinkedHashMap<String, Long>()
        for (d in devices) {
            accumulatedMap[d.deviceKey] = aggregates[d.deviceKey]?.totalDurationMs ?: 0L
        }
        for (cfg in dedupedConnectedConfigs) {
            if (cfg.deviceKey == KEY_UNKNOWN) {
                val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(cfg.macAddress)) "" else cfg.macAddress
                val sumUnknown = logs
                    .filter { log ->
                        log.deviceKey == KEY_UNKNOWN && (
                            (safeMac.isNotEmpty() && log.deviceMac.equals(safeMac, ignoreCase = true)) ||
                                (safeMac.isEmpty() && log.deviceName.equals(cfg.displayName, ignoreCase = true))
                            )
                    }
                    .sumOf { it.durationMs.coerceAtLeast(0L) }
                accumulatedMap[cfg.instanceId] = sumUnknown
            } else {
                accumulatedMap[cfg.instanceId] = aggregates[cfg.deviceKey]?.totalDurationMs ?: 0L
            }
        }

        // Query independent Connected Timer rows (48h window + any currently open connections).
        val connectedLiveMap = LinkedHashMap<String, Long>()
        val totalConnectedMap = LinkedHashMap<String, Long>()
        val gameConnectedMap = LinkedHashMap<String, Long>()
        val gameActiveMap = LinkedHashMap<String, Long>()
        val connCutoffMs = nowMs - RETENTION_WINDOW_MS

        data class ConnRow(
            val instanceId: String,
            val deviceKey: String,
            val deviceName: String,
            val deviceMac: String,
            val startMs: Long,
            val endMs: Long?,
            val durationMs: Long,
            val gameMode: Boolean
        )
        val connRows = mutableListOf<ConnRow>()
        readableDatabase.rawQuery(
            """
            SELECT instance_id, device_key, device_name, device_mac,
                   connected_at_ms, disconnected_at_ms, duration_ms,
                   start_elapsed_ms, last_checkpoint_ms, last_checkpoint_elapsed_ms,
                   game_mode_active
            FROM $TABLE_CONNECTIONS
            WHERE disconnected_at_ms IS NULL OR disconnected_at_ms >= ?
            ORDER BY connected_at_ms DESC
            """.trimIndent(),
            arrayOf(connCutoffMs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val instId = c.getString(0)
                val devKey = c.getString(1)
                val devName = c.getString(2)
                val devMac = c.getString(3)
                val cStart = c.getLong(4)
                val cEnd = if (c.isNull(5)) null else c.getLong(5)
                val cStored = c.getLong(6)
                val cStartEl = c.getLong(7)
                val cCpMs = c.getLong(8)
                val cCpEl = c.getLong(9)
                val cGame = c.getInt(10) == 1
                val cDur = if (cEnd == null) {
                    computeBestElapsedDurationMs(
                        startMs = cStart,
                        startElapsedMs = cStartEl,
                        storedDurationMs = cStored,
                        lastCheckpointMs = cCpMs,
                        lastCheckpointElapsedMs = cCpEl,
                        nowMs = nowMs,
                        currentElapsedMs = currentElapsedMs
                    )
                } else {
                    cStored.coerceAtLeast(0L)
                }
                connRows.add(ConnRow(instId, devKey, devName, devMac, cStart, cEnd, cDur, cGame))
            }
        }

        // Accumulate Connected Timers (live + total + game-mode) keyed by BOTH instanceId and deviceKey.
        var totalConnected48h = 0L
        var totalGameConnected48h = 0L
        for (row in connRows) {
            if (row.endMs == null) {
                val prevLive = connectedLiveMap[row.instanceId] ?: 0L
                if (row.durationMs > prevLive) {
                    connectedLiveMap[row.instanceId] = row.durationMs
                }
                if (row.deviceKey != KEY_UNKNOWN) {
                    val prevKeyLive = connectedLiveMap[row.deviceKey] ?: 0L
                    if (row.durationMs > prevKeyLive) {
                        connectedLiveMap[row.deviceKey] = row.durationMs
                    }
                }
            }
            totalConnectedMap[row.instanceId] = (totalConnectedMap[row.instanceId] ?: 0L) + row.durationMs
            if (row.deviceKey != KEY_UNKNOWN && row.deviceKey != row.instanceId) {
                totalConnectedMap[row.deviceKey] = (totalConnectedMap[row.deviceKey] ?: 0L) + row.durationMs
            }
            totalConnected48h += row.durationMs
            if (row.gameMode) {
                gameConnectedMap[row.instanceId] = (gameConnectedMap[row.instanceId] ?: 0L) + row.durationMs
                if (row.deviceKey != KEY_UNKNOWN && row.deviceKey != row.instanceId) {
                    gameConnectedMap[row.deviceKey] = (gameConnectedMap[row.deviceKey] ?: 0L) + row.durationMs
                }
                totalGameConnected48h += row.durationMs
            }
        }

        // Accumulate Active Output Game Mode ms per device/name for Logs breakdown.
        for (log in logs) {
            if (log.gameModeActive) {
                gameActiveMap[log.deviceKey] = (gameActiveMap[log.deviceKey] ?: 0L) + log.durationMs.coerceAtLeast(0L)
            }
        }

        // Attach matched Connected Duration onto each SessionLog (always >= Active Output duration).
        val enrichedLogs = logs.map { log ->
            val logEnd = log.endMs ?: (log.startMs + log.durationMs)
            val matchedConn = connRows.firstOrNull { cr ->
                val sameDev = if (log.deviceKey != KEY_UNKNOWN) {
                    cr.deviceKey == log.deviceKey
                } else {
                    cr.deviceKey == KEY_UNKNOWN && (
                        (log.deviceMac.isNotEmpty() && cr.deviceMac.equals(log.deviceMac, ignoreCase = true)) ||
                            cr.deviceName.equals(log.deviceName, ignoreCase = true)
                        )
                }
                if (!sameDev) return@firstOrNull false
                val crEnd = cr.endMs ?: nowMs
                cr.startMs <= logEnd + 2_000L && crEnd >= log.startMs - 2_000L
            }
            val connMs = maxOf(log.durationMs, matchedConn?.durationMs ?: 0L)
            log.copy(connectedDurationMs = connMs)
        }

        // Ensure every known device has a Connected Total >= Active Total even for pre-v7 legacy logs.
        for (d in devices) {
            val activeSum = accumulatedMap[d.deviceKey] ?: 0L
            val connSum = totalConnectedMap[d.deviceKey] ?: 0L
            if (connSum < activeSum) {
                totalConnectedMap[d.deviceKey] = activeSum
            }
            val gActive = gameActiveMap[d.deviceKey] ?: 0L
            val gConn = gameConnectedMap[d.deviceKey] ?: 0L
            if (gConn < gActive) {
                gameConnectedMap[d.deviceKey] = gActive
            }
        }
        for (cfg in dedupedConnectedConfigs) {
            val activeSum = accumulatedMap[cfg.instanceId] ?: 0L
            val connSum = totalConnectedMap[cfg.instanceId] ?: 0L
            if (connSum < activeSum) {
                totalConnectedMap[cfg.instanceId] = activeSum
            }
            if (!connectedLiveMap.containsKey(cfg.instanceId)) {
                connectedLiveMap[cfg.instanceId] = 0L
            }
        }

        return DashboardSnapshot(
            devices = normalizedDevices,
            aggregates = aggregates,
            logs = enrichedLogs,
            hourlyMinutes24h = hourly.toList(),
            hourlyByDevice24h = hourlyByDevice.mapValues { it.value.toList() },
            total24hDurationMs = total24h,
            totalConnects = totalConnects,
            totalDrops = totalDrops,
            mostUsedName = mostUsed?.first,
            mostUsedDurationMs = mostUsed?.second ?: 0L,
            lastRssiDbm = lastRssi,
            lastProximityTrend = lastTrend,
            unknownAlertCount = unknownAlerts,
            activeDeviceKey = activeDeviceKey,
            activeVolumePct = AudioTelemetryEngine.getRealMusicVolumePct(context),
            activeDeviceBatteryPct = activeLog?.batteryPct ?: activeConfigMarked?.lastBatteryPct,
            activeDeviceConfig = activeConfigMarked,
            connectedDeviceKeys = effectiveConnectedKeys,
            connectedDevices = dedupedConnectedConfigs,
            activeOutputId = resolvedActiveOutputId,
            activeSessionLiveMs = activeLog?.durationMs ?: 0L,
            snapshotElapsedMs = currentElapsedMs,
            deviceAccumulatedMs = accumulatedMap,
            deviceConnectedLiveMs = connectedLiveMap,
            deviceTotalConnectedMs = totalConnectedMap,
            deviceGameConnectedMs = gameConnectedMap,
            deviceGameActiveMs = gameActiveMap,
            totalConnected48hMs = maxOf(totalConnected48h, logs.sumOf { it.durationMs.coerceAtLeast(0L) }),
            totalGameConnected48hMs = maxOf(
                totalGameConnected48h,
                logs.filter { it.gameModeActive }.sumOf { it.durationMs.coerceAtLeast(0L) }
            ),
            hourlyTodayMinutes = hourlyToday.toList(),
            hourlyTodayByDevice = hourlyTodayByDevice.mapValues { it.value.toList() },
            todayDurationMs = todayTotalMs,
            hourlyYesterdayMinutes = hourlyYesterday.toList(),
            hourlyYesterdayByDevice = hourlyYesterdayByDevice.mapValues { it.value.toList() },
            yesterdayDurationMs = yesterdayTotalMs,
            isPlaybackActive = isPlaybackActive,
            rssiStatusLabel = rssiStatusLabel
        )
    }

    fun getRecentLogs(
        limit: Int = 120,
        nowMs: Long = System.currentTimeMillis(),
        currentElapsedMs: Long = SystemClock.elapsedRealtime()
    ): List<SessionLog> {
        val list = mutableListOf<SessionLog>()
        val sql = """
            SELECT s.id, s.device_key, COALESCE(d.display_name, s.device_name), s.device_mac,
                   s.connection_type, s.is_known, s.start_ms, s.end_ms, s.duration_ms, s.disconnect_count,
                   s.avg_volume_pct, s.max_volume_pct, s.battery_pct, s.has_mic,
                   s.min_rssi_dbm, s.avg_rssi_dbm, s.max_rssi_dbm, s.last_rssi_dbm,
                   s.weak_signal_events, s.proximity_trend, s.disconnect_reason_proxy,
                   s.start_elapsed_ms, s.last_checkpoint_ms, s.last_checkpoint_elapsed_ms,
                   s.game_mode_active, s.is_playback_active
            FROM $TABLE_SESSIONS s
            LEFT JOIN $TABLE_DEVICES d ON d.device_key = s.device_key
            ORDER BY s.start_ms DESC
            LIMIT ?
        """.trimIndent()

        readableDatabase.rawQuery(sql, arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) {
                val startMs = c.getLong(6)
                val endMs = if (c.isNull(7)) null else c.getLong(7)
                val storedDuration = c.getLong(8)
                val startElapsed = c.getLong(21)
                val cpMs = c.getLong(22)
                val cpElapsed = c.getLong(23)
                val isPlaying = c.getInt(25) == 1
                val durationMs = if (endMs == null) {
                    computeActiveSegmentDurationMs(
                        storedDurationMs = storedDuration,
                        lastCheckpointMs = cpMs,
                        lastCheckpointElapsedMs = cpElapsed,
                        isPlaybackActive = isPlaying,
                        nowMs = nowMs,
                        currentElapsedMs = currentElapsedMs
                    )
                } else {
                    storedDuration.coerceAtLeast(0L)
                }
                list.add(
                    SessionLog(
                        id = c.getLong(0),
                        deviceKey = c.getString(1),
                        deviceName = c.getString(2),
                        deviceMac = c.getString(3),
                        connectionType = c.getString(4),
                        isKnown = c.getInt(5) == 1,
                        startMs = startMs,
                        endMs = endMs,
                        durationMs = durationMs,
                        disconnectCount = c.getInt(9),
                        avgVolumePct = c.getInt(10),
                        maxVolumePct = c.getInt(11),
                        batteryPct = if (c.isNull(12)) null else c.getInt(12).takeIf { it in 0..100 },
                        hasMic = c.getInt(13) == 1,
                        minRssiDbm = if (c.isNull(14)) null else c.getInt(14),
                        avgRssiDbm = if (c.isNull(15)) null else c.getInt(15),
                        maxRssiDbm = if (c.isNull(16)) null else c.getInt(16),
                        lastRssiDbm = if (c.isNull(17)) null else c.getInt(17),
                        weakSignalEvents = c.getInt(18),
                        proximityTrend = c.getString(19) ?: SignalAnalyzer.TREND_UNAVAILABLE,
                        disconnectReasonProxy = c.getString(20) ?: SignalAnalyzer.REASON_UNKNOWN,
                        startElapsedMs = startElapsed,
                        lastCheckpointMs = cpMs,
                        lastCheckpointElapsedMs = cpElapsed,
                        gameModeActive = c.getInt(24) == 1
                    )
                )
            }
        }
        return list
    }

    private fun dayKeyFor(timestampMs: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
    }

    companion object {
        const val DB_NAME = "joybeat_audio_logs.db"
        const val DB_VERSION = 8
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val RETENTION_WINDOW_MS = 48L * 60L * 60L * 1000L
        const val MICRO_DISCONNECT_MERGE_MS = 25_000L
        const val FLAP_DISCARD_MS = 2_000L
        const val MAX_STALE_GAP_MS = 3L * 60L * 1000L
        const val ROUTE_WIRED = "WIRED"

        const val TABLE_DEVICES = "devices"
        const val TABLE_SESSIONS = "audio_sessions"
        const val TABLE_CONNECTIONS = "device_connections"

        const val KEY_ZEB_THUNDER = "zeb_thunder"
        const val KEY_NORD_BUDS = "nord_buds_3r"
        const val KEY_MAKPOWER = "makpower"
        const val KEY_UNKNOWN = "unknown"

        const val DISPLAY_NAME_ZEB_THUNDER = "Zebronics Zeb-Thunder"
        const val DISPLAY_NAME_ONEPLUS_BUDS = "OnePlus Buds Pro 3"
        const val DISPLAY_NAME_MAKPOWER = "Makpower"

        const val CONN_BLUETOOTH = "BLUETOOTH"
        const val CONN_WIRED = "WIRED"

        fun drawableForKey(deviceKey: String): Int {
            return when (deviceKey) {
                KEY_ZEB_THUNDER -> R.drawable.ic_device_zeb_thunder
                KEY_NORD_BUDS -> R.drawable.ic_device_nord_buds
                KEY_MAKPOWER -> R.drawable.ic_device_makpower_premium
                else -> R.drawable.ic_device_unknown_animated
            }
        }

        fun subtitleForKey(deviceKey: String): String {
            return when (deviceKey) {
                KEY_ZEB_THUNDER -> "Over-ear Bluetooth headphones"
                KEY_NORD_BUDS -> "Wireless TWS earbuds"
                KEY_MAKPOWER -> "Wired 3.5mm earphone"
                else -> "Unrecognized audio accessory"
            }
        }

        fun formatBatteryLabel(batteryPct: Int?, isWired: Boolean = false): String {
            return when {
                isWired -> "Wired"
                batteryPct != null && batteryPct in 0..100 -> "Battery $batteryPct%"
                else -> "Battery --%"
            }
        }

        fun formatDuration(durationMs: Long): String {
            val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            return when {
                h > 0L -> String.format(Locale.US, "%dh %02dm", h, m)
                m > 0L -> String.format(Locale.US, "%dm %02ds", m, s)
                else -> "$s sec"
            }
        }

        /**
         * Formats planner slot durations cleanly as `Xh Ym` (e.g. 137 -> "2h 17m", 480 -> "8h 00m")
         * and `< 60m` as `Xm` (e.g. 45 -> "45m").
         */
        fun formatPlannerDuration(minutes: Int): String {
            val safe = minutes.coerceAtLeast(0)
            if (safe < 60) return "${safe}m"
            val h = safe / 60
            val m = safe % 60
            return String.format(Locale.US, "%dh %02dm", h, m)
        }

        /**
         * Chronological section header label for Logs: "Today", "Yesterday", or "MMM d".
         */
        fun dateGroupHeader(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
            val yCal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, -1)
            }
            val yesterdayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(yCal.time)
            val itemKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
            return when (itemKey) {
                todayKey -> "Today"
                yesterdayKey -> "Yesterday"
                else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
            }
        }

        fun formatTimestamp(ms: Long): String {
            return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(ms))
        }
    }
}
