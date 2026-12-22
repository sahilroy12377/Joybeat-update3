package com.joybeat.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joybeat.app.AudioLogDb
import com.joybeat.app.DeviceConfig
import com.joybeat.app.R
import com.joybeat.app.SolarArcState
import com.joybeat.app.ui.theme.LocalJoybeatColors
import com.joybeat.app.ui.theme.deviceAccentFor
import com.joybeat.app.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Floating 3D-tilted product artwork with a moving, device-color-tinted ambient
 * ground shadow/glow underneath:
 * - Makpower: Sky-Blue / Cyan animated under-shadow/glow
 * - OnePlus Buds Pro 3 (and Nord Buds 3r alias): Green animated under-shadow/glow
 * - Zebronics Zeb-Thunder: Teal / Mint animated under-shadow/glow
 */
@Composable
fun FloatingDeviceArtwork(
    device: DeviceConfig,
    isActive: Boolean,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalJoybeatColors.current
    val accent = remember(device.deviceKey, colors.isDarkSurface) {
        deviceAccentFor(device.deviceKey, colors.isDarkSurface)
    }

    if (device.deviceKey == AudioLogDb.KEY_UNKNOWN) {
        UnknownRadarPulse(size = size, modifier = modifier)
        return
    }

    val transition = rememberInfiniteTransition(label = "device_float_3d")

    val floatPhase by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatPhase"
    )
    val tiltY by transition.animateFloat(
        initialValue = if (isActive) -8f else -4f,
        targetValue = if (isActive) 8f else 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tiltY"
    )
    val tiltX by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tiltX"
    )
    val artScale by transition.animateFloat(
        initialValue = 0.98f,
        targetValue = if (isActive) 1.045f else 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "artScale"
    )

    val floatY = floatPhase * if (isActive) 7f else 4.5f
    // Shadow responds physically to height & 3D tilt: larger/brighter as artwork lowers, drifts gently with tiltY.
    val shadowWidthScale = 0.88f + (floatPhase + 1f) * 0.14f
    val shadowAlpha = (if (isActive) 0.42f else 0.28f) + (floatPhase + 1f) * (if (isActive) 0.12f else 0.08f)
    val shadowDriftX = tiltY * 1.1f

    val bitmap = remember(device.drawableResId, device.connectionType) {
        if (device.connectionType == AudioLogDb.CONN_BLUETOOTH) {
            runCatching {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    inScaled = false
                }
                BitmapFactory.decodeResource(context.resources, device.drawableResId, opts)
                    ?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    val artworkLiftDp = size * 0.04f
    val motionModifier = Modifier
        .size(size * 0.88f)
        .graphicsLayer {
            translationY = floatY - artworkLiftDp.toPx()
            rotationY = tiltY
            rotationX = tiltX
            scaleX = artScale
            scaleY = artScale
            cameraDistance = 12f * density
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        // Animated moving ambient ground shadow / tinted glow underneath product
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier.fillMaxSize()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(size * 0.26f)
                    .graphicsLayer {
                        translationX = shadowDriftX
                        scaleX = shadowWidthScale
                        scaleY = 0.86f + (floatPhase + 1f) * 0.10f
                    }
            ) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val rx = this.size.width * 0.48f
                val ry = this.size.height * 0.44f

                // Flatten radial gradient vertically into a soft ambient ground glow oval
                scale(scaleX = 1f, scaleY = (ry / rx).coerceAtLeast(0.18f), pivot = center) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to accent.glow.copy(alpha = shadowAlpha.coerceIn(0f, 0.7f)),
                            0.48f to accent.primary.copy(alpha = (shadowAlpha * 0.55f).coerceIn(0f, 0.5f)),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = rx
                        ),
                        radius = rx,
                        center = center
                    )
                }
            }
        }

        // Single primary device artwork (no duplicate mini thumbnails or stray side icons)
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = device.displayName,
                contentScale = ContentScale.Fit,
                modifier = motionModifier
            )
        } else {
            Image(
                painter = painterResource(
                    id = if (device.connectionType == AudioLogDb.CONN_WIRED) {
                        R.drawable.ic_device_makpower_premium
                    } else {
                        device.drawableResId
                    }
                ),
                contentDescription = device.displayName,
                contentScale = ContentScale.Fit,
                modifier = motionModifier
            )
        }
    }
}

