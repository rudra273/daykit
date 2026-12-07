package com.daykit.feature.focus.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.DayKitApplication
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.designsystem.DayKitTheme
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppIconOrMonogram
import com.daykit.core.designsystem.components.ditheredGlow
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.TimeFormat
import com.daykit.feature.applock.domain.InstalledApp
import com.daykit.feature.focus.data.FocusModeSnapshot
import com.daykit.feature.focus.data.FocusModeStore
import com.daykit.feature.focus.service.FocusNotifier
import com.daykit.feature.widget.updateDayflowWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val OledBlack = Color(0xFF000000)
private val MinimalSurface = Color(0xFF12141B)
private val MinimalBorder = Color(0x1AFFFFFF)
private val MinimalAccent = Color(0xFF5E9CFF)
private val MinimalMint = Color(0xFF34D399)
private val MinimalAmber = Color(0xFFFFB020)
private val MinimalCoral = Color(0xFFFF5A5F)
private val MinimalMuted = Color(0xFF8E92A4)

private sealed interface MinimalOverlayState {
    data object None : MinimalOverlayState
    data object UnlockChallenge : MinimalOverlayState
    data object UnlockChoices : MinimalOverlayState
    data class SessionCompleted(val minutesFocused: Long, val label: String) : MinimalOverlayState
}

/**
 * Calm OLED Minimal Screen shown during Minimal Focus Mode.
 *
 * Displays only the clock/timer, user-selected allowed apps, an always-accessible
 * Emergency/Phone dialer button, and the user's chosen mindful Unlock flow.
 */
class FocusModeActivity : FragmentActivity() {
    private val container
        get() = (application as DayKitApplication).container

    private var blockedBannerState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (container.settingFlagCache.get(SecureSettingRepository.KEY_SCREENSHOT_PROTECTION) != false) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        consumeBlockedExtra(intent)
        setContent {
            DayKitTheme {
                MinimalFocusScreen(
                    blockedAppNotice = blockedBannerState,
                    onClearBlockedNotice = { blockedBannerState = null },
                    onMinimizeForPeek = { moveTaskToBack(true) },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeBlockedExtra(intent)
    }

    private fun consumeBlockedExtra(intent: Intent?) {
        val label = intent?.getStringExtra(EXTRA_BLOCKED_APP_LABEL)?.takeIf { it.isNotBlank() }
        if (label != null) {
            blockedBannerState = "$label is paused during Focus Mode"
        }
    }

    @Composable
    private fun MinimalFocusScreen(
        blockedAppNotice: String?,
        onClearBlockedNotice: () -> Unit,
        onMinimizeForPeek: () -> Unit,
        onClose: () -> Unit,
    ) {
        val context = LocalContext.current
        val haptics = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val zone = remember { ZoneId.systemDefault() }

        val snapshot by container.focusModeStore.state.collectAsStateWithLifecycle()
        var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
        var overlay by remember { mutableStateOf<MinimalOverlayState>(MinimalOverlayState.None) }
        var lastActiveSnapshot by remember { mutableStateOf<FocusModeSnapshot?>(null) }

        LaunchedEffect(Unit) {
            installedApps = container.installedAppProvider.loadLaunchableApps()
        }

        LaunchedEffect(blockedAppNotice) {
            if (blockedAppNotice != null) {
                delay(3_200L)
                onClearBlockedNotice()
            }
        }

        // Tick every second to keep timer & clock accurate and handle clean completion.
        LaunchedEffect(Unit) {
            while (true) {
                val now = System.currentTimeMillis()
                nowMillis = now
                val current = container.focusModeStore.snapshot()
                if (current.active) {
                    lastActiveSnapshot = current
                }
                if (current.isExpired(now) && overlay !is MinimalOverlayState.SessionCompleted) {
                    val minutes = (current.durationMillis / 60_000L).coerceAtLeast(1L)
                    val label = current.label
                    val sid = current.sessionId
                    container.focusModeStore.stop()
                    val appContext = context.applicationContext
                    completionScope.launch {
                        runCatching {
                            container.dayflowRepository.completeSessionById(sid, current.endAtMillis)
                            updateDayflowWidgets(appContext)
                        }
                    }
                    FocusNotifier.notifySessionCompleted(
                        context = appContext,
                        sessionId = sid,
                        minutes = minutes,
                        minimalMode = true,
                        label = label,
                    )
                    overlay = MinimalOverlayState.SessionCompleted(minutesFocused = minutes, label = label)
                } else if (!current.active && overlay !is MinimalOverlayState.SessionCompleted) {
                    // If AppMonitorService beat us to stopping an expired timed session, still
                    // show the completion card instead of silently closing the screen.
                    val prior = lastActiveSnapshot
                    if (prior != null && prior.durationMillis > 0L && now >= prior.endAtMillis - 2_000L) {
                        val minutes = (prior.durationMillis / 60_000L).coerceAtLeast(1L)
                        overlay = MinimalOverlayState.SessionCompleted(minutesFocused = minutes, label = prior.label)
                    } else {
                        onClose()
                        break
                    }
                }
                delay(1_000L)
            }
        }

        // Back never exits Focus Mode accidentally; it only dismisses unlock overlays.
        BackHandler(enabled = true) {
            when (overlay) {
                is MinimalOverlayState.UnlockChallenge,
                is MinimalOverlayState.UnlockChoices,
                -> overlay = MinimalOverlayState.None
                is MinimalOverlayState.SessionCompleted -> onClose()
                MinimalOverlayState.None -> Unit
            }
        }

        val allowedApps = remember(installedApps, snapshot.allowedPackages) {
            installedApps
                .filter { it.packageName in snapshot.allowedPackages }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
        }
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val isPeeking = snapshot.isQuickPeeking(nowMillis)
        val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val clockText = TimeFormat.format(zonedNow.hour, zonedNow.minute)
        val dateText = zonedNow.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OledBlack)
                .ditheredGlow(if (isPeeking) MinimalAmber else MinimalAccent, alpha = 0.14f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = statusTop + Spacing.lg,
                        bottom = navBottom + Spacing.lg,
                        start = Spacing.xl,
                        end = Spacing.xl,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Top status pill + clock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background((if (isPeeking) MinimalAmber else MinimalAccent).copy(alpha = 0.16f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = when {
                                isPeeking -> "QUICK PEEK · ${formatMinimalClock(snapshot.quickPeekRemainingMillis(nowMillis))}"
                                snapshot.label.isNotBlank() -> snapshot.label.uppercase(Locale.getDefault())
                                else -> "MINIMAL FOCUS"
                            },
                            style = MaterialTheme.typography.labelMedium.tabularNums,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPeeking) MinimalAmber else MinimalAccent,
                        )
                    }
                    Text(
                        text = "$clockText · $dateText",
                        style = MaterialTheme.typography.labelMedium.tabularNums,
                        color = MinimalMuted,
                    )
                }

                // Gentle redirect notice when user tapped a paused app
                AnimatedVisibility(
                    visible = blockedAppNotice != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = Spacing.md)
                            .clip(CircleShape)
                            .background(MinimalSurface)
                            .border(1.dp, MinimalBorder, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = blockedAppNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xl))

