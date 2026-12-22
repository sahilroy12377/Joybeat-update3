package com.joybeat.app

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.joybeat.app.ui.JoybeatApp
import com.joybeat.app.ui.theme.JoybeatTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var db: AudioLogDb
    private lateinit var prefs: JoybeatPreferences

    private var refreshTick by mutableIntStateOf(0)
    private var themeModeState by mutableStateOf(ThemeMode.DAY)
    private var autoSlideState by mutableStateOf(true)
    private var verticalDeckState by mutableStateOf(false)
    private var serviceRunningState by mutableStateOf(false)
    private var gameModeKeysState by mutableStateOf<Set<String>>(emptySet())
    private var snackbarMessageState by mutableStateOf<String?>(null)
    private var promptedBtOnOpen = false

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
        tryPromptEnableBluetooth()
        startMonitorService()
    }

    private val notificationsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
        startMonitorService()
    }

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        db = AudioLogDb(this)
        prefs = JoybeatPreferences(this)
        themeModeState = prefs.getThemeMode()
        autoSlideState = prefs.isAutoSlideEnabled()
        verticalDeckState = prefs.isVerticalDeviceLayout()
        gameModeKeysState = prefs.getGameModeEnabledKeys(db.getKnownDevices())

        applySystemBarAppearance(themeModeState)
        val savedSnapshot = prefs.getActiveSessionSnapshot()
        val excludeKey = AudioForegroundService.activeDeviceKeyFlow.value ?: savedSnapshot?.deviceKey
        db.finalizeOrphanedSessions(excludeDeviceKey = excludeKey)
        db.purgeExpiredSessions()
        startMonitorService()

        setContent {
            val dataVersion by AudioForegroundService.dataVersion.collectAsState()
            val activeDeviceKey by AudioForegroundService.activeDeviceKeyFlow.collectAsState()
            val activeOutputId by AudioForegroundService.activeOutputIdFlow.collectAsState()
            val connectedDeviceKeys by AudioForegroundService.connectedDeviceKeysFlow.collectAsState()
            val connectedDeviceConfigs by AudioForegroundService.connectedDeviceConfigsFlow.collectAsState()
            val isPlaybackActive by AudioForegroundService.isPlaybackActiveFlow.collectAsState()
            val rssiStatusLabel by AudioForegroundService.rssiStatusLabelFlow.collectAsState()
            val overlayEvent by AudioForegroundService.overlayEventFlow.collectAsState()

            // Refresh live clock-driven solar arc and continuous session durations every 10s.
            LaunchedEffect(Unit) {
                while (true) {
                    delay(10_000L)
                    refreshTick++
                    serviceRunningState = AudioForegroundService.isServiceRunning
                }
            }

            LaunchedEffect(themeModeState) {
                applySystemBarAppearance(themeModeState)
            }

            val snapshot = remember(
                dataVersion,
                activeDeviceKey,
                activeOutputId,
                connectedDeviceKeys,
                connectedDeviceConfigs,
                isPlaybackActive,
                rssiStatusLabel,
                refreshTick
            ) {
                db.buildDashboardSnapshot(
                    context = this@MainActivity,
                    activeDeviceKey = activeDeviceKey,
                    connectedDeviceKeys = connectedDeviceKeys,
                    connectedDeviceConfigs = connectedDeviceConfigs,
                    activeOutputId = activeOutputId,
                    isPlaybackActive = isPlaybackActive,
                    rssiStatusLabel = rssiStatusLabel
                )
            }
            val permissions = remember(refreshTick) {
                AudioTelemetryEngine.readPermissionSnapshot(this@MainActivity)
            }
            val solarArc = remember(refreshTick) {
                AudioTelemetryEngine.computeSolarArc(this@MainActivity)
            }

            JoybeatTheme(themeMode = themeModeState) {
                JoybeatApp(
                    snapshot = snapshot,
                    permissions = permissions,
                    solarArc = solarArc,
                    themeMode = themeModeState,
                    autoSlideEnabled = autoSlideState,
                    verticalDeviceLayout = verticalDeckState,
                    serviceRunning = serviceRunningState,
                    activePopupEvent = overlayEvent,
                    gameModeEnabledKeys = gameModeKeysState,
                    snackbarMessage = snackbarMessageState,
                    onCycleTheme = { cycleThemeMode() },
                    onToggleAutoSlide = { toggleAutoSlide() },
                    onToggleDeviceLayout = { toggleDeviceLayout() },
                    onRequestBluetooth = { requestBluetoothPermissions() },
                    onRequestEnableBluetooth = { tryPromptEnableBluetooth(force = true) },
                    onRequestNotifications = { requestNotificationPermission() },
                    onRequestOverlay = { requestOverlayPermission() },
                    onToggleService = { toggleMonitorService() },
                    onDismissPopup = { AudioForegroundService.clearOverlayEvent() },
                    onToggleGameMode = { device, enabled -> handleToggleGameMode(device, enabled) },
                    onOpenSystemAudioEffects = { launchSystemAudioPanelWithFallback() },
                    onOpenOutputSwitcher = { launchMediaOutputSwitcher(null) },
                    onOpenOutputSwitcherWithTarget = { targetName -> launchMediaOutputSwitcher(targetName) },
                    onClearSnackbar = { snackbarMessageState = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AudioForegroundService.isAppInForeground = true
        serviceRunningState = AudioForegroundService.isServiceRunning
        gameModeKeysState = prefs.getGameModeEnabledKeys(db.getKnownDevices())
        refreshTick++
        if (!promptedBtOnOpen) {
            promptedBtOnOpen = true
            tryPromptEnableBluetooth(force = false)
        }
    }

    override fun onPause() {
        AudioForegroundService.isAppInForeground = false
        super.onPause()
    }

    private fun handleToggleGameMode(device: DeviceConfig, enabled: Boolean) {
        prefs.setGameModeEnabled(device.deviceKey, device.macAddress, enabled)
        gameModeKeysState = prefs.getGameModeEnabledKeys(db.getKnownDevices())

        val svcIntent = Intent(this, AudioForegroundService::class.java).apply {
            action = AudioForegroundService.ACTION_GAME_MODE_CHANGED
            putExtra(AudioForegroundService.EXTRA_DEVICE_KEY, device.deviceKey)
            putExtra(AudioForegroundService.EXTRA_GAME_MODE_ENABLED, enabled)
        }
        runCatching { startService(svcIntent) }

        if (enabled) {
            val openedPanel = launchSystemAudioPanelWithFallback()
            if (!openedPanel) {
                snackbarMessageState = "Game Mode ON — sound panel not available on this phone."
            }
        } else {
            snackbarMessageState = "Game Mode OFF for ${device.displayName}."
        }
        refreshTick++
    }

    /**
     * Safely opens the system audio effects / equalizer panel without forcing third-party EQ bands.
     * Fallback order: ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL -> ACTION_SOUND_SETTINGS -> snackbar.
     */
    private fun launchSystemAudioPanelWithFallback(): Boolean {
        val effectsIntent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioManager.AUDIO_SESSION_ID_GENERATE)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_GAME)
        }
        val openedEffects = runCatching {
            startActivity(effectsIntent)
            true
        }.getOrDefault(false)
        if (openedEffects) return true

        val soundSettingsIntent = Intent(Settings.ACTION_SOUND_SETTINGS)
        val openedSettings = runCatching {
            startActivity(soundSettingsIntent)
            snackbarMessageState = "Game Mode ON — opened phone sound settings."
            true
        }.getOrDefault(false)
        if (openedSettings) return true

        snackbarMessageState = "Game Mode ON — sound panel not available on this phone."
        return false
    }

    /**
     * Safely opens Android's Media Output / audio device picker with progressive fallbacks:
     * SystemUI Media Output dialog -> Volume Panel (API 29+) -> Bluetooth Settings -> Sound Settings -> snackbar.
     */
    private fun launchMediaOutputSwitcher(targetDeviceName: String? = null): Boolean {
        val targetHint = targetDeviceName?.takeIf { it.isNotBlank() }
        val mediaOutputIntent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
            putExtra("package_name", packageName)
        }
        if (runCatching { startActivity(mediaOutputIntent); true }.getOrDefault(false)) {
            return true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val volumePanelIntent = Intent(Settings.Panel.ACTION_VOLUME)
            if (runCatching {
                    startActivity(volumePanelIntent)
                    if (targetHint != null) {
                        snackbarMessageState = "Pick $targetHint in the audio output panel."
                    }
                    true
                }.getOrDefault(false)
            ) {
                return true
            }
        }

        val btSettingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        if (runCatching {
                startActivity(btSettingsIntent)
                snackbarMessageState = if (targetHint != null) {
                    "Select $targetHint in Bluetooth settings to switch output."
                } else {
                    "Switch active audio output in Bluetooth settings."
                }
                true
            }.getOrDefault(false)
        ) {
            return true
        }

        val soundSettingsIntent = Intent(Settings.ACTION_SOUND_SETTINGS)
        if (runCatching {
                startActivity(soundSettingsIntent)
                snackbarMessageState = if (targetHint != null) {
                    "Select $targetHint in sound settings to switch output."
                } else {
                    "Opened phone sound settings to switch output."
                }
                true
            }.getOrDefault(false)
        ) {
            return true
        }

        snackbarMessageState = "Output switcher isn't available on this phone — switch in Bluetooth settings."
        return false
    }

    private fun applySystemBarAppearance(mode: ThemeMode) {
        val style = if (mode == ThemeMode.DAY) {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    private fun cycleThemeMode() {
        val next = when (themeModeState) {
            ThemeMode.DAY -> ThemeMode.NIGHT
            ThemeMode.NIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.DAY
        }
        themeModeState = next
        prefs.setThemeMode(next)
    }

    private fun toggleAutoSlide() {
        val next = !autoSlideState
        autoSlideState = next
        prefs.setAutoSlideEnabled(next)
    }

    private fun toggleDeviceLayout() {
        val next = !verticalDeckState
        verticalDeckState = next
        prefs.setVerticalDeviceLayout(next)
    }

    private fun requestBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            )
        } else {
            tryPromptEnableBluetooth(force = true)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { overlaySettingsLauncher.launch(intent) }
        }
    }

    private fun tryPromptEnableBluetooth(force: Boolean = false) {
        val perms = AudioTelemetryEngine.readPermissionSnapshot(this)
        if (!perms.bluetoothGranted) return
        if (perms.bluetoothEnabled && !force) return
        if (!perms.bluetoothEnabled) {
            runCatching {
                enableBluetoothLauncher.launch(AudioTelemetryEngine.buildEnableBluetoothIntent())
            }
        }
    }

    private fun startMonitorService() {
        val intent = Intent(this, AudioForegroundService::class.java).apply {
            action = AudioForegroundService.ACTION_SYNC_STATE
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            serviceRunningState = true
        }
    }

    private fun toggleMonitorService() {
        if (AudioForegroundService.isServiceRunning) {
            val stopIntent = Intent(this, AudioForegroundService::class.java).apply {
                action = AudioForegroundService.ACTION_STOP_MONITOR
            }
            runCatching { startService(stopIntent) }
            serviceRunningState = false
        } else {
            startMonitorService()
        }
        refreshTick++
    }
}