/**
 * Premium Unknown-Device radar animation in crisp Day/Night black-and-white framing:
 * - Layered expanding radar/pulse waves with staggered StartOffset phases (no per-cycle stall)
 * - Smooth rotating sweep/scan highlight drawn via Canvas + graphicsLayer
 * - Subtle breathing scale on the center warning icon
 */
@Composable
fun UnknownRadarPulse(
    size: Dp = 120.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    val ink = if (colors.isDarkSurface) Color.White else Color.Black
    val coreBg = if (colors.isDarkSurface) Color(0xFF1A1A1F) else Color(0xFFF2F2F5)
    val transition = rememberInfiniteTransition(label = "unknown_radar_sweep")

    val wave1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(0)
        ),
        label = "wave1"
    )
    val wave2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(700)
        ),
        label = "wave2"
    )
    val wave3 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(1400)
        ),
        label = "wave3"
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepAngle"
    )
    val coreScale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coreScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { clip = false }
        ) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f

            drawCircle(
                color = ink.copy(alpha = 0.08f),
                radius = maxR * 0.96f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = ink.copy(alpha = 0.12f),
                radius = maxR * 0.64f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            rotate(degrees = sweepAngle, pivot = center) {
                val sweepBrush = Brush.sweepGradient(
                    0.0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    0.96f to ink.copy(alpha = 0.22f),
                    1.0f to ink.copy(alpha = 0.42f),
                    center = center
                )
                drawArc(
                    brush = sweepBrush,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(center.x - maxR * 0.96f, center.y - maxR * 0.96f),
                    size = Size(maxR * 1.92f, maxR * 1.92f)
                )
                drawLine(
                    color = ink.copy(alpha = 0.68f),
                    start = center,
                    end = Offset(center.x + maxR * 0.95f, center.y),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            listOf(wave1, wave2, wave3).forEach { p ->
                val radius = maxR * (0.28f + p * 0.70f)
                val alpha = (1f - p).coerceIn(0f, 1f) * 0.58f
                drawCircle(
                    color = ink.copy(alpha = alpha),
                    radius = radius,
                    center = center,
                    style = Stroke(width = (1.5f + (1f - p) * 1.5f).dp.toPx())
                )
            }

            drawCircle(
                color = coreBg,
                radius = maxR * 0.30f,
                center = center
            )
            drawCircle(
                color = ink.copy(alpha = 0.24f),
                radius = maxR * 0.30f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Unknown device alert",
            tint = ink,
            modifier = Modifier
                .size(size * 0.28f)
                .graphicsLayer {
                    scaleX = coreScale
                    scaleY = coreScale
                }
        )
    }
}

@Composable
fun SolarArcCard(
    solar: SolarArcState,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    val transition = rememberInfiniteTransition(label = "solar_glow")
    val glowPulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(22.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (solar.isDaylight) "Daylight Rhythm" else "Night Rhythm",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Local clock · ${solar.currentTimeLabel}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = colors.textMuted
                )
            }
            Text(
                text = if (solar.isDaylight) "Sun Above" else "After Sunset",
                style = MaterialTheme.typography.labelMedium,
                color = if (solar.isDaylight) colors.sunGold else colors.nightIndigo,
                modifier = Modifier
                    .background(
                        if (solar.isDaylight) colors.warningSoft else colors.surfaceAlt,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
        ) {
            val left = 20.dp.toPx()
            val right = size.width - 20.dp.toPx()
            val baseY = size.height - 14.dp.toPx()
            val radiusX = (right - left) / 2f
            val radiusY = size.height - 28.dp.toPx()
            val cx = (left + right) / 2f

            drawLine(
                color = colors.border,
                start = Offset(left, baseY),
                end = Offset(right, baseY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            val fullPath = Path()
            val steps = 48
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val angle = PI * (1.0 - t)
                val x = (cx + radiusX * cos(angle)).toFloat()
                val y = (baseY - radiusY * sin(angle)).toFloat()
                if (i == 0) fullPath.moveTo(x, y) else fullPath.lineTo(x, y)
            }
            drawPath(
                path = fullPath,
                color = colors.border,
                style = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                )
            )

            val p = solar.progress.coerceIn(0f, 1f)
            val elapsedPath = Path()
            val elapsedSteps = (steps * p).toInt().coerceAtLeast(1)
            for (i in 0..elapsedSteps) {
                val t = (i / steps.toFloat()).coerceAtMost(p)
                val angle = PI * (1.0 - t)
                val x = (cx + radiusX * cos(angle)).toFloat()
                val y = (baseY - radiusY * sin(angle)).toFloat()
                if (i == 0) elapsedPath.moveTo(x, y) else elapsedPath.lineTo(x, y)
            }
            drawPath(
                path = elapsedPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(colors.accent, colors.sunGold)
                ),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )

            val sunAngle = PI * (1.0 - p)
            val sx = (cx + radiusX * cos(sunAngle)).toFloat()
            val sy = (baseY - radiusY * sin(sunAngle)).toFloat()
            val orbColor = if (solar.isDaylight) colors.sunGold else colors.nightIndigo

            drawCircle(
                color = orbColor.copy(alpha = 0.22f),
                radius = 15.dp.toPx() * glowPulse,
                center = Offset(sx, sy)
            )
            drawCircle(
                color = orbColor,
                radius = 7.dp.toPx(),
                center = Offset(sx, sy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 2.5.dp.toPx(),
                center = Offset(sx - 1.5.dp.toPx(), sy - 1.5.dp.toPx())
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Sunrise",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Text(
                    text = solar.sunriseLabel,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = colors.textPrimary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Sunset",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Text(
                    text = solar.sunsetLabel,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = colors.textPrimary
                )
            }
        }
    }
}