                // Minimalist centerpiece dial
                MinimalTimerRing(
                    snapshot = snapshot,
                    nowMillis = nowMillis,
                    isPeeking = isPeeking,
                )

                if (isPeeking) {
                    Spacer(Modifier.height(Spacing.md))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MinimalAccent.copy(alpha = 0.18f))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                container.focusModeStore.resumeFromQuickPeek()
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Resume Focus Now",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MinimalAccent,
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xl))

                // Allowed apps dock
                Text(
                    text = if (allowedApps.isEmpty()) "ESSENTIAL MODE" else "ALLOWED APPS",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 1.4.sp,
                    color = MinimalMuted,
                    modifier = Modifier.align(Alignment.Start),
                )
                Spacer(Modifier.height(Spacing.sm))

                if (allowedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.SelfImprovement,
                                contentDescription = null,
                                tint = MinimalMuted.copy(alpha = 0.6f),
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                text = "Only emergency calls are open.\nEnjoy the quiet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MinimalMuted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(vertical = Spacing.xs),
                    ) {
                        items(allowedApps, key = { it.packageName }) { app ->
                            MinimalAllowedAppRow(
                                app = app,
                                onOpen = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    if (launch != null) {
                                        runCatching { context.startActivity(launch) }
                                    }
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                // Bottom action bar: Emergency Dialer (zero friction) + Cool Unlock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(MinimalCoral.copy(alpha = 0.16f))
                            .border(1.dp, MinimalCoral.copy(alpha = 0.38f), CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            }
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = MinimalCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = "Emergency",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MinimalCoral,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(MinimalSurface)
                            .border(1.dp, MinimalBorder, CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                overlay = MinimalOverlayState.UnlockChallenge
                            }
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = "Unlock",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }

            // Overlays: Cool Unlock -> Post-Unlock Choice -> Session Completed
            when (val activeOverlay = overlay) {
                MinimalOverlayState.None -> Unit

                MinimalOverlayState.UnlockChallenge -> {
                    FocusUnlockChallengeOverlay(
                        style = snapshot.unlockStyle,
                        onUnlocked = { overlay = MinimalOverlayState.UnlockChoices },
                        onCancel = { overlay = MinimalOverlayState.None },
                    )
                }

                MinimalOverlayState.UnlockChoices -> {
                    PostUnlockChoiceOverlay(
                        snapshot = snapshot,
                        nowMillis = nowMillis,
                        onQuickPeek = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            container.focusModeStore.startQuickPeek(FocusModeStore.QUICK_PEEK_MILLIS)
                            overlay = MinimalOverlayState.None
                            onMinimizeForPeek()
                        },
                        onEndSession = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val elapsedMin = snapshot.elapsedMillis(nowMillis) / 60_000L
                            val sid = snapshot.sessionId
                            val label = snapshot.label
                            val wasOpenEnded = snapshot.isOpenEnded
                            container.focusModeStore.stop()
                            val appContext = context.applicationContext
                            completionScope.launch {
                                runCatching {
                                    container.dayflowRepository.stop(markOpenEndedCompleted = wasOpenEnded)
                                    updateDayflowWidgets(appContext)
                                }
                            }
                            if (wasOpenEnded && elapsedMin >= 1L) {
                                FocusNotifier.notifySessionCompleted(
                                    context = appContext,
                                    sessionId = sid,
                                    minutes = elapsedMin,
                                    minimalMode = true,
                                    label = label,
                                )
                            }
                            onClose()
                        },
                        onKeepFocusing = { overlay = MinimalOverlayState.None },
                    )
                }

                is MinimalOverlayState.SessionCompleted -> {
                    SessionCompletedOverlay(
                        minutesFocused = activeOverlay.minutesFocused,
                        label = activeOverlay.label,
                        onDone = onClose,
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_BLOCKED_APP_LABEL = "blocked_app_label"
        // Process-scoped IO scope so finish() never cancels persisting session stop/completion.
        private val completionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun intent(context: Context, blockedAppLabel: String? = null): Intent =
            Intent(context, FocusModeActivity::class.java).apply {
                if (!blockedAppLabel.isNullOrBlank()) {
                    putExtra(EXTRA_BLOCKED_APP_LABEL, blockedAppLabel)
                }
            }
    }
}

@Composable
private fun MinimalTimerRing(
    snapshot: FocusModeSnapshot,
    nowMillis: Long,
    isPeeking: Boolean,
) {
    val accent = if (isPeeking) MinimalAmber else MinimalAccent
    val progress = snapshot.progressFraction(nowMillis)
    val mainClock = if (snapshot.isOpenEnded) {
        formatMinimalClock(snapshot.elapsedMillis(nowMillis))
    } else {
        formatMinimalClock(snapshot.remainingMillis(nowMillis))
    }
    val subLabel = when {
        isPeeking -> "Paused for Quick Peek"
        snapshot.isOpenEnded -> "Elapsed · Open session"
        else -> "Remaining"
    }

    Box(modifier = Modifier.size(204.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = mainClock,
                style = MaterialTheme.typography.displayMedium.tabularNums,
                fontWeight = FontWeight.Light,
                color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MinimalMuted,
            )
        }
    }
}

