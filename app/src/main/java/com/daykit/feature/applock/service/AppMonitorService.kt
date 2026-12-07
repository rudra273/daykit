package com.daykit.feature.applock.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.daykit.DayKitApplication
import com.daykit.MainActivity
import com.daykit.R
import com.daykit.navigation.QuickAction
import com.daykit.core.util.TimeFormat
import com.daykit.feature.reminder.notification.TodayReminderPreview
import com.daykit.feature.reminder.notification.nextReminderToday
import java.time.Instant
import java.time.ZoneId
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.permissions.AppLockPermissionChecker
import com.daykit.core.security.CredentialKind
import com.daykit.core.session.AppLockSessionManager
import com.daykit.feature.applock.domain.SamsungSecureFolderSupport
import com.daykit.feature.applock.domain.SettingsPackageResolver
import com.daykit.feature.applock.ui.LockActivity
import com.daykit.feature.focus.data.FocusAppLimitCache
import com.daykit.feature.focus.data.FocusEssentialPackages
import com.daykit.feature.focus.data.FocusModeSnapshot
import com.daykit.feature.focus.data.FocusModeStore
import com.daykit.feature.focus.data.FocusScheduleCache
import com.daykit.feature.focus.data.FocusUsageTracker
import com.daykit.feature.focus.service.FocusNotifier
import com.daykit.feature.focus.ui.FocusModeActivity
import com.daykit.feature.widget.updateDayflowWidgets
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

class AppMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var detector: ForegroundAppDetector
    private lateinit var overlayController: LockOverlayController
    // Read on the poll loop for scheduled focus sessions. Plain prefs, so it
    // works before the encrypted DB is unlocked — same reason as
    // LockedPackageCache. Never swap this for the repository.
    private lateinit var focusScheduleCache: FocusScheduleCache
    private lateinit var focusAppLimitCache: FocusAppLimitCache
    private lateinit var focusModeStore: FocusModeStore
    private var essentialFocusPackages: Set<String> = emptySet()
    private var launcherPackages: Set<String> = emptySet()
    private var lastMinimalRedirectPackage: String? = null
    private var lastMinimalRedirectAtMillis = 0L
    private val notifiedDailyLimits = mutableSetOf<String>()
    private lateinit var settingsPackage: String
    @Volatile
    private var lockedPackages = emptySet<String>()
    // Package -> epoch-millis at which its strict timed lock ("focus block")
    // expires. While now < expiry the app is blocked regardless of PIN grants.
    @Volatile
    private var focusBlockedPackages = emptyMap<String, Long>()
    @Volatile
    private var enabledAppLimits = emptyMap<String, Int>()
    @Volatile
    private var biometricEnabled = false
    @Volatile
    private var lastForegroundPackage: String? = null
    @Volatile
    private var lastForegroundClassName: String? = null
    @Volatile
    private var activeActivityLockPackage: String? = null
    // Guards the usage fields below, which the poll loop writes and the main
    // thread reads through the overlay's isFocusBlocked check.
    private val usageLock = Any()
    private var activeForegroundStartedMillis = 0L
    private var activeForegroundPackageForUsage: String? = null
    private var cachedUsageToday = emptyMap<String, Long>()
    private var lastUsageQueryMillis = 0L
    private var cachedStartOfDayMillis = 0L
    // Adaptive polling: we only need the fast 250ms cadence for a short burst
    // right after a foreground change (to cover a locked app before the user
    // sees it). Once the foreground app is stable we back off to a ~1s cadence,
    // which cuts steady-state UsageStats queries ~4x with no switch latency.
    private var fastPollUntilMillis = 0L
    // True when the current activity lock is a focus-block countdown (vs a PIN
    // challenge). Lets us re-arm a PIN gate once a block expires on the same app.
    @Volatile
    private var activeActivityLockIsFocus = false

    @Volatile
    private var screenInteractive = true
    private val sessionResetReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    resetLockSession()
                }

                Intent.ACTION_SCREEN_ON -> screenInteractive = true

                Intent.ACTION_USER_PRESENT -> resetLockSession()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Foreground promotion keeps the monitor alive while DayKit is backgrounded;
        // as a plain background service the OS killed it within minutes, leaving
        // locked apps unprotected until DayKit was reopened.
        startForeground(NOTIFICATION_ID, buildNotification())
        val container = (application as DayKitApplication).container
        detector = ForegroundAppDetector(this)
        focusScheduleCache = container.focusScheduleCache
        focusAppLimitCache = container.focusAppLimitCache
        focusModeStore = container.focusModeStore
        essentialFocusPackages = FocusEssentialPackages.resolveEssentialPackages(this)
        launcherPackages = FocusEssentialPackages.resolveLauncherPackages(this)
        settingsPackage = SettingsPackageResolver.resolve(this)
        overlayController = LockOverlayController(
            context = this,
            credentialRepository = container.credentialRepository,
            onBiometricRequested = { packageName -> launchActivityLockScreen(packageName) },
            isFocusBlocked = { packageName ->
                val now = System.currentTimeMillis()
                val manuallyBlocked = focusBlockedPackages[packageName]?.let { it > now } == true
                // Session windows count too, or a PIN entered on the overlay
                // could open an app a scheduled session is blocking.
                val sessionBlocked = focusScheduleCache.activeWindows(now)
                    .containsKey(packageName)
                val limitBlocked = isDailyLimitExceeded(packageName, now)
                manuallyBlocked || sessionBlocked || limitBlocked
            },
        )
        // Seed synchronously from the prefs caches so there is no window where the
        // monitor loop runs with an empty locked set or stale biometric flag.
        lockedPackages = container.appLockRepository.getLockedPackages()
        focusBlockedPackages = container.focusRepository.activeFocusPackages()
            .mapNotNull { pkg ->
                container.focusRepository.focusBlockUntil(pkg)?.let { pkg to it }
            }
            .toMap()
        enabledAppLimits = focusAppLimitCache.getEnabledLimits()
        biometricEnabled = container.settingFlagCache
            .get(SecureSettingRepository.KEY_BIOMETRIC_ENABLED) == true
        screenInteractive = getSystemService(PowerManager::class.java)?.isInteractive != false
        registerSessionResetReceiver()
        observeLockedApps()
        observeFocusBlocks()
        observeAppLimits()
        observeBiometricSetting()
        monitorForegroundApps()
        observeTodayReminder()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppLockPermissionChecker.hasUsageAccess(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { unregisterReceiver(sessionResetReceiver) }
        resetLockSession()
        mainHandler.post { overlayController.dismiss() }
        scope.cancel()
        super.onDestroy()
    }

    private fun registerSessionResetReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, sessionResetReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun resetLockSession() {
        AppLockSessionManager.clearAll()
        activeActivityLockPackage = null
        activeActivityLockIsFocus = false
        lastForegroundPackage = null
        lastForegroundClassName = null
        mainHandler.post { overlayController.dismiss() }
        synchronized(usageLock) {
            activeForegroundStartedMillis = 0L
            activeForegroundPackageForUsage = null
        }
    }

    private fun observeAppLimits() {
        val container = (application as DayKitApplication).container
        scope.launch(Dispatchers.IO) {
            flow { emitAll(container.focusAppLimitRepository.observeAppLimits()) }
                .catch { /* keep current cache; DB may be unavailable */ }
                .collect { limits ->
                    enabledAppLimits = limits.filter { it.enabled }.associate { it.packageName to it.dailyLimitMinutes }
                    focusAppLimitCache.putEnabledLimits(enabledAppLimits)
                }
        }
    }

    // Called from the poll loop and, via the overlay's isFocusBlocked, background workers.
    private fun getTodayUsageMillis(targetPackage: String, now: Long): Long = synchronized(usageLock) {
        val startOfDay = FocusUsageTracker.getStartOfDayMillis(now)
        if (startOfDay != cachedStartOfDayMillis || now - lastUsageQueryMillis > USAGE_QUERY_INTERVAL_MILLIS) {
            if (startOfDay != cachedStartOfDayMillis && activeForegroundStartedMillis in 1 until startOfDay) {
                activeForegroundStartedMillis = startOfDay
            }
            cachedStartOfDayMillis = startOfDay
            cachedUsageToday = FocusUsageTracker.queryTodayUsageStats(this, now)
            lastUsageQueryMillis = now
        }
        val baseUsage = cachedUsageToday[targetPackage] ?: 0L
        val ongoingSession = if (activeForegroundPackageForUsage == targetPackage) {
            unaccountedForegroundMillis(now)
        } else 0L
        baseUsage + ongoingSession
    }

    /**
     * Live foreground time the cached query has not seen yet. The query already
     * includes the open session up to [lastUsageQueryMillis], so only time after
     * the later of that and the session start is new. Caller holds [usageLock].
     */
    private fun unaccountedForegroundMillis(now: Long): Long {
        if (activeForegroundStartedMillis <= 0L) return 0L
        val countedUntil = maxOf(activeForegroundStartedMillis, lastUsageQueryMillis)
        return (now - countedUntil).coerceAtLeast(0L)
    }

    private fun isDailyLimitExceeded(targetPackage: String, now: Long): Boolean {
        val limitMinutes = enabledAppLimits[targetPackage] ?: return false
        val usageMillis = getTodayUsageMillis(targetPackage, now)
        return usageMillis >= limitMinutes * 60_000L
    }

    private fun observeLockedApps() {
        val repository = (application as DayKitApplication).container.appLockRepository
        scope.launch {
            repository.observeLockedApps()
                .catch { lockedPackages = emptySet() }
                .collect { apps ->
                    lockedPackages = apps.map { it.packageName }.toSet()
                    (application as DayKitApplication).container.lockedPackageCache
                        .putPackages(lockedPackages)
                }
        }
    }

    private fun observeFocusBlocks() {
        val repository = (application as DayKitApplication).container.focusRepository
        scope.launch {
            repository.observeFocusBlocks()
                .catch { focusBlockedPackages = emptyMap() }
                .collect { blocks ->
                    focusBlockedPackages = blocks.associate { it.packageName to it.lockUntilMillis }
                }
        }
    }

    private fun observeBiometricSetting() {
        val container = (application as DayKitApplication).container
        scope.launch(Dispatchers.IO) {
            flow { emitAll(container.secureSettingRepository.observeBoolean(SecureSettingRepository.KEY_BIOMETRIC_ENABLED)) }
                .catch { /* keep cached settingFlagCache value */ }
                .collect { enabled ->
                    biometricEnabled = enabled == true
                }
        }
    }

    private fun monitorForegroundApps() {
        scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                // Always check Minimal Focus Mode expiry even while screen is off so timed
                // sessions finish cleanly on schedule and notify the user.
                val minimalSnapshot = focusModeStore.snapshot()
                if (minimalSnapshot.isExpired(now)) {
                    handleMinimalFocusExpired(minimalSnapshot)
                }

                // No app can come to the foreground while the screen is off, so skip
                // the usage-stats query entirely; the saved budget funds the faster
                // interactive poll below.
                if (!screenInteractive) {
                    delay(SCREEN_OFF_POLL_INTERVAL_MILLIS)
                    continue
                }

                val foregroundApp = runCatching { detector.currentResumedApp() }.getOrNull()
                val detectedPackage = foregroundApp?.packageName
                val foregroundPackage = detectedPackage ?: lastForegroundPackage
                val foregroundClassName = if (detectedPackage != null) {
                    foregroundApp.className
                } else {
                    lastForegroundClassName
                }

                // When UsageStats has no event in the 20s lookback (e.g. watching a video or
                // reading continuously), fall back to lastForegroundPackage so daily limits,
                // scheduled routines, Quick Peek expiry, and App Lock TTL still enforce on time.
                if (foregroundPackage == null) {
                    val fastPoll = now < fastPollUntilMillis
                    delay(if (fastPoll) FAST_POLL_INTERVAL_MILLIS else IDLE_POLL_INTERVAL_MILLIS)
                    continue
                }

                if (detectedPackage != null && detectedPackage != lastForegroundPackage) {
                    synchronized(usageLock) {
                        val oldPkg = activeForegroundPackageForUsage
                        if (oldPkg != null) {
                            val currentBase = cachedUsageToday[oldPkg] ?: 0L
                            cachedUsageToday = cachedUsageToday +
                                (oldPkg to (currentBase + unaccountedForegroundMillis(now)))
                        }
                        activeForegroundPackageForUsage = detectedPackage
                        activeForegroundStartedMillis = now
                    }
                    lastForegroundPackage = detectedPackage
                    lastForegroundClassName = foregroundApp.className
                    // A switch just happened — poll fast for a short burst so the
                    // lock covers the app immediately, then let the loop settle
                    // back to the idle cadence below.
                    fastPollUntilMillis = now + FAST_POLL_DURATION_MILLIS
                    if (detectedPackage == packageName && activeActivityLockPackage != null) {
                        // Keep the active challenge in front without clearing the target session.
                    } else {
                        if (detectedPackage != packageName) {
                            activeActivityLockPackage = null
                            activeActivityLockIsFocus = false
                        }
                        // Evicting (or, in a relaxed re-lock mode, stamping) every other
                        // package's grant is safe here: a real app switch always
                        // surfaces the new package as a resume event.
                        AppLockSessionManager.onForegroundChanged(detectedPackage)
                    }
                } else if (detectedPackage != null) {
                    lastForegroundClassName = foregroundApp.className
                }

                // Strict timed lock: while now < expiry the app is blocked no
                // matter what — a PIN grant must NOT satisfy it. This is OR'd in
                // ahead of the normal grant check and applies even to apps that
                // are not in the PIN-locked set.
                // A scheduled session blocks its group's apps for the duration of
                // the window. Read straight from the prefs cache — never the
                // repository, which would touch the encrypted DB and may be
                // unavailable here. It also self-corrects if the end alarm was
                // deferred by Doze, since the window simply stops matching.
                val sessionUntil = focusScheduleCache
                    .activeWindows(now)[foregroundPackage]
                    ?.endMillis
                    ?.takeIf { it > now }

                val limitExceeded = isDailyLimitExceeded(foregroundPackage, now)
                val limitUntil = if (limitExceeded) {
                    val dayKey = LocalDate.now().toString()
                    val notifyKey = "$dayKey:$foregroundPackage"
                    if (notifiedDailyLimits.add(notifyKey)) {
                        val limitMin = enabledAppLimits[foregroundPackage] ?: 0
                        if (limitMin > 0) {
                            FocusNotifier.notifyDailyLimitReached(
                                context = this@AppMonitorService,
                                packageName = foregroundPackage,
                                appLabel = resolveLabel(foregroundPackage),
                                limitMinutes = limitMin,
                                dayKey = dayKey,
                            )
                        }
                    }
                    FocusUsageTracker.getEndOfDayMillis(now)
                } else null

                val focusBlockUntil = listOfNotNull(
                    focusBlockedPackages[foregroundPackage]
                        ?.takeIf { it > now },
                    sessionUntil,
                    limitUntil,
                ).maxOrNull()
                val focusBlocked = focusBlockUntil != null
                val isDailyLimitBlock = focusBlockUntil != null && focusBlockUntil == limitUntil

                val minimalEnforcing = minimalSnapshot.isEnforcing(now)

                // When a focus block expires, its countdown LockActivity finishes
                // itself. Clear the activity dedup so that if the app is ALSO
                // PIN-locked, the PIN challenge can be re-shown for it (otherwise
                // launchActivityLockScreen would early-return on the stale package).
                // Guarded by activeActivityLockIsFocus so we never reset a live PIN
                // challenge's dedup and relaunch it in a loop.
                if (!focusBlocked &&
                    activeActivityLockIsFocus &&
                    activeActivityLockPackage == foregroundPackage
                ) {
                    activeActivityLockPackage = null
                    activeActivityLockIsFocus = false
                    // Prune the now-expired block from the store so the manage
                    // screen and this service's map drop it promptly rather than
                    // waiting on the flow's own expiry wake-up.
                    (application as DayKitApplication).container.focusRepository.refreshFocusBlocks()
                }

                // Safety invariant: never lock or block emergency dialers, in-call UI, system UI,
                // keyboards, or active calls — even if the user accidentally added one to a block.
                val isEssentialOrCall = foregroundPackage in essentialFocusPackages ||
                    FocusEssentialPackages.isInCall(this@AppMonitorService)

                val notBypassed = foregroundPackage != packageName &&
                    !isEssentialOrCall &&
                    !SamsungSecureFolderSupport.shouldBypassLock(
                        packageName = foregroundPackage,
                        className = foregroundClassName,
                        settingsPackage = settingsPackage,
                    )

                val shouldLock = notBypassed && (
                    focusBlocked ||
                        (
                            foregroundPackage in lockedPackages &&
                                !AppLockSessionManager.isAllowed(foregroundPackage)
                            )
                    )

                val shouldMinimalRedirect = !shouldLock && notBypassed &&
                    FocusEssentialPackages.shouldRedirectToMinimalScreen(
                        foregroundPackage = foregroundPackage,
                        daykitPackage = packageName,
                        allowedPackages = minimalSnapshot.allowedPackages,
                        essentialPackages = essentialFocusPackages,
                        launcherPackages = launcherPackages,
                        isFocusModeEnforcing = minimalEnforcing,
                    )

                if (shouldLock) {
                    launchLockScreen(foregroundPackage, focusBlockUntil, isDailyLimit = isDailyLimitBlock)
                } else if (shouldMinimalRedirect) {
                    mainHandler.post { overlayController.dismiss() }
                    launchMinimalFocusRedirect(foregroundPackage, now)
                } else if (foregroundPackage !in lockedPackages && !focusBlocked) {
                    mainHandler.post { overlayController.dismiss() }
                }

                // Stay on the fast cadence during the post-switch burst, and while
                // a lock is still pending so the challenge lands promptly; otherwise
                // idle-poll to save battery.
                val fastPoll = shouldLock || shouldMinimalRedirect || System.currentTimeMillis() < fastPollUntilMillis
                delay(if (fastPoll) FAST_POLL_INTERVAL_MILLIS else IDLE_POLL_INTERVAL_MILLIS)
            }
        }
    }

    private fun launchLockScreen(
        packageName: String,
        focusBlockUntil: Long? = null,
        isDailyLimit: Boolean = false,
    ) {
        // Route both focus blocks AND Master PIN/biometric challenges through LockActivity
        // so Window.setHideOverlayWindows(true) and FLAG_SECURE always protect credential entry
        // from tapjacking overlays (TYPE_APPLICATION_OVERLAY cannot call setHideOverlayWindows).
        mainHandler.post {
            overlayController.dismiss()
            launchActivityLockScreen(packageName, focusBlockUntil, isDailyLimit)
        }
    }

    private fun launchActivityLockScreen(
        packageName: String,
        focusBlockUntil: Long? = null,
        isDailyLimit: Boolean = false,
    ) {
        if (activeActivityLockPackage == packageName) return
        activeActivityLockPackage = packageName
        activeActivityLockIsFocus = focusBlockUntil != null
        val intent = LockActivity.intent(this, packageName, focusBlockUntil, isDailyLimit)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        runCatching { startActivity(intent) }.onFailure { error ->
            activeActivityLockPackage = null
            activeActivityLockIsFocus = false
            Log.w("AppMonitorService", "Could not start LockActivity for $packageName", error)
        }
    }

    private fun launchMinimalFocusRedirect(blockedPackage: String, nowMillis: Long) {
        if (lastMinimalRedirectPackage == blockedPackage &&
            nowMillis - lastMinimalRedirectAtMillis < MINIMAL_REDIRECT_COOLDOWN_MILLIS
        ) {
            return
        }
        lastMinimalRedirectPackage = blockedPackage
        lastMinimalRedirectAtMillis = nowMillis
        val label = resolveLabel(blockedPackage)
        mainHandler.post {
            val intent = FocusModeActivity.intent(this, blockedAppLabel = label)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                )
            runCatching { startActivity(intent) }
        }
    }

    private fun handleMinimalFocusExpired(expired: FocusModeSnapshot) {
        focusModeStore.stop()
        val minutes = (expired.durationMillis / 60_000L).coerceAtLeast(1L)
        FocusNotifier.notifySessionCompleted(
            context = this,
            sessionId = expired.sessionId,
            minutes = minutes,
            minimalMode = true,
            label = expired.label,
        )
        scope.launch {
            runCatching {
                val container = (application as DayKitApplication).container
                container.dayflowRepository.completeSessionById(expired.sessionId, expired.endAtMillis)
                updateDayflowWidgets(this@AppMonitorService)
            }
        }
    }

    private fun resolveLabel(packageName: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun observeTodayReminder() {
        val container = (application as DayKitApplication).container
        scope.launch {
            val reminders = flow {
                emitAll(container.reminderRepository.observeReminders())
            }.catch { error ->
                Log.w("AppMonitorService", "Could not read upcoming reminders", error)
                emit(emptyList())
            }
            val clock = flow {
                while (true) {
                    val now = System.currentTimeMillis()
                    emit(now)
                    // Refresh at minute boundaries, including the start of a new day.
                    delay(60_000L - now % 60_000L)
                }
            }
            combine(reminders, clock, container.focusModeStore.state) { items, now, minimal ->
                Triple(nextReminderToday(items, now), minimal, now)
            }
                .distinctUntilChanged()
                .collect { (next, minimal, now) ->
                    getSystemService(NotificationManager::class.java)
                        .notify(NOTIFICATION_ID, buildNotification(next, minimal, now))
                }
        }
    }

    private fun buildNotification(
        nextReminder: TodayReminderPreview? = null,
        minimalFocus: FocusModeSnapshot? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): Notification {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "App Lock protection",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Keeps App Lock monitoring active"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        fun actionIntent(action: QuickAction): PendingIntent = PendingIntent.getActivity(
            this,
            action.ordinal + 1,
            Intent(this, MainActivity::class.java).apply {
                this.action = action.intentAction
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val activeMinimal = minimalFocus?.takeIf { it.isRunning(nowMillis) }
        val contentIntent = if (activeMinimal != null) {
            PendingIntent.getActivity(
                this,
                99,
                FocusModeActivity.intent(this).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } else {
            actionIntent(if (nextReminder == null) QuickAction.AddReminder else QuickAction.Reminders)
        }
        val builder = Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentIntent(contentIntent)
            .apply {
                // Hide the "Add reminder" shortcut into MainActivity while Minimal Focus Mode is active.
                if (activeMinimal == null) {
                    addAction(
                        Notification.Action.Builder(
                            android.graphics.drawable.Icon.createWithResource(this@AppMonitorService, R.drawable.ic_reminder),
                            "Add reminder",
                            actionIntent(QuickAction.AddReminder),
                        ).build(),
                    )
                }
            }
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
        if (activeMinimal != null) {
            val title = activeMinimal.label.ifBlank { "Minimal Focus active" }
            val detail = when {
                activeMinimal.isQuickPeeking(nowMillis) -> {
                    val mins = ((activeMinimal.quickPeekRemainingMillis(nowMillis) + 59_999L) / 60_000L).coerceAtLeast(1L)
                    "Quick Peek · ${mins}m left — Tap to return"
                }
                activeMinimal.isOpenEnded -> "Open session — Tap to open Minimal Screen"
                else -> {
                    val mins = ((activeMinimal.remainingMillis(nowMillis) + 59_999L) / 60_000L).coerceAtLeast(1L)
                    "${mins}m left — Tap to open Minimal Screen"
                }
            }
            builder.setContentTitle(title).setContentText(detail)
        } else {
            nextReminder?.let {
                val due = Instant.ofEpochMilli(it.dueAtMillis).atZone(ZoneId.systemDefault())
                builder.setContentTitle(it.title)
                    .setContentText(TimeFormat.format(due.hour, due.minute))
            }
        }
        return builder.build()
    }

    companion object {
        // Fast cadence used only in a burst right after a foreground change (and
        // while a lock is pending); idle cadence used once the foreground app is
        // stable. Backing off from a flat 250ms to 1s at rest is the main battery
        // win, since each tick is a UsageStats query (binder IPC).
        private const val FAST_POLL_INTERVAL_MILLIS = 250L
        private const val IDLE_POLL_INTERVAL_MILLIS = 1_000L
        private const val FAST_POLL_DURATION_MILLIS = 2_000L
        private const val SCREEN_OFF_POLL_INTERVAL_MILLIS = 1_500L
        private const val USAGE_QUERY_INTERVAL_MILLIS = 30_000L
        private const val MINIMAL_REDIRECT_COOLDOWN_MILLIS = 1_200L
        private const val NOTIFICATION_CHANNEL_ID = "app_lock_monitor"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context): Boolean {
            return runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AppMonitorService::class.java),
                )
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AppMonitorService::class.java))
        }
    }
}
