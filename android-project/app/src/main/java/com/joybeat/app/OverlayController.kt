package com.joybeat.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AnimationUtils
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

data class OverlayEvent(
    val device: DeviceConfig,
    val isConnected: Boolean,
    val isUnknown: Boolean,
    val batteryPct: Int?,
    val volumePct: Int,
    val sessionDurationMs: Long,
    val rssiDbm: Int?,
    val proximityTrend: String?,
    val disconnectReason: String?,
    val macMaskedByAndroid: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

class OverlayController(private val context: Context) {

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = JoybeatPreferences(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: View? = null
    private var activeAnimatedDrawable: Animatable? = null
    private var glowAnimatorSet: AnimatorSet? = null
    private var autoDismissRunnable: Runnable? = null

    fun show(event: OverlayEvent) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            dismissInternal()

            val inflater = LayoutInflater.from(context)
            val view = inflater.inflate(R.layout.view_device_overlay, null)
            val card = view.findViewById<LinearLayout>(R.id.overlayCard)
            val handle = view.findViewById<View>(R.id.viewOverlayHandle)
            val badge = view.findViewById<TextView>(R.id.tvOverlayStateBadge)
            val title = view.findViewById<TextView>(R.id.tvOverlayDeviceName)
            val meta = view.findViewById<TextView>(R.id.tvOverlayDeviceMeta)
            val underGlow = view.findViewById<View>(R.id.viewOverlayUnderGlow)
            val cutout = view.findViewById<ImageView>(R.id.ivOverlayDeviceCutout)
            val divider = view.findViewById<View>(R.id.viewOverlayDivider)
            val line1 = view.findViewById<TextView>(R.id.tvOverlayLine1)
            val line2 = view.findViewById<TextView>(R.id.tvOverlayLine2)
            val signalBar = view.findViewById<ProgressBar>(R.id.pbOverlaySignal)
            val progressTrack = view.findViewById<FrameLayout>(R.id.viewOverlayTrack)
            val progressBar = view.findViewById<View>(R.id.viewOverlayProgress)
            val doneButton = view.findViewById<Button>(R.id.btnOverlayDone)

            val themeMode = prefs.getThemeMode()
            val isDark = themeMode != ThemeMode.DAY
            val accentColor = deviceAccentColor(event, isDark)
            val glowColor = deviceGlowColor(event, isDark)

            applyCardTheme(
                isDark = isDark,
                accentColor = accentColor,
                glowColor = glowColor,
                onAccentColor = if (event.isUnknown) {
                    if (isDark) Color.BLACK else Color.WHITE
                } else {
                    if (isDark) Color.parseColor("#041E1C") else Color.WHITE
                },
                card = card,
                handle = handle,
                badge = badge,
                title = title,
                meta = meta,
                underGlow = underGlow,
                divider = divider,
                line1 = line1,
                line2 = line2,
                progressTrack = progressTrack,
                progressBar = progressBar,
                doneButton = doneButton,
                event = event
            )

            val isWired = event.device.connectionType == AudioLogDb.CONN_WIRED

            when {
                event.isUnknown -> {
                    badge.text = context.getString(R.string.unknown_device_badge)
                    title.text = context.getString(R.string.unknown_device_message)
                }

                event.isConnected -> {
                    badge.text = "Connected"
                    title.text = event.device.displayName
                }

                else -> {
                    badge.text = "Disconnected"
                    title.text = event.device.displayName
                }
            }

            meta.text = if (event.isUnknown && event.device.displayName.isNotBlank()) {
                event.device.displayName
            } else {
                event.device.subtitle
            }

            cutout.background = null
            cutout.scaleType = ImageView.ScaleType.FIT_CENTER
            bindDeviceGraphic(cutout, event)

            if (event.isConnected) {
                val batteryPart = AudioLogDb.formatBatteryLabel(
                    batteryPct = event.batteryPct,
                    isWired = isWired
                )
                line1.text = "$batteryPart · Volume ${event.volumePct}%"
                line2.text = SignalAnalyzer.formatSignalDetailed(
                    event.rssiDbm,
                    event.proximityTrend,
                    isWired = isWired
                )

                if (!isWired && event.rssiDbm != null) {
                    val snap = SignalAnalyzer.analyze(event.rssiDbm)
                    signalBar.visibility = View.VISIBLE
                    signalBar.progress = snap.scorePct
                    signalBar.progressTintList = ColorStateList.valueOf(accentColor)
                } else {
                    signalBar.visibility = View.GONE
                }
            } else {
                line1.text = "Session ${AudioLogDb.formatDuration(event.sessionDurationMs)} · ${SignalAnalyzer.formatDropReasonLabel(event.disconnectReason)}"
                line2.text = if (isWired) {
                    SignalAnalyzer.WIRED_LABEL
                } else {
                    "Last signal: ${SignalAnalyzer.formatSignalLabel(event.rssiDbm, isWired = false)}"
                }
                signalBar.visibility = View.GONE
            }

            val dismissAction = View.OnClickListener { dismiss() }
            view.setOnClickListener(dismissAction)
            doneButton.setOnClickListener(dismissAction)
            card.setOnClickListener { /* Keep taps inside card from accidentally closing */ }

            val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM
            }

            val added = runCatching {
                windowManager.addView(view, params)
                rootView = view
                true
            }.getOrDefault(false)

            if (!added) return@post

            // Smooth slide up from the bottom edge on BOTH connect and disconnect
            val slideInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            card.post {
                val startOffset = card.height.toFloat().coerceAtLeast(360f)
                card.translationY = startOffset
                card.alpha = 0.92f
                card.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(290L)
                    .setInterpolator(slideInterpolator)
                    .start()
            }

            // Preserve product floating animation
            runCatching {
                val floatAnim = AnimationUtils.loadAnimation(context, R.anim.overlay_float)
                cutout.startAnimation(floatAnim)
            }

            // Preserve moving under-image tinted glow/shadow synchronized with float rhythm
            if (!event.isUnknown) {
                startUnderGlowAnimation(underGlow, isConnected = event.isConnected)
            } else {
                underGlow.visibility = View.GONE
            }

            progressBar.scaleX = 1f
            progressBar.animate()
                .scaleX(0f)
                .setDuration(AUTO_DISMISS_MS)
                .start()

            val runnable = Runnable { dismiss() }
            autoDismissRunnable = runnable
            mainHandler.postDelayed(runnable, AUTO_DISMISS_MS)
        }
    }

    private fun startUnderGlowAnimation(glowView: View, isConnected: Boolean) {
        glowView.visibility = View.VISIBLE
        val scaleX = ObjectAnimator.ofFloat(glowView, View.SCALE_X, 0.84f, 1.12f).apply {
            duration = 2600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val scaleY = ObjectAnimator.ofFloat(glowView, View.SCALE_Y, 0.80f, 1.14f).apply {
            duration = 2600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val alpha = ObjectAnimator.ofFloat(
            glowView,
            View.ALPHA,
            if (isConnected) 0.42f else 0.28f,
            if (isConnected) 0.82f else 0.56f
        ).apply {
            duration = 2600L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val driftX = ObjectAnimator.ofFloat(glowView, View.TRANSLATION_X, -10f, 10f).apply {
            duration = 3200L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
        }
        glowAnimatorSet = AnimatorSet().apply {
            playTogether(scaleX, scaleY, alpha, driftX)
            start()
        }
    }

    private fun deviceAccentColor(event: OverlayEvent, isDark: Boolean): Int {
        if (event.isUnknown) return if (isDark) Color.WHITE else Color.BLACK
        return when (event.device.deviceKey) {
            AudioLogDb.KEY_MAKPOWER -> Color.parseColor(if (isDark) "#38BDF8" else "#0284C7")
            AudioLogDb.KEY_NORD_BUDS -> Color.parseColor(if (isDark) "#4ADE80" else "#16A34A")
            AudioLogDb.KEY_ZEB_THUNDER -> Color.parseColor(if (isDark) "#2DD4BF" else "#0D9488")
            else -> if (isDark) Color.WHITE else Color.BLACK
        }
    }

    private fun deviceGlowColor(event: OverlayEvent, isDark: Boolean): Int {
        if (event.isUnknown) return if (isDark) Color.WHITE else Color.BLACK
        return when (event.device.deviceKey) {
            AudioLogDb.KEY_MAKPOWER -> Color.parseColor(if (isDark) "#0EA5E9" else "#38BDF8")
            AudioLogDb.KEY_NORD_BUDS -> Color.parseColor(if (isDark) "#22C55E" else "#4ADE80")
            AudioLogDb.KEY_ZEB_THUNDER -> Color.parseColor(if (isDark) "#14B8A6" else "#2DD4BF")
            else -> if (isDark) Color.WHITE else Color.BLACK
        }
    }

    private fun applyCardTheme(
        isDark: Boolean,
        accentColor: Int,
        glowColor: Int,
        onAccentColor: Int,
        card: LinearLayout,
        handle: View,
        badge: TextView,
        title: TextView,
        meta: TextView,
        underGlow: View,
        divider: View,
        line1: TextView,
        line2: TextView,
        progressTrack: FrameLayout,
        progressBar: View,
        doneButton: Button,
        event: OverlayEvent
    ) {
        val density = context.resources.displayMetrics.density
        val topRadiusPx = 28f * density
        val pillRadiusPx = 10f * density
        val buttonRadiusPx = 14f * density

        val surfaceColor = if (isDark) Color.parseColor("#0B0B0D") else Color.WHITE
        val borderColor = if (event.isUnknown) {
            if (isDark) Color.parseColor("#2A2A30") else Color.parseColor("#E5E5EA")
        } else {
            Color.argb(
                if (isDark) 115 else 95,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor)
            )
        }
        val fgPrimary = if (isDark) Color.WHITE else Color.BLACK
        val fgSecondary = if (isDark) Color.parseColor("#B8B8C2") else Color.parseColor("#52525B")
        val subtleBg = if (isDark) Color.parseColor("#1A1A1F") else Color.parseColor("#F2F2F5")

        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(surfaceColor)
            setStroke((1.2f * density).toInt().coerceAtLeast(1), borderColor)
            cornerRadii = floatArrayOf(
                topRadiusPx, topRadiusPx,
                topRadiusPx, topRadiusPx,
                0f, 0f,
                0f, 0f
            )
        }

        handle.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isDark) Color.parseColor("#2A2A30") else Color.parseColor("#E5E5EA"))
            cornerRadius = 4f * density
        }

        // Radial tinted ambient glow directly beneath device artwork
        underGlow.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 62f * density
            colors = intArrayOf(
                Color.argb(140, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                Color.argb(55, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                Color.TRANSPARENT
            )
        }

        val badgeSolid = if (event.isUnknown || event.isConnected) accentColor else Color.argb(
            if (isDark) 42 else 28,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        val badgeText = if (event.isUnknown || event.isConnected) onAccentColor else accentColor
        badge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(badgeSolid)
            cornerRadius = pillRadiusPx
        }
        badge.setTextColor(badgeText)

        title.setTextColor(fgPrimary)
        meta.setTextColor(fgSecondary)
        divider.setBackgroundColor(if (isDark) Color.parseColor("#2A2A30") else Color.parseColor("#E5E5EA"))
        line1.setTextColor(fgPrimary)
        line2.setTextColor(fgSecondary)

        progressTrack.setBackgroundColor(subtleBg)
        progressBar.setBackgroundColor(accentColor)

        doneButton.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(accentColor)
            cornerRadius = buttonRadiusPx
        }
        doneButton.setTextColor(onAccentColor)
    }

    private fun bindDeviceGraphic(target: ImageView, event: OverlayEvent) {
        if (event.isUnknown) {
            target.setImageResource(R.drawable.ic_device_unknown_animated)
            val drawable = target.drawable
            if (drawable is Animatable) {
                activeAnimatedDrawable = drawable
                drawable.start()
            }
            return
        }

        if (event.device.connectionType == AudioLogDb.CONN_WIRED) {
            target.setImageResource(R.drawable.ic_device_makpower_premium)
            return
        }

        val options = BitmapFactory.Options().apply {
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bmp = runCatching {
            BitmapFactory.decodeResource(context.resources, event.device.drawableResId, options)
        }.getOrNull()
        if (bmp != null) {
            target.setImageBitmap(bmp)
        } else {
            target.setImageResource(event.device.drawableResId)
        }
    }

    fun dismiss() {
        mainHandler.post { dismissInternal() }
    }

    private fun dismissInternal() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
        glowAnimatorSet?.cancel()
        glowAnimatorSet = null
        activeAnimatedDrawable?.stop()
        activeAnimatedDrawable = null
        val view = rootView ?: return
        rootView = null
        runCatching { windowManager.removeView(view) }
    }

    companion object {
        const val AUTO_DISMISS_MS = 6000L
    }
}