@Composable
private fun MinimalAllowedAppRow(
    app: InstalledApp,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MinimalSurface)
            .border(1.dp, MinimalBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = Spacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconOrMonogram(
            icon = app.icon,
            label = app.label,
            packageName = app.packageName,
        )
        Spacer(Modifier.width(Spacing.md))
        Text(
            text = app.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MinimalMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun PostUnlockChoiceOverlay(
    snapshot: FocusModeSnapshot,
    nowMillis: Long,
    onQuickPeek: () -> Unit,
    onEndSession: () -> Unit,
    onKeepFocusing: () -> Unit,
) {
    val elapsedMinutes = (snapshot.elapsedMillis(nowMillis) / 60_000L).coerceAtLeast(0L)
    val showQuickPeek = snapshot.quickPeekEnabled && !snapshot.isQuickPeeking(nowMillis)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MinimalSurface)
                .border(1.dp, MinimalBorder, RoundedCornerShape(26.dp))
                .padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Unlocked",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = if (elapsedMinutes > 0L) {
                    "You've stayed focused for $elapsedMinutes min so far."
                } else {
                    "What would you like to do?"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MinimalMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xl))

            if (showQuickPeek) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MinimalAccent)
                        .clickable(onClick = onQuickPeek)
                        .padding(vertical = 15.dp, horizontal = Spacing.lg),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = "5-min Quick Peek",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = "Check an OTP or urgent message — Focus resumes automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MinimalMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.lg))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MinimalCoral.copy(alpha = 0.16f))
                    .border(1.dp, MinimalCoral.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onEndSession)
                    .padding(vertical = 14.dp, horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "End Focus Session",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MinimalCoral,
                )
            }

            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onKeepFocusing)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MinimalMint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Keep focusing",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MinimalMint,
                )
            }
        }
    }
}

@Composable
private fun SessionCompletedOverlay(
    minutesFocused: Long,
    label: String,
    onDone: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack.copy(alpha = 0.96f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MinimalSurface)
                .border(1.dp, MinimalMint.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
                .padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MinimalMint,
                modifier = Modifier.size(52.dp),
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = if (label.isNotBlank()) "$label complete" else "Focus session complete",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "You stayed present for $minutesFocused min. Your phone is back to normal.",
                style = MaterialTheme.typography.bodyMedium,
                color = MinimalMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xl))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MinimalMint)
                    .clickable(onClick = onDone)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OledBlack,
                )
            }
        }
    }
}

private fun formatMinimalClock(millis: Long): String {
    val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
