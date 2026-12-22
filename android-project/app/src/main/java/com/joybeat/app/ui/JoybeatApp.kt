package com.joybeat.app.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joybeat.app.AudioLogDb
import com.joybeat.app.DashboardSnapshot
import com.joybeat.app.DeviceAggregate
import com.joybeat.app.DeviceConfig
import com.joybeat.app.OverlayEvent
import com.joybeat.app.PermissionSnapshot
import com.joybeat.app.SessionLog
import com.joybeat.app.SignalAnalyzer
import com.joybeat.app.SolarArcState
import com.joybeat.app.ThemeMode
import com.joybeat.app.ui.components.Activity24hChart
import com.joybeat.app.ui.components.AnimatedBatteryIndicator
import com.joybeat.app.ui.components.FloatingDeviceArtwork
import com.joybeat.app.ui.components.SolarArcCard
import com.joybeat.app.ui.components.UnknownRadarPulse
import com.joybeat.app.ui.theme.LocalJoybeatColors
import com.joybeat.app.ui.theme.deviceAccentFor
import com.joybeat.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SECTION_TABS = listOf("Devices", "Graphs", "Logs", "Diagnostics")
private val SheetSlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun JoybeatApp(
    snapshot: DashboardSnapshot,
    permissions: PermissionSnapshot,
    solarArc: SolarArcState,
    themeMode: ThemeMode,
    autoSlideEnabled: Boolean,
    verticalDeviceLayout: Boolean,
    serviceRunning: Boolean,
    activePopupEvent: OverlayEvent?,
    gameModeEnabledKeys: Set<String> = emptySet(),
    snackbarMessage: String? = null,
    onCycleTheme: () -> Unit,
    onToggleAutoSlide: () -> Unit,
    onToggleDeviceLayout: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestOverlay: () -> Unit,
    onToggleService: () -> Unit,
    onDismissPopup: () -> Unit,
    onToggleGameMode: (DeviceConfig, Boolean) -> Unit = { _, _ -> },
    onOpenSystemAudioEffects: () -> Unit = {},
    onOpenOutputSwitcher: () -> Unit = {},
    onOpenOutputSwitcherWithTarget: (String?) -> Unit = { onOpenOutputSwitcher() },
    onClearSnackbar: () -> Unit = {}
) {
    val colors = LocalJoybeatColors.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { SECTION_TABS.size })
    val tabRowState = rememberLazyListState()
    val logsListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    var isPopupOpen by remember { mutableStateOf(false) }
    var selectedDetailDevice by remember { mutableStateOf<DeviceConfig?>(null) }
    var liveElapsedNowMs by remember(snapshot.snapshotElapsedMs) {
        mutableLongStateOf(snapshot.snapshotElapsedMs.takeIf { it > 0L } ?: SystemClock.elapsedRealtime())
    }

    // Single 1-second UI ticker:
    // - Connected Timer delta ticks for ALL currently connected devices (Active + Standby).
    // - Active Output delta ticks STRICTLY for snapshot.activeOutputId (standby Active timers stay frozen).
    val hasAnyConnectedDevice = snapshot.activeOutputId != null || snapshot.connectedDevices.isNotEmpty()
    LaunchedEffect(serviceRunning, hasAnyConnectedDevice, snapshot.snapshotElapsedMs) {
        if (!serviceRunning || !hasAnyConnectedDevice) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            liveElapsedNowMs = SystemClock.elapsedRealtime()
        }
    }

    val liveConnectedDeltaMs = if (serviceRunning && hasAnyConnectedDevice && snapshot.snapshotElapsedMs > 0L) {
        (liveElapsedNowMs - snapshot.snapshotElapsedMs).coerceAtLeast(0L)
    } else {
        0L
    }
    val liveDeltaMs = if (serviceRunning && snapshot.activeOutputId != null && snapshot.isPlaybackActive && snapshot.snapshotElapsedMs > 0L) {
        liveConnectedDeltaMs
    } else {
        0L
    }

    LaunchedEffect(activePopupEvent) {
        isPopupOpen = activePopupEvent != null
        if (activePopupEvent != null) {
            delay(6000L)
            onDismissPopup()
        }
    }

    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            delay(3600L)
            onClearSnackbar()
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        tabRowState.animateScrollToItem(pagerState.currentPage)
    }

    LaunchedEffect(autoSlideEnabled, isPopupOpen, selectedDetailDevice, lastInteractionMs) {
        if (!autoSlideEnabled || isPopupOpen || selectedDetailDevice != null) return@LaunchedEffect
        delay(6500L)
        if (!pagerState.isScrollInProgress && !logsListState.isScrollInProgress && !isPopupOpen && selectedDetailDevice == null) {
            val next = (pagerState.currentPage + 1) % SECTION_TABS.size
            pagerState.animateScrollToPage(next)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    lastInteractionMs = System.currentTimeMillis()
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Joybeat",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    val headerConnectedCount = snapshot.connectedDevices.size
                        .coerceAtLeast(snapshot.connectedDeviceKeys.size)
                    Text(
                        text = when {
                            (snapshot.activeOutputId != null || snapshot.activeDeviceKey != null) && headerConnectedCount > 1 ->
                                "$headerConnectedCount connected · Active Output"
                            snapshot.activeOutputId != null || snapshot.activeDeviceKey != null -> "Live audio session active"
                            headerConnectedCount > 0 -> "$headerConnectedCount connected"
                            serviceRunning -> "Monitoring connected devices"
                            else -> "Offline audio companion"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactHeaderChip(
                        icon = if (autoSlideEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        label = if (autoSlideEnabled) "Auto" else "Paused",
                        highlighted = autoSlideEnabled,
                        onClick = {
                            lastInteractionMs = System.currentTimeMillis()
                            onToggleAutoSlide()
                        }
                    )
                    CompactHeaderChip(
                        icon = when (themeMode) {
                            ThemeMode.DAY -> Icons.Rounded.LightMode
                            ThemeMode.NIGHT -> Icons.Rounded.NightlightRound
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        },
                        label = themeMode.label,
                        highlighted = false,
                        onClick = {
                            lastInteractionMs = System.currentTimeMillis()
                            onCycleTheme()
                        }
                    )
                }
            }

            LazyRow(
                state = tabRowState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                items(SECTION_TABS.size) { index ->
                    val label = SECTION_TABS[index]
                    val selected = pagerState.currentPage == index
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.textPrimary else colors.surface,
                        border = BorderStroke(1.dp, if (selected) colors.textPrimary else colors.border),
                        modifier = Modifier.clickable {
                            lastInteractionMs = System.currentTimeMillis()
                            scope.launch { pagerState.animateScrollToPage(index) }
                        }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colors.canvas else colors.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            val dockRoutes = remember(snapshot.devices, snapshot.connectedDevices) {
                buildList {
                    addAll(snapshot.connectedDevices)
                    snapshot.devices.forEach { d ->
                        if (none { it.instanceId == d.instanceId || (d.deviceKey != AudioLogDb.KEY_UNKNOWN && it.deviceKey == d.deviceKey) }) {
                            add(d)
                        }
                    }
                }.distinctBy { it.instanceId }
            }
            val dockConnectedIds = remember(snapshot.connectedDevices) {
                snapshot.connectedDevices.map { it.instanceId }.toSet()
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> DevicesSection(
                        snapshot = snapshot,
                        liveDeltaMs = liveDeltaMs,
                        liveConnectedDeltaMs = liveConnectedDeltaMs,
                        verticalDeviceLayout = verticalDeviceLayout,
                        gameModeEnabledKeys = gameModeEnabledKeys,
                        onToggleDeviceLayout = onToggleDeviceLayout,
                        onOpenOutputSwitcher = onOpenOutputSwitcher,
                        onSelectDevice = { selectedDetailDevice = it }
                    )

                    1 -> GraphsSection(
                        snapshot = snapshot,
                        solarArc = solarArc
                    )

                    2 -> LogsSection(
                        logs = snapshot.logs,
                        liveDeltaMs = liveDeltaMs,
                        liveConnectedDeltaMs = liveConnectedDeltaMs,
                        totalConnected48hMs = snapshot.totalConnected48hMs,
                        totalGameConnected48hMs = snapshot.totalGameConnected48hMs,
                        deviceTotalConnectedMs = snapshot.deviceTotalConnectedMs,
                        deviceGameConnectedMs = snapshot.deviceGameConnectedMs,
                        connectedCount = snapshot.connectedDevices.size,
                        connectedGameCount = snapshot.connectedDevices.count { gameModeEnabledKeys.contains(it.deviceKey) },
                        listState = logsListState
                    )

                    3 -> DiagnosticsSection(
                        permissions = permissions,
                        volumePct = snapshot.activeVolumePct,
                        serviceRunning = serviceRunning,
                        onRequestBluetooth = onRequestBluetooth,
                        onRequestEnableBluetooth = onRequestEnableBluetooth,
                        onRequestNotifications = onRequestNotifications,
                        onRequestOverlay = onRequestOverlay,
                        onToggleService = onToggleService
                    )
                }
            }

            // Slim always-accessible bottom Output Switcher bar (in layout flow — never overlaps cards or tabs)
            OutputSwitcherBar(
                routes = dockRoutes,
                connectedIds = dockConnectedIds,
                activeOutputId = snapshot.activeOutputId,
                onPickRoute = onOpenOutputSwitcherWithTarget,
                onOpenSwitcher = onOpenOutputSwitcher
            )
        }

        // Smooth zoom-in Device Details overlay screen
        AnimatedVisibility(
            visible = selectedDetailDevice != null,
            enter = scaleIn(
                initialScale = 0.84f,
                animationSpec = tween(durationMillis = 280, easing = SheetSlideEasing)
            ) + fadeIn(animationSpec = tween(220)),
            exit = scaleOut(
                targetScale = 0.88f,
                animationSpec = tween(durationMillis = 210, easing = SheetSlideEasing)
            ) + fadeOut(animationSpec = tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            selectedDetailDevice?.let { rawDevice ->
                val freshDevice = if (rawDevice.deviceKey == AudioLogDb.KEY_UNKNOWN) {
                    snapshot.connectedDevices.firstOrNull { it.instanceId == rawDevice.instanceId }
                        ?: snapshot.activeDeviceConfig?.takeIf { it.instanceId == rawDevice.instanceId }
                        ?: rawDevice
                } else {
                    snapshot.connectedDevices.firstOrNull { it.instanceId == rawDevice.instanceId }
                        ?: snapshot.devices.firstOrNull { it.deviceKey == rawDevice.deviceKey }
                        ?: rawDevice
                }
                val isConnected = snapshot.activeOutputId == freshDevice.instanceId ||
                    (snapshot.activeOutputId == null && snapshot.activeDeviceKey == freshDevice.deviceKey)
                val isConnectedElsewhere = !isConnected &&
                    snapshot.connectedDevices.any { it.instanceId == freshDevice.instanceId }
                val activeSession = snapshot.logs.firstOrNull {
                    it.deviceKey == freshDevice.deviceKey && it.endMs == null && (
                        freshDevice.deviceKey != AudioLogDb.KEY_UNKNOWN ||
                            it.deviceName.equals(freshDevice.displayName, ignoreCase = true)
                        )
                }
                val deviceBattery = if (isConnected) {
                    snapshot.activeDeviceBatteryPct ?: activeSession?.batteryPct ?: freshDevice.lastBatteryPct
                } else {
                    snapshot.connectedDevices.firstOrNull { it.instanceId == freshDevice.instanceId }?.lastBatteryPct
                        ?: freshDevice.lastBatteryPct
                }
                val baseAccumMs = snapshot.deviceAccumulatedMs[freshDevice.instanceId]
                    ?: snapshot.deviceAccumulatedMs[freshDevice.deviceKey]
                    ?: snapshot.aggregates[freshDevice.deviceKey]?.totalDurationMs
                    ?: 0L
                val isDeviceLinked = isConnected || isConnectedElsewhere
                val baseConnLiveMs = if (isDeviceLinked) {
                    snapshot.deviceConnectedLiveMs[freshDevice.instanceId]
                        ?: snapshot.deviceConnectedLiveMs[freshDevice.deviceKey]
                        ?: 0L
                } else {
                    0L
                }
                val baseTotalConnMs = snapshot.deviceTotalConnectedMs[freshDevice.instanceId]
                    ?: snapshot.deviceTotalConnectedMs[freshDevice.deviceKey]
                    ?: baseAccumMs
                val detailRoutes = remember(snapshot.devices, snapshot.connectedDevices) {
                    buildList {
                        addAll(snapshot.connectedDevices)
                        snapshot.devices.forEach { d ->
                            if (none { it.instanceId == d.instanceId || (d.deviceKey != AudioLogDb.KEY_UNKNOWN && it.deviceKey == d.deviceKey) }) {
                                add(d)
                            }
                        }
                    }.distinctBy { it.instanceId }
                }
                val detailConnectedIds = remember(snapshot.connectedDevices) {
                    snapshot.connectedDevices.map { it.instanceId }.toSet()
                }
                DeviceDetailsScreen(
                    device = freshDevice,
                    aggregate = snapshot.aggregates[freshDevice.deviceKey],
                    activeSession = activeSession,
                    isConnected = isConnected,
                    volumePct = snapshot.activeVolumePct,
                    batteryPct = deviceBattery,
                    gameModeEnabled = gameModeEnabledKeys.contains(freshDevice.deviceKey),
                    onBack = { selectedDetailDevice = null },
                    onToggleGameMode = { enabled -> onToggleGameMode(freshDevice, enabled) },
                    onOpenSoundPanel = onOpenSystemAudioEffects,
                    isConnectedElsewhere = isConnectedElsewhere,
                    onOpenOutputSwitcher = onOpenOutputSwitcher,
                    accumulatedDurationMs = baseAccumMs,
                    liveDeltaMs = if (isConnected) liveDeltaMs else 0L,
                    connectedDurationMs = baseConnLiveMs,
                    totalConnectedDurationMs = baseTotalConnMs + if (isDeviceLinked) liveConnectedDeltaMs else 0L,
                    liveConnectedDeltaMs = if (isDeviceLinked) liveConnectedDeltaMs else 0L,
                    routeChips = detailRoutes,
                    activeOutputId = snapshot.activeOutputId,
                    connectedIds = detailConnectedIds,
                    onPickOutputRoute = onOpenOutputSwitcherWithTarget,
                    monitoringActive = serviceRunning,
                    isPlaybackActive = snapshot.isPlaybackActive && isConnected,
                    rssiStatusLabel = snapshot.rssiStatusLabel
                )
            }
        }

        // Dim backdrop for bottom half-card flash popup
        AnimatedVisibility(
            visible = activePopupEvent != null,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onDismissPopup)
            )
        }

        // Compact bottom half-card sliding up smoothly from bottom edge on BOTH connect & disconnect
        AnimatedVisibility(
            visible = activePopupEvent != null,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 290, easing = SheetSlideEasing),
                initialOffsetY = { fullHeight -> fullHeight }
            ) + fadeIn(animationSpec = tween(200)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 220, easing = SheetSlideEasing),
                targetOffsetY = { fullHeight -> fullHeight }
            ) + fadeOut(animationSpec = tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            activePopupEvent?.let { event ->
                InAppFlashPopup(
                    event = event,
                    onDismiss = onDismissPopup
                )
            }
        }

        // Auto-dismissing snackbar banner for Game Mode / sound panel fallback feedback
        AnimatedVisibility(
            visible = snackbarMessage != null,
            enter = slideInVertically(
                animationSpec = tween(220, easing = SheetSlideEasing),
                initialOffsetY = { it }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(180, easing = SheetSlideEasing),
                targetOffsetY = { it }
            ) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            snackbarMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0D121F),
                    border = BorderStroke(1.dp, Color(0xFF00F0FF).copy(alpha = 0.65f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClearSnackbar)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFFE8FAFF),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactHeaderChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalJoybeatColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) colors.accentSoft else colors.surface,
        border = BorderStroke(1.dp, if (highlighted) colors.accent.copy(alpha = 0.35f) else colors.border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) colors.accent else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) colors.accent else colors.textPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DevicesSection(
    snapshot: DashboardSnapshot,
    liveDeltaMs: Long,
    liveConnectedDeltaMs: Long,
    verticalDeviceLayout: Boolean,
    gameModeEnabledKeys: Set<String>,
    onToggleDeviceLayout: () -> Unit,
    onOpenOutputSwitcher: () -> Unit,
    onSelectDevice: (DeviceConfig) -> Unit
) {
    val colors = LocalJoybeatColors.current
    val connectedList = remember(snapshot.connectedDevices, snapshot.activeDeviceConfig, snapshot.activeOutputId) {
        val raw = buildList {
            addAll(snapshot.connectedDevices)
            snapshot.activeDeviceConfig?.let { activeCfg ->
                if (none { it.instanceId == activeCfg.instanceId }) add(activeCfg)
            }
        }
        raw.distinctBy { it.instanceId }
            .sortedByDescending { it.instanceId == snapshot.activeOutputId }
    }
    val featuredDevice = remember(
        snapshot.devices,
        snapshot.activeDeviceKey,
        snapshot.activeDeviceConfig,
        snapshot.mostUsedName
    ) {
        snapshot.activeDeviceConfig
            ?: snapshot.devices.firstOrNull { it.deviceKey == snapshot.activeDeviceKey }
            ?: snapshot.devices.firstOrNull { it.displayName == snapshot.mostUsedName }
            ?: snapshot.devices.firstOrNull()
    }
    val deckDevices = remember(snapshot.devices, connectedList) {
        val unknownConnected = connectedList.filter { it.deviceKey == AudioLogDb.KEY_UNKNOWN }
        (unknownConnected + snapshot.devices).distinctBy { it.instanceId }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        featuredDevice?.let { device ->
            item {
                val isHeroConnected = snapshot.activeOutputId == device.instanceId ||
                    (snapshot.activeOutputId == null && snapshot.activeDeviceKey == device.deviceKey)
                val heroBattery = if (isHeroConnected) {
                    snapshot.activeDeviceBatteryPct ?: device.lastBatteryPct
                } else {
                    device.lastBatteryPct
                }
                val heroRssi = if (device.deviceKey == AudioLogDb.KEY_UNKNOWN) {
                    snapshot.logs.firstOrNull { it.deviceKey == AudioLogDb.KEY_UNKNOWN && it.endMs == null }?.lastRssiDbm
                } else {
                    snapshot.aggregates[device.deviceKey]?.lastRssiDbm
                }
                val heroLiveSessionMs = if (isHeroConnected) snapshot.activeSessionLiveMs + liveDeltaMs else 0L
                val heroConnectedLiveMs = if (isHeroConnected) {
                    (snapshot.deviceConnectedLiveMs[device.instanceId]
                        ?: snapshot.deviceConnectedLiveMs[device.deviceKey]
                        ?: snapshot.activeSessionLiveMs) + liveConnectedDeltaMs
                } else {
                    0L
                }
                val heroAccumMs = (snapshot.deviceAccumulatedMs[device.instanceId]
                    ?: snapshot.deviceAccumulatedMs[device.deviceKey]
                    ?: snapshot.aggregates[device.deviceKey]?.totalDurationMs
                    ?: 0L) + if (isHeroConnected) liveDeltaMs else 0L
                HeroFeaturedCard(
                    device = device,
                    isConnected = isHeroConnected,
                    batteryPct = heroBattery,
                    volumePct = snapshot.activeVolumePct,
                    lastRssiDbm = heroRssi,
                    connectedLiveMs = heroConnectedLiveMs,
                    liveSessionMs = heroLiveSessionMs,
                    accumulatedMs = heroAccumMs,
                    gameModeEnabled = gameModeEnabledKeys.contains(device.deviceKey),
                    onClick = { onSelectDevice(device) }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatTile(
                    label = "24h Listening",
                    value = AudioLogDb.formatDuration(
                        snapshot.total24hDurationMs + if (snapshot.activeOutputId != null) liveDeltaMs else 0L
                    ),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    label = "Connects",
                    value = snapshot.totalConnects.toString(),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    label = "Drops",
                    value = snapshot.totalDrops.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Connected Devices section: shows ALL simultaneously connected audio devices (never hides standby ones)
        if (connectedList.isNotEmpty()) {
            item {
                ConnectedDevicesSection(
                    connectedDevices = connectedList,
                    activeOutputId = snapshot.activeOutputId,
                    activeBatteryPct = snapshot.activeDeviceBatteryPct,
                    deviceAccumulatedMs = snapshot.deviceAccumulatedMs,
                    deviceConnectedLiveMs = snapshot.deviceConnectedLiveMs,
                    liveDeltaMs = liveDeltaMs,
                    liveConnectedDeltaMs = liveConnectedDeltaMs,
                    gameModeEnabledKeys = gameModeEnabledKeys,
                    onOpenOutputSwitcher = onOpenOutputSwitcher,
                    onSelectDevice = onSelectDevice
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Your Audio Deck",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            connectedList.size > 1 ->
                                "${connectedList.size} Connected · tap to inspect"
                            verticalDeviceLayout -> "Vertical list"
                            else -> "Swipe horizontally to compare"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable(onClick = onOpenOutputSwitcher)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Switch audio output",
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Switch",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleDeviceLayout,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                    ) {
                        Icon(
                            imageVector = if (verticalDeviceLayout) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                            contentDescription = "Switch device layout",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (verticalDeviceLayout) {
            items(deckDevices, key = { it.instanceId }) { device ->
                val isActiveOutput = snapshot.activeOutputId == device.instanceId ||
                    (snapshot.activeOutputId == null && snapshot.activeDeviceKey == device.deviceKey)
                val isLinked = !isActiveOutput && connectedList.any { it.instanceId == device.instanceId }
                val deckBattery = if (isActiveOutput) {
                    snapshot.activeDeviceBatteryPct ?: device.lastBatteryPct
                } else {
                    connectedList.firstOrNull { it.instanceId == device.instanceId }?.lastBatteryPct
                        ?: device.lastBatteryPct
                }
                val accumMs = (snapshot.deviceAccumulatedMs[device.instanceId]
                    ?: snapshot.deviceAccumulatedMs[device.deviceKey]
                    ?: snapshot.aggregates[device.deviceKey]?.totalDurationMs
                    ?: 0L) + if (isActiveOutput) liveDeltaMs else 0L
                val connectedMs = if (isActiveOutput || isLinked) {
                    (snapshot.deviceConnectedLiveMs[device.instanceId]
                        ?: snapshot.deviceConnectedLiveMs[device.deviceKey]
                        ?: 0L) + liveConnectedDeltaMs
                } else {
                    snapshot.deviceTotalConnectedMs[device.instanceId]
                        ?: snapshot.deviceTotalConnectedMs[device.deviceKey]
                        ?: accumMs
                }
                DeviceDeckCard(
                    device = device,
                    aggregate = snapshot.aggregates[device.deviceKey],
                    isActiveOutput = isActiveOutput,
                    isConnectedStandby = isLinked,
                    batteryPct = deckBattery,
                    connectedDurationMs = connectedMs,
                    accumulatedDurationMs = accumMs,
                    gameModeEnabled = gameModeEnabledKeys.contains(device.deviceKey),
                    onClick = { onSelectDevice(device) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(deckDevices, key = { it.instanceId }) { device ->
                        val isActiveOutput = snapshot.activeOutputId == device.instanceId ||
                            (snapshot.activeOutputId == null && snapshot.activeDeviceKey == device.deviceKey)
                        val isLinked = !isActiveOutput && connectedList.any { it.instanceId == device.instanceId }
                        val deckBattery = if (isActiveOutput) {
                            snapshot.activeDeviceBatteryPct ?: device.lastBatteryPct
                        } else {
                            connectedList.firstOrNull { it.instanceId == device.instanceId }?.lastBatteryPct
                                ?: device.lastBatteryPct
                        }
                        val accumMs = (snapshot.deviceAccumulatedMs[device.instanceId]
                            ?: snapshot.deviceAccumulatedMs[device.deviceKey]
                            ?: snapshot.aggregates[device.deviceKey]?.totalDurationMs
                            ?: 0L) + if (isActiveOutput) liveDeltaMs else 0L
                        val connectedMs = if (isActiveOutput || isLinked) {
                            (snapshot.deviceConnectedLiveMs[device.instanceId]
                                ?: snapshot.deviceConnectedLiveMs[device.deviceKey]
                                ?: 0L) + liveConnectedDeltaMs
                        } else {
                            snapshot.deviceTotalConnectedMs[device.instanceId]
                                ?: snapshot.deviceTotalConnectedMs[device.deviceKey]
                                ?: accumMs
                        }
                        DeviceDeckCard(
                            device = device,
                            aggregate = snapshot.aggregates[device.deviceKey],
                            isActiveOutput = isActiveOutput,
                            isConnectedStandby = isLinked,
                            batteryPct = deckBattery,
                            connectedDurationMs = connectedMs,
                            accumulatedDurationMs = accumMs,
                            gameModeEnabled = gameModeEnabledKeys.contains(device.deviceKey),
                            onClick = { onSelectDevice(device) },
                            modifier = Modifier.width(292.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun OutputSwitcherBar(
    routes: List<DeviceConfig>,
    connectedIds: Set<String>,
    activeOutputId: String?,
    onPickRoute: (String?) -> Unit,
    onOpenSwitcher: () -> Unit
) {
    val colors = LocalJoybeatColors.current
    val activeGreen = if (colors.isDarkSurface) Color(0xFF22C55E) else Color(0xFF16A34A)
    val activeGreenSoft = if (colors.isDarkSurface) Color(0xFF0E2A1A) else Color(0xFFDCFCE7)
    val connectedBlue = if (colors.isDarkSurface) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val connectedBlueSoft = if (colors.isDarkSurface) Color(0xFF11223F) else Color(0xFFDBEAFE)

    Surface(
        color = colors.surface,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.textPrimary)
                        .clickable(onClick = onOpenSwitcher)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Switch Output",
                        tint = colors.canvas,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Switch Output",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.canvas,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    items(routes, key = { it.instanceId }) { route ->
                        val isRouteActive = activeOutputId != null && route.instanceId == activeOutputId
                        val isRouteConnected = !isRouteActive && connectedIds.contains(route.instanceId)
                        val label = if (route.connectionType == AudioLogDb.CONN_WIRED) "Wired" else route.displayName

                        val chipBg = when {
                            isRouteActive -> activeGreenSoft
                            isRouteConnected -> connectedBlueSoft
                            else -> colors.surfaceAlt
                        }
                        val chipFg = when {
                            isRouteActive -> activeGreen
                            isRouteConnected -> connectedBlue
                            else -> colors.textSecondary
                        }
                        val chipBorder = when {
                            isRouteActive -> activeGreen.copy(alpha = 0.65f)
                            isRouteConnected -> connectedBlue.copy(alpha = 0.45f)
                            else -> colors.border
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    onPickRoute(if (route.connectionType == AudioLogDb.CONN_WIRED) null else route.displayName)
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isRouteActive) activeGreen else if (isRouteConnected) connectedBlue else colors.textMuted.copy(alpha = 0.45f))
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isRouteActive || isRouteConnected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = chipFg,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isRouteActive) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(activeGreen, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            } else if (isRouteConnected) {
                                Text(
                                    text = "Connected",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = connectedBlue,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedDevicesSection(
    connectedDevices: List<DeviceConfig>,
    activeOutputId: String?,
    activeBatteryPct: Int?,
    deviceAccumulatedMs: Map<String, Long>,
    deviceConnectedLiveMs: Map<String, Long>,
    liveDeltaMs: Long,
    liveConnectedDeltaMs: Long,
    gameModeEnabledKeys: Set<String>,
    onOpenOutputSwitcher: () -> Unit,
    onSelectDevice: (DeviceConfig) -> Unit
) {
    val colors = LocalJoybeatColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Connected",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${connectedDevices.size} Connected",
                        style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .background(colors.accentSoft, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "Switch",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenOutputSwitcher)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            connectedDevices.forEach { device ->
                val isActive = device.instanceId == activeOutputId
                val isWired = device.connectionType == AudioLogDb.CONN_WIRED
                val devAccent = deviceAccentFor(device.deviceKey, colors.isDarkSurface)
                val battery = if (isActive) activeBatteryPct ?: device.lastBatteryPct else device.lastBatteryPct
                val baseActiveDuration = deviceAccumulatedMs[device.instanceId]
                    ?: deviceAccumulatedMs[device.deviceKey]
                    ?: 0L
                val displayedActiveDuration = baseActiveDuration + if (isActive) liveDeltaMs else 0L
                val baseConnectedDuration = deviceConnectedLiveMs[device.instanceId]
                    ?: deviceConnectedLiveMs[device.deviceKey]
                    ?: 0L
                val displayedConnectedDuration = baseConnectedDuration + liveConnectedDeltaMs

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isActive) devAccent.softBg.copy(alpha = 0.42f) else colors.surfaceAlt,
                    border = BorderStroke(
                        width = if (isActive) 1.3.dp else 1.dp,
                        color = if (isActive) devAccent.primary.copy(alpha = 0.7f) else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(device) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FloatingDeviceArtwork(
                            device = device,
                            isActive = isActive,
                            size = 44.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = device.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isActive) "Active Output" else "Standby",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isActive) devAccent.onPrimary else colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(
                                            if (isActive) devAccent.primary else colors.surface,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                if (gameModeEnabledKeys.contains(device.deviceKey)) {
                                    GameModeMicroBadge()
                                }
                            }
                            AnimatedBatteryIndicator(
                                batteryPct = if (isWired) null else battery,
                                isWired = isWired,
                                isActive = isActive,
                                gameMode = false
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Connected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = AudioLogDb.formatDuration(displayedConnectedDuration),
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isActive) "Active" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) devAccent.primary else colors.textMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = AudioLogDb.formatDuration(displayedActiveDuration),
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                                    color = if (isActive) devAccent.primary else colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroFeaturedCard(
    device: DeviceConfig,
    isConnected: Boolean,
    batteryPct: Int?,
    volumePct: Int,
    lastRssiDbm: Int?,
    connectedLiveMs: Long,
    liveSessionMs: Long,
    accumulatedMs: Long,
    gameModeEnabled: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalJoybeatColors.current
    val devAccent = deviceAccentFor(device.deviceKey, colors.isDarkSurface)
    val isWired = device.connectionType == AudioLogDb.CONN_WIRED
    val cardBorderColor = when {
        gameModeEnabled -> Color(0xFF00F0FF).copy(alpha = 0.72f)
        isConnected -> devAccent.primary
        else -> devAccent.primary.copy(alpha = 0.28f)
    }

    Surface(
        shape = RoundedCornerShape(if (gameModeEnabled) 14.dp else 24.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (isConnected || gameModeEnabled) 1.5.dp else 1.dp,
            color = cardBorderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(116.dp)
                    .background(
                        if (gameModeEnabled) Color(0xFF0D121F) else devAccent.softBg.copy(alpha = 0.55f),
                        RoundedCornerShape(if (gameModeEnabled) 10.dp else 20.dp)
                    )
            ) {
                FloatingDeviceArtwork(
                    device = device,
                    isActive = isConnected || gameModeEnabled,
                    size = 104.dp
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .background(
                                color = if (isConnected) devAccent.softBg else colors.surfaceAlt,
                                shape = RoundedCornerShape(7.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        gameModeEnabled && isConnected -> Color(0xFF00F0FF)
                                        isConnected -> devAccent.primary
                                        else -> colors.textMuted
                                    }
                                )
                        )
                        Text(
                            text = if (isConnected) "Active Output" else "Standby",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isConnected) devAccent.primary else colors.textMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (gameModeEnabled) {
                        GameModeMicroBadge()
                    }
                }

                Text(
                    text = device.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "Tap for details & Game Mode",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Box(
                    modifier = Modifier
                        .background(colors.surfaceAlt, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    AnimatedBatteryIndicator(
                        batteryPct = if (isWired) null else batteryPct,
                        isWired = isWired,
                        isActive = isConnected,
                        gameMode = false
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isConnected) {
                        MetricBadge(text = "Connected ${AudioLogDb.formatDuration(connectedLiveMs)}")
                        MetricBadge(text = "Active ${AudioLogDb.formatDuration(liveSessionMs)}")
                    } else if (accumulatedMs > 0L) {
                        MetricBadge(text = "Active ${AudioLogDb.formatDuration(accumulatedMs)}")
                    }
                    MetricBadge(text = "Vol $volumePct%")
                    if (!isWired && lastRssiDbm != null) {
                        MetricBadge(text = SignalAnalyzer.bucketFromRssi(lastRssiDbm).label)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameModeMicroBadge() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .background(Color(0xFF0D121F), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.SportsEsports,
            contentDescription = "Game Mode",
            tint = Color(0xFF00F0FF),
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = "GAME",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color(0xFF22FF88),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MetricBadge(text: String) {
    val colors = LocalJoybeatColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.tabular(),
        color = colors.textSecondary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(colors.surfaceAlt, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceDeckCard(
    device: DeviceConfig,
    aggregate: DeviceAggregate?,
    isActiveOutput: Boolean,
    isConnectedStandby: Boolean,
    batteryPct: Int?,
    connectedDurationMs: Long,
    accumulatedDurationMs: Long,
    gameModeEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    val devAccent = deviceAccentFor(device.deviceKey, colors.isDarkSurface)
    val isWired = device.connectionType == AudioLogDb.CONN_WIRED
    val connects = aggregate?.connectCount ?: 0
    val drops = aggregate?.dropCount ?: 0
    val sessions = aggregate?.sessionCount ?: 0
    val firstSessionMs = aggregate?.firstSessionDurationMs ?: 0L
    val total24hMs = aggregate?.last24hDurationMs ?: 0L

    val signalDisplay = if (isWired) {
        SignalAnalyzer.WIRED_LABEL
    } else {
        SignalAnalyzer.formatSignalLabel(aggregate?.lastRssiDbm, isWired = false)
    }

    val borderCol = when {
        gameModeEnabled -> Color(0xFF00F0FF).copy(alpha = 0.65f)
        isActiveOutput -> devAccent.primary
        isConnectedStandby -> devAccent.primary.copy(alpha = 0.55f)
        else -> devAccent.primary.copy(alpha = 0.25f)
    }

    Surface(
        shape = RoundedCornerShape(if (gameModeEnabled) 12.dp else 22.dp),
        color = colors.surface,
        border = BorderStroke(
            width = if (isActiveOutput || gameModeEnabled) 1.5.dp else 1.dp,
            color = borderCol
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FloatingDeviceArtwork(
                    device = device,
                    isActive = isActiveOutput || isConnectedStandby || gameModeEnabled,
                    size = 70.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActiveOutput || isConnectedStandby || gameModeEnabled) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isActiveOutput) {
                                Text(
                                    text = "Active Output",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = devAccent.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(devAccent.primary, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            } else if (isConnectedStandby) {
                                Text(
                                    text = "Connected",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = devAccent.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .background(devAccent.softBg, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (gameModeEnabled) {
                                GameModeMicroBadge()
                            }
                        }
                    }
                    AnimatedBatteryIndicator(
                        batteryPct = if (isWired) null else batteryPct,
                        isWired = isWired,
                        isActive = isActiveOutput || isConnectedStandby,
                        gameMode = false
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border)
            )

            DeviceMetricRow(
                label = if (isActiveOutput || isConnectedStandby) "Connected (Live)" else "Connected",
                value = AudioLogDb.formatDuration(connectedDurationMs)
            )
            DeviceMetricRow(
                label = when {
                    isActiveOutput -> "Active (Live)"
                    isConnectedStandby -> "Active (Paused)"
                    else -> "Active"
                },
                value = AudioLogDb.formatDuration(accumulatedDurationMs)
            )
            DeviceMetricRow(label = "Connects", value = connects.toString())
            DeviceMetricRow(label = "Drops", value = drops.toString())
            DeviceMetricRow(label = "Sessions", value = sessions.toString())
            DeviceMetricRow(label = "Signal", value = signalDisplay)
            DeviceMetricRow(
                label = "First / 24h",
                value = "${AudioLogDb.formatDuration(firstSessionMs)} · ${AudioLogDb.formatDuration(total24hMs)}"
            )
        }
    }
}

@Composable
private fun DeviceMetricRow(label: String, value: String) {
    val colors = LocalJoybeatColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GraphsSection(
    snapshot: DashboardSnapshot,
    solarArc: SolarArcState
) {
    val colors = LocalJoybeatColors.current
    val todayBuckets = remember(snapshot.hourlyTodayMinutes, snapshot.hourlyMinutes24h) {
        if (snapshot.hourlyTodayMinutes.any { it > 0 }) snapshot.hourlyTodayMinutes else snapshot.hourlyMinutes24h
    }
    val plannerSlots = remember(todayBuckets) {
        val morning = todayBuckets.slice(5..11).sum()
        val afternoon = todayBuckets.slice(12..16).sum()
        val evening = todayBuckets.slice(17..20).sum()
        val night = todayBuckets.slice(21..23).sum() +
            todayBuckets.slice(0..4).sum()
        listOf(
            Triple("Morning", "5:00 AM – 12:00 PM", morning),
            Triple("Afternoon", "12:00 PM – 5:00 PM", afternoon),
            Triple("Evening", "5:00 PM – 9:00 PM", evening),
            Triple("Night", "9:00 PM – 5:00 AM", night)
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SolarArcCard(solar = solarArc)
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Listening Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "48h auto-delete",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier
                        .background(colors.surfaceAlt, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        item {
            Activity24hChart(
                hourlyMinutes = snapshot.hourlyTodayMinutes,
                hourlyByDevice = snapshot.hourlyTodayByDevice,
                total24hLabel = AudioLogDb.formatDuration(snapshot.todayDurationMs),
                title = "Today · 24h Activity",
                subtitle = "12 AM – 11:59 PM (local day)"
            )
        }

        item {
            Activity24hChart(
                hourlyMinutes = snapshot.hourlyYesterdayMinutes,
                hourlyByDevice = snapshot.hourlyYesterdayByDevice,
                total24hLabel = AudioLogDb.formatDuration(snapshot.yesterdayDurationMs),
                title = "Yesterday · 24h Activity",
                subtitle = "Previous day (within 48h window)"
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Listening planner",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Daily Listening Planner",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }

                    plannerSlots.forEach { (slot, window, mins) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = slot,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = window,
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = colors.textMuted
                                )
                            }
                            Text(
                                text = if (mins > 0) AudioLogDb.formatPlannerDuration(mins) else "No sessions",
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = if (mins > 0) colors.accent else colors.textMuted
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogsSection(
    logs: List<SessionLog>,
    liveDeltaMs: Long,
    liveConnectedDeltaMs: Long,
    totalConnected48hMs: Long,
    totalGameConnected48hMs: Long,
    deviceTotalConnectedMs: Map<String, Long>,
    deviceGameConnectedMs: Map<String, Long>,
    connectedCount: Int,
    connectedGameCount: Int,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    val colors = LocalJoybeatColors.current
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Activity, 1 = Game Mode
    val gameLogs = remember(logs) { logs.filter { it.gameModeActive } }
    val shownLogs = if (selectedSubTab == 1) gameLogs else logs
    val totalActiveDurationMs = remember(shownLogs, liveDeltaMs) {
        shownLogs.sumOf { log ->
            log.durationMs.coerceAtLeast(0L) + if (log.endMs == null) liveDeltaMs else 0L
        }
    }
    val baseTabConnectedMs = if (selectedSubTab == 1) totalGameConnected48hMs else totalConnected48hMs
    val tabLiveConnMultiplier = if (selectedSubTab == 1) connectedGameCount else connectedCount
    val totalTabConnectedMs = maxOf(
        totalActiveDurationMs,
        baseTabConnectedMs + if (tabLiveConnMultiplier > 0) liveConnectedDeltaMs * tabLiveConnMultiplier else 0L
    )
    val perDeviceTotals = remember(shownLogs, liveDeltaMs, liveConnectedDeltaMs, selectedSubTab, deviceTotalConnectedMs, deviceGameConnectedMs) {
        shownLogs
            .groupBy { it.deviceName.ifBlank { "Audio Device" } }
            .map { (name, items) ->
                val activeSum = items.sumOf { log ->
                    log.durationMs.coerceAtLeast(0L) + if (log.endMs == null) liveDeltaMs else 0L
                }
                val isLive = items.any { it.endMs == null }
                val key = items.first().deviceKey
                val connBase = if (selectedSubTab == 1) {
                    deviceGameConnectedMs[key] ?: 0L
                } else {
                    deviceTotalConnectedMs[key] ?: 0L
                }
                val connSum = maxOf(activeSum, connBase + if (isLive) liveConnectedDeltaMs else 0L)
                Triple(name, Pair(connSum, activeSum), Pair(isLive, key))
            }
            .sortedByDescending { it.second.first }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedSubTab == 1) "Game Mode Logs" else "Activity History",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = "48h auto-delete",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier
                        .background(colors.surfaceAlt, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Sub-tabs: Activity | Game Mode
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LogsSubTabButton(
                    label = "Activity",
                    count = logs.size,
                    selected = selectedSubTab == 0,
                    isGameTab = false,
                    onClick = { selectedSubTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                LogsSubTabButton(
                    label = "Game Mode",
                    count = gameLogs.size,
                    selected = selectedSubTab == 1,
                    isGameTab = true,
                    onClick = { selectedSubTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Dual-timer summary banner: Connected vs. Active Output totals
        item {
            Surface(
                shape = RoundedCornerShape(if (selectedSubTab == 1) 12.dp else 16.dp),
                color = if (selectedSubTab == 1) Color(0xFF0D121F) else colors.surface,
                border = BorderStroke(
                    1.dp,
                    if (selectedSubTab == 1) Color(0xFF00F0FF).copy(alpha = 0.45f) else colors.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (selectedSubTab == 1) "Connected (Game)" else "Total Connected",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedSubTab == 1) Color(0xFF9FB6CC) else colors.textMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = AudioLogDb.formatDuration(totalTabConnectedMs),
                            style = MaterialTheme.typography.titleMedium.tabular().copy(fontWeight = FontWeight.Bold),
                            color = if (selectedSubTab == 1) Color(0xFF00F0FF) else colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (selectedSubTab == 1) "Active (Game)" else "Total Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedSubTab == 1) Color(0xFF9FB6CC) else colors.textMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = AudioLogDb.formatDuration(totalActiveDurationMs),
                            style = MaterialTheme.typography.titleMedium.tabular().copy(fontWeight = FontWeight.Bold),
                            color = if (selectedSubTab == 1) Color(0xFF22FF88) else colors.accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Per-device dual-timer breakdown (Connected vs. Active Output) under BOTH Activity & Game Mode tabs
        if (perDeviceTotals.isNotEmpty()) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    perDeviceTotals.forEach { (name, pairMs, meta) ->
                        val (connSumMs, activeSumMs) = pairMs
                        val (isLive, key) = meta
                        val devAccent = deviceAccentFor(key, colors.isDarkSurface)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .background(
                                    color = if (selectedSubTab == 1) Color(0xFF0D121F) else colors.surface,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (selectedSubTab == 1) Color(0xFF00F0FF) else devAccent.primary)
                                )
                                Text(
                                    text = name + if (isLive) " •" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selectedSubTab == 1) Color(0xFFD6EAFF) else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Connected ${AudioLogDb.formatDuration(connSumMs)} · Active ${AudioLogDb.formatDuration(activeSumMs)}",
                                style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Medium),
                                color = if (selectedSubTab == 1) Color(0xFF22FF88) else devAccent.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        if (shownLogs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (selectedSubTab == 1) {
                                "No Game Mode sessions yet"
                            } else {
                                "No listening sessions yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (selectedSubTab == 1) {
                                "Tap any device card and toggle Game Mode ON to tag gaming sessions here automatically."
                            } else {
                                "Connect your Bluetooth headphones or plug in your Makpower earphone. Real sessions appear here automatically and clear after 48 hours."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                }
            }
        } else {
            val groupedLogs = shownLogs
                .sortedByDescending { it.startMs }
                .groupBy { AudioLogDb.dateGroupHeader(it.startMs) }
            groupedLogs.forEach { (dateHeader, dayLogs) ->
                item(key = "hdr_$dateHeader") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (selectedSubTab == 1) Color(0xFF00F0FF) else colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.dp)
                                .background(
                                    if (selectedSubTab == 1) Color(0xFF00F0FF).copy(alpha = 0.25f) else colors.border
                                )
                        )
                        Text(
                            text = "${dayLogs.size}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = colors.textMuted
                        )
                    }
                }
                items(dayLogs, key = { it.id }) { log ->
                    EditorialLogCard(log = log)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun LogsSubTabButton(
    label: String,
    count: Int,
    selected: Boolean,
    isGameTab: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    val bg = when {
        selected && isGameTab -> Color(0xFF0D121F)
        selected -> colors.textPrimary
        else -> colors.surface
    }
    val border = when {
        selected && isGameTab -> Color(0xFF00F0FF).copy(alpha = 0.78f)
        selected -> colors.textPrimary
        else -> colors.border
    }
    val fg = when {
        selected && isGameTab -> Color(0xFF00F0FF)
        selected -> colors.canvas
        else -> colors.textSecondary
    }
    val countColor = when {
        selected && isGameTab -> Color(0xFF22FF88)
        selected -> colors.canvas.copy(alpha = 0.78f)
        else -> colors.textMuted
    }

    Surface(
        shape = RoundedCornerShape(if (isGameTab && selected) 10.dp else 14.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.3.dp else 1.dp, border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isGameTab) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                color = countColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun EditorialLogCard(log: SessionLog) {
    val colors = LocalJoybeatColors.current
    val isActive = log.endMs == null
    val isUnknown = !log.isKnown || log.deviceKey == AudioLogDb.KEY_UNKNOWN
    val isWired = log.connectionType == AudioLogDb.CONN_WIRED
    val devAccent = deviceAccentFor(log.deviceKey, colors.isDarkSurface)

    val statusText = when {
        isUnknown -> "Unknown alert"
        isActive -> "Active"
        else -> SignalAnalyzer.formatDropReasonLabel(log.disconnectReasonProxy)
    }
    val statusBg = when {
        isUnknown -> devAccent.softBg
        isActive -> devAccent.primary
        else -> devAccent.softBg
    }
    val statusFg = when {
        isUnknown -> devAccent.primary
        isActive -> devAccent.onPrimary
        else -> devAccent.primary
    }

    Surface(
        shape = RoundedCornerShape(if (log.gameModeActive) 12.dp else 20.dp),
        color = colors.surface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                log.gameModeActive -> Color(0xFF00F0FF).copy(alpha = 0.55f)
                isUnknown -> colors.textPrimary.copy(alpha = 0.35f)
                else -> devAccent.primary.copy(alpha = 0.28f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (log.gameModeActive) Color(0xFF00F0FF) else devAccent.primary)
                    )
                    Text(
                        text = if (isUnknown) "Srikn, this is not your device" else log.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (log.gameModeActive) {
                        GameModeMicroBadge()
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusFg,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .background(statusBg, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = AudioLogDb.formatTimestamp(log.startMs),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colors.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Connected: ${AudioLogDb.formatDuration(maxOf(log.durationMs, log.connectedDurationMs))}",
                        style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Active: ${AudioLogDb.formatDuration(log.durationMs)}",
                        style = MaterialTheme.typography.labelMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
                        color = if (isActive) devAccent.primary else colors.textPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedBatteryIndicator(
                    batteryPct = if (isWired) null else log.batteryPct,
                    isWired = isWired,
                    isActive = isActive,
                    gameMode = false
                )
                Text(
                    text = "Vol ${log.avgVolumePct}% · ${
                        when {
                            isWired -> if (isActive) SignalAnalyzer.WIRED_LABEL else SignalAnalyzer.NOT_CONNECTED_LABEL
                            log.lastRssiDbm != null -> SignalAnalyzer.formatSignalLabel(log.lastRssiDbm, isWired = false, isConnected = true)
                            isActive -> SignalAnalyzer.RSSI_UNAVAILABLE_OEM
                            else -> SignalAnalyzer.NOT_CONNECTED_LABEL
                        }
                    }",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiagnosticsSection(
    permissions: PermissionSnapshot,
    volumePct: Int,
    serviceRunning: Boolean,
    onRequestBluetooth: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestOverlay: () -> Unit,
    onToggleService: () -> Unit
) {
    val colors = LocalJoybeatColors.current

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "Permissions & System Health",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.Bluetooth,
                title = "Bluetooth Access & Scan",
                subtitle = "Detects your headphones, battery percentage, and signal strength without tracking your location.",
                granted = permissions.bluetoothGranted && permissions.bluetoothScanGranted,
                statusText = when {
                    !permissions.bluetoothGranted -> "Permission needed"
                    !permissions.bluetoothEnabled -> "Bluetooth is off"
                    else -> "Ready"
                },
                actionLabel = if (!permissions.bluetoothGranted || !permissions.bluetoothScanGranted) {
                    "Allow Bluetooth"
                } else if (!permissions.bluetoothEnabled) {
                    "Turn On Bluetooth"
                } else {
                    null
                },
                onAction = {
                    if (!permissions.bluetoothGranted || !permissions.bluetoothScanGranted) {
                        onRequestBluetooth()
                    } else {
                        onRequestEnableBluetooth()
                    }
                }
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifications",
                subtitle = "Keeps Joybeat active in the background and delivers connect/disconnect alerts when overlay is off.",
                granted = permissions.notificationsGranted,
                statusText = if (permissions.notificationsGranted) "Allowed" else "Needed",
                actionLabel = if (!permissions.notificationsGranted) "Allow Notifications" else null,
                onAction = onRequestNotifications
            )
        }

        item {
            PermissionCard(
                icon = Icons.Rounded.Layers,
                title = "Screen Pop-Up Overlay",
                subtitle = "Shows the animated headphone pop-up card over other apps when you connect or disconnect.",
                granted = permissions.overlayGranted,
                statusText = if (permissions.overlayGranted) "Allowed" else "Needed",
                actionLabel = if (!permissions.overlayGranted) "Allow Overlay" else null,
                onAction = onRequestOverlay
            )
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Live volume",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Current Media Volume",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "$volumePct%",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = colors.accent
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Device recognition",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Smart Device Memory",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                    }
                    Text(
                        text = "Remembers your OnePlus Buds Pro 3, Zebronics Zeb-Thunder, and Makpower headset automatically—even if you rename them in phone settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )

                    OutlinedButton(
                        onClick = onToggleService,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (serviceRunning) "Stop Background Monitor" else "Start Background Monitor",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    statusText: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    val colors = LocalJoybeatColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, if (granted) colors.border else colors.warning.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .background(
                                if (granted) colors.accentSoft else colors.warningSoft,
                                RoundedCornerShape(12.dp)
                            )
                    ) {
                        Icon(
                            imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                            contentDescription = title,
                            tint = if (granted) colors.accent else colors.warning,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) colors.accent else colors.warning,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .background(
                            if (granted) colors.accentSoft else colors.warningSoft,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )

            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.textPrimary,
                        contentColor = colors.canvas
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

/**
 * Compact bottom half-card flash popup in crisp Day/Night black-and-white palette.
 * Slides up smoothly from the bottom edge on BOTH connect and disconnect.
 */
@Composable
private fun InAppFlashPopup(
    event: OverlayEvent,
    onDismiss: () -> Unit
) {
    val colors = LocalJoybeatColors.current
    val isDark = colors.isDarkSurface
    val cardBg = if (isDark) Color(0xFF0B0B0D) else Color.White
    val inkPrimary = if (isDark) Color.White else Color.Black
    val inkSecondary = if (isDark) Color(0xFFB8B8C2) else Color(0xFF52525B)
    val baseDivider = if (isDark) Color(0xFF2A2A30) else Color(0xFFE5E5EA)
    val isWired = event.device.connectionType == AudioLogDb.CONN_WIRED
    val devAccent = deviceAccentFor(
        if (event.isUnknown) AudioLogDb.KEY_UNKNOWN else event.device.deviceKey,
        isDark
    )

    val borderCol = if (event.isUnknown) {
        baseDivider
    } else {
        devAccent.primary.copy(alpha = if (isDark) 0.45f else 0.38f)
    }
    val solidBadge = event.isUnknown || event.isConnected
    val badgeBg = if (solidBadge) devAccent.primary else devAccent.softBg
    val badgeFg = if (solidBadge) devAccent.onPrimary else devAccent.primary

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = cardBg,
        shadowElevation = 18.dp,
        border = BorderStroke(1.2.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = false, onClick = {})
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(baseDivider)
            )

            Text(
                text = when {
                    event.isUnknown -> "Unknown Device"
                    event.isConnected -> "Connected"
                    else -> "Disconnected"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = badgeFg,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .background(badgeBg, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (event.isUnknown) {
                        "Srikn, this is not your device"
                    } else {
                        event.device.displayName
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = inkPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (event.isUnknown && event.device.displayName.isNotBlank()) {
                        event.device.displayName
                    } else {
                        event.device.subtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (event.isUnknown) {
                UnknownRadarPulse(size = 112.dp)
            } else {
                FloatingDeviceArtwork(
                    device = event.device,
                    isActive = event.isConnected,
                    size = 122.dp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(baseDivider)
            )

            if (event.isConnected) {
                val batterySummary = AudioLogDb.formatBatteryLabel(
                    batteryPct = event.batteryPct,
                    isWired = isWired
                )
                Text(
                    text = "$batterySummary · Volume ${event.volumePct}%",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = inkPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = SignalAnalyzer.formatSignalDetailed(
                        event.rssiDbm,
                        event.proximityTrend,
                        isWired = isWired
                    ),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = inkSecondary,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = "Session ${AudioLogDb.formatDuration(event.sessionDurationMs)} · ${SignalAnalyzer.formatDropReasonLabel(event.disconnectReason)}",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = inkPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isWired) {
                        SignalAnalyzer.WIRED_LABEL
                    } else {
                        "Last signal: ${SignalAnalyzer.formatSignalLabel(event.rssiDbm, isWired = false)}"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = inkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = devAccent.primary,
                    contentColor = devAccent.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