/**
 * Stacked 24-hour activity chart keeping each device series visually distinct:
 * - Makpower: Sky-Blue / Cyan
 * - OnePlus Buds Pro 3: Green
 * - Zebronics Zeb-Thunder: Teal / Mint
 */
@Composable
fun Activity24hChart(
    hourlyMinutes: List<Int>,
    hourlyByDevice: Map<String, List<Int>>,
    total24hLabel: String,
    modifier: Modifier = Modifier,
    title: String = "24-Hour Listening Activity",
    subtitle: String = "Minutes per hour by device"
) {
    val colors = LocalJoybeatColors.current
    val seriesOrder = listOf(
        AudioLogDb.KEY_ZEB_THUNDER,
        AudioLogDb.KEY_NORD_BUDS,
        AudioLogDb.KEY_MAKPOWER
    )
    val maxVal = (0 until 24).maxOfOrNull { hr ->
        seriesOrder.sumOf { key -> hourlyByDevice[key]?.getOrNull(hr) ?: 0 }
            .coerceAtLeast(hourlyMinutes.getOrNull(hr) ?: 0)
    }?.coerceAtLeast(10) ?: 10

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(22.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
            Text(
                text = total24hLabel,
                style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                color = colors.accent
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        ) {
            val count = 24
            val gap = 4.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            val maxHeight = size.height - 6.dp.toPx()

            for (hr in 0 until count) {
                val x = hr * (barWidth + gap)
                var currentBottom = size.height
                var drewSegment = false

                for (key in seriesOrder) {
                    val mins = (hourlyByDevice[key]?.getOrNull(hr) ?: 0).coerceAtLeast(0)
                    if (mins <= 0) continue
                    val segHeight = ((mins.toFloat() / maxVal.toFloat()) * maxHeight)
                        .coerceAtLeast(4.dp.toPx())
                    val topY = (currentBottom - segHeight).coerceAtLeast(0f)
                    val segColor = deviceAccentFor(key, colors.isDarkSurface).primary

                    drawRoundRect(
                        color = segColor,
                        topLeft = Offset(x, topY),
                        size = Size(barWidth, currentBottom - topY),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    currentBottom = (topY - 1.dp.toPx()).coerceAtLeast(0f)
                    drewSegment = true
                }

                if (!drewSegment) {
                    val emptyH = 4.dp.toPx()
                    drawRoundRect(
                        color = colors.surfaceAlt,
                        topLeft = Offset(x, size.height - emptyH),
                        size = Size(barWidth, emptyH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }
        }

        // Per-device series legend (never mixing series colors)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            seriesOrder.forEach { key ->
                val devAccent = deviceAccentFor(key, colors.isDarkSurface)
                val shortLabel = when (key) {
                    AudioLogDb.KEY_ZEB_THUNDER -> "Zeb-Thunder"
                    AudioLogDb.KEY_NORD_BUDS -> "Buds Pro 3"
                    else -> "Makpower"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(devAccent.primary)
                    )
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.textMuted
                )
            }
        }
    }
}

/**
 * Animated battery capsule drawable/indicator with smooth fill transition,
 * subtle pulse while active, and explicit "Battery 84%" / "Battery --%" / "Wired" label.
 * Zero Modifier.align(...) calls inside.
 */
@Composable
fun AnimatedBatteryIndicator(
    batteryPct: Int?,
    isWired: Boolean,
    isActive: Boolean,
    gameMode: Boolean = false,
    showLabel: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LocalJoybeatColors.current
    val validPct = batteryPct?.takeIf { it in 0..100 }
    val targetFraction = when {
        isWired -> 1f
        validPct != null -> (validPct / 100f).coerceIn(0.06f, 1f)
        else -> 0f
    }
    val animatedFill by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "batteryFill"
    )

    val transition = rememberInfiniteTransition(label = "batteryPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = if (isActive || gameMode) 0.72f else 0.92f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "batteryPulseAlpha"
    )

    val strokeColor = when {
        gameMode -> Color(0xFF00F0FF).copy(alpha = 0.85f)
        colors.isDarkSurface -> Color(0xFF9CA3AF)
        else -> Color(0xFF52525B)
    }
    val fillColor = when {
        gameMode && isWired -> Color(0xFF00F0FF)
        gameMode && validPct == null -> Color(0xFF64748B)
        gameMode && validPct != null && validPct <= 15 -> Color(0xFFFF3B5C)
        gameMode && validPct != null && validPct <= 35 -> Color(0xFF8B5CF6)
        gameMode -> Color(0xFF22FF88)
        isWired -> if (colors.isDarkSurface) Color(0xFF38BDF8) else Color(0xFF0284C7)
        validPct == null -> Color.Transparent
        validPct <= 15 -> Color(0xFFEF4444)
        validPct <= 35 -> Color(0xFFF59E0B)
        else -> if (colors.isDarkSurface) Color(0xFF4ADE80) else Color(0xFF16A34A)
    }
    val labelText = AudioLogDb.formatBatteryLabel(validPct, isWired)
    val labelColor = when {
        gameMode -> Color(0xFFE2F8FF)
        else -> colors.textSecondary
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(26.dp)
                .height(13.dp)
        ) {
            val strokeW = 1.4.dp.toPx()
            val capW = 2.6.dp.toPx()
            val capH = size.height * 0.44f
            val bodyW = size.width - capW - 1.5.dp.toPx()
            val bodyH = size.height - strokeW
            val bodyTop = strokeW / 2f
            val bodyLeft = strokeW / 2f
            val corner = 3.dp.toPx()

            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(bodyLeft, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = strokeW)
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(bodyLeft + bodyW + 1.2.dp.toPx(), (size.height - capH) / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
            )

            val innerPad = 2.2.dp.toPx()
            val maxFillW = (bodyW - innerPad * 2f).coerceAtLeast(0f)
            val fillH = (bodyH - innerPad * 2f).coerceAtLeast(0f)

            if (animatedFill > 0.01f && fillColor != Color.Transparent) {
                drawRoundRect(
                    color = fillColor.copy(alpha = pulseAlpha),
                    topLeft = Offset(bodyLeft + innerPad, bodyTop + innerPad),
                    size = Size(maxFillW * animatedFill, fillH),
                    cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx())
                )
            } else if (!isWired && validPct == null) {
                val dashY = size.height / 2f
                drawLine(
                    color = strokeColor.copy(alpha = 0.55f),
                    start = Offset(bodyLeft + innerPad + 2.dp.toPx(), dashY),
                    end = Offset(bodyLeft + bodyW - innerPad - 2.dp.toPx(), dashY),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        if (showLabel) {
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.tabular().copy(
                    fontWeight = if (gameMode || isActive) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = labelColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

