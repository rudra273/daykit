package com.daykit.feature.wallpaper

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.daykit.feature.dailywidgets.AgendaState
import com.daykit.feature.dailywidgets.BatteryState
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetRenderer
import com.daykit.feature.dailywidgets.DailyWidgetStyle
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.DeviceStepCounter
import com.daykit.feature.dailywidgets.SolarArcState
import com.daykit.feature.dailywidgets.StepsChartState
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.dailywidgets.WallpaperWidgetSlot
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherPhysicsEngine
import com.daykit.feature.weather.WeatherPrefs
import com.daykit.feature.weather.WeatherSnapshot
import com.daykit.feature.weather.WeatherSyncWorker
import com.daykit.feature.weather.lerpColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Adaptive-frame-rate Live Wallpaper rendering DayKit's procedural backdrops (or user photo)
 * with multi-widget Liquid Glass & Solid overlays.
 *
 * Battery-smart:
 *  - Runs Choreographer 60fps ONLY when visible AND animating a Live preset or Weather cube
 *    (and system Reduce Motion is off).
 *  - When showing a static preset/photo with static/clock widgets, drops to 0fps idle and
 *    redraws on surface/offset/preference changes and exact minute boundaries.
 *  - Performs all bitmap decoding, blurring, cloud-puff generation, and Room agenda queries
 *    asynchronously off the main thread.
 */
class WeatherGlassWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = WeatherGlassEngine()

    private inner class WeatherGlassEngine : Engine(), Choreographer.FrameCallback {
        private val choreographer = Choreographer.getInstance()
        private val mainHandler = Handler(Looper.getMainLooper())
        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        private var visible = false
        private var usesWeatherSync = false
        private var surfaceReady = false
        private var destroyed = false
        private var surfaceW = 1080
        private var surfaceH = 2400
        private var lastFrameNanos = 0L
        private var elapsedSeconds = 0f
        private var sceneMotion = emptySet<SceneMotion>()
        private var pond: KoiPond? = null
        private var sceneStart = 0f
        private var garageStart = 0f
        private var garageEffects = GarageEffect.load(applicationContext)

        private val powerManager = applicationContext.getSystemService(PowerManager::class.java)
        private val keyguardManager = applicationContext.getSystemService(KeyguardManager::class.java)
        @Volatile
        private var reduceMotionCached = false
        @Volatile
        private var powerSaveCached = false
        private var powerReceiverRegistered = false
        private var motionObserverRegistered = false

        private val motionScaleObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                refreshSystemMotionFlags()
                if (visible) startAppropriateLoop()
            }
        }

        private val powerStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) garageStart = elapsedSeconds
                when (intent.action) {
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
                    Intent.ACTION_SCREEN_OFF,
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT,
                    -> {
                        refreshSystemMotionFlags()
                        if (visible) {
                            startAppropriateLoop()
                            if (!needsContinuousFrames()) drawFrame(0.016f)
                        }
                    }
                }
            }
        }

        private var pageXOffset = 0f
        private var pageXStep = 0f
        private var firstObservedOffset = Float.NaN
        private var minObservedOffset = 0f
        private var seenOffsetChange = false

        private var snapshot: WeatherSnapshot = WeatherPrefs.loadSnapshot(applicationContext)
        private var useFahrenheit: Boolean = WeatherPrefs.useFahrenheit(applicationContext)
        private var onlyOnFirstPage: Boolean = WeatherPrefs.onlyOnFirstPage(applicationContext)
        private var wallpaperDim: Float = WeatherPrefs.wallpaperDim(applicationContext)
        private var widgetSlots: List<WallpaperWidgetSlot> = WallpaperLayoutPrefs.loadSlots(applicationContext)
        private var activePreset: WallpaperPreset? = WallpaperPreset.fromId(WeatherPrefs.wallpaperPresetId(applicationContext))
        private var signalEffects = SignalEffect.load(applicationContext)
        private var signalPlaying = true
        private val playback = SignalPlayback(applicationContext, mainHandler) { playing ->
            if (playing != signalPlaying) {
                signalPlaying = playing
                startAppropriateLoop()
            }
        }

        private fun syncPlayback() {
            val needed = visible && activePreset == WallpaperPreset.LIVE_MIDNIGHT_SIGNAL &&
                SignalEffect.SYNC in signalEffects
            if (needed) {
                signalPlaying = playback.start()
            } else {
                playback.stop()
                signalPlaying = true
            }
        }

        private var velvetEffects = VelvetEffect.load(applicationContext)
        private var blackHoleConfig: BlackHoleConfig = BlackHolePrefs.load(applicationContext)
        private var orbitalConfig: OrbitalHorizonConfig = OrbitalHorizonPrefs.load(applicationContext)
        private var shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig> = ShaderWallpaperPrefs.loadAll(applicationContext)
        private var loadedPhotoVersion: Long = -1L

        private var cachedDataAt = 0L
        private var cachedSolar: SolarArcState = DailyWidgetDataProvider.loadSolarArcState(applicationContext)
        private var cachedBattery: BatteryState = DailyWidgetDataProvider.loadBatteryState(applicationContext)
        private var cachedSteps: StepsChartState = DailyWidgetDataProvider.loadStepsState(applicationContext)
        private var cachedAgenda: AgendaState = DailyWidgetDataProvider.loadAgendaState(applicationContext)

        private var bgBitmap: Bitmap? = null
        private var bgBlurredBitmap: Bitmap? = null
        private var photoLoadJob: Job? = null
        private var agendaLoadJob: Job? = null

        private val sim = WeatherPhysicsEngine(maxRaindrops = 150, maxSplashes = 200, maxRipples = 28)
        private val weatherRenderer = WeatherGlassRenderer()
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val dimPaint = Paint()
        private val defaultBgPaint = Paint(Paint.DITHER_FLAG)
        private val clipPath = Path()
        private val srcRect = Rect()
        private val dstRect = RectF()
        private val cardRect = RectF()
        private val sqRect = RectF()

        private var nightCache = false
        private var nightCheckedAt = 0L

        private val staticTickRunnable = Runnable {
            if (!visible || needsContinuousFrames()) return@Runnable
            refreshWidgetDataIfNeeded(System.currentTimeMillis())
            drawFrame(0.016f)
            scheduleNextStaticTick()
        }

        private val weatherPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            // Ignore unrelated or null keys during batch clears; reload on any wallpaper/weather key change.
            if (key == null ||
                key.startsWith("wallpaper_") ||
                key.startsWith("bh_") ||
                key.startsWith("oh_") ||
                key.startsWith("sw_") ||
                key.startsWith("wl_") ||
                key in WEATHER_KEYS
            ) {
                reloadPrefs()
            }
        }

        private val stepsPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            cachedSteps = DailyWidgetDataProvider.loadStepsState(applicationContext)
            if (visible && !needsContinuousFrames()) {
                drawFrame(0.016f)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(true)
            refreshSystemMotionFlags()
            runCatching {
                applicationContext.contentResolver.registerContentObserver(
                    Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                    false,
                    motionScaleObserver,
                )
                motionObserverRegistered = true
            }
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }
                ContextCompat.registerReceiver(
                    applicationContext,
                    powerStateReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                powerReceiverRegistered = true
            }
            reloadPrefs()
            WeatherPrefs.prefs(applicationContext).registerOnSharedPreferenceChangeListener(weatherPrefListener)
            applicationContext.getSharedPreferences(DeviceStepCounter.PREFS_NAME, Context.MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(stepsPrefListener)
            engineScope.launch {
                WeatherCloudPuffCache.warmUp()
                if (visible && !destroyed) {
                    mainHandler.post { if (visible && !destroyed && !needsContinuousFrames()) drawFrame(0.016f) }
                }
            }
        }

        override fun onDestroy() {
            destroyed = true
            updateWeatherSyncUse(false)
            visible = false
            syncPlayback()
            surfaceReady = false
            stopFrameLoops()
            mainHandler.removeCallbacksAndMessages(null)
            engineScope.cancel()
            if (motionObserverRegistered) {
                runCatching { applicationContext.contentResolver.unregisterContentObserver(motionScaleObserver) }
                motionObserverRegistered = false
            }
            if (powerReceiverRegistered) {
                runCatching { applicationContext.unregisterReceiver(powerStateReceiver) }
                powerReceiverRegistered = false
            }
            WeatherPrefs.prefs(applicationContext).unregisterOnSharedPreferenceChangeListener(weatherPrefListener)
            applicationContext.getSharedPreferences(DeviceStepCounter.PREFS_NAME, Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(stepsPrefListener)
            bgBitmap?.recycle()
            bgBlurredBitmap?.recycle()
            bgBitmap = null
            bgBlurredBitmap = null
            super.onDestroy()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            val frame = holder.surfaceFrame
            if (frame.width() > 0 && frame.height() > 0) {
                surfaceW = frame.width()
                surfaceH = frame.height()
            }
            reloadWallpaperPhotoAsync(force = true)
            drawFrame(0.016f)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            stopFrameLoops()
            super.onSurfaceDestroyed(holder)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceReady = true
            surfaceW = width.coerceAtLeast(1)
            surfaceH = height.coerceAtLeast(1)
            reloadWallpaperPhotoAsync(force = true)
            drawFrame(0.016f)
        }

        override fun onTouchEvent(event: android.view.MotionEvent) {
            if (isReduceMotionEnabled()) return
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN ||
                event.actionMasked == android.view.MotionEvent.ACTION_MOVE) {
                pond?.point(event.x/surfaceW, event.y/surfaceH, elapsedSeconds-sceneStart)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (!visible) syncPlayback()
            stopFrameLoops()
            if (visible) {
                reloadPrefs()
                lastFrameNanos = 0L
                startAppropriateLoop()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            val clamped = if (xOffset.isFinite()) xOffset.coerceIn(0f, 1f) else return
            if (firstObservedOffset.isNaN()) {
                firstObservedOffset = clamped
                minObservedOffset = clamped
            } else {
                if (kotlin.math.abs(clamped - firstObservedOffset) > 0.01f) {
                    seenOffsetChange = true
                }
                if (clamped < minObservedOffset) {
                    minObservedOffset = clamped
                }
            }
            if (clamped <= 0.001f || clamped >= 0.999f) {
                seenOffsetChange = true
            }
            val changed = kotlin.math.abs(clamped - pageXOffset) > 0.001f
            pageXOffset = clamped
            pageXStep = if (xOffsetStep.isFinite() && xOffsetStep > 0.005f && xOffsetStep <= 1.0f) {
                xOffsetStep
            } else {
                0f
            }
            if (visible && changed && onlyOnFirstPage && !needsContinuousFrames()) {
                drawFrame(0.016f)
            }
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!visible || destroyed || !surfaceReady || !needsContinuousFrames()) return
            // Cap wallpaper animations to ~30fps to save GPU/battery on high-refresh displays.
            if (lastFrameNanos != 0L && frameTimeNanos - lastFrameNanos < TARGET_FRAME_INTERVAL_NANOS) {
                choreographer.postFrameCallback(this)
                return
            }
            val dt = if (lastFrameNanos == 0L) {
                0.033f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
            }
            lastFrameNanos = frameTimeNanos
            drawFrame(dt)
            choreographer.postFrameCallback(this)
        }

        private fun refreshSystemMotionFlags() {
            reduceMotionCached = runCatching {
                Settings.Global.getFloat(
                    applicationContext.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }.getOrDefault(false)
            powerSaveCached = powerManager?.isPowerSaveMode == true
        }

        private fun isReduceMotionEnabled(): Boolean = reduceMotionCached || powerSaveCached

        private fun needsContinuousFrames(): Boolean {
            if (isReduceMotionEnabled()) return false
            if (powerManager?.isInteractive == false) return false
            val moving = when (activePreset) {
                WallpaperPreset.LIVE_MIDNIGHT_SIGNAL -> SignalEffect.RAIN in signalEffects ||
                    SignalEffect.CITY in signalEffects || (signalPlaying && signalEffects.any { it != SignalEffect.SYNC })
                in SceneMotion.groups.keys -> sceneMotion.isNotEmpty()
                WallpaperPreset.LIVE_MIDNIGHT_GARAGE -> garageEffects.isNotEmpty()
                WallpaperPreset.LIVE_VELVET -> velvetEffects.isNotEmpty()
                else -> activePreset?.isLive == true
            }
            if (moving) return true
            return widgetSlots.any { it.type == DailyWidgetType.GLASS_WEATHER }
        }

        private fun updateWeatherSyncUse(inUse: Boolean) {
            if (usesWeatherSync == inUse) return
            usesWeatherSync = inUse
            WeatherSyncWorker.updateWallpaperUse(applicationContext, inUse)
        }

        private fun stopFrameLoops() {
            choreographer.removeFrameCallback(this)
            mainHandler.removeCallbacks(staticTickRunnable)
        }

        private fun startAppropriateLoop() {
            stopFrameLoops()
            if (!visible) return
            if (needsContinuousFrames()) {
                choreographer.postFrameCallback(this)
            } else {
                drawFrame(0.016f)
                scheduleNextStaticTick()
            }
        }

        private fun scheduleNextStaticTick() {
            mainHandler.removeCallbacks(staticTickRunnable)
            if (!visible || needsContinuousFrames()) return
            val hasTimeSensitiveWidget = (activePreset == WallpaperPreset.LIVE_ORBITAL_HORIZON && orbitalConfig.syncWithTime) ||
                activePreset == WallpaperPreset.LIVE_ONE_DAY ||
                activePreset == WallpaperPreset.LIVE_RAIN_GLASS ||
                widgetSlots.any {
                    it.type == DailyWidgetType.RADIAL_DIAL_CLOCK ||
                        it.type == DailyWidgetType.LIQUID_GLASS_CLOCK ||
                        it.type == DailyWidgetType.SOLAR_ARC ||
                        it.type == DailyWidgetType.BENTO_AGENDA ||
                        it.type == DailyWidgetType.BENTO_BATTERY ||
                        it.type == DailyWidgetType.STEPS_BAR_CHART
                }
            if (!hasTimeSensitiveWidget) return
            val now = System.currentTimeMillis()
            val delayMs = (60_000L - (now % 60_000L) + 120L).coerceIn(500L, 60_500L)
            mainHandler.postDelayed(staticTickRunnable, delayMs)
        }

        private fun reloadPrefs() {
            snapshot = WeatherPrefs.loadSnapshot(applicationContext)
            nightCheckedAt = 0L
            cachedDataAt = 0L
            useFahrenheit = WeatherPrefs.useFahrenheit(applicationContext)
            onlyOnFirstPage = WeatherPrefs.onlyOnFirstPage(applicationContext)
            wallpaperDim = WeatherPrefs.wallpaperDim(applicationContext)
            widgetSlots = WallpaperLayoutPrefs.loadSlots(applicationContext)
            val next = WallpaperPreset.fromId(WeatherPrefs.wallpaperPresetId(applicationContext))
            if (activePreset != next) {
                garageStart = elapsedSeconds
                sceneStart = elapsedSeconds
            }
            sceneMotion = SceneMotion.load(applicationContext, next)
            pond = if (next == WallpaperPreset.LIVE_KOI) pond ?: KoiPond() else null
            setTouchEventsEnabled(pond != null &&
                (SceneMotion.FOLLOW in sceneMotion || SceneMotion.RIPPLE in sceneMotion))
            activePreset = next
            garageEffects = GarageEffect.load(applicationContext)
            signalEffects = SignalEffect.load(applicationContext)
            syncPlayback()
            velvetEffects = VelvetEffect.load(applicationContext)
            blackHoleConfig = BlackHolePrefs.load(applicationContext)
            orbitalConfig = OrbitalHorizonPrefs.load(applicationContext)
            shaderConfigs = ShaderWallpaperPrefs.loadAll(applicationContext)
            reloadWallpaperPhotoAsync(force = false)
            refreshWidgetDataIfNeeded(System.currentTimeMillis())
            updateWeatherSyncUse(
                !isPreview && (
                    activePreset == WallpaperPreset.LIVE_RAIN_GLASS ||
                        widgetSlots.any { it.type == DailyWidgetType.GLASS_WEATHER || it.type == DailyWidgetType.SOLAR_ARC }
                    ),
            )
            if (visible) {
                startAppropriateLoop()
            }
        }

        private fun refreshWidgetDataIfNeeded(nowMillis: Long) {
            if (nowMillis - cachedDataAt > 30_000L || nowMillis < cachedDataAt) {
                cachedSolar = DailyWidgetDataProvider.loadSolarArcState(applicationContext, nowMillis)
                cachedBattery = DailyWidgetDataProvider.loadBatteryState(applicationContext)
                cachedSteps = DailyWidgetDataProvider.loadStepsState(applicationContext, nowMillis)
                cachedDataAt = nowMillis
                if (widgetSlots.any { it.type == DailyWidgetType.BENTO_AGENDA }) {
                    agendaLoadJob?.cancel()
                    agendaLoadJob = engineScope.launch {
                        val loaded = DailyWidgetDataProvider.loadAgendaStateAsync(applicationContext, nowMillis)
                        withContext(Dispatchers.Main) {
                            cachedAgenda = loaded
                            if (visible && !needsContinuousFrames()) {
                                drawFrame(0.016f)
                            }
                        }
                    }
                }
            }
        }

        private fun reloadWallpaperPhotoAsync(force: Boolean) {
            val version = WeatherPrefs.wallpaperPhotoVersion(applicationContext)
            if (!force && version == loadedPhotoVersion) return
            loadedPhotoVersion = version

            val preset = activePreset
            val targetW = surfaceW.coerceIn(360, 1440)
            val targetH = surfaceH.coerceIn(640, 2560)

            photoLoadJob?.cancel()
            if (preset != null && preset.isLive) {
                swapBitmaps(null, null)
                return
            }

            photoLoadJob = engineScope.launch(Dispatchers.IO) {
                val pair: Pair<Bitmap, Bitmap>? = if (preset != null) {
                    runCatching {
                        val rendered = LiquidGlassWallpaperRenderer.renderBitmap(preset, targetW, targetH)
                        val blurred = LiquidGlassWallpaperRenderer.createSoftBlurredCopy(rendered)
                        rendered to blurred
                    }.getOrNull()
                } else {
                    val file = WeatherPrefs.wallpaperPhotoFile(applicationContext)
                    if (!file.exists() || file.length() == 0L) {
                        null
                    } else {
                        runCatching {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.absolutePath, opts)
                            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
                            var sample = 1
                            while (opts.outWidth / (sample * 2) >= targetW || opts.outHeight / (sample * 2) >= targetH) {
                                sample *= 2
                            }
                            val decoded = BitmapFactory.decodeFile(
                                file.absolutePath,
                                BitmapFactory.Options().apply { inSampleSize = sample },
                            ) ?: return@runCatching null
                            decoded to LiquidGlassWallpaperRenderer.createSoftBlurredCopy(decoded)
                        }.getOrNull()
                    }
                }

                withContext(Dispatchers.Main) {
                    if (destroyed) {
                        pair?.first?.recycle()
                        pair?.second?.recycle()
                        return@withContext
                    }
                    swapBitmaps(pair?.first, pair?.second)
                    if (visible && !needsContinuousFrames()) {
                        drawFrame(0.016f)
                    }
                }
            }
        }

        private fun swapBitmaps(nextBg: Bitmap?, nextBlurred: Bitmap?) {
            if (destroyed) {
                nextBg?.recycle()
                nextBlurred?.recycle()
                return
            }
            val oldBg = bgBitmap
            val oldBlur = bgBlurredBitmap
            bgBitmap = nextBg
            bgBlurredBitmap = nextBlurred
            if (oldBg !== nextBg) oldBg?.recycle()
            if (oldBlur !== nextBlurred) oldBlur?.recycle()
        }

        private fun drawFrame(dt: Float) {
            if (destroyed || !surfaceReady) return
            val holder = surfaceHolder ?: return
            if (holder.surface?.isValid != true) return
            val canvas = try {
                holder.lockHardwareCanvas()
            } catch (_: Throwable) {
                try {
                    holder.lockCanvas()
                } catch (_: Throwable) {
                    null
                }
            } ?: return

            try {
                runCatching { renderScene(canvas, dt) }
                    .onFailure { Log.w(TAG, "Wallpaper frame render failed", it) }
            } finally {
                try {
                    holder.unlockCanvasAndPost(canvas)
                } catch (_: Throwable) {
                    // Surface may already be torn down
                }
            }
        }

        private fun isNightCached(nowMillis: Long): Boolean {
            if (nowMillis - nightCheckedAt > 60_000L || nowMillis < nightCheckedAt) {
                nightCache = snapshot.isNight(nowMillis)
                nightCheckedAt = nowMillis
            }
            return nightCache
        }

        private fun renderScene(canvas: Canvas, dt: Float) {
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            val t = snapshot.intensity.coerceIn(0f, 1f)
            val wind = snapshot.windStrength.coerceIn(0f, 1f)
            val reduceMotion = isReduceMotionEnabled()
            if (!reduceMotion) {
                elapsedSeconds += dt
            }

            val nowMillis = System.currentTimeMillis()

            // 1. Full-screen background
            val preset = activePreset
            val isLiveBackdrop = preset != null && preset.isLive
            val photo = bgBitmap
            when {
                isLiveBackdrop -> {
                    LiquidGlassWallpaperRenderer.draw(
                        canvas = canvas,
                        preset = preset!!,
                        width = w,
                        height = h,
                        timeSeconds = when {
                            !reduceMotion && preset == WallpaperPreset.LIVE_MIDNIGHT_GARAGE -> elapsedSeconds - garageStart
                            !reduceMotion && preset in SceneMotion.groups -> elapsedSeconds - sceneStart
                            !reduceMotion -> elapsedSeconds
                            preset == WallpaperPreset.LIVE_VELVET -> 0f
                            else -> 1.8f
                        },
                        sceneMotion = if (reduceMotion && preset == WallpaperPreset.LIVE_KOI) emptySet() else sceneMotion,
                        pond = pond,
                        garageEffects = garageEffects,
                        velvetEffects = velvetEffects,
                        signalEffects = signalEffects,
                        signalPlaying = signalPlaying,
                        blackHoleConfig = blackHoleConfig,
                        orbitalConfig = orbitalConfig,
                        shaderConfig = shaderConfigs[preset],
                        pageOffset = if (seenOffsetChange) pageXOffset else 0.5f,
                        solarProgress = cachedSolar.curveProgress,
                        nowUtcMillis = nowMillis,
                        weatherLat = if (snapshot.isLiveSynced) snapshot.latitude else null,
                        weatherLon = if (snapshot.isLiveSynced) snapshot.longitude else null,
                        weatherCity = if (snapshot.isLiveSynced) snapshot.city else null,
                        context = applicationContext,
                        weatherIntensity = t,
                        weatherWind = wind,
                        isNight = isNightCached(nowMillis),
                    )
                }
                photo != null && !photo.isRecycled -> {
                    drawCenterCrop(canvas, photo, w, h, bgPaint)
                    if (wallpaperDim > 0.005f) {
                        dimPaint.color = Color.argb((wallpaperDim * 255f).toInt().coerceIn(0, 180), 0, 0, 0)
                        canvas.drawRect(0f, 0f, w, h, dimPaint)
                    }
                }
                else -> {
                    drawDefaultBackdrop(canvas, w, h, t)
                }
            }

            val slots = widgetSlots
            if (slots.isEmpty()) return

            // 2. "Page 1 only" slide/fade factor (never hide in preview)
            val pageProgress = if (onlyOnFirstPage && !isPreview && seenOffsetChange) {
                val isRtl = resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
                val distFromPage1 = if (isRtl) 1f - pageXOffset else pageXOffset
                val step = if (pageXStep > 0f) pageXStep else 0.25f
                (distFromPage1 / step).coerceIn(0f, 1.4f)
            } else {
                0f
            }
            val widgetAlpha = (1f - pageProgress * 1.15f).coerceIn(0f, 1f)
            if (widgetAlpha <= 0.01f) return

            refreshWidgetDataIfNeeded(nowMillis)

            val slideOffsetX = -pageProgress * w * 0.75f
            val marginX = w * 0.03f
            val marginY = h * 0.04f
            val blurred = bgBlurredBitmap
            val isDarkUi = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val isNight = isNightCached(nowMillis)
            val puffs = WeatherCloudPuffCache.getOrNull()

            var steppedWeather = false
            for (slot in slots) {
                val cardW = (w * slot.widthFraction).coerceIn(w * 0.30f, w * 0.94f)
                val cardH = (cardW / slot.effectiveAspectRatio).coerceIn(120f, h * 0.65f)
                val baseLeft = (w * slot.centerX - cardW * 0.5f)
                    .coerceIn(marginX, (w - cardW - marginX).coerceAtLeast(marginX))
                val cardLeft = baseLeft + slideOffsetX
                val cardTop = (h * slot.centerY - cardH * 0.5f)
                    .coerceIn(marginY, (h - cardH - marginY).coerceAtLeast(marginY))
                cardRect.set(cardLeft, cardTop, cardLeft + cardW, cardTop + cardH)

                val layerSave = if (widgetAlpha < 0.99f) {
                    canvas.saveLayerAlpha(
                        cardLeft - 32f,
                        cardTop - 32f,
                        cardRect.right + 32f,
                        cardRect.bottom + 32f,
                        (widgetAlpha * 255).toInt(),
                    )
                } else {
                    canvas.save()
                }

                if (slot.type == DailyWidgetType.GLASS_WEATHER) {
                    val cardSize = min(cardW, cardH)
                    val cornerRadius = cardSize * 0.22f
                    sqRect.set(cardLeft, cardTop, cardLeft + cardSize, cardTop + cardSize)
                    val kind = snapshot.visualKind
                    if (!steppedWeather && !reduceMotion) {
                        sim.updateBounds(cardSize, cardSize, cornerRadius)
                        sim.step(dt, intensity = t, windStrength = wind, kind = kind)
                        steppedWeather = true
                    }

                    clipPath.reset()
                    clipPath.addRoundRect(sqRect, cornerRadius, cornerRadius, Path.Direction.CW)
                    canvas.clipPath(clipPath)
                    if (blurred != null && !blurred.isRecycled) {
                        drawCenterCrop(canvas, blurred, w, h, bgPaint)
                    }
                    canvas.save()
                    canvas.translate(cardLeft, cardTop)
                    if (reduceMotion) {
                        weatherRenderer.drawStaticCube(
                            canvas = canvas,
                            rect = RectF(0f, 0f, cardSize, cardSize),
                            snapshot = snapshot,
                            useFahrenheit = useFahrenheit,
                            transparentOverWallpaper = true,
                            puffs = puffs,
                            nowMillis = nowMillis,
                        )
                    } else {
                        weatherRenderer.drawLiveBackdropAndAtmosphere(
                            canvas = canvas,
                            s = cardSize,
                            cornerRadius = cornerRadius,
                            intensity = t,
                            kind = kind,
                            isNight = isNight,
                            engine = sim,
                            puffs = puffs,
                            transparentOverWallpaper = true,
                        )
                        val unit = snapshot.unitSymbol(useFahrenheit)
                        weatherRenderer.drawTextAndIcon(
                            canvas = canvas,
                            s = cardSize,
                            city = snapshot.city,
                            tempText = "${snapshot.displayTemp(useFahrenheit)}$unit",
                            conditionLabel = snapshot.conditionLabel,
                            highLowText = "H:${snapshot.displayHigh(useFahrenheit)}°  L:${snapshot.displayLow(useFahrenheit)}°",
                            kind = kind,
                            isNight = isNight,
                            windStrength = wind,
                            elapsedSec = sim.elapsed,
                        )
                    }
                    canvas.restore()
                } else {
                    val hasBlurBackdrop = slot.type.style == DailyWidgetStyle.LIQUID_GLASS &&
                        blurred != null && !blurred.isRecycled
                    val useLiquidGlassBackdrop = hasBlurBackdrop ||
                        (slot.type.style == DailyWidgetStyle.LIQUID_GLASS && isLiveBackdrop)
                    if (hasBlurBackdrop) {
                        val cr = when (slot.type) {
                            DailyWidgetType.LIQUID_GLASS_CLOCK -> cardH * 0.24f
                            DailyWidgetType.SOLAR_ARC -> min(cardW, cardH) * 0.22f
                            else -> cardH * 0.18f
                        }
                        canvas.save()
                        clipPath.reset()
                        clipPath.addRoundRect(cardRect, cr, cr, Path.Direction.CW)
                        canvas.clipPath(clipPath)
                        drawCenterCrop(canvas, blurred!!, w, h, bgPaint)
                        canvas.restore()
                    }

                    val slotDark = slot.surfaceTheme.resolveDark(
                        preset?.effectiveIsDark(shaderConfigs[preset]) ?: isDarkUi,
                    )
                    when (slot.type) {
                        DailyWidgetType.SOLAR_ARC ->
                            DailyWidgetRenderer.drawSolarArc(canvas, cardRect, cachedSolar, overWallpaperBlur = useLiquidGlassBackdrop)
                        DailyWidgetType.RADIAL_DIAL_CLOCK ->
                            DailyWidgetRenderer.drawRadialDialClock(canvas, cardRect, nowMillis, overWallpaperBlur = useLiquidGlassBackdrop)
                        DailyWidgetType.LIQUID_GLASS_CLOCK ->
                            DailyWidgetRenderer.drawLiquidGlassClock(canvas, cardRect, nowMillis, overWallpaperBlur = useLiquidGlassBackdrop)
                        DailyWidgetType.STEPS_BAR_CHART ->
                            DailyWidgetRenderer.drawStepsBarChart(canvas, cardRect, cachedSteps)
                        DailyWidgetType.BENTO_BATTERY ->
                            DailyWidgetRenderer.drawBentoBattery(canvas, cardRect, cachedBattery, darkSurface = slotDark)
                        DailyWidgetType.BENTO_AGENDA -> {
                            // Redact private agenda item titles when rendered behind the lock screen.
                            val agendaToDraw = if (keyguardManager?.isKeyguardLocked == true) {
                                cachedAgenda.copy(
                                    eventCountLabel = if (cachedAgenda.items.isNotEmpty()) {
                                        "${cachedAgenda.items.size} private"
                                    } else {
                                        cachedAgenda.eventCountLabel
                                    },
                                    items = emptyList(),
                                )
                            } else {
                                cachedAgenda
                            }
                            DailyWidgetRenderer.drawBentoAgenda(canvas, cardRect, agendaToDraw, darkSurface = slotDark)
                        }
                        DailyWidgetType.GLASS_WEATHER -> Unit
                    }
                }

                canvas.restoreToCount(layerSave)
            }
        }

        private fun drawCenterCrop(canvas: Canvas, bmp: Bitmap, viewW: Float, viewH: Float, paint: Paint) {
            val bw = bmp.width.toFloat()
            val bh = bmp.height.toFloat()
            val scale = max(viewW / bw, viewH / bh)
            val scaledW = bw * scale
            val scaledH = bh * scale
            val left = (viewW - scaledW) * 0.5f
            val top = (viewH - scaledH) * 0.5f
            srcRect.set(0, 0, bmp.width, bmp.height)
            dstRect.set(left, top, left + scaledW, top + scaledH)
            canvas.drawBitmap(bmp, srcRect, dstRect, paint)
        }

        private fun drawDefaultBackdrop(canvas: Canvas, w: Float, h: Float, t: Float) {
            val top = lerpColor(0xFF102238.toInt(), 0xFF0A0E14.toInt(), t)
            val mid = lerpColor(0xFF182C44.toInt(), 0xFF12171F.toInt(), t)
            val bot = lerpColor(0xFF0C141E.toInt(), 0xFF07090D.toInt(), t)
            defaultBgPaint.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(top, mid, bot),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, defaultBgPaint)
        }
    }

    private companion object {
        const val TAG = "WeatherGlassWallpaper"
        const val TARGET_FRAME_INTERVAL_NANOS = 31_000_000L // ~30 fps cap
        val WEATHER_KEYS = setOf(
            "city", "lat", "lon", "temp_c", "high_c", "low_c",
            "wind_kmh", "wmo_code", "intensity", "wind_strength",
            "condition_label", "updated_at", "is_live",
            "sunrise_millis", "sunset_millis", "utc_offset_seconds",
            "use_fahrenheit",
        )
    }
}
