package com.joybeat.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joybeat.app.AudioLogDb
import com.joybeat.app.DeviceAggregate
import com.joybeat.app.DeviceConfig
import com.joybeat.app.SessionLog
import com.joybeat.app.SignalAnalyzer
import com.joybeat.app.ui.components.AnimatedBatteryIndicator
import com.joybeat.app.ui.components.FloatingDeviceArtwork
import com.joybeat.app.ui.theme.LocalJoybeatColors
import com.joybeat.app.ui.theme.deviceAccentFor
import com.joybeat.app.ui.theme.tabular

/**
 * Dedicated zoom-in Device Details screen with continuous gentle floating hero artwork
 * and a per-device Gaming Mode switch that transforms the aesthetic into an obsidian
 * tactical theme with electric cyan, violet, and acid-mint glow (no flat gold).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceDetailsScreen(
    device: DeviceConfig,
    aggregate: DeviceAggregate?,
    activeSession: SessionLog?,
    isConnected: Boolean,
    volumePct: Int,
    batteryPct: Int?,
    gameModeEnabled: Boolean,
    onBack: () -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onOpenSoundPanel: () -> Unit,
    isConnectedElsewhere: Boolean = false,
    onOpenOutputSwitcher: () -> Unit = {},
    accumulatedDurationMs: Long = 0L,
    liveDeltaMs: Long = 0L,
    connectedDurationMs: Long = 0L,
    totalConnectedDurationMs: Long = 0L,
    liveConnectedDeltaMs: Long = 0L,
    routeChips: List<DeviceConfig> = emptyList(),
    activeOutputId: String? = null,
    connectedIds: Set<String> = emptySet(),
    onPickOutputRoute: (String?) -> Unit = { onOpenOutputSwitcher() },
    monitoringActive: Boolean = true,
    isPlaybackActive: Boolean = false,
    rssiStatusLabel: String = SignalAnalyzer.NOT_CONNECTED_LABEL
) {
    val colors = LocalJoybeatColors.current
    val isWired = device.connectionType == AudioLogDb.CONN_WIRED
    val devAccent = deviceAccentFor(device.deviceKey, colors.isDarkSurface)

    // True Gaming Mode palette: obsidian chassis + neon electric cyan / violet / acid-mint
    val neonCyan = Color(0xFF00F0FF)
    val neonViolet = Color(0xFF8B5CF6)
    val neonMint = Color(0xFF22FF88)
    val gamingBg = Color(0xFF070A12)
    val gamingCard = Color(0xFF0D121F)
    val gamingCardAlt = Color(0xFF12192B)

    val screenBg by animateColorAsState(
        targetValue = if (gameModeEnabled) gamingBg else colors.canvas,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "detailBg"
    )
    val cardBg by animateColorAsState(
        targetValue = if (gameModeEnabled) gamingCard else colors.surface,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "detailCardBg"
    )
    val subtleBg by animateColorAsState(
        targetValue = if (gameModeEnabled) gamingCardAlt else colors.surfaceAlt,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "detailSubtleBg"
    )
    val textPrimary by animateColorAsState(
        targetValue = if (gameModeEnabled) Color(0xFFF3FAFF) else colors.textPrimary,
        animationSpec = tween(300),
        label = "detailTextPrimary"
    )
    val textSecondary by animateColorAsState(
        targetValue = if (gameModeEnabled) Color(0xFF9FB6CC) else colors.textMuted,
        animationSpec = tween(300),
        label = "detailTextSecondary"
    )

    val cornerRadius = if (gameModeEnabled) 10.dp else 22.dp
    val accentPrimary = if (gameModeEnabled) neonCyan else devAccent.primary
    val accentBorder = if (gameModeEnabled) neonCyan.copy(alpha = 0.58f) else devAccent.primary.copy(alpha = 0.30f)

    val haptic = LocalHapticFeedback.current

    // Choreographed anime/sci-fi Game Mode power-up sequence (~750ms boot + 900ms callout settle)
    // keyed by boostTriggerId so EVERY click replays cleanly.
    val bootMs = remember { Animatable(900f) }
    val collapseProgress = remember { Animatable(0f) }
    var boostTriggerId by remember(device.deviceKey) { mutableStateOf(0) }
    var lastGameModeState by remember(device.deviceKey) { mutableStateOf(gameModeEnabled) }
    var isCollapsing by remember(device.deviceKey) { mutableStateOf(false) }

    LaunchedEffect(gameModeEnabled) {
        if (gameModeEnabled && !lastGameModeState) {
            isCollapsing = false
            collapseProgress.snapTo(0f)
            boostTriggerId += 1
        } else if (!gameModeEnabled && lastGameModeState) {
            isCollapsing = true
            collapseProgress.snapTo(0f)
            collapseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            )
            isCollapsing = false
        }
        lastGameModeState = gameModeEnabled
    }

    LaunchedEffect(boostTriggerId) {
        if (boostTriggerId > 0 && gameModeEnabled) {
            bootMs.snapTo(0f)
            bootMs.animateTo(
                targetValue = 900f,
                animationSpec = tween(durationMillis = 900, easing = LinearEasing)
            )
        }
    }

    val tMs = if (gameModeEnabled && boostTriggerId > 0) bootMs.value else 900f
    // Phase 1 (0–180ms): Diagonal neon scan/slash wipe + brief border surge
    val slashPhase = ((tMs - 0f) / 180f).coerceIn(0f, 1f)
    val slashActive = gameModeEnabled && boostTriggerId > 0 && tMs in 0f..220f
    // Phase 2 (150–420ms): Corner brackets snap inward from outside + reticle spins fast and settles
    val rawBracketT = ((tMs - 150f) / 270f).coerceIn(0f, 1f)
    val bracketSnap = 1f - (1f - rawBracketT) * (1f - rawBracketT) * (1f - rawBracketT) // cubic ease-out
    val bootReticleSpin = if (boostTriggerId > 0 && tMs < 460f) {
        val r = (tMs / 460f).coerceIn(0f, 1f)
        val eased = 1f - (1f - r) * (1f - r) * (1f - r)
        (1f - eased) * -540f
    } else {
        0f
    }
    // Phase 3 (200–650ms): Two expanding shockwave pulse rings behind artwork
    val shock1T = ((tMs - 200f) / 320f).coerceIn(0f, 1f)
    val shock1Active = gameModeEnabled && boostTriggerId > 0 && tMs in 200f..520f
    val shock2T = ((tMs - 320f) / 330f).coerceIn(0f, 1f)
    val shock2Active = gameModeEnabled && boostTriggerId > 0 && tMs in 320f..650f
    // Phase 4 (0–900ms): Impact callout ("GAME MODE LOCKED" / "BOOST ENGAGED") with 1.15 -> 1.0 scale punch
    val calloutActive = gameModeEnabled && boostTriggerId > 0 && tMs < 900f
    val calloutScale = if (tMs < 180f) {
        1.15f - (tMs / 180f) * 0.15f
    } else {
        1f
    }
    val calloutAlpha = when {
        tMs < 80f -> (tMs / 80f)
        tMs > 680f -> 1f - ((tMs - 680f) / 220f)
        else -> 1f
    }.coerceIn(0f, 1f)

    // Softer reverse collapse on toggle OFF
    val collapseT = collapseProgress.value
    val heroScalePunch = when {
        slashActive -> {
            if (slashPhase < 0.4f) 1f + (slashPhase / 0.4f) * 0.045f
            else 1.045f - ((slashPhase - 0.4f) / 0.6f) * 0.045f
        }
        isCollapsing -> 1f - kotlin.math.sin(collapseT * Math.PI).toFloat() * 0.02f
        else -> 1f
    }
    val burstFlashAlpha = if (slashActive) (1f - slashPhase).coerceIn(0f, 1f) else 0f
    val showBoostBanner = calloutActive

    // Continuous subtle floating rhythm + Anime HUD reticle rotation (pauses cleanly when monitoring is paused).
    val heroTransition = rememberInfiniteTransition(label = "details_hero_float")
    val animCardFloatY by heroTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cardFloatY"
    )
    val animGlowPulse by heroTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val animScanShift by heroTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanShift"
    )
    val animReticleAngle by heroTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reticleAngle"
    )

    val cardFloatY = if (monitoringActive) animCardFloatY else 0f
    val glowPulse = if (monitoringActive) animGlowPulse else 0.34f
    val scanShift = if (monitoringActive) animScanShift else 0.25f
    val reticleAngle = if (monitoringActive) animReticleAngle else 0f

    val isAnyConnected = isConnected || isConnectedElsewhere
    val liveRssi = if (isConnected && !isWired) activeSession?.lastRssiDbm else null
    val signalText = when {
        !isAnyConnected -> SignalAnalyzer.NOT_CONNECTED_LABEL
        isWired -> SignalAnalyzer.WIRED_LABEL
        liveRssi != null -> SignalAnalyzer.formatSignalDetailed(
            liveRssi,
            activeSession?.proximityTrend,
            isWired = false,
            isConnected = true
        )
        isConnected && rssiStatusLabel.isNotBlank() && rssiStatusLabel != SignalAnalyzer.NOT_CONNECTED_LABEL -> rssiStatusLabel
        else -> SignalAnalyzer.RSSI_UNAVAILABLE_OEM
    }

    val effectiveLiveDeltaMs = if (monitoringActive && isConnected && isPlaybackActive) liveDeltaMs.coerceAtLeast(0L) else 0L
    val effectiveConnDeltaMs = if (monitoringActive && isAnyConnected) liveConnectedDeltaMs.coerceAtLeast(0L) else 0L
    val liveConnectedTimerMs = connectedDurationMs.coerceAtLeast(0L) + effectiveConnDeltaMs
    val liveSessionDurationMs = (activeSession?.durationMs ?: 0L) + effectiveLiveDeltaMs
    val totalAccumulatedMs = maxOf(
        accumulatedDurationMs,
        aggregate?.totalDurationMs ?: 0L,
        activeSession?.durationMs ?: 0L
    ) + effectiveLiveDeltaMs
    val totalConnectedAccumulatedMs = maxOf(
        totalConnectedDurationMs,
        liveConnectedTimerMs,
        totalAccumulatedMs
    )
    val effectiveBattery = if (isWired) null else (batteryPct ?: activeSession?.batteryPct ?: device.lastBatteryPct)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .clickable(enabled = false, onClick = {})
    ) {
        // Subtle ambient tactical neon glow backdrop + device-accent tint & crisp 220ms entry scanline wipe
        if (gameModeEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to devAccent.primary.copy(alpha = 0.24f * glowPulse),
                        0.45f to neonCyan.copy(alpha = 0.14f * glowPulse),
                        0.75f to neonViolet.copy(alpha = 0.08f * glowPulse),
                        1.0f to Color.Transparent,
                        center = Offset(size.width * 0.5f, size.height * 0.24f),
                        radius = size.width * 0.78f
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(size.width * 0.5f, size.height * 0.24f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to neonMint.copy(alpha = 0.11f * glowPulse),
                        1.0f to Color.Transparent,
                        center = Offset(size.width * 0.85f, size.height * 0.82f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.85f, size.height * 0.82f)
                )
                // Moving tactical scanline (freezes cleanly when monitoring is paused)
                val scanY = size.height * scanShift
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.5f to devAccent.primary.copy(alpha = if (monitoringActive) 0.26f else 0.08f),
                        1.0f to Color.Transparent
                    ),
                    start = Offset(0f, scanY),
                    end = Offset(size.width, scanY),
                    strokeWidth = 1.5.dp.toPx()
                )
                // Phase 1 (0–180ms): Diagonal neon scan/slash wipe + speed-lines sweeping across the overlay
                if (slashActive) {
                    val fade = (1f - slashPhase).coerceIn(0f, 1f)
                    val slashX = -size.width * 0.25f + (size.width * 1.55f) * slashPhase
                    val lineColors = listOf(neonCyan, Color.White, devAccent.primary, neonMint, neonViolet)
                    for (i in 0 until 12) {
                        val yBase = size.height * (0.04f + i * 0.082f)
                        val len = size.width * (0.34f + (i % 3) * 0.16f)
                        val offsetShift = ((i * 53) % 100) / 100f * size.width * 0.4f
                        val startX = slashX - len * 0.5f + offsetShift - size.width * 0.2f
                        val slope = -len * 0.34f
                        val lColor = lineColors[i % lineColors.size].copy(alpha = (0.35f + (i % 3) * 0.18f) * fade)
                        drawLine(
                            color = lColor,
                            start = Offset(startX, yBase + slope * -0.5f),
                            end = Offset(startX + len, yBase + slope * 0.5f),
                            strokeWidth = if (i % 3 == 0) 3.dp.toPx() else 1.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    // Primary razor neon slash crossing bottom-left -> top-right
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                neonCyan.copy(alpha = 0.88f * fade),
                                Color.White.copy(alpha = 0.96f * fade),
                                devAccent.primary.copy(alpha = 0.82f * fade),
                                Color.Transparent
                            ),
                            start = Offset(slashX - size.width * 0.45f, size.height * 0.85f),
                            end = Offset(slashX + size.width * 0.45f, size.height * 0.05f)
                        ),
                        start = Offset(slashX - size.width * 0.45f, size.height * 0.85f),
                        end = Offset(slashX + size.width * 0.45f, size.height * 0.05f),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Secondary violet counter-slash
                    drawLine(
                        color = neonViolet.copy(alpha = 0.65f * fade),
                        start = Offset(slashX - size.width * 0.35f, size.height * 0.95f),
                        end = Offset(slashX + size.width * 0.35f, size.height * 0.18f),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Phase 4 (0–900ms): Impact callout ("GAME MODE LOCKED" / "BOOST ENGAGED") with 1.15 -> 1.0 scale punch
        if (calloutActive) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 66.dp, start = 20.dp, end = 20.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = calloutScale
                        scaleY = calloutScale
                        alpha = calloutAlpha
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF041A24).copy(alpha = 0.96f),
                                neonCyan.copy(alpha = 0.36f),
                                devAccent.primary.copy(alpha = 0.34f),
                                Color(0xFF041A24).copy(alpha = 0.96f)
                            )
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (tMs < 360f) "GAME MODE LOCKED" else "BOOST ENGAGED",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.8.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(if (gameModeEnabled) 8.dp else 12.dp))
                        .background(cardBg)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (gameModeEnabled) "TACTICAL PROFILE" else "DEVICE DETAILS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .background(
                            if (gameModeEnabled) neonMint.copy(alpha = 0.16f) else subtleBg,
                            RoundedCornerShape(if (gameModeEnabled) 6.dp else 10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = when {
                            gameModeEnabled -> "GAME"
                            isConnected -> "OUTPUT"
                            isConnectedElsewhere -> "LINKED"
                            else -> "IDLE"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = when {
                            gameModeEnabled -> neonMint
                            isConnected -> devAccent.primary
                            isConnectedElsewhere -> textPrimary
                            else -> textSecondary
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Hero card with continuous gentle floating effect + single device artwork
                item {
                    val heroBorderBrush = if (gameModeEnabled) {
                        if (slashActive) {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.94f * burstFlashAlpha + 0.06f),
                                    neonCyan,
                                    neonMint
                                )
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(
                                    neonCyan.copy(alpha = glowPulse),
                                    neonViolet.copy(alpha = 0.72f),
                                    neonMint.copy(alpha = glowPulse * 0.9f)
                                )
                            )
                        }
                    } else {
                        Brush.linearGradient(
                            colors = listOf(accentBorder, accentBorder)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(if (gameModeEnabled) 10.dp else 26.dp),
                        color = cardBg,
                        border = BorderStroke(
                            if (slashActive) 2.5.dp else if (gameModeEnabled) 1.5.dp else 1.dp,
                            heroBorderBrush
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationY = cardFloatY.dp.toPx()
                                scaleX = heroScalePunch
                                scaleY = heroScalePunch
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                gameModeEnabled -> neonMint
                                                isConnected -> devAccent.primary
                                                isConnectedElsewhere -> accentPrimary.copy(alpha = 0.55f)
                                                else -> textSecondary
                                            }
                                        )
                                )
                                Text(
                                    text = when {
                                        gameModeEnabled && isConnected -> "ACTIVE OUTPUT · GAMING"
                                        gameModeEnabled && isConnectedElsewhere -> "CONNECTED · STANDBY"
                                        gameModeEnabled -> "LOW-LATENCY TAG READY"
                                        isConnected -> "Active Output"
                                        isConnectedElsewhere -> "Connected · Standby"
                                        else -> "Standby"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = if (gameModeEnabled) 0.8.sp else 0.sp
                                    ),
                                    color = if (gameModeEnabled) neonCyan else if (isConnected) devAccent.primary else textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (gameModeEnabled) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .background(
                                            if (showBoostBanner) neonCyan.copy(alpha = 0.24f) else Color(0xFF0A2430),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = "Boost Engaged",
                                        tint = if (showBoostBanner) Color.White else neonMint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (showBoostBanner) "BOOST ENGAGED · GAME MODE ON" else "BOOST ENGAGED",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.1.sp
                                        ),
                                        color = if (showBoostBanner) Color.White else neonCyan,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(190.dp)
                            ) {
                                if (gameModeEnabled || isCollapsing) {
                                    // Rotating Anime HUD reticle ring + dual shockwave pulse rings + snapping corner brackets
                                    val hudAlpha = if (isCollapsing) (1f - collapseT).coerceIn(0f, 1f) else 1f
                                    val effectiveSpin = reticleAngle + bootReticleSpin
                                    val bracketOutwardPx = if (isCollapsing) {
                                        collapseT * 16f
                                    } else {
                                        (1f - bracketSnap) * 18f
                                    }
                                    val ringScale = if (isCollapsing) (1f - collapseT * 0.14f) else 1f
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val center = Offset(cx, cy)
                                        val outerR = size.minDimension * 0.47f * ringScale
                                        val innerR = size.minDimension * 0.39f * ringScale

                                        // Phase 3 (200–650ms): Two expanding shockwave pulse rings tinted to device accent
                                        if (shock1Active) {
                                            val r1 = size.minDimension * (0.28f + shock1T * 0.42f)
                                            drawCircle(
                                                color = devAccent.primary.copy(alpha = (1f - shock1T) * 0.85f),
                                                radius = r1,
                                                center = center,
                                                style = Stroke(width = (3.5f * (1f - shock1T) + 1f).dp.toPx())
                                            )
                                        }
                                        if (shock2Active) {
                                            val r2 = size.minDimension * (0.24f + shock2T * 0.46f)
                                            drawCircle(
                                                color = neonCyan.copy(alpha = (1f - shock2T) * 0.72f),
                                                radius = r2,
                                                center = center,
                                                style = Stroke(width = (2.8f * (1f - shock2T) + 0.8f).dp.toPx())
                                            )
                                        }

                                        // Soft device-accent glow halo
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                0.0f to devAccent.primary.copy(alpha = 0.34f * glowPulse * hudAlpha),
                                                0.62f to neonCyan.copy(alpha = 0.14f * glowPulse * hudAlpha),
                                                1.0f to Color.Transparent,
                                                center = center,
                                                radius = outerR
                                            ),
                                            radius = outerR,
                                            center = center
                                        )

                                        // Outer segmented rotating reticle ring (spins fast during boot, then settles)
                                        rotate(degrees = effectiveSpin, pivot = center) {
                                            drawCircle(
                                                color = devAccent.primary.copy(alpha = 0.36f * hudAlpha),
                                                radius = outerR,
                                                center = center,
                                                style = Stroke(
                                                    width = 1.2.dp.toPx(),
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                                                )
                                            )
                                            drawArc(
                                                color = neonCyan.copy(alpha = 0.88f * hudAlpha),
                                                startAngle = -20f,
                                                sweepAngle = 56f,
                                                useCenter = false,
                                                topLeft = Offset(cx - outerR, cy - outerR),
                                                size = Size(outerR * 2f, outerR * 2f),
                                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                            drawArc(
                                                color = devAccent.primary.copy(alpha = 0.92f * hudAlpha),
                                                startAngle = 160f,
                                                sweepAngle = 56f,
                                                useCenter = false,
                                                topLeft = Offset(cx - outerR, cy - outerR),
                                                size = Size(outerR * 2f, outerR * 2f),
                                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                        }

                                        // Counter-rotating inner tactical ring
                                        rotate(degrees = -effectiveSpin * 1.4f, pivot = center) {
                                            drawArc(
                                                color = neonViolet.copy(alpha = 0.68f * hudAlpha),
                                                startAngle = 50f,
                                                sweepAngle = 44f,
                                                useCenter = false,
                                                topLeft = Offset(cx - innerR, cy - innerR),
                                                size = Size(innerR * 2f, innerR * 2f),
                                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                            drawArc(
                                                color = neonMint.copy(alpha = 0.68f * hudAlpha),
                                                startAngle = 230f,
                                                sweepAngle = 44f,
                                                useCenter = false,
                                                topLeft = Offset(cx - innerR, cy - innerR),
                                                size = Size(innerR * 2f, innerR * 2f),
                                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                        }

                                        // Phase 2 (150–420ms): 4 corner HUD brackets snap inward from outside to lock on
                                        val bLen = 14.dp.toPx()
                                        val pad = 4.dp.toPx() - bracketOutwardPx.dp.toPx()
                                        val bColor = devAccent.primary.copy(alpha = 0.90f * hudAlpha)
                                        val bw = 2.2.dp.toPx()
                                        // Top-Left
                                        drawLine(bColor, Offset(pad, pad), Offset(pad + bLen, pad), bw, StrokeCap.Round)
                                        drawLine(bColor, Offset(pad, pad), Offset(pad, pad + bLen), bw, StrokeCap.Round)
                                        // Top-Right
                                        drawLine(bColor, Offset(size.width - pad, pad), Offset(size.width - pad - bLen, pad), bw, StrokeCap.Round)
                                        drawLine(bColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + bLen), bw, StrokeCap.Round)
                                        // Bottom-Left
                                        drawLine(bColor, Offset(pad, size.height - pad), Offset(pad + bLen, size.height - pad), bw, StrokeCap.Round)
                                        drawLine(bColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - bLen), bw, StrokeCap.Round)
                                        // Bottom-Right
                                        drawLine(bColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - bLen, size.height - pad), bw, StrokeCap.Round)
                                        drawLine(bColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - bLen), bw, StrokeCap.Round)
                                    }
                                }
                                FloatingDeviceArtwork(
                                    device = device,
                                    isActive = monitoringActive && (isConnected || isConnectedElsewhere || gameModeEnabled),
                                    size = 152.dp
                                )
                            }

                            Text(
                                text = device.displayName,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = device.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(subtleBg, RoundedCornerShape(if (gameModeEnabled) 6.dp else 10.dp))
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    AnimatedBatteryIndicator(
                                        batteryPct = effectiveBattery,
                                        isWired = isWired,
                                        isActive = isConnected || isConnectedElsewhere,
                                        gameMode = gameModeEnabled
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .background(subtleBg, RoundedCornerShape(if (gameModeEnabled) 6.dp else 10.dp))
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Volume $volumePct%",
                                        style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                                        color = if (gameModeEnabled) Color(0xFFE2F8FF) else textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Per-device Game Mode switch card
                item {
                    val toggleBorder = if (gameModeEnabled) {
                        BorderStroke(1.4.dp, neonViolet.copy(alpha = 0.85f))
                    } else {
                        BorderStroke(1.dp, colors.border)
                    }
                    Surface(
                        shape = RoundedCornerShape(cornerRadius),
                        color = cardBg,
                        border = toggleBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .background(
                                                if (gameModeEnabled) neonCyan.copy(alpha = 0.14f) else subtleBg,
                                                RoundedCornerShape(if (gameModeEnabled) 8.dp else 12.dp)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SportsEsports,
                                            contentDescription = "Game Mode",
                                            tint = if (gameModeEnabled) neonCyan else devAccent.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Game Mode",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = textPrimary
                                        )
                                        Text(
                                            text = if (gameModeEnabled) {
                                                "GAMING ACTIVE · Sessions tagged for Game Mode logs"
                                            } else {
                                                "Tag this device for gaming sessions & sound panel"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (gameModeEnabled) neonMint else textSecondary
                                        )
                                    }
                                }

                                Switch(
                                    checked = gameModeEnabled,
                                    onCheckedChange = { checked ->
                                        haptic.performHapticFeedback(
                                            if (checked) HapticFeedbackType.LongPress
                                            else HapticFeedbackType.TextHandleMove
                                        )
                                        onToggleGameMode(checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF041016),
                                        checkedTrackColor = neonCyan,
                                        checkedBorderColor = neonMint,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.surfaceAlt,
                                        uncheckedBorderColor = colors.border
                                    )
                                )
                            }

                            if (gameModeEnabled) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TacticalTag(
                                        label = if (monitoringActive) "HUD ACTIVE" else "HUD PAUSED",
                                        tint = if (monitoringActive) devAccent.primary else Color(0xFFF59E0B)
                                    )
                                    TacticalTag(label = "LOW-LATENCY TAG", tint = neonCyan)
                                    TacticalTag(label = "LOGGED IN GAME TAB", tint = neonViolet)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenSoundPanel,
                                    shape = RoundedCornerShape(if (gameModeEnabled) 8.dp else 12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (gameModeEnabled) neonCyan.copy(alpha = 0.6f) else colors.border
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Open Sound Panel",
                                        tint = if (gameModeEnabled) neonCyan else devAccent.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = "Sound Panel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (gameModeEnabled) neonCyan else textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { onPickOutputRoute(null) },
                                    shape = RoundedCornerShape(if (gameModeEnabled) 8.dp else 12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (gameModeEnabled) neonMint.copy(alpha = 0.6f) else colors.border
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = "Switch Output",
                                        tint = if (gameModeEnabled) neonMint else devAccent.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = "Switch Output",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (gameModeEnabled) neonMint else textPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (routeChips.isNotEmpty()) {
                                val activeGreen = if (gameModeEnabled || colors.isDarkSurface) Color(0xFF22C55E) else Color(0xFF16A34A)
                                val activeGreenSoft = if (gameModeEnabled || colors.isDarkSurface) Color(0xFF0E2A1A) else Color(0xFFDCFCE7)
                                val connectedBlue = if (gameModeEnabled || colors.isDarkSurface) Color(0xFF60A5FA) else Color(0xFF2563EB)
                                val connectedBlueSoft = if (gameModeEnabled || colors.isDarkSurface) Color(0xFF11223F) else Color(0xFFDBEAFE)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    routeChips.forEach { route ->
                                        val isRouteActive = activeOutputId != null && route.instanceId == activeOutputId
                                        val isRouteConnected = !isRouteActive && connectedIds.contains(route.instanceId)
                                        val chipLabel = if (route.connectionType == AudioLogDb.CONN_WIRED) "Wired" else route.displayName
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    when {
                                                        isRouteActive -> activeGreenSoft
                                                        isRouteConnected -> connectedBlueSoft
                                                        else -> subtleBg
                                                    }
                                                )
                                                .clickable {
                                                    onPickOutputRoute(if (route.connectionType == AudioLogDb.CONN_WIRED) null else route.displayName)
                                                }
                                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            isRouteActive -> activeGreen
                                                            isRouteConnected -> connectedBlue
                                                            else -> textSecondary.copy(alpha = 0.45f)
                                                        }
                                                    )
                                            )
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isRouteActive || isRouteConnected) FontWeight.SemiBold else FontWeight.Medium
                                                ),
                                                color = when {
                                                    isRouteActive -> activeGreen
                                                    isRouteConnected -> connectedBlue
                                                    else -> textPrimary
                                                },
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

                // Live / Current Status + Totals card with clear sub-headers
                item {
                    Surface(
                        shape = RoundedCornerShape(cornerRadius),
                        color = cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (gameModeEnabled) devAccent.primary.copy(alpha = 0.42f) else colors.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Live telemetry",
                                    tint = accentPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (gameModeEnabled) "LIVE / CURRENT STATUS" else "Live / Current Status",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        letterSpacing = if (gameModeEnabled) 0.9.sp else 0.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentPrimary
                                )
                            }

                            DetailStatRow(
                                label = "Connected Timer",
                                value = if (isAnyConnected) AudioLogDb.formatDuration(liveConnectedTimerMs) else "Not connected",
                                labelColor = textSecondary,
                                valueColor = if (isAnyConnected) textPrimary else textSecondary
                            )
                            DetailStatRow(
                                label = "Active Output Timer",
                                value = when {
                                    isConnected && isPlaybackActive -> AudioLogDb.formatDuration(liveSessionDurationMs)
                                    isConnected -> "Standby · Silent (${AudioLogDb.formatDuration(liveSessionDurationMs)})"
                                    isConnectedElsewhere -> "Paused · Standby"
                                    else -> "Not connected"
                                },
                                labelColor = textSecondary,
                                valueColor = if (isConnected && isPlaybackActive && gameModeEnabled) neonMint else if (isConnected && isPlaybackActive) accentPrimary else textPrimary
                            )
                            DetailStatRow(
                                label = "Playback State",
                                value = when {
                                    !monitoringActive -> "Monitoring paused"
                                    isConnected && isPlaybackActive -> "Verified playback"
                                    isConnected -> "Connected (idle)"
                                    isConnectedElsewhere -> "Secondary link"
                                    else -> "Not connected"
                                },
                                labelColor = textSecondary,
                                valueColor = if (monitoringActive && isConnected && isPlaybackActive) neonMint else textSecondary
                            )
                            DetailStatRow(
                                label = "Battery",
                                value = AudioLogDb.formatBatteryLabel(effectiveBattery, isWired),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Signal",
                                value = signalText,
                                labelColor = textSecondary,
                                valueColor = if (!isAnyConnected) textSecondary else textPrimary
                            )
                            DetailStatRow(
                                label = "Media Volume",
                                value = "$volumePct%",
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )

                            Spacer(modifier = Modifier.height(4.dp))
                            DetailSectionSubHeader(
                                title = "TOTALS",
                                color = if (gameModeEnabled) neonCyan else devAccent.primary
                            )
                            DetailStatRow(
                                label = "Total Connected",
                                value = AudioLogDb.formatDuration(totalConnectedAccumulatedMs),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Total Active Output",
                                value = AudioLogDb.formatDuration(totalAccumulatedMs),
                                labelColor = textSecondary,
                                valueColor = if (isConnected) accentPrimary else textPrimary
                            )
                        }
                    }
                }

                // Single-Session & Windowed Totals card with clear sub-headers
                item {
                    Surface(
                        shape = RoundedCornerShape(cornerRadius),
                        color = cardBg,
                        border = BorderStroke(
                            1.dp,
                            if (gameModeEnabled) neonViolet.copy(alpha = 0.35f) else colors.border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DetailSectionSubHeader(
                                title = "SINGLE-SESSION METRICS",
                                color = if (gameModeEnabled) neonViolet else devAccent.primary
                            )
                            DetailStatRow(
                                label = "First Session",
                                value = AudioLogDb.formatDuration(aggregate?.firstSessionDurationMs ?: 0L),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Connects",
                                value = (aggregate?.connectCount ?: 0).toString(),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Drops",
                                value = (aggregate?.dropCount ?: 0).toString(),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Sessions",
                                value = (aggregate?.sessionCount ?: 0).toString(),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )

                            Spacer(modifier = Modifier.height(4.dp))
                            DetailSectionSubHeader(
                                title = "WINDOWED TOTALS",
                                color = if (gameModeEnabled) neonMint else devAccent.primary
                            )
                            DetailStatRow(
                                label = "Last 24h",
                                value = AudioLogDb.formatDuration(aggregate?.last24hDurationMs ?: 0L),
                                labelColor = textSecondary,
                                valueColor = textPrimary
                            )
                            DetailStatRow(
                                label = "Total (48h log)",
                                value = AudioLogDb.formatDuration(aggregate?.totalDurationMs ?: 0L),
                                labelColor = textSecondary,
                                valueColor = accentPrimary
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = onBack,
                        shape = RoundedCornerShape(if (gameModeEnabled) 8.dp else 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentPrimary,
                            contentColor = if (gameModeEnabled) Color(0xFF041016) else devAccent.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (gameModeEnabled) "DONE" else "Done",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = if (gameModeEnabled) 1.sp else 0.sp
                            )
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun TacticalTag(
    label: String,
    tint: Color
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        ),
        color = tint,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun DetailSectionSubHeader(
    title: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            ),
            color = color,
            maxLines = 1,
            softWrap = false
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(color.copy(alpha = 0.24f))
        )
    }
}

@Composable
private fun DetailStatRow(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = labelColor
        )
        Spacer(modifier = Modifier.size(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.tabular().copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
