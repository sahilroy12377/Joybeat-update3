package com.joybeat.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioForegroundService : Service() {

    private lateinit var db: AudioLogDb
    private lateinit var prefs: JoybeatPreferences
    private lateinit var overlayController: OverlayController
    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager
    private var mediaRouter: MediaRouter? = null

    private val handler = Handler(Looper.getMainLooper())
    private var activeSessionId: Long = -1L
    private var activeDeviceKey: String? = null
    private var activeOutputId: String? = null
    private var activeDeviceName: String = ""
    private var activeDeviceMac: String = ""
    private var activeConnectionType: String = AudioLogDb.CONN_BLUETOOTH
    private var activeIsUnknown: Boolean = false
    private var activeMacMasked: Boolean = false
    private var activeBatteryPct: Int? = null
    private var activeSessionStartMs: Long = 0L
    private var activeStartElapsedMs: Long = 0L
    private var activeGameMode: Boolean = false
    private var activeRssiDbm: Int? = null
    private var activeTrend: String = SignalAnalyzer.NOT_CONNECTED_LABEL
    private var activePlaybackVerified: Boolean = false
    private var lastRssiSampleElapsedMs: Long = 0L
    private val stateLock = Any()
    private val rssiWindow = ArrayDeque<Int>()
    private val connectedDevicesMap = LinkedHashMap<String, ConnectedEntry>()

    private var wiredReceiverRegistered = false
    private var noisyReceiverRegistered = false
    private var volumeObserverRegistered = false
    private var btAdapterReceiverRegistered = false
    private var a2dpReceiverRegistered = false
    private var audioDeviceCallbackRegistered = false
    private var mediaRouterCallbackRegistered = false
    private var lastObservedVolumePct: Int = -1
    private var syncInFlight: Boolean = false
    private var pendingActiveCandidate: ConnectedEntry? = null

    private data class ConnectedEntry(
        val internalId: String,
        val device: DeviceConfig,
        val isUnknown: Boolean,
        val macMasked: Boolean,
        val batteryPct: Int?,
        val rssiDbm: Int?,
        val hasMic: Boolean,
        val connectedAtMs: Long,
        val fromWired: Boolean,
        val isActive: Boolean = false
    )

    private val debouncedSyncRunnable = Runnable {
        syncCurrentlyConnectedAudio(verifyExistingSession = activeDeviceKey != null)
    }

    private val pendingActiveSwitchRunnable = Runnable {
        val candidate = pendingActiveCandidate ?: return@Runnable
        pendingActiveCandidate = null
        if (!connectedDevicesMap.containsKey(candidate.internalId)) return@Runnable
        if (activeOutputId == candidate.internalId && activeSessionId > 0L) return@Runnable
        if (candidate.fromWired) {
            handleWiredConnected(hasMic = candidate.hasMic, suppressPopup = false)
        } else {
            handleBluetoothConnected(
                deviceName = candidate.device.displayName,
                deviceMac = candidate.device.macAddress,
                batteryPct = candidate.batteryPct,
                rssiDbm = candidate.rssiDbm,
                macMasked = candidate.macMasked,
                suppressPopup = false,
                forceActiveOutput = true
            )
        }
    }

    private val rssiPollRunnable = object : Runnable {
        override fun run() {
            val key = activeDeviceKey
            if (key != null && activeConnectionType == AudioLogDb.CONN_BLUETOOTH) {
                pollConnectedBluetoothRssi(key)
                handler.postDelayed(this, RSSI_POLL_INTERVAL_MS)
            }
        }
    }

    private val playbackPollRunnable = object : Runnable {
        override fun run() {
            val key = activeDeviceKey ?: return
            val verifiedNow = isPlaybackOutputVerified()
            if (verifiedNow != activePlaybackVerified) {
                activePlaybackVerified = verifiedNow
                persistActiveCheckpoint(key, isPlaybackActive = verifiedNow)
                broadcastDataUpdated()
            } else if (verifiedNow) {
                persistActiveCheckpoint(key, isPlaybackActive = true)
            }
            handler.postDelayed(this, PLAYBACK_POLL_INTERVAL_MS)
        }
    }

    private val checkpointRunnable = object : Runnable {
        override fun run() {
            val key = activeDeviceKey
            val nowMs = System.currentTimeMillis()
            val elapsedMs = SystemClock.elapsedRealtime()
            if (key != null) {
                val verifiedNow = isPlaybackOutputVerified()
                activePlaybackVerified = verifiedNow
                persistActiveCheckpoint(key, isPlaybackActive = verifiedNow)
            }
            if (connectedDevicesMap.isNotEmpty()) {
                db.checkpointAllOpenConnections(connectedDevicesMap.keys, nowMs, elapsedMs)
            }
            if (key != null || connectedDevicesMap.isNotEmpty()) {
                broadcastDataUpdated()
                handler.postDelayed(this, CHECKPOINT_INTERVAL_MS)
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
            val eventNowMs = System.currentTimeMillis()
            val eventElapsedMs = SystemClock.elapsedRealtime()
            val key = activeDeviceKey ?: return
            Log.d(TAG_ROUTER, "ACTION_AUDIO_BECOMING_NOISY -> finalizing active output segment cleanly")
            activePlaybackVerified = false
            stopRssiPolling()
            stopPlaybackPolling()
            db.endRealSession(
                deviceKey = key,
                deviceMac = activeDeviceMac,
                finalRssiDbm = activeRssiDbm,
                manualTrigger = true,
                nowMs = eventNowMs,
                currentElapsedMs = eventElapsedMs,
                reasonOverride = SignalAnalyzer.REASON_AUDIO_NOISY
            )
            clearActiveState()
            prefs.clearActiveSessionSnapshot()
            updateForegroundNotification(currentStatusText())
            broadcastDataUpdated()
        }
    }

    private val wiredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_HEADSET_PLUG) return
            val state = intent.getIntExtra("state", -1)
            val hasMic = intent.getIntExtra("microphone", 0) == 1
            when (state) {
                1 -> handleWiredConnected(hasMic)
                0 -> handleWiredDisconnected()
            }
        }
    }

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                val eventNowMs = System.currentTimeMillis()
                val eventElapsedMs = SystemClock.elapsedRealtime()
                val hadActiveBt = activeDeviceKey != null && activeConnectionType == AudioLogDb.CONN_BLUETOOTH
                val activeName = activeDeviceName
                val activeMac = activeDeviceMac
                val activeRssi = activeRssiDbm
                val activeMasked = activeMacMasked
                val btEntries = connectedDevicesMap.values.filter { !it.fromWired }.toList()
                for (entry in btEntries) {
                    db.endConnectionSession(entry.internalId, entry.device.deviceKey, eventNowMs, eventElapsedMs)
                }
                connectedDevicesMap.entries.removeAll { !it.value.fromWired }
                if (hadActiveBt) {
                    handleBluetoothDisconnected(
                        deviceName = activeName,
                        deviceMac = activeMac,
                        rssiDbm = activeRssi,
                        macMasked = activeMasked,
                        eventNowMs = eventNowMs,
                        eventElapsedMs = eventElapsedMs,
                        reasonOverride = SignalAnalyzer.REASON_BT_OFF
                    )
                } else {
                    activeRssiDbm = null
                    activeTrend = SignalAnalyzer.NOT_CONNECTED_LABEL
                    broadcastDataUpdated()
                }
            }
        }
    }

    private val a2dpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_A2DP_ACTIVE_DEVICE_CHANGED -> {
                    val device = readBluetoothDeviceExtra(intent)
                    if (device != null && hasBluetoothConnectPermission()) {
                        val safeName = readBluetoothDisplayName(device)
                        val safeMac = runCatching { device.address.orEmpty() }.getOrDefault("")
                        val battery = readBluetoothBatteryLevel(device)
                        val rssi = SignalAnalyzer.tryReadDeviceRssi(device)
                        val macMasked = AudioTelemetryEngine.isMaskedMacAddress(safeMac)
                        val match = db.matchBluetoothDevice(safeName, safeMac, autoBindMac = true)
                        val entry = upsertConnectedEntry(
                            device = match.device,
                            isUnknown = match.isUnknown,
                            macMasked = macMasked || match.macMaskedByAndroid,
                            batteryPct = battery ?: match.device.lastBatteryPct,
                            rssiDbm = rssi,
                            hasMic = false,
                            fromWired = false
                        )
                        // Debounce 1.5s to ignore Bluetooth handshake flaps during A -> B -> C switches.
                        scheduleDebouncedActiveSwitch(entry)
                    } else {
                        scheduleDebouncedSync()
                    }
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    val device = readBluetoothDeviceExtra(intent)
                    if (device != null && hasBluetoothConnectPermission()) {
                        val safeName = readBluetoothDisplayName(device)
                        val safeMac = runCatching { device.address.orEmpty() }.getOrDefault("")
                        val macMasked = AudioTelemetryEngine.isMaskedMacAddress(safeMac)
                        when (state) {
                            BluetoothProfile.STATE_CONNECTED -> {
                                val battery = readBluetoothBatteryLevel(device)
                                val rssi = SignalAnalyzer.tryReadDeviceRssi(device)
                                val match = db.matchBluetoothDevice(safeName, safeMac, autoBindMac = true)
                                upsertConnectedEntry(
                                    device = match.device,
                                    isUnknown = match.isUnknown,
                                    macMasked = macMasked || match.macMaskedByAndroid,
                                    batteryPct = battery ?: match.device.lastBatteryPct,
                                    rssiDbm = rssi,
                                    hasMic = false,
                                    fromWired = false
                                )
                                scheduleDebouncedSync()
                            }

                            BluetoothProfile.STATE_DISCONNECTED -> {
                                handleBluetoothDisconnected(
                                    deviceName = safeName,
                                    deviceMac = safeMac,
                                    rssiDbm = SignalAnalyzer.tryReadDeviceRssi(device),
                                    macMasked = macMasked
                                )
                            }
                        }
                    } else {
                        scheduleDebouncedSync()
                    }
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val wiredAdded = addedDevices.firstOrNull { isWiredAudioOutput(it) }
            if (wiredAdded != null) {
                val hasMic = wiredAdded.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    wiredAdded.type == AudioDeviceInfo.TYPE_USB_HEADSET
                Log.d(TAG_ROUTER, "Wired output added (type=${wiredAdded.type}, hasMic=$hasMic) -> prioritizing WIRED immediately")
                handleWiredConnected(hasMic = hasMic)
                return
            }
            if (addedDevices.any { isRelevantAudioOutput(it) }) {
                Log.d(TAG_ROUTER, "BT/audio output added -> scheduling debounced OS route sync")
                scheduleDebouncedSync()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val wiredRemoved = removedDevices.any { isWiredAudioOutput(it) }
            if (wiredRemoved && !hasWiredOutputDevice()) {
                Log.d(TAG_ROUTER, "Wired output removed -> falling back to active BT route")
                handleWiredDisconnected()
                return
            }
            if (removedDevices.any { isRelevantAudioOutput(it) }) {
                Log.d(TAG_ROUTER, "BT/audio output removed -> scheduling debounced OS route sync")
                scheduleDebouncedSync()
            }
        }
    }

    private val mediaRouterCallback = object : MediaRouter.SimpleCallback() {
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) {
            if ((type and MediaRouter.ROUTE_TYPE_LIVE_AUDIO) != 0) {
                scheduleDebouncedSync()
            }
        }

        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) {
            if ((info.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_AUDIO) != 0) {
                scheduleDebouncedSync()
            }
        }
    }

    private val volumeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            val key = activeDeviceKey ?: return
            val currentVol = AudioTelemetryEngine.getRealMusicVolumePct(this@AudioForegroundService)
            if (currentVol != lastObservedVolumePct) {
                lastObservedVolumePct = currentVol
                db.recordVolumeSnapshot(key, currentVol)
                broadcastDataUpdated()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        db = AudioLogDb(this)
        prefs = JoybeatPreferences(this)
        overlayController = OverlayController(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        createNotificationChannels()
        startForegroundSafely(buildForegroundNotification(getString(R.string.notif_idle)))

        val savedSnapshot = prefs.getActiveSessionSnapshot()
        // Do NOT wipe an active session snapshot before confirming whether the device is still connected.
        db.finalizeOrphanedSessions(excludeDeviceKey = savedSnapshot?.deviceKey)
        db.purgeExpiredSessions()

        if (savedSnapshot != null) {
            restoreSnapshotInMemory(savedSnapshot)
        }

        registerWiredReceiver()
        registerNoisyReceiver()
        registerBtStateReceiver()
        registerA2dpReceiver()
        registerAudioDeviceCallback()
        registerMediaRouterCallback()
        registerVolumeObserver()
        syncCurrentlyConnectedAudio(verifyExistingSession = savedSnapshot != null)
        isServiceRunning = true
        broadcastDataUpdated()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely(buildForegroundNotification(currentStatusText()))

        when (intent?.action) {
            ACTION_BT_CONNECTED -> {
                val name = intent.getStringExtra(EXTRA_DEVICE_NAME).orEmpty()
                val mac = intent.getStringExtra(EXTRA_DEVICE_MAC).orEmpty()
                val macMasked = intent.getBooleanExtra(EXTRA_MAC_MASKED, false)
                val battery = if (intent.hasExtra(EXTRA_BATTERY_PCT)) {
                    intent.getIntExtra(EXTRA_BATTERY_PCT, -1).takeIf { it in 0..100 }
                } else {
                    null
                }
                val rssi = if (intent.hasExtra(EXTRA_RSSI_DBM)) {
                    intent.getIntExtra(EXTRA_RSSI_DBM, Int.MIN_VALUE).takeIf { it in -120..10 }
                } else {
                    null
                }
                // Strict single-source-of-truth: NEVER mark Active purely from ACL_CONNECTED.
                // Record the device + start its Connected Timer immediately, then verify actual OS audio route after debounce.
                val match = db.matchBluetoothDevice(name, mac, autoBindMac = true)
                val effectiveMasked = macMasked || match.macMaskedByAndroid
                synchronized(stateLock) {
                    upsertConnectedEntry(
                        device = match.device,
                        isUnknown = match.isUnknown,
                        macMasked = effectiveMasked,
                        batteryPct = battery ?: match.device.lastBatteryPct,
                        rssiDbm = rssi,
                        hasMic = false,
                        fromWired = false
                    )
                }
                Log.d(TAG_ROUTER, "ACL connected: ${match.device.displayName} (id=${match.device.deviceKey}) -> Connected timer started; awaiting OS route sync")
                updateForegroundNotification(currentStatusText())
                broadcastDataUpdated()
                scheduleDebouncedSync()
            }

            ACTION_BT_DISCONNECTED -> {
                val name = intent.getStringExtra(EXTRA_DEVICE_NAME).orEmpty()
                val mac = intent.getStringExtra(EXTRA_DEVICE_MAC).orEmpty()
                val macMasked = intent.getBooleanExtra(EXTRA_MAC_MASKED, false)
                val rssi = if (intent.hasExtra(EXTRA_RSSI_DBM)) {
                    intent.getIntExtra(EXTRA_RSSI_DBM, Int.MIN_VALUE).takeIf { it in -120..10 }
                } else {
                    null
                }
                handleBluetoothDisconnected(name, mac, rssi, macMasked)
            }

            ACTION_BATTERY_UPDATED -> {
                val name = intent.getStringExtra(EXTRA_DEVICE_NAME).orEmpty()
                val mac = intent.getStringExtra(EXTRA_DEVICE_MAC).orEmpty()
                val battery = intent.getIntExtra(EXTRA_BATTERY_PCT, -1).takeIf { it in 0..100 }
                if (battery != null) {
                    val match = db.matchBluetoothDevice(name, mac, autoBindMac = true)
                    val entryId = internalIdFor(match.device.deviceKey, match.device.macAddress, name)
                    connectedDevicesMap[entryId]?.let { existing ->
                        connectedDevicesMap[entryId] = existing.copy(
                            batteryPct = battery,
                            device = existing.device.copy(lastBatteryPct = battery)
                        )
                    }
                    if (!match.isUnknown) {
                        db.updateBattery(match.device.deviceKey, battery)
                        if (activeDeviceKey == match.device.deviceKey) {
                            activeBatteryPct = battery
                            persistActiveCheckpoint(match.device.deviceKey)
                            updateForegroundNotification(currentStatusText())
                        }
                    }
                    broadcastDataUpdated()
                }
            }

            ACTION_GAME_MODE_CHANGED -> {
                val key = intent.getStringExtra(EXTRA_DEVICE_KEY).orEmpty()
                val enabled = intent.getBooleanExtra(EXTRA_GAME_MODE_ENABLED, false)
                if (key.isNotEmpty()) {
                    if (enabled) {
                        db.updateConnectionGameMode(key, true)
                    }
                    if (activeDeviceKey == key) {
                        activeGameMode = enabled
                        if (enabled) {
                            db.setActiveSessionGameMode(key, true)
                        }
                        persistActiveCheckpoint(key)
                    }
                    broadcastDataUpdated()
                }
            }

            ACTION_SYNC_STATE -> syncCurrentlyConnectedAudio(verifyExistingSession = activeDeviceKey != null)

            ACTION_STOP_MONITOR -> {
                val nowMs = System.currentTimeMillis()
                val elapsedMs = SystemClock.elapsedRealtime()
                activePlaybackVerified = false
                activeDeviceKey?.let { key ->
                    db.endRealSession(
                        deviceKey = key,
                        deviceMac = activeDeviceMac,
                        finalRssiDbm = activeRssiDbm,
                        manualTrigger = true,
                        nowMs = nowMs,
                        currentElapsedMs = elapsedMs,
                        reasonOverride = SignalAnalyzer.REASON_SERVICE_PAUSED
                    )
                }
                if (connectedDevicesMap.isNotEmpty()) {
                    db.checkpointAllOpenConnections(connectedDevicesMap.keys, nowMs, elapsedMs)
                }
                clearActiveState()
                prefs.clearActiveSessionSnapshot()
                stopCheckpointPolling()
                stopPlaybackPolling()
                stopRssiPolling()
                isServiceRunning = false
                broadcastDataUpdated()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        return START_STICKY
    }

    private fun restoreSnapshotInMemory(snapshot: ActiveSessionSnapshot) {
        val open = db.getOpenSession(snapshot.deviceKey)
        activeSessionId = open?.id ?: snapshot.sessionId
        activeDeviceKey = snapshot.deviceKey
        activeDeviceName = open?.deviceName?.ifBlank { snapshot.deviceName } ?: snapshot.deviceName
        activeDeviceMac = open?.deviceMac?.ifBlank { snapshot.deviceMac } ?: snapshot.deviceMac
        activeOutputId = internalIdFor(snapshot.deviceKey, activeDeviceMac, activeDeviceName)
        activeConnectionType = open?.connectionType ?: snapshot.connectionType
        activeIsUnknown = snapshot.isUnknown
        activeMacMasked = snapshot.macMasked
        activeBatteryPct = open?.batteryPct ?: snapshot.batteryPct
        activeSessionStartMs = open?.startMs ?: snapshot.startWallMs
        activeStartElapsedMs = open?.startElapsedMs?.takeIf { it > 0L } ?: snapshot.startElapsedMs
        activeGameMode = (open?.gameModeActive == true) ||
            snapshot.gameModeActive ||
            prefs.isGameModeEnabled(snapshot.deviceKey, activeDeviceMac)
        activeRssiDbm = open?.lastRssiDbm
        startCheckpointPolling()
        if (activeConnectionType == AudioLogDb.CONN_BLUETOOTH) {
            startRssiPolling()
        }
        updateForegroundNotification(currentStatusText())
    }

    private fun handleBluetoothConnected(
        deviceName: String,
        deviceMac: String,
        batteryPct: Int?,
        rssiDbm: Int?,
        macMasked: Boolean,
        suppressPopup: Boolean = false,
        forceActiveOutput: Boolean = true
    ) {
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        val match = db.matchBluetoothDevice(deviceName, deviceMac, autoBindMac = true)
        val device = match.device
        val effectiveBattery = batteryPct ?: device.lastBatteryPct
        val effectiveMasked = macMasked || match.macMaskedByAndroid

        // Always record this device in our multi-device connection map keyed by stable internal ID.
        upsertConnectedEntry(
            device = device,
            isUnknown = match.isUnknown,
            macMasked = effectiveMasked,
            batteryPct = effectiveBattery,
            rssiDbm = rssiDbm,
            hasMic = false,
            fromWired = false
        )

        // If another device is actively outputting audio and this is a passive background reconnect,
        // keep the current active output timer uninterrupted and avoid spamming a duplicate pop-up.
        val anotherDeviceActive = activeDeviceKey != null && !isSameActiveDevice(device.deviceKey, device.macAddress)
        if (anotherDeviceActive && !forceActiveOutput) {
            updateForegroundNotification(currentStatusText())
            broadcastDataUpdated()
            return
        }

        val switchingFromOther = anotherDeviceActive && forceActiveOutput
        val volumePct = AudioTelemetryEngine.getRealMusicVolumePct(this)
        val gameModeEnabled = prefs.isGameModeEnabled(device.deviceKey, device.macAddress)

        val verifiedPlaying = isPlaybackOutputVerified()
        activePlaybackVerified = verifiedPlaying

        // Atomically closes/checkpoints Device A (if switching) and starts/resumes/merges Device B.
        val (sessionId, resumedOrMerged) = db.startRealSession(
            deviceKey = device.deviceKey,
            deviceName = device.displayName,
            deviceMac = device.macAddress,
            connectionType = AudioLogDb.CONN_BLUETOOTH,
            isKnown = !match.isUnknown,
            initialVolumePct = volumePct,
            batteryPct = effectiveBattery,
            hasMic = false,
            initialRssiDbm = rssiDbm,
            gameModeActive = gameModeEnabled,
            isPlaybackActive = verifiedPlaying,
            nowMs = nowMs,
            startElapsedMs = elapsedMs
        )

        val openSession = if (resumedOrMerged) db.getOpenSession(device.deviceKey) else null
        val resolvedId = internalIdFor(device.deviceKey, device.macAddress, device.displayName)
        synchronized(stateLock) {
            // Clear active flag on ALL connected entries first so only ONE device is ever Active.
            setSingleActiveFlagLocked(resolvedId)
            activeSessionId = sessionId
            activeDeviceKey = device.deviceKey
            activeDeviceName = device.displayName
            activeDeviceMac = device.macAddress
            activeOutputId = resolvedId
        }
        Log.d(TAG_ROUTER, "Active output -> ${device.displayName} (id=$resolvedId, switching=$switchingFromOther, playing=$verifiedPlaying, resumedOrMerged=$resumedOrMerged)")
        activeConnectionType = AudioLogDb.CONN_BLUETOOTH
        activeIsUnknown = match.isUnknown
        activeMacMasked = effectiveMasked
        activeBatteryPct = batteryPct ?: openSession?.batteryPct ?: device.lastBatteryPct
        activeSessionStartMs = openSession?.startMs ?: nowMs
        activeStartElapsedMs = openSession?.startElapsedMs?.takeIf { it > 0L } ?: elapsedMs
        activeGameMode = gameModeEnabled || (openSession?.gameModeActive == true)
        activeRssiDbm = rssiDbm
        lastRssiSampleElapsedMs = if (rssiDbm != null) elapsedMs else 0L
        rssiWindow.clear()
        if (rssiDbm != null) {
            rssiWindow.addLast(rssiDbm)
            activeTrend = SignalAnalyzer.TREND_STEADY
        } else {
            activeTrend = SignalAnalyzer.RSSI_UNAVAILABLE_OEM
        }
        lastObservedVolumePct = volumePct

        prefs.saveActiveSessionSnapshot(
            ActiveSessionSnapshot(
                sessionId = activeSessionId,
                deviceKey = device.deviceKey,
                deviceName = device.displayName,
                deviceMac = device.macAddress,
                connectionType = AudioLogDb.CONN_BLUETOOTH,
                isUnknown = match.isUnknown,
                macMasked = activeMacMasked,
                startWallMs = activeSessionStartMs,
                startElapsedMs = activeStartElapsedMs,
                lastCheckpointWallMs = nowMs,
                lastCheckpointElapsedMs = elapsedMs,
                batteryPct = activeBatteryPct,
                gameModeActive = activeGameMode
            )
        )

        startRssiPolling()
        startPlaybackPolling()
        startCheckpointPolling()
        updateForegroundNotification(currentStatusText())

        if (!suppressPopup && (!resumedOrMerged || switchingFromOther)) {
            val event = OverlayEvent(
                device = device,
                isConnected = true,
                isUnknown = match.isUnknown,
                batteryPct = activeBatteryPct,
                volumePct = volumePct,
                sessionDurationMs = 0L,
                rssiDbm = rssiDbm,
                proximityTrend = activeTrend,
                disconnectReason = null,
                macMaskedByAndroid = activeMacMasked
            )
            presentConnectionEvent(event)
        }
        broadcastDataUpdated()
    }

    private fun handleBluetoothDisconnected(
        deviceName: String,
        deviceMac: String,
        rssiDbm: Int?,
        macMasked: Boolean,
        eventNowMs: Long = System.currentTimeMillis(),
        eventElapsedMs: Long = SystemClock.elapsedRealtime(),
        reasonOverride: String? = null
    ) {
        val nowMs = eventNowMs
        val elapsedMs = eventElapsedMs
        val match = db.matchBluetoothDevice(deviceName, deviceMac, autoBindMac = false)
        val device = match.device
        val entryId = internalIdFor(device.deviceKey, device.macAddress, deviceName)
        db.endConnectionSession(entryId, device.deviceKey, nowMs, elapsedMs)
        connectedDevicesMap.remove(entryId)
        if (device.deviceKey != AudioLogDb.KEY_UNKNOWN) {
            val matchingIds = connectedDevicesMap.values
                .filter { it.device.deviceKey == device.deviceKey && !it.fromWired }
                .map { it.internalId }
            matchingIds.forEach { db.endConnectionSession(it, device.deviceKey, nowMs, elapsedMs) }
            connectedDevicesMap.entries.removeAll { it.value.device.deviceKey == device.deviceKey && !it.value.fromWired }
        }

        val wasActive = isSameActiveDevice(device.deviceKey, device.macAddress)
        if (!wasActive) {
            if (match.isUnknown) {
                val closedUnknown = db.endRealSession(
                    deviceKey = device.deviceKey,
                    deviceMac = device.macAddress,
                    finalRssiDbm = rssiDbm,
                    manualTrigger = false,
                    nowMs = nowMs,
                    currentElapsedMs = elapsedMs,
                    reasonOverride = reasonOverride
                )
                val event = OverlayEvent(
                    device = device,
                    isConnected = false,
                    isUnknown = true,
                    batteryPct = closedUnknown?.batteryPct ?: device.lastBatteryPct,
                    volumePct = AudioTelemetryEngine.getRealMusicVolumePct(this),
                    sessionDurationMs = closedUnknown?.durationMs ?: 0L,
                    rssiDbm = rssiDbm,
                    proximityTrend = closedUnknown?.proximityTrend ?: SignalAnalyzer.NOT_CONNECTED_LABEL,
                    disconnectReason = closedUnknown?.disconnectReasonProxy
                        ?: reasonOverride
                        ?: SignalAnalyzer.classifyDisconnectReason(rssiDbm, 0, manualTrigger = false),
                    macMaskedByAndroid = macMasked || match.macMaskedByAndroid
                )
                presentConnectionEvent(event)
            }
            // Keep the active output session running undisturbed.
            updateForegroundNotification(currentStatusText())
            broadcastDataUpdated()
            return
        }

        stopRssiPolling()
        stopPlaybackPolling()
        stopCheckpointPolling()

        val finalRssi = rssiDbm ?: activeRssiDbm
        val closed = db.endRealSession(
            deviceKey = device.deviceKey,
            deviceMac = device.macAddress,
            finalRssiDbm = finalRssi,
            manualTrigger = false,
            nowMs = nowMs,
            currentElapsedMs = elapsedMs,
            reasonOverride = reasonOverride
        )
        val sessionMs = closed?.durationMs ?: 0L
        val reason = closed?.disconnectReasonProxy
            ?: reasonOverride
            ?: SignalAnalyzer.classifyDisconnectReason(finalRssi, 0, manualTrigger = false)

        clearActiveState()
        prefs.clearActiveSessionSnapshot()

        // If another connected audio device remains (multi-device scenario), promote it cleanly to Active Output.
        val fallbackEntry = connectedDevicesMap.values.firstOrNull { it.fromWired }
            ?: connectedDevicesMap.values.firstOrNull()
        if (fallbackEntry != null) {
            if (fallbackEntry.fromWired) {
                handleWiredConnected(hasMic = fallbackEntry.hasMic, suppressPopup = true)
            } else {
                handleBluetoothConnected(
                    deviceName = fallbackEntry.device.displayName,
                    deviceMac = fallbackEntry.device.macAddress,
                    batteryPct = fallbackEntry.batteryPct,
                    rssiDbm = fallbackEntry.rssiDbm,
                    macMasked = fallbackEntry.macMasked,
                    suppressPopup = true,
                    forceActiveOutput = true
                )
            }
            return
        }

        updateForegroundNotification(getString(R.string.notif_idle))

        val event = OverlayEvent(
            device = device,
            isConnected = false,
            isUnknown = match.isUnknown,
            batteryPct = closed?.batteryPct ?: device.lastBatteryPct,
            volumePct = AudioTelemetryEngine.getRealMusicVolumePct(this),
            sessionDurationMs = sessionMs,
            rssiDbm = finalRssi,
            proximityTrend = closed?.proximityTrend ?: SignalAnalyzer.TREND_UNAVAILABLE,
            disconnectReason = reason,
            macMaskedByAndroid = macMasked || match.macMaskedByAndroid
        )
        presentConnectionEvent(event)
        broadcastDataUpdated()
    }

    private fun handleWiredConnected(hasMic: Boolean, suppressPopup: Boolean = false) {
        val device = db.getDeviceByKey(AudioLogDb.KEY_MAKPOWER) ?: return
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        val volumePct = AudioTelemetryEngine.getRealMusicVolumePct(this)
        val gameModeEnabled = prefs.isGameModeEnabled(device.deviceKey, "")
        val switchingFromOther = activeDeviceKey != null && activeDeviceKey != device.deviceKey

        upsertConnectedEntry(
            device = device,
            isUnknown = false,
            macMasked = false,
            batteryPct = null,
            rssiDbm = null,
            hasMic = hasMic,
            fromWired = true
        )
        stopRssiPolling()

        val verifiedPlaying = isPlaybackOutputVerified()
        activePlaybackVerified = verifiedPlaying

        val (sessionId, resumedOrMerged) = db.startRealSession(
            deviceKey = device.deviceKey,
            deviceName = device.displayName,
            deviceMac = "",
            connectionType = AudioLogDb.CONN_WIRED,
            isKnown = true,
            initialVolumePct = volumePct,
            batteryPct = null,
            hasMic = hasMic,
            initialRssiDbm = null,
            gameModeActive = gameModeEnabled,
            isPlaybackActive = verifiedPlaying,
            nowMs = nowMs,
            startElapsedMs = elapsedMs
        )

        val openSession = if (resumedOrMerged) db.getOpenSession(device.deviceKey) else null
        synchronized(stateLock) {
            setSingleActiveFlagLocked(device.deviceKey)
            activeSessionId = sessionId
            activeDeviceKey = device.deviceKey
            activeDeviceName = device.displayName
            activeDeviceMac = ""
            activeOutputId = device.deviceKey
        }
        Log.d(TAG_ROUTER, "Active output -> ${AudioLogDb.ROUTE_WIRED} (id=${device.deviceKey}, switching=$switchingFromOther, resumedOrMerged=$resumedOrMerged)")
        activeConnectionType = AudioLogDb.CONN_WIRED
        activeIsUnknown = false
        activeMacMasked = false
        activeBatteryPct = null
        activeSessionStartMs = openSession?.startMs ?: nowMs
        activeStartElapsedMs = openSession?.startElapsedMs?.takeIf { it > 0L } ?: elapsedMs
        activeGameMode = gameModeEnabled || (openSession?.gameModeActive == true)
        activeRssiDbm = null
        activeTrend = SignalAnalyzer.WIRED_LABEL
        lastObservedVolumePct = volumePct

        prefs.saveActiveSessionSnapshot(
            ActiveSessionSnapshot(
                sessionId = activeSessionId,
                deviceKey = device.deviceKey,
                deviceName = device.displayName,
                deviceMac = "",
                connectionType = AudioLogDb.CONN_WIRED,
                isUnknown = false,
                macMasked = false,
                startWallMs = activeSessionStartMs,
                startElapsedMs = activeStartElapsedMs,
                lastCheckpointWallMs = nowMs,
                lastCheckpointElapsedMs = elapsedMs,
                batteryPct = null,
                gameModeActive = activeGameMode
            )
        )

        startPlaybackPolling()
        startCheckpointPolling()
        updateForegroundNotification(currentStatusText())

        if (!suppressPopup && (!resumedOrMerged || switchingFromOther)) {
            val event = OverlayEvent(
                device = device,
                isConnected = true,
                isUnknown = false,
                batteryPct = null,
                volumePct = volumePct,
                sessionDurationMs = 0L,
                rssiDbm = null,
                proximityTrend = SignalAnalyzer.WIRED_LABEL,
                disconnectReason = null
            )
            presentConnectionEvent(event)
        }
        broadcastDataUpdated()
    }

    private fun handleWiredDisconnected() {
        val device = db.getDeviceByKey(AudioLogDb.KEY_MAKPOWER) ?: return
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        db.endConnectionSession(device.deviceKey, device.deviceKey, nowMs, elapsedMs)
        connectedDevicesMap.remove(device.deviceKey)

        val wasActive = activeDeviceKey == device.deviceKey
        if (!wasActive) {
            updateForegroundNotification(currentStatusText())
            broadcastDataUpdated()
            return
        }

        stopPlaybackPolling()
        stopCheckpointPolling()

        val closed = db.endRealSession(
            deviceKey = device.deviceKey,
            deviceMac = "",
            finalRssiDbm = null,
            manualTrigger = true,
            nowMs = nowMs,
            currentElapsedMs = elapsedMs
        )
        val sessionMs = closed?.durationMs ?: computeActiveElapsedMs(nowMs, elapsedMs)

        clearActiveState()
        prefs.clearActiveSessionSnapshot()

        // If a Bluetooth device is still connected when wired headset is unplugged, resume it cleanly.
        val remainingBt = connectedDevicesMap.values.firstOrNull { !it.fromWired }
        if (remainingBt != null) {
            handleBluetoothConnected(
                deviceName = remainingBt.device.displayName,
                deviceMac = remainingBt.device.macAddress,
                batteryPct = remainingBt.batteryPct,
                rssiDbm = remainingBt.rssiDbm,
                macMasked = remainingBt.macMasked,
                suppressPopup = true,
                forceActiveOutput = true
            )
            return
        }

        updateForegroundNotification(getString(R.string.notif_idle))

        val event = OverlayEvent(
            device = device,
            isConnected = false,
            isUnknown = false,
            batteryPct = null,
            volumePct = AudioTelemetryEngine.getRealMusicVolumePct(this),
            sessionDurationMs = sessionMs,
            rssiDbm = null,
            proximityTrend = SignalAnalyzer.WIRED_LABEL,
            disconnectReason = SignalAnalyzer.REASON_MANUAL_DISCONNECT
        )
        presentConnectionEvent(event)
        broadcastDataUpdated()
    }

    private fun clearActiveState() {
        synchronized(stateLock) {
            clearAllActiveFlagsLocked()
            activeSessionId = -1L
            activeDeviceKey = null
            activeOutputId = null
            activeDeviceName = ""
        }
        activeDeviceMac = ""
        activeIsUnknown = false
        activeMacMasked = false
        activeBatteryPct = null
        activeSessionStartMs = 0L
        activeStartElapsedMs = 0L
        activeGameMode = false
        activeRssiDbm = null
        activePlaybackVerified = false
        lastRssiSampleElapsedMs = 0L
        activeTrend = SignalAnalyzer.NOT_CONNECTED_LABEL
        rssiWindow.clear()
    }

    private fun isPlaybackOutputVerified(): Boolean {
        return runCatching {
            audioManager.isMusicActive ||
                audioManager.mode == AudioManager.MODE_IN_COMMUNICATION ||
                audioManager.mode == AudioManager.MODE_IN_CALL
        }.getOrDefault(false)
    }

    private fun computeActiveElapsedMs(nowMs: Long, elapsedMs: Long): Long {
        if (!activePlaybackVerified) return 0L
        val fromElapsed = if (activeStartElapsedMs > 0L && elapsedMs >= activeStartElapsedMs) {
            (elapsedMs - activeStartElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val fromWall = if (activeSessionStartMs > 0L && nowMs > activeSessionStartMs) {
            (nowMs - activeSessionStartMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return maxOf(fromElapsed, fromWall)
    }

    private fun persistActiveCheckpoint(deviceKey: String, isPlaybackActive: Boolean? = null) {
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        val playingFlag = isPlaybackActive ?: activePlaybackVerified
        db.checkpointActiveSession(
            deviceKey = deviceKey,
            nowMs = nowMs,
            currentElapsedMs = elapsedMs,
            batteryPct = activeBatteryPct,
            gameModeActive = activeGameMode,
            isPlaybackActive = playingFlag
        )
        prefs.updateActiveSessionCheckpoint(
            checkpointWallMs = nowMs,
            checkpointElapsedMs = elapsedMs,
            batteryPct = activeBatteryPct,
            gameModeActive = activeGameMode
        )
    }

    private fun presentConnectionEvent(event: OverlayEvent) {
        _overlayEventFlow.value = event
        when {
            isAppInForeground -> overlayController.dismiss()
            Settings.canDrawOverlays(this) -> overlayController.show(event)
            else -> postFallbackEventNotification(event)
        }
    }

    private fun postFallbackEventNotification(event: OverlayEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            EVENT_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            event.isUnknown -> getString(R.string.unknown_device_message)
            event.isConnected -> "${event.device.displayName} connected"
            else -> "${event.device.displayName} disconnected"
        }
        val body = if (event.isConnected) {
            val batteryPart = AudioLogDb.formatBatteryLabel(
                batteryPct = event.batteryPct,
                isWired = event.device.connectionType == AudioLogDb.CONN_WIRED
            )
            "$batteryPart · Volume ${event.volumePct}%"
        } else {
            "Session ${AudioLogDb.formatDuration(event.sessionDurationMs)} · ${SignalAnalyzer.formatDropReasonLabel(event.disconnectReason)}"
        }

        val notification = NotificationCompat.Builder(this, EVENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_audio)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            notificationManager.notify(EVENT_NOTIFICATION_ID, notification)
        }
    }

    private fun startRssiPolling() {
        handler.removeCallbacks(rssiPollRunnable)
        handler.postDelayed(rssiPollRunnable, RSSI_POLL_INTERVAL_MS)
    }

    private fun stopRssiPolling() {
        handler.removeCallbacks(rssiPollRunnable)
    }

    private fun startPlaybackPolling() {
        handler.removeCallbacks(playbackPollRunnable)
        handler.postDelayed(playbackPollRunnable, PLAYBACK_POLL_INTERVAL_MS)
    }

    private fun stopPlaybackPolling() {
        handler.removeCallbacks(playbackPollRunnable)
    }

    private fun startCheckpointPolling() {
        handler.removeCallbacks(checkpointRunnable)
        handler.postDelayed(checkpointRunnable, CHECKPOINT_INTERVAL_MS)
    }

    private fun stopCheckpointPolling() {
        handler.removeCallbacks(checkpointRunnable)
    }

    private fun pollConnectedBluetoothRssi(deviceKey: String) {
        if (!hasBluetoothConnectPermission()) {
            activeRssiDbm = null
            activeTrend = SignalAnalyzer.RSSI_UNAVAILABLE_OEM
            broadcastDataUpdated()
            return
        }
        val adapter = AudioTelemetryEngine.getBluetoothAdapter(this)
        if (adapter == null || !adapter.isEnabled) {
            activeRssiDbm = null
            activeTrend = SignalAnalyzer.NOT_CONNECTED_LABEL
            broadcastDataUpdated()
            return
        }
        val btDevice = findActiveBluetoothDevice(adapter)
        val rssi = btDevice?.let { SignalAnalyzer.tryReadDeviceRssi(it) }
        val nowElapsed = SystemClock.elapsedRealtime()

        if (rssi == null) {
            // Invalidate stale RSSI values if OEM/Android stops exposing RSSI for > 30s.
            if (lastRssiSampleElapsedMs == 0L || (nowElapsed - lastRssiSampleElapsedMs) > RSSI_STALE_TIMEOUT_MS) {
                activeRssiDbm = null
                activeTrend = SignalAnalyzer.RSSI_UNAVAILABLE_OEM
                rssiWindow.clear()
                broadcastDataUpdated()
            }
            return
        }

        lastRssiSampleElapsedMs = nowElapsed
        rssiWindow.addLast(rssi)
        while (rssiWindow.size > RSSI_TREND_WINDOW_SIZE) {
            rssiWindow.removeFirst()
        }
        val trend = SignalAnalyzer.computeProximityTrend(rssiWindow.toList())
        activeRssiDbm = rssi
        activeTrend = trend
        db.recordRssiSample(deviceKey, rssi, trend)
        broadcastDataUpdated()
    }

    private fun findActiveBluetoothDevice(adapter: BluetoothAdapter): BluetoothDevice? {
        return runCatching {
            val bonded = adapter.bondedDevices ?: return null
            bonded.firstOrNull { d ->
                val rawMac = runCatching { d.address.orEmpty() }.getOrDefault("")
                if (activeDeviceMac.isNotEmpty() && !AudioTelemetryEngine.isMaskedMacAddress(rawMac)) {
                    rawMac.equals(activeDeviceMac, ignoreCase = true)
                } else {
                    val name = readBluetoothDisplayName(d)
                    name.isNotEmpty() && name.equals(activeDeviceName, ignoreCase = true)
                }
            }
        }.getOrNull()
    }

    private fun readBluetoothDisplayName(device: BluetoothDevice): String {
        return runCatching {
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.alias
            } else {
                null
            }
            alias?.takeIf { it.isNotBlank() } ?: device.name.orEmpty()
        }.getOrDefault("")
    }

    private fun readBluetoothBatteryLevel(device: BluetoothDevice): Int? {
        return runCatching {
            val m = device.javaClass.getMethod("getBatteryLevel")
            (m.invoke(device) as? Int)?.takeIf { it in 0..100 }
        }.getOrNull()
    }

    private fun readA2dpActiveDevice(proxy: BluetoothProfile): BluetoothDevice? {
        return runCatching {
            val m = proxy.javaClass.getMethod("getActiveDevice")
            m.invoke(proxy) as? BluetoothDevice
        }.getOrNull()
    }

    private fun readBluetoothDeviceExtra(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun isWiredAudioOutput(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        val t = info.type
        return t == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            t == AudioDeviceInfo.TYPE_USB_HEADSET ||
            t == AudioDeviceInfo.TYPE_USB_DEVICE
    }

    private fun isBluetoothAudioOutput(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        val t = info.type
        if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
            return true
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (t == AudioDeviceInfo.TYPE_BLE_HEADSET || t == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    private fun isRelevantAudioOutput(info: AudioDeviceInfo): Boolean {
        return isWiredAudioOutput(info) || isBluetoothAudioOutput(info)
    }

    private fun hasWiredOutputDevice(): Boolean {
        val fromOutputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isWiredAudioOutput(it) }
        }.getOrDefault(false)
        if (fromOutputs) return true
        return runCatching {
            @Suppress("DEPRECATION")
            audioManager.isWiredHeadsetOn
        }.getOrDefault(false)
    }

    private fun readCommunicationDeviceName(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return ""
        return runCatching {
            val comm = audioManager.communicationDevice ?: return ""
            if (!isRelevantAudioOutput(comm)) return ""
            comm.productName?.toString()?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun readOutputDeviceNames(): List<String> {
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { isBluetoothAudioOutput(it) }
                .mapNotNull { it.productName?.toString()?.trim()?.takeIf { n -> n.isNotEmpty() } }
                .distinct()
        }.getOrDefault(emptyList())
    }

    private fun clearAllActiveFlagsLocked() {
        val snapshotEntries = connectedDevicesMap.entries.toList()
        for ((k, v) in snapshotEntries) {
            if (v.isActive) {
                connectedDevicesMap[k] = v.copy(
                    isActive = false,
                    device = v.device.copy(isActiveOutput = false)
                )
            }
        }
    }

    private fun setSingleActiveFlagLocked(targetId: String?) {
        clearAllActiveFlagsLocked()
        if (targetId != null) {
            connectedDevicesMap[targetId]?.let { target ->
                connectedDevicesMap[targetId] = target.copy(
                    isActive = true,
                    device = target.device.copy(isActiveOutput = true)
                )
            }
        }
    }

    private fun internalIdFor(deviceKey: String, macAddress: String, fallbackName: String): String {
        if (deviceKey != AudioLogDb.KEY_UNKNOWN) return deviceKey
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(macAddress)) {
            ""
        } else {
            macAddress.trim().uppercase(Locale.US)
        }
        return if (safeMac.isNotEmpty()) {
            "unknown:$safeMac"
        } else {
            "unknown:${fallbackName.trim().lowercase(Locale.US).ifEmpty { "bt" }}"
        }
    }

    private fun isSameActiveDevice(deviceKey: String, macAddress: String): Boolean {
        val currentKey = activeDeviceKey ?: return false
        if (currentKey != deviceKey) return false
        if (deviceKey != AudioLogDb.KEY_UNKNOWN) return true
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(macAddress)) "" else macAddress.uppercase(Locale.US)
        return safeMac.isEmpty() || activeDeviceMac.isEmpty() || activeDeviceMac.equals(safeMac, ignoreCase = true)
    }

    private fun upsertConnectedEntry(
        device: DeviceConfig,
        isUnknown: Boolean,
        macMasked: Boolean,
        batteryPct: Int?,
        rssiDbm: Int?,
        hasMic: Boolean,
        fromWired: Boolean
    ): ConnectedEntry {
        val id = internalIdFor(device.deviceKey, device.macAddress, device.displayName)
        val existing = connectedDevicesMap[id]
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        val entry = ConnectedEntry(
            internalId = id,
            device = device.copy(
                lastBatteryPct = batteryPct ?: existing?.batteryPct ?: device.lastBatteryPct,
                instanceId = id
            ),
            isUnknown = isUnknown,
            macMasked = macMasked,
            batteryPct = batteryPct ?: existing?.batteryPct,
            rssiDbm = rssiDbm ?: existing?.rssiDbm,
            hasMic = hasMic || (existing?.hasMic == true),
            connectedAtMs = existing?.connectedAtMs ?: nowMs,
            fromWired = fromWired
        )
        connectedDevicesMap[id] = entry
        // Dual-Timer: guarantee EVERY connected device has an active continuous Connected Timer row.
        val gameModeEnabled = prefs.isGameModeEnabled(device.deviceKey, device.macAddress)
        db.startOrResumeConnection(
            instanceId = id,
            deviceKey = device.deviceKey,
            deviceName = device.displayName,
            deviceMac = device.macAddress,
            connectionType = if (fromWired) AudioLogDb.CONN_WIRED else AudioLogDb.CONN_BLUETOOTH,
            isKnown = !isUnknown,
            gameModeActive = gameModeEnabled,
            nowMs = nowMs,
            startElapsedMs = elapsedMs
        )
        startCheckpointPolling()
        return entry
    }

    private fun scheduleDebouncedSync() {
        handler.removeCallbacks(debouncedSyncRunnable)
        handler.postDelayed(debouncedSyncRunnable, OUTPUT_SWITCH_DEBOUNCE_MS)
    }

    private fun scheduleDebouncedActiveSwitch(candidate: ConnectedEntry) {
        pendingActiveCandidate = candidate
        handler.removeCallbacks(pendingActiveSwitchRunnable)
        handler.postDelayed(pendingActiveSwitchRunnable, OUTPUT_SWITCH_DEBOUNCE_MS)
        broadcastDataUpdated()
    }

    private fun readActiveMediaRouteName(): String {
        return runCatching {
            val router = mediaRouter ?: (getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter)?.also {
                mediaRouter = it
            }
            val route = router?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO) ?: return ""
            route.name?.toString()?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun findMediaRouterMatch(entries: Collection<ConnectedEntry>, routeName: String): ConnectedEntry? {
        if (routeName.isBlank()) return null
        val normRoute = routeName.lowercase(Locale.US)
        return entries.firstOrNull { entry ->
            val normName = entry.device.displayName.lowercase(Locale.US)
            normName.isNotEmpty() && (normRoute.contains(normName) || normName.contains(normRoute))
        }
    }

    /**
     * Queries wired headset status plus BOTH Bluetooth A2DP and HEADSET (HFP) profiles
     * so multiple simultaneously connected audio devices are detected without duplicates.
     */
    private fun syncCurrentlyConnectedAudio(verifyExistingSession: Boolean = false) {
        val wiredOn = hasWiredOutputDevice()

        if (wiredOn) {
            db.getDeviceByKey(AudioLogDb.KEY_MAKPOWER)?.let { wiredDev ->
                upsertConnectedEntry(
                    device = wiredDev,
                    isUnknown = false,
                    macMasked = false,
                    batteryPct = null,
                    rssiDbm = null,
                    hasMic = false,
                    fromWired = true
                )
            }
        } else {
            connectedDevicesMap.remove(AudioLogDb.KEY_MAKPOWER)
        }

        if (!hasBluetoothConnectPermission()) {
            if (wiredOn) {
                if (activeDeviceKey != AudioLogDb.KEY_MAKPOWER) {
                    handleWiredConnected(hasMic = false, suppressPopup = verifyExistingSession)
                } else {
                    persistActiveCheckpoint(AudioLogDb.KEY_MAKPOWER)
                    broadcastDataUpdated()
                }
            } else if (verifyExistingSession && activeDeviceKey == AudioLogDb.KEY_MAKPOWER) {
                finalizeMissingRestoredSession()
            } else {
                broadcastDataUpdated()
            }
            return
        }

        val adapter = AudioTelemetryEngine.getBluetoothAdapter(this)
        if (adapter == null || !adapter.isEnabled) {
            connectedDevicesMap.entries.removeAll { !it.value.fromWired }
            if (wiredOn) {
                if (activeDeviceKey != AudioLogDb.KEY_MAKPOWER) {
                    handleWiredConnected(hasMic = false, suppressPopup = verifyExistingSession)
                } else {
                    persistActiveCheckpoint(AudioLogDb.KEY_MAKPOWER)
                    broadcastDataUpdated()
                }
            } else if (verifyExistingSession && activeDeviceKey != null) {
                finalizeMissingRestoredSession()
            } else {
                broadcastDataUpdated()
            }
            return
        }

        if (syncInFlight) return
        syncInFlight = true

        val discovered = LinkedHashMap<String, ConnectedEntry>()
        var a2dpActiveId: String? = null
        var pendingProfiles = 2
        var syncCompleted = false

        val syncTimeoutRunnable = Runnable {
            if (!syncCompleted) {
                syncCompleted = true
                syncInFlight = false
                broadcastDataUpdated()
            }
        }
        handler.postDelayed(syncTimeoutRunnable, 3_000L)

        fun finishSync() {
            pendingProfiles--
            if (pendingProfiles > 0 || syncCompleted) return
            syncCompleted = true
            handler.removeCallbacks(syncTimeoutRunnable)
            syncInFlight = false

            // Rebuild connected Bluetooth entries cleanly without stale devices or duplicate cards.
            val syncNowMs = System.currentTimeMillis()
            val syncElapsedMs = SystemClock.elapsedRealtime()
            connectedDevicesMap.entries.removeAll { !it.value.fromWired }
            discovered.forEach { (id, entry) ->
                connectedDevicesMap[id] = entry
                val gameOn = prefs.isGameModeEnabled(entry.device.deviceKey, entry.device.macAddress)
                db.startOrResumeConnection(
                    instanceId = id,
                    deviceKey = entry.device.deviceKey,
                    deviceName = entry.device.displayName,
                    deviceMac = entry.device.macAddress,
                    connectionType = AudioLogDb.CONN_BLUETOOTH,
                    isKnown = !entry.isUnknown,
                    gameModeActive = gameOn,
                    nowMs = syncNowMs,
                    startElapsedMs = syncElapsedMs
                )
            }
            // Close stale DB connection rows whose devices are no longer actually connected.
            db.closeStaleConnections(connectedDevicesMap.keys, syncNowMs, syncElapsedMs)
            if (connectedDevicesMap.isNotEmpty()) {
                startCheckpointPolling()
            }

            if (wiredOn) {
                if (activeDeviceKey != AudioLogDb.KEY_MAKPOWER) {
                    handleWiredConnected(hasMic = false, suppressPopup = verifyExistingSession)
                } else {
                    persistActiveCheckpoint(AudioLogDb.KEY_MAKPOWER)
                    updateForegroundNotification(currentStatusText())
                    broadcastDataUpdated()
                }
                return
            }

            if (discovered.isEmpty()) {
                if (verifyExistingSession && activeDeviceKey != null) {
                    finalizeMissingRestoredSession()
                } else {
                    updateForegroundNotification(getString(R.string.notif_idle))
                    broadcastDataUpdated()
                }
                return
            }

            // Pick the SINGLE exclusive active audio output from real OS routing signals:
            // 1) Wired headset (already handled immediately above with WIRED priority)
            // 2) API 31+ AudioManager.communicationDevice (if matching a connected BT output)
            // 3) BluetoothA2dp.getActiveDevice() reported by Android
            // 4) MediaRouter selected live-audio route matching a connected device
            // 5) AudioManager.getDevices(GET_DEVICES_OUTPUTS) active BT sink match
            // 6) Currently active output ONLY if still connected and no OS signal contradicted it
            val commName = readCommunicationDeviceName()
            val commMatch = findMediaRouterMatch(discovered.values, commName)
            val routeName = readActiveMediaRouteName()
            val routeMatch = findMediaRouterMatch(discovered.values, routeName)
            val outputNames = readOutputDeviceNames()
            val outputMatch = outputNames.firstNotNullOfOrNull { findMediaRouterMatch(discovered.values, it) }
            val a2dpMatch = a2dpActiveId?.let { discovered[it] }
            val existingMatch = activeOutputId?.let { discovered[it] }
                ?: activeDeviceKey?.let { key ->
                    discovered.values.firstOrNull { isSameActiveDevice(it.device.deviceKey, it.device.macAddress) || it.device.deviceKey == key }
                }

            val selectedEntry = commMatch
                ?: a2dpMatch
                ?: routeMatch
                ?: outputMatch
                ?: existingMatch
                ?: discovered.values.first()

            Log.d(
                TAG_ROUTER,
                "Route sync: connected=${discovered.size}, wired=$wiredOn, comm='${commName}', a2dp='${a2dpMatch?.device?.displayName.orEmpty()}', mediaRoute='${routeName}', outputs=$outputNames -> chosen='${selectedEntry.device.displayName}'"
            )

            val sameAsActive = activeOutputId == selectedEntry.internalId &&
                isSameActiveDevice(selectedEntry.device.deviceKey, selectedEntry.device.macAddress)
            if (!sameAsActive || activeSessionId <= 0L) {
                handleBluetoothConnected(
                    deviceName = selectedEntry.device.displayName,
                    deviceMac = selectedEntry.device.macAddress,
                    batteryPct = selectedEntry.batteryPct,
                    rssiDbm = selectedEntry.rssiDbm,
                    macMasked = selectedEntry.macMasked,
                    suppressPopup = verifyExistingSession && activeDeviceKey != null,
                    forceActiveOutput = true
                )
            } else {
                selectedEntry.batteryPct?.let {
                    if (!selectedEntry.isUnknown) {
                        db.updateBattery(selectedEntry.device.deviceKey, it)
                    }
                    activeBatteryPct = it
                }
                persistActiveCheckpoint(selectedEntry.device.deviceKey)
                updateForegroundNotification(currentStatusText())
                broadcastDataUpdated()
            }
        }

        fun collectFromProfile(profile: Int) {
            val started = runCatching {
                adapter.getProfileProxy(
                    this,
                    object : BluetoothProfile.ServiceListener {
                        override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                            runCatching {
                                val devices = proxy.connectedDevices.orEmpty()
                                val activeDev = if (p == BluetoothProfile.A2DP) readA2dpActiveDevice(proxy) else null
                                val activeMac = activeDev?.let { runCatching { it.address.orEmpty() }.getOrDefault("") }.orEmpty()
                                val activeName = activeDev?.let { readBluetoothDisplayName(it) }.orEmpty()

                                for (d in devices) {
                                    val safeName = readBluetoothDisplayName(d)
                                    val safeMac = runCatching { d.address.orEmpty() }.getOrDefault("")
                                    val macMasked = AudioTelemetryEngine.isMaskedMacAddress(safeMac)
                                    val battery = readBluetoothBatteryLevel(d)
                                    val rssi = SignalAnalyzer.tryReadDeviceRssi(d)
                                    val match = db.matchBluetoothDevice(safeName, safeMac, autoBindMac = true)
                                    val id = internalIdFor(match.device.deviceKey, match.device.macAddress, safeName)
                                    val existing = discovered[id]
                                    discovered[id] = ConnectedEntry(
                                        internalId = id,
                                        device = match.device.copy(
                                            lastBatteryPct = battery ?: existing?.batteryPct ?: match.device.lastBatteryPct,
                                            instanceId = id
                                        ),
                                        isUnknown = match.isUnknown,
                                        macMasked = macMasked || match.macMaskedByAndroid,
                                        batteryPct = battery ?: existing?.batteryPct,
                                        rssiDbm = rssi ?: existing?.rssiDbm,
                                        hasMic = false,
                                        connectedAtMs = existing?.connectedAtMs ?: System.currentTimeMillis(),
                                        fromWired = false
                                    )
                                    if (p == BluetoothProfile.A2DP && activeDev != null) {
                                        val sameMac = activeMac.isNotEmpty() &&
                                            !AudioTelemetryEngine.isMaskedMacAddress(activeMac) &&
                                            activeMac.equals(safeMac, ignoreCase = true)
                                        val sameName = activeName.isNotEmpty() && activeName.equals(safeName, ignoreCase = true)
                                        if (sameMac || sameName) {
                                            a2dpActiveId = id
                                        }
                                    }
                                }
                            }
                            runCatching { adapter.closeProfileProxy(p, proxy) }
                            finishSync()
                        }

                        override fun onServiceDisconnected(p: Int) = Unit
                    },
                    profile
                )
            }.getOrDefault(false)
            if (!started) {
                finishSync()
            }
        }

        collectFromProfile(BluetoothProfile.A2DP)
        collectFromProfile(BluetoothProfile.HEADSET)
    }

    private fun finalizeMissingRestoredSession() {
        val key = activeDeviceKey ?: return
        stopRssiPolling()
        stopCheckpointPolling()
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        db.endRealSession(
            deviceKey = key,
            deviceMac = activeDeviceMac,
            finalRssiDbm = activeRssiDbm,
            manualTrigger = false,
            nowMs = nowMs,
            currentElapsedMs = elapsedMs
        )
        clearActiveState()
        prefs.clearActiveSessionSnapshot()
        updateForegroundNotification(getString(R.string.notif_idle))
        broadcastDataUpdated()
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun registerWiredReceiver() {
        if (wiredReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_HEADSET_PLUG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wiredReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(wiredReceiver, filter)
        }
        wiredReceiverRegistered = true
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(noisyReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun registerBtStateReceiver() {
        if (btAdapterReceiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(btStateReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(btStateReceiver, filter)
        }
        btAdapterReceiverRegistered = true
    }

    private fun registerA2dpReceiver() {
        if (a2dpReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ACTION_A2DP_ACTIVE_DEVICE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(a2dpReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(a2dpReceiver, filter)
        }
        a2dpReceiverRegistered = true
    }

    private fun registerAudioDeviceCallback() {
        if (audioDeviceCallbackRegistered) return
        runCatching {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
            audioDeviceCallbackRegistered = true
        }
    }

    private fun registerMediaRouterCallback() {
        if (mediaRouterCallbackRegistered) return
        runCatching {
            val router = getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter ?: return
            mediaRouter = router
            router.addCallback(
                MediaRouter.ROUTE_TYPE_LIVE_AUDIO,
                mediaRouterCallback,
                MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            )
            mediaRouterCallbackRegistered = true
        }
    }

    private fun registerVolumeObserver() {
        if (volumeObserverRegistered) return
        contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            volumeObserver
        )
        volumeObserverRegistered = true
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val monitorChannel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_description)
                setShowBadge(false)
            }
            val eventChannel = NotificationChannel(
                EVENT_CHANNEL_ID,
                "Connection Pop-Ups",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant connect and disconnect alerts when screen overlay is turned off."
            }
            notificationManager.createNotificationChannel(monitorChannel)
            notificationManager.createNotificationChannel(eventChannel)
        }
    }

    private fun startForegroundSafely(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildForegroundNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_audio)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateForegroundNotification(contentText: String) {
        runCatching {
            notificationManager.notify(NOTIFICATION_ID, buildForegroundNotification(contentText))
        }
    }

    private fun currentStatusText(): String {
        val name = activeDeviceName
        val connectedCount = connectedDevicesMap.values.map { it.internalId }.distinct().size
        return when {
            name.isNotBlank() && connectedCount > 1 -> "$name · Active Output ($connectedCount Connected)"
            name.isNotBlank() -> "$name · Active Output"
            connectedCount > 0 -> "$connectedCount Connected"
            else -> getString(R.string.notif_idle)
        }
    }

    private fun broadcastDataUpdated() {
        val (dedupedConfigs, currentActiveId, currentActiveKey) = synchronized(stateLock) {
            setSingleActiveFlagLocked(activeOutputId)
            val list = connectedDevicesMap.values
                .sortedByDescending { it.internalId == activeOutputId }
                .map {
                    it.device.copy(
                        lastBatteryPct = it.batteryPct ?: it.device.lastBatteryPct,
                        instanceId = it.internalId,
                        isActiveOutput = (activeOutputId != null && it.internalId == activeOutputId)
                    )
                }
                .distinctBy { it.instanceId }
            Triple(list, activeOutputId, activeDeviceKey)
        }
        val keys = buildSet {
            dedupedConfigs.forEach { add(it.deviceKey) }
            currentActiveKey?.let { add(it) }
        }
        val routeKey = when {
            currentActiveKey == AudioLogDb.KEY_MAKPOWER -> AudioLogDb.ROUTE_WIRED
            else -> currentActiveId
        }
        val currentRssiStatus = when {
            currentActiveId == null && dedupedConfigs.isEmpty() -> SignalAnalyzer.NOT_CONNECTED_LABEL
            currentActiveKey == AudioLogDb.KEY_MAKPOWER -> SignalAnalyzer.WIRED_LABEL
            activeRssiDbm != null -> SignalAnalyzer.formatSignalDetailed(activeRssiDbm, activeTrend, isWired = false, isConnected = true)
            else -> SignalAnalyzer.RSSI_UNAVAILABLE_OEM
        }
        _connectedDeviceConfigsFlow.value = dedupedConfigs
        _connectedDeviceKeysFlow.value = keys
        _activeOutputIdFlow.value = currentActiveId
        _activeOutputRouteFlow.value = routeKey
        _activeDeviceKeyFlow.value = currentActiveKey
        _isPlaybackActiveFlow.value = currentActiveId != null && activePlaybackVerified
        _rssiStatusLabelFlow.value = currentRssiStatus
        _dataVersion.value = _dataVersion.value + 1L
    }

    override fun onDestroy() {
        // Persist a final checkpoint for active output AND all open Connected Timers without closing them so START_STICKY resumes cleanly.
        val destroyNowMs = System.currentTimeMillis()
        val destroyElapsedMs = SystemClock.elapsedRealtime()
        activeDeviceKey?.let { persistActiveCheckpoint(it) }
        if (connectedDevicesMap.isNotEmpty()) {
            db.checkpointAllOpenConnections(connectedDevicesMap.keys, destroyNowMs, destroyElapsedMs)
        }
        handler.removeCallbacks(debouncedSyncRunnable)
        handler.removeCallbacks(pendingActiveSwitchRunnable)
        stopRssiPolling()
        stopPlaybackPolling()
        stopCheckpointPolling()
        overlayController.dismiss()
        if (wiredReceiverRegistered) {
            runCatching { unregisterReceiver(wiredReceiver) }
            wiredReceiverRegistered = false
        }
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        if (btAdapterReceiverRegistered) {
            runCatching { unregisterReceiver(btStateReceiver) }
            btAdapterReceiverRegistered = false
        }
        if (a2dpReceiverRegistered) {
            runCatching { unregisterReceiver(a2dpReceiver) }
            a2dpReceiverRegistered = false
        }
        if (audioDeviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
            audioDeviceCallbackRegistered = false
        }
        if (mediaRouterCallbackRegistered) {
            runCatching { mediaRouter?.removeCallback(mediaRouterCallback) }
            mediaRouterCallbackRegistered = false
        }
        if (volumeObserverRegistered) {
            runCatching { contentResolver.unregisterContentObserver(volumeObserver) }
            volumeObserverRegistered = false
        }
        isServiceRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "joybeat_monitor_channel"
        const val EVENT_CHANNEL_ID = "joybeat_event_channel"
        const val NOTIFICATION_ID = 4101
        const val EVENT_NOTIFICATION_ID = 4102

        const val TAG_ROUTER = "JoybeatRouter"
        const val RSSI_POLL_INTERVAL_MS = 8_000L
        const val RSSI_STALE_TIMEOUT_MS = 30_000L
        const val PLAYBACK_POLL_INTERVAL_MS = 5_000L
        const val CHECKPOINT_INTERVAL_MS = 90_000L
        const val OUTPUT_SWITCH_DEBOUNCE_MS = 1_500L
        const val RSSI_TREND_WINDOW_SIZE = 4

        const val ACTION_BT_CONNECTED = "com.joybeat.app.ACTION_BT_CONNECTED"
        const val ACTION_BT_DISCONNECTED = "com.joybeat.app.ACTION_BT_DISCONNECTED"
        const val ACTION_BATTERY_UPDATED = "com.joybeat.app.ACTION_BATTERY_UPDATED"
        const val ACTION_GAME_MODE_CHANGED = "com.joybeat.app.ACTION_GAME_MODE_CHANGED"
        const val ACTION_SYNC_STATE = "com.joybeat.app.ACTION_SYNC_STATE"
        const val ACTION_STOP_MONITOR = "com.joybeat.app.ACTION_STOP_MONITOR"
        const val ACTION_A2DP_ACTIVE_DEVICE_CHANGED = "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED"

        const val EXTRA_DEVICE_NAME = "extra_device_name"
        const val EXTRA_DEVICE_MAC = "extra_device_mac"
        const val EXTRA_MAC_MASKED = "extra_mac_masked"
        const val EXTRA_BATTERY_PCT = "extra_battery_pct"
        const val EXTRA_RSSI_DBM = "extra_rssi_dbm"
        const val EXTRA_DEVICE_KEY = "extra_device_key"
        const val EXTRA_GAME_MODE_ENABLED = "extra_game_mode_enabled"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var isAppInForeground: Boolean = false

        private val _overlayEventFlow = MutableStateFlow<OverlayEvent?>(null)
        val overlayEventFlow: StateFlow<OverlayEvent?> = _overlayEventFlow.asStateFlow()

        private val _dataVersion = MutableStateFlow(0L)
        val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

        private val _activeDeviceKeyFlow = MutableStateFlow<String?>(null)
        val activeDeviceKeyFlow: StateFlow<String?> = _activeDeviceKeyFlow.asStateFlow()

        private val _activeOutputIdFlow = MutableStateFlow<String?>(null)
        val activeOutputIdFlow: StateFlow<String?> = _activeOutputIdFlow.asStateFlow()

        private val _activeOutputRouteFlow = MutableStateFlow<String?>(null)
        val activeOutputRouteFlow: StateFlow<String?> = _activeOutputRouteFlow.asStateFlow()

        private val _connectedDeviceKeysFlow = MutableStateFlow<Set<String>>(emptySet())
        val connectedDeviceKeysFlow: StateFlow<Set<String>> = _connectedDeviceKeysFlow.asStateFlow()

        private val _connectedDeviceConfigsFlow = MutableStateFlow<List<DeviceConfig>>(emptyList())
        val connectedDeviceConfigsFlow: StateFlow<List<DeviceConfig>> = _connectedDeviceConfigsFlow.asStateFlow()

        private val _isPlaybackActiveFlow = MutableStateFlow(false)
        val isPlaybackActiveFlow: StateFlow<Boolean> = _isPlaybackActiveFlow.asStateFlow()

        private val _rssiStatusLabelFlow = MutableStateFlow(SignalAnalyzer.NOT_CONNECTED_LABEL)
        val rssiStatusLabelFlow: StateFlow<String> = _rssiStatusLabelFlow.asStateFlow()

        fun clearOverlayEvent() {
            _overlayEventFlow.value = null
        }
    }
}
