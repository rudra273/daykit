package com.daykit.feature.today.ui

import com.daykit.core.designsystem.components.ditheredGlow
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import com.daykit.core.designsystem.tabularNums
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.daykit.AppContainer
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.MinTouchTarget
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppIconOrMonogram
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.AppTopBarCompactHeight
import com.daykit.core.designsystem.components.AppTopBarHeight
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.permissions.AppLockPermissionChecker
import com.daykit.core.util.Money
import com.daykit.core.util.TimeFormat
import com.daykit.feature.applock.domain.InstalledApp
import com.daykit.feature.dayflow.data.ActivityCatalog
import com.daykit.feature.dayflow.data.ActivityDefinition
import com.daykit.feature.dayflow.data.ActivityInsights
import com.daykit.feature.dayflow.data.DayflowActivityLogEntity
import com.daykit.feature.dayflow.data.DayflowDayEntity
import com.daykit.feature.dayflow.data.DayflowPlanItemEntity
import com.daykit.feature.dayflow.data.focusedMinutesOn
import com.daykit.feature.dayflow.data.moodOptionFor
import com.daykit.feature.dayflow.ui.DayflowProgressBar
import com.daykit.feature.dayflow.ui.LogActivitySheet
import com.daykit.feature.dayflow.ui.PlanItemSheet
import com.daykit.feature.dayflow.ui.activityIconFor
import com.daykit.feature.dayflow.ui.dayflowAccentColor
import com.daykit.feature.focus.data.ArmedSchedule
import com.daykit.feature.focus.data.FocusAppLimit
import com.daykit.feature.focus.data.FocusUsageTracker
import com.daykit.feature.focus.ui.BlockedNow
import com.daykit.feature.focus.ui.CountdownRing
import com.daykit.feature.focus.ui.FocusBudgetBar
import com.daykit.feature.focus.ui.FocusMode
import com.daykit.feature.focus.ui.buildBlockedNow
import com.daykit.feature.habit.data.Habit
import com.daykit.feature.habit.data.HabitDashboard
import com.daykit.feature.habit.data.HabitGoalType
import com.daykit.feature.habit.ui.habitColor
import com.daykit.feature.habit.ui.HabitReminderTime
import com.daykit.feature.notifications.ui.NotificationBellButton
import com.daykit.feature.reminder.data.Reminder
import com.daykit.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One Pomodoro work session; the bar chart's floor so a single session doesn't fill it. */
private const val POMODORO_MINUTES = 25L
private const val MAX_REMINDERS = 5

@Composable
fun TodayScreen(
    container: AppContainer,
    bottomBarPadding: PaddingValues,
    onOpenTool: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var planSheetState by remember { mutableStateOf<Pair<LocalDate, DayflowPlanItemEntity?>?>(null) }
    var logSheetState by remember { mutableStateOf<Triple<ActivityDefinition, LocalDate, DayflowActivityLogEntity?>?>(null) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var todayUsage by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var hasUsageAccess by remember { mutableStateOf(AppLockPermissionChecker.hasUsageAccess(context)) }
    var armed by remember { mutableStateOf<List<ArmedSchedule>>(emptyList()) }
    var apps by remember { mutableStateOf<Map<String, InstalledApp>>(emptyMap()) }
    LaunchedEffect(Unit) {
        apps = container.installedAppProvider.loadLaunchableApps().associateBy { it.packageName }
    }
    // Refreshes on every resume (usage changes while DayKit is in the background), then
    // once a minute so relative times, budgets and the date roll over while open.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = System.currentTimeMillis()
                hasUsageAccess = AppLockPermissionChecker.hasUsageAccess(context)
                armed = container.focusScheduleRepository.armedSchedules()
                todayUsage = withContext(Dispatchers.IO) { container.focusAppLimitRepository.getTodayUsageMap() }
                delay(60_000 - System.currentTimeMillis() % 60_000)
            }
        }
    }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val month = YearMonth.from(today)
    val monthKey = month.toString()

    LaunchedEffect(monthKey) { container.expenseRepository.ensureMonth(monthKey) }

    // Flows are remembered: a fresh Room flow per recomposition would restart collection.
    val habitDashboard by remember { container.habitRepository.observeDashboard() }
        .collectAsStateWithLifecycle(initialValue = null)
    val reminders by remember { container.reminderRepository.observeReminders() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val monthSummary by remember(monthKey) { container.expenseRepository.observeMonth(monthKey) }
        .collectAsStateWithLifecycle(initialValue = null)
    val sessions by remember { container.dayflowRepository.observeSessions() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val moodHistory by remember { container.dayflowRepository.observeMoodHistory() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val todayPlan by remember(today) { container.dayflowRepository.observePlanItemsForDate(today) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val tomorrowPlan by remember(today) { container.dayflowRepository.observePlanItemsForDate(today.plusDays(1)) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val todayDayflow by remember(today) { container.dayflowRepository.observeDay(today) }
        .collectAsStateWithLifecycle(initialValue = null)
    val allActivitiesCatalog by remember { container.dayflowRepository.observeAllActivitiesCatalog() }
        .collectAsStateWithLifecycle(initialValue = ActivityCatalog.mergeAllWithStored(emptyList()))
    val allActivityLogs by remember { container.dayflowRepository.observeAllActivityLogs() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val appLimits by remember { container.focusAppLimitRepository.observeAppLimits() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val focusBlocks by remember { container.focusRepository.observeFocusBlocks() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val enabledActivities = remember(allActivitiesCatalog) { allActivitiesCatalog.filter { it.enabled } }
    val allActivitiesById = remember(allActivitiesCatalog) { allActivitiesCatalog.associateBy { it.id } }
    val todayActivityLogs = remember(allActivityLogs, today) {
        val key = today.toString()
        allActivityLogs.filter { it.date == key }
    }
    val planLeftToday = todayPlan.count { !it.completed }

    val week = TodayStats.lastSevenDays(today)
    val weekLabels = week.map { it.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }

    // ── Habits ──
    val dashboard = habitDashboard
    val buildHabits = dashboard?.buildHabits.orEmpty()
    val habitsDone = buildHabits.count { dashboard?.logFor(it.habitId, today)?.completed == true }

    // ── Pomodoro (Dayflow) ──
    val pomodoroWeek = week.map { focusedMinutesOn(sessions, it, now, zone) }

    // ── Focus: screen-time budget across enabled daily limits ──
    val enabledLimits = appLimits.filter { it.enabled }
    val budgetMillis = enabledLimits.sumOf { it.dailyLimitMinutes * 60_000L }
    val usedMillis = enabledLimits.sumOf { (todayUsage[it.packageName] ?: 0L).coerceAtMost(it.dailyLimitMinutes * 60_000L) }
    val hasBudget = budgetMillis > 0 && hasUsageAccess
    val activeSessions = armed.filter { now in it.startMillis until it.endMillis }
    val blockedNow = buildBlockedNow(
        focusBlocks = focusBlocks,
        appLimits = appLimits,
        todayUsage = todayUsage,
        activeSessions = activeSessions,
        labelFor = { apps[it]?.label },
        nowMillis = now,
    )

    // ── Reminders ──
    val endOfToday = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val pending = reminders.filter { !it.completed && !it.paused }.sortedBy { it.dueAt() }
    val dueToday = pending.count { it.dueAt() < endOfToday }
    val clearedToday = reminders.count { r ->
        r.acknowledgedAtMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == today } == true
    }

    val accents = MaterialTheme.extendedColors.accents
    val habitRing = if (buildHabits.isEmpty()) 0f else habitsDone.toFloat() / buildHabits.size
    // Budget left rather than used, so every ring reads "fuller is better".
    val budgetRing = if (hasBudget) 1f - usedMillis.toFloat() / budgetMillis else 0f
    val reminderTotal = clearedToday + dueToday
    val reminderRing = if (reminderTotal == 0) 0f else clearedToday.toFloat() / reminderTotal
    val scored = listOfNotNull(
        habitRing.takeIf { buildHabits.isNotEmpty() },
        budgetRing.takeIf { hasBudget },
        reminderRing.takeIf { reminderTotal > 0 },
    )
    val dayScore = if (scored.isEmpty()) 0 else (scored.average().toFloat() * 100).toInt()

    val headerHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + AppTopBarCompactHeight
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = headerHeight + Spacing.md,
                bottom = bottomBarPadding.calculateBottomPadding() + Spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            item(key = "hero") {
                HeroCard(
                    greeting = greetingFor(LocalTime.now(zone)),
                    summary = daySummary(planLeftToday, buildHabits.size - habitsDone, dueToday),
                    score = dayScore,
                    rings = listOf(
                        Ring(habitRing, accents.green),
                        Ring(budgetRing, FocusMode.DailyLimit.accent),
                        Ring(reminderRing, accents.orange),
                    ),
                    legend = listOf(
                        Triple(accents.green, "Habits", if (buildHabits.isEmpty()) "—" else "$habitsDone/${buildHabits.size}"),
                        Triple(
                            FocusMode.DailyLimit.accent, "Screen time",
                            if (hasBudget) "${FocusUsageTracker.formatRemaining(budgetMillis - usedMillis)} left" else "—",
                        ),
                        Triple(accents.orange, "Reminders", if (reminderTotal == 0) "—" else "$clearedToday/$reminderTotal"),
                    ),
                )
            }

            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    QuickAction("Dayflow", Icons.Rounded.AutoAwesome, accents.indigo, Modifier.weight(1f)) { onOpenTool(Routes.TOOL_DAYFLOW) }
                    QuickAction("Focus", Icons.Rounded.HourglassTop, accents.red, Modifier.weight(1f)) { onOpenTool(Routes.TOOL_FOCUS) }
                    QuickAction("Expense", Icons.Rounded.AccountBalanceWallet, accents.pink, Modifier.weight(1f)) { onOpenTool(Routes.TOOL_EXPENSES) }
                    QuickAction("Remind", Icons.Rounded.NotificationsActive, accents.orange, Modifier.weight(1f)) { onOpenTool(Routes.TOOL_REMINDERS) }
                }
            }

            item(key = "dayflow-plan") {
                TodayPlanCard(
                    todayItems = todayPlan,
                    tomorrowCount = tomorrowPlan.size,
                    accent = accents.blue,
                    tomorrowAccent = accents.indigo,
                    onOpen = { onOpenTool(Routes.TOOL_DAYFLOW) },
                    onAddToday = { planSheetState = today to null },
                    onPlanTomorrow = { planSheetState = today.plusDays(1) to null },
                    onEditItem = { item -> planSheetState = today to item },
                    onToggle = { item ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            runCatching { container.dayflowRepository.togglePlanItem(item.id, !item.completed) }
                        }
                    },
                )
            }

            item(key = "dayflow-activities") {
                TodayActivitiesCard(
                    today = today,
                    enabledActivities = enabledActivities,
                    allActivitiesById = allActivitiesById,
                    todayLogs = todayActivityLogs,
                    allLogs = allActivityLogs,
                    zone = zone,
                    accent = accents.teal,
                    onOpen = { onOpenTool(Routes.TOOL_DAYFLOW) },
                    onQuickAddWater = { amountMl, unit ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        scope.launch {
                            runCatching {
                                container.dayflowRepository.logActivity(
                                    activityId = ActivityCatalog.ID_WATER,
                                    date = today,
                                    value = amountMl,
                                    unit = unit,
                                )
                            }
                        }
                    },
                    onLogActivity = { act -> logSheetState = Triple(act, today, null) },
                    onEditLog = { log ->
                        val act = allActivitiesById[log.activityId]
                        if (act != null) {
                            val d = runCatching { LocalDate.parse(log.date) }.getOrElse { today }
                            logSheetState = Triple(act, d, log)
                        }
                    },
                )
            }

            item(key = "habits") {
                HabitsCard(
                    dashboard = dashboard,
                    habits = buildHabits,
                    done = habitsDone,
                    today = today,
                    week = week,
                    weekLabels = weekLabels,
                    accent = accents.green,
                    onOpen = { onOpenTool(Routes.TOOL_HABITS) },
                    onToggle = { habit, completed ->
                        scope.launch {
                            runCatching {
                                val newCompleted = !completed
                                container.habitRepository.saveDailyProgress(
                                    habitId = habit.habitId,
                                    date = today,
                                    minutes = if (newCompleted && habit.goalType == HabitGoalType.Time) habit.targetMinutes.coerceAtLeast(1) else 0,
                                    progressCount = if (newCompleted && habit.goalType == HabitGoalType.Count) habit.targetCount.coerceAtLeast(1) else 0,
                                    completed = newCompleted,
                                    note = null,
                                )
                            }
                        }
                    },
                )
            }

            item(key = "reminders") {
                RemindersCard(
                    pending = pending,
                    now = now,
                    endOfToday = endOfToday,
                    zone = zone,
                    accent = accents.orange,
                    onOpen = { onOpenTool(Routes.TOOL_REMINDERS) },
                    onComplete = { reminder ->
                        scope.launch { runCatching { container.reminderRepository.markComplete(reminder.reminderId) } }
                    },
                )
            }

            item(key = "focus") {
                FocusCard(
                    blocked = blockedNow,
                    limits = enabledLimits,
                    usage = todayUsage,
                    apps = apps,
                    hasUsageAccess = hasUsageAccess,
                    budgetMillis = budgetMillis,
                    usedMillis = usedMillis,
                    accent = accents.red,
                    onOpen = { onOpenTool(Routes.TOOL_FOCUS) },
                )
            }

            item(key = "pomodoro") {
                PomodoroCard(
                    minutes = pomodoroWeek,
                    labels = weekLabels,
                    accent = accents.indigo,
                    onOpen = { onOpenTool(Routes.TOOL_FOCUS_TIMER) },
                )
            }

            item(key = "mood") {
                val moods = remember(moodHistory) { moodHistory.associate { it.date to it.mood } }
                MoodCard(
                    week = week,
                    labels = weekLabels,
                    moods = moods,
                    todayDay = todayDayflow,
                    accent = accents.purple,
                    onOpen = { onOpenTool(Routes.TOOL_DAYFLOW) },
                )
            }

            monthSummary?.let { summary ->
                item(key = "spending") {
                    val cumulative = remember(summary, today) { TodayStats.cumulativeSpend(summary.entries, month, today) }
                    val categories = remember(summary) { TodayStats.topCategories(summary.entries) }
                    val spentToday = summary.entries.filter { it.expenseDate == today.toString() }.sumOf { it.amountMinor }
                    SpendingCard(
                        total = summary.totalMinor,
                        limit = summary.limitMinor,
                        spentToday = spentToday,
                        cumulative = cumulative,
                        daysInMonth = month.lengthOfMonth(),
                        categories = categories,
                        onOpen = { onOpenTool(Routes.TOOL_EXPENSES) },
                    )
                }
            }
        }
        AppTopBar(
            title = "Today",
            subtitle = today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
            height = AppTopBarCompactHeight,
            modifier = Modifier.align(Alignment.TopCenter),
            actions = {
                NotificationBellButton(
                    container = container,
                    onClick = { onOpenTool(Routes.TOOL_NOTIFICATIONS) },
                )
            },
        )
    }

    planSheetState?.let { (initialDate, existingItem) ->
        PlanItemSheet(
            today = today,
            initialDate = initialDate,
            existing = existingItem,
            onSave = { date, title, note, priority ->
                planSheetState = null
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    runCatching {
                        if (existingItem != null) {
                            container.dayflowRepository.updatePlanItem(
                                existingItem.copy(
                                    date = date.toString(),
                                    title = title,
                                    note = note,
                                    priority = priority,
                                ),
                            )
                        } else {
                            container.dayflowRepository.addPlanItem(date, title, note, priority)
                        }
                    }
                }
            },
            onDelete = if (existingItem != null) {
                {
                    val id = existingItem.id
                    planSheetState = null
                    scope.launch { runCatching { container.dayflowRepository.deletePlanItem(id) } }
                }
            } else null,
            onDismiss = { planSheetState = null },
        )
    }

    logSheetState?.let { (activity, initialDate, existingLog) ->
        LogActivitySheet(
            activity = activity,
            today = today,
            initialDate = initialDate,
            existing = existingLog,
            onSave = { date, spanDays, value, secondaryValue, unit, tag, costMinor, note ->
                logSheetState = null
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                    runCatching {
                        if (existingLog != null) {
                            container.dayflowRepository.updateActivityLog(
                                existingLog.copy(
                                    date = date.toString(),
                                    value = value,
                                    secondaryValue = secondaryValue,
                                    unit = unit,
                                    tag = tag,
                                    costMinor = costMinor,
                                    note = note,
                                ),
                            )
                        } else if (spanDays > 1) {
                            container.dayflowRepository.logActivityRange(
                                activityId = activity.id,
                                startDate = date,
                                spanDays = spanDays,
                                value = value,
                                secondaryValue = secondaryValue,
                                unit = unit,
                                tag = tag,
                                costMinor = costMinor,
                                note = note,
                            )
                        } else {
                            container.dayflowRepository.logActivity(
                                activityId = activity.id,
                                date = date,
                                value = value,
                                secondaryValue = secondaryValue,
                                unit = unit,
                                tag = tag,
                                costMinor = costMinor,
                                note = note,
                            )
                        }
                    }
                }
            },
            onDelete = if (existingLog != null) {
                {
                    val id = existingLog.id
                    logSheetState = null
                    scope.launch { runCatching { container.dayflowRepository.deleteActivityLog(id) } }
                }
            } else null,
            onDismiss = { logSheetState = null },
        )
    }
}

// ─────────────────────────────── Hero ───────────────────────────────

@Composable
private fun HeroCard(
    greeting: String,
    summary: String,
    score: Int,
    rings: List<Ring>,
    legend: List<Triple<Color, String, String>>,
) {
    val glow = MaterialTheme.colorScheme.primary
    AppCard(contentPadding = PaddingValues(0.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .ditheredGlow(glow, alpha = 0.16f)
                .padding(Spacing.lg),
        ) {
            Text(greeting, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extendedColors.textMuted)
            Spacer(Modifier.height(Spacing.lg))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActivityRings(
                    rings = rings,
                    strokeWidth = 10.dp,
                    gap = 3.5.dp,
                    modifier = Modifier
                        .size(134.dp)
                        .semantics { contentDescription = "Day progress $score percent" },
                ) {
                    Text(
                        text = "$score%",
                        style = MaterialTheme.typography.titleLarge.tabularNums,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(Spacing.xl))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    legend.forEach { (color, label, value) -> LegendRow(color, label, value) }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(vertical = Spacing.md, horizontal = Spacing.xs)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AccentIconTile(icon = icon, accent = accent, size = 36.dp, iconSize = 20.dp)
            Spacer(Modifier.height(Spacing.xs))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Icon tile + title/subtitle + chevron; the whole row opens the tool. */
@Composable
private fun CardHeader(icon: ImageVector, accent: Color, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClickLabel = "Open $title", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentIconTile(icon = icon, accent = accent, size = 34.dp, iconSize = 19.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.extendedColors.textMuted)
    }
}

@Composable
private fun EmptyHint(text: String, action: String, accent: Color, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.extendedColors.inputField)
            .clickable(onClick = onClick)
            .padding(Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extendedColors.textMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xs))
        Text(action, style = MaterialTheme.typography.labelLarge, color = accent)
    }
}

// ─────────────────────────────── Habits ───────────────────────────────

@Composable
private fun HabitsCard(
    dashboard: HabitDashboard?,
    habits: List<Habit>,
    done: Int,
    today: LocalDate,
    week: List<LocalDate>,
    weekLabels: List<String>,
    accent: Color,
    onOpen: () -> Unit,
    onToggle: (Habit, Boolean) -> Unit,
) {
    AppCard {
        CardHeader(
            Icons.Rounded.TaskAlt, accent, "Habits",
            if (habits.isEmpty()) "Build a daily routine" else "$done of ${habits.size} done today",
            onOpen,
        )
        if (dashboard == null || habits.isEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            EmptyHint("No habits yet — build one to start tracking.", "Add habit", accent, onOpen)
            return@AppCard
        }
        val completion = remember(dashboard, week) { TodayStats.habitCompletion(dashboard, week) }
        Spacer(Modifier.height(Spacing.lg))
        WeekBarChart(
            values = completion,
            labels = weekLabels,
            color = accent,
            maxValue = 1f,
            chartHeight = 64.dp,
            valueLabels = completion.map { if (it > 0f) "${(it * 100).toInt()}%" else "" },
        )
        Spacer(Modifier.height(Spacing.md))
        HorizontalDivider(color = MaterialTheme.extendedColors.divider)
        habits.forEach { habit ->
            val completed = dashboard.logFor(habit.habitId, today)?.completed == true
            HabitRow(
                habit = habit,
                completed = completed,
                streak = TodayStats.streak(dashboard, habit.habitId, today),
                weekDone = week.map { dashboard.logFor(habit.habitId, it)?.completed == true },
                onToggle = { onToggle(habit, completed) },
            )
        }
    }
}

@Composable
private fun HabitRow(habit: Habit, completed: Boolean, streak: Int, weekDone: List<Boolean>, onToggle: () -> Unit) {
    val color = habitColor(habit.colorIndex)
    val fill by animateColorAsState(if (completed) color else Color.Transparent, label = "habitFill")
    Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(MinTouchTarget)
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClickLabel = if (completed) "Mark not done" else "Mark done", onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .border(2.dp, color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (completed) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(Spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(habit.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(goalText(habit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
                HabitReminderTime(habit)
                if (streak > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.extendedColors.accents.orange, modifier = Modifier.size(14.dp))
                        Text("$streak days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extendedColors.accents.orange)
                    }
                }
            }
        }
        // Last 7 days, today on the right.
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.semantics {
            contentDescription = "${weekDone.count { it }} of 7 days this week"
        }) {
            weekDone.forEach { day ->
                Box(
                    Modifier
                        .size(width = 6.dp, height = 18.dp)
                        .clip(CircleShape)
                        .background(if (day) color else MaterialTheme.extendedColors.inputField),
                )
            }
        }
    }
}

// ─────────────────────────────── Reminders ───────────────────────────────

@Composable
private fun RemindersCard(
    pending: List<Reminder>,
    now: Long,
    endOfToday: Long,
    zone: ZoneId,
    accent: Color,
    onOpen: () -> Unit,
    onComplete: (Reminder) -> Unit,
) {
    val overdue = pending.count { it.dueAt() < now }
    AppCard {
        CardHeader(
            Icons.Rounded.NotificationsActive, accent, "Up next",
            when {
                pending.isEmpty() -> "Nothing scheduled"
                overdue > 0 -> "$overdue overdue · ${pending.size} pending"
                else -> "${pending.size} pending"
            },
            onOpen,
        )
        Spacer(Modifier.height(Spacing.md))
        if (pending.isEmpty()) {
            EmptyHint("You're all caught up.", "Add reminder", accent, onOpen)
            return@AppCard
        }
        val shown = pending.take(MAX_REMINDERS)
        shown.forEachIndexed { index, reminder ->
            ReminderTimelineRow(
                reminder = reminder,
                now = now,
                isToday = reminder.dueAt() < endOfToday,
                zone = zone,
                accent = accent,
                isLast = index == shown.lastIndex,
                onComplete = { onComplete(reminder) },
            )
        }
        if (pending.size > shown.size) {
            Text(
                "+${pending.size - shown.size} more",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier.padding(start = 64.dp, top = Spacing.xs),
            )
        }
    }
}

@Composable
private fun ReminderTimelineRow(
    reminder: Reminder,
    now: Long,
    isToday: Boolean,
    zone: ZoneId,
    accent: Color,
    isLast: Boolean,
    onComplete: () -> Unit,
) {
    val due = reminder.dueAt()
    val late = due < now
    val tone = if (late) MaterialTheme.colorScheme.error else accent
    val dueTime = Instant.ofEpochMilli(due).atZone(zone)
    val divider = MaterialTheme.extendedColors.divider
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.End) {
            Text(
                TimeFormat.format(dueTime.hour, dueTime.minute).replace(" ", "\n"),
                style = MaterialTheme.typography.labelMedium,
                color = if (late) tone else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                lineHeight = MaterialTheme.typography.labelSmall.lineHeight,
            )
            if (!isToday) {
                Text(
                    dueTime.toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }
        // Timeline spine: a dot with a connector to the next row.
        Box(
            Modifier
                .width(24.dp)
                .height(56.dp)
                .drawBehind {
                    val cx = size.width / 2
                    if (!isLast) drawLine(divider, Offset(cx, size.height / 2), Offset(cx, size.height + 8.dp.toPx()), 2.dp.toPx())
                    drawCircle(tone.copy(alpha = 0.22f), 8.dp.toPx(), Offset(cx, size.height / 2))
                    drawCircle(tone, 4.dp.toPx(), Offset(cx, size.height / 2))
                },
        )
        Column(Modifier.weight(1f)) {
            Text(reminder.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (late) "Overdue · ${relativeTime(due, now)}" else relativeTime(due, now),
                style = MaterialTheme.typography.bodySmall,
                color = if (late) tone else MaterialTheme.extendedColors.textMuted,
            )
        }
        Box(
            Modifier
                .size(MinTouchTarget)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Complete ${reminder.title}", onClick = onComplete),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(tone.asAccentContainer()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = tone, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ─────────────────────────────── Focus & mood ───────────────────────────────

@Composable
private fun FocusCard(
    blocked: List<BlockedNow>,
    limits: List<FocusAppLimit>,
    usage: Map<String, Long>,
    apps: Map<String, InstalledApp>,
    hasUsageAccess: Boolean,
    budgetMillis: Long,
    usedMillis: Long,
    accent: Color,
    onOpen: () -> Unit,
) {
    AppCard {
        CardHeader(
            Icons.Rounded.HourglassTop, accent, "Focus",
            when {
                blocked.isNotEmpty() -> "${blocked.size} app${if (blocked.size == 1) "" else "s"} blocked now"
                budgetMillis > 0 && hasUsageAccess ->
                    "${FocusUsageTracker.formatUsage(usedMillis)} of ${FocusUsageTracker.formatUsage(budgetMillis)} screen time used"
                else -> "Block distracting apps"
            },
            onOpen,
        )
        if (blocked.isEmpty() && limits.isEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            EmptyHint("Set a daily limit to get a screen-time budget.", "Open Focus", accent, onOpen)
            return@AppCard
        }
        if (blocked.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            Text("Blocked now", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extendedColors.textMuted)
            Spacer(Modifier.height(Spacing.sm))
            // Each ring drains toward the moment the app opens again.
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                blocked.forEach { item ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 64.dp)) {
                        CountdownRing(progress = item.progress, color = item.mode.accent, size = 52.dp) {
                            AppIconOrMonogram(icon = apps[item.packageName]?.icon, label = item.label, packageName = item.packageName)
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            item.caption,
                            style = MaterialTheme.typography.labelSmall,
                            color = item.mode.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (limits.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            if (!hasUsageAccess) {
                Text(
                    "Usage access is off, so daily limits can't be measured.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
                return@AppCard
            }
            Text("Daily limits", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extendedColors.textMuted)
            // The limits closest to running out first.
            limits
                .filter { it.dailyLimitMinutes > 0 }
                .sortedByDescending { (usage[it.packageName] ?: 0L).toFloat() / (it.dailyLimitMinutes * 60_000L) }
                .take(3)
                .forEach { limit -> LimitRow(limit, apps[limit.packageName], usage[limit.packageName] ?: 0L) }
        }
    }
}

@Composable
private fun LimitRow(limit: FocusAppLimit, app: InstalledApp?, usedMillis: Long) {
    val limitMillis = (limit.dailyLimitMinutes * 60_000L).coerceAtLeast(1L)
    val exceeded = usedMillis >= limitMillis
    val color = if (exceeded) MaterialTheme.extendedColors.danger else FocusMode.DailyLimit.accent
    val label = app?.label ?: limit.packageName
    Row(Modifier.fillMaxWidth().padding(top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        AppIconOrMonogram(icon = app?.icon, label = label, packageName = limit.packageName)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    if (exceeded) "Locked till midnight" else "${FocusUsageTracker.formatRemaining((limitMillis - usedMillis).coerceAtLeast(0L))} left",
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                )
            }
            Spacer(Modifier.height(6.dp))
            FocusBudgetBar(progress = (usedMillis.toFloat() / limitMillis).coerceIn(0f, 1f), color = color)
        }
    }
}

@Composable
private fun TodayPlanCard(
    todayItems: List<DayflowPlanItemEntity>,
    tomorrowCount: Int,
    accent: Color,
    tomorrowAccent: Color,
    onOpen: () -> Unit,
    onAddToday: () -> Unit,
    onPlanTomorrow: () -> Unit,
    onEditItem: (DayflowPlanItemEntity) -> Unit,
    onToggle: (DayflowPlanItemEntity) -> Unit,
) {
    val done = todayItems.count { it.completed }
    val orange = MaterialTheme.extendedColors.accents.orange
    val subtitle = when {
        todayItems.isEmpty() && tomorrowCount > 0 -> "$tomorrowCount planned for tomorrow"
        todayItems.isEmpty() -> "Plan your day or tomorrow"
        tomorrowCount > 0 -> "$done of ${todayItems.size} done · $tomorrowCount for tomorrow"
        else -> "$done of ${todayItems.size} done today"
    }
    AppCard {
        CardHeader(Icons.Rounded.Checklist, accent, "Daily Plan", subtitle, onOpen)
        Spacer(Modifier.height(Spacing.md))
        if (todayItems.isEmpty()) {
            EmptyHint("Nothing planned for today yet.", "Add a task", accent, onAddToday)
        } else {
            todayItems.take(4).forEachIndexed { idx, item ->
                val fill by animateColorAsState(if (item.completed) accent else Color.Transparent, label = "todayPlanFill")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditItem(item) }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(MinTouchTarget)
                            .clip(CircleShape)
                            .clickable(role = Role.Checkbox, onClick = { onToggle(item) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(fill)
                                .border(2.dp, if (item.completed) accent else MaterialTheme.extendedColors.textTertiary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.completed) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    if (item.priority > 0 && !item.completed) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = "Top priority",
                            tint = orange,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (item.completed) MaterialTheme.extendedColors.textMuted else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (idx < todayItems.take(4).lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.extendedColors.divider,
                        modifier = Modifier.padding(start = 44.dp),
                    )
                }
            }
            if (todayItems.size > 4) {
                Text(
                    text = "+${todayItems.size - 4} more in Dayflow",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs),
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(accent.asAccentContainer())
                    .clickable(onClick = onAddToday)
                    .padding(horizontal = Spacing.md, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Add today",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(tomorrowAccent.asAccentContainer())
                    .clickable(onClick = onPlanTomorrow)
                    .padding(horizontal = Spacing.md, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, tint = tomorrowAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (tomorrowCount > 0) "Tomorrow ($tomorrowCount)" else "Plan tomorrow",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tomorrowAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TodayActivitiesCard(
    today: LocalDate,
    enabledActivities: List<ActivityDefinition>,
    allActivitiesById: Map<String, ActivityDefinition>,
    todayLogs: List<DayflowActivityLogEntity>,
    allLogs: List<DayflowActivityLogEntity>,
    zone: ZoneId,
    accent: Color,
    onOpen: () -> Unit,
    onQuickAddWater: (Double, String) -> Unit,
    onLogActivity: (ActivityDefinition) -> Unit,
    onEditLog: (DayflowActivityLogEntity) -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val water = remember(enabledActivities) { enabledActivities.firstOrNull { it.id == ActivityCatalog.ID_WATER } }
    val period = remember(enabledActivities) { enabledActivities.firstOrNull { it.id == ActivityCatalog.ID_PERIOD } }
    val quickChips = remember(enabledActivities) {
        val preferred = enabledActivities.filter { it.id != ActivityCatalog.ID_WATER }
        val pinned = preferred.filter { it.pinned }
        if (pinned.isNotEmpty()) pinned else preferred.take(6)
    }
    val periodicSnapshots = remember(enabledActivities, allLogs, today) {
        enabledActivities
            .filter { it.isPeriodic }
            .mapNotNull { act ->
                val latest = ActivityInsights.latestLog(allLogs, act.id) ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse(latest.date) }.getOrNull() ?: return@mapNotNull null
                Triple(act, latest, date)
            }
            .sortedByDescending { it.third }
            .take(3)
    }

    AppCard {
        CardHeader(
            Icons.Rounded.AutoGraph,
            accent,
            "Activities",
            when {
                enabledActivities.isEmpty() -> "Enable trackers in Dayflow"
                todayLogs.isEmpty() -> "${enabledActivities.size} active trackers"
                else -> "${todayLogs.size} logged today"
            },
            onOpen,
        )

        if (enabledActivities.isEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            EmptyHint("Turn on trackers you care about in Dayflow.", "Manage trackers", accent, onOpen)
            return@AppCard
        }

        // Hydration quick bar (only when Water Intake is enabled)
        if (water != null) {
            val cyan = accents.cyan
            val todayWater = ActivityInsights.dailySum(allLogs, water.id, today)
            val goal = water.dailyGoal ?: 2500.0
            val progress = (todayWater / goal).toFloat().coerceIn(0f, 1f)
            Spacer(Modifier.height(Spacing.md))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.extendedColors.inputField.copy(alpha = 0.7f))
                    .clickable { onLogActivity(water) }
                    .padding(Spacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = "Water",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = "${ActivityInsights.formatNumber(todayWater)} / ${ActivityInsights.formatNumber(goal)} ${water.unit}",
                        style = MaterialTheme.typography.bodySmall.tabularNums,
                        color = MaterialTheme.extendedColors.textMuted,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(cyan.asAccentContainer())
                            .clickable { onQuickAddWater(water.stepAmount, water.unit) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "+${ActivityInsights.formatNumber(water.stepAmount)} ${water.unit}",
                            style = MaterialTheme.typography.labelSmall.tabularNums,
                            fontWeight = FontWeight.SemiBold,
                            color = cyan,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                DayflowProgressBar(progress = progress, color = cyan, height = 5.dp)
            }
        }

        // Cycle status strip (only when Period & Cycle is enabled)
        if (period != null) {
            val pink = accents.pink
            val periodLogs = remember(allLogs) { allLogs.filter { it.activityId == ActivityCatalog.ID_PERIOD } }
            val summary = remember(periodLogs, today) { ActivityInsights.computeCycleSummary(periodLogs, today) }
            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(pink.asAccentContainer())
                    .clickable { onLogActivity(period) }
                    .padding(horizontal = Spacing.md, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.MonitorHeart, contentDescription = null, tint = pink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = when {
                        summary == null -> "Period & Cycle · Log last period date"
                        summary.isOnPeriod && summary.periodDay != null -> "Period day ${summary.periodDay} · Avg ${summary.averageCycleLength}d"
                        summary.daysUntilNext == 0 -> "Cycle day ${summary.cycleDay} · Period est. today"
                        summary.daysUntilNext > 0 -> "Cycle day ${summary.cycleDay} · Next est. in ${summary.daysUntilNext}d"
                        else -> "Cycle day ${summary.cycleDay}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = pink,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Log",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = pink,
                )
            }
        }

        // Quick-log pills for enabled trackers
        if (quickChips.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                quickChips.forEach { act ->
                    val actAccent = dayflowAccentColor(act.colorKey)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.extendedColors.inputField)
                            .clickable { onLogActivity(act) }
                            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AccentIconTile(
                            icon = activityIconFor(act.iconKey),
                            accent = actAccent,
                            size = 24.dp,
                            iconSize = 14.dp,
                        )
                        Text(
                            text = act.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Today's logged entries OR recent periodic "last done" highlights
        if (todayLogs.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            HorizontalDivider(color = MaterialTheme.extendedColors.divider)
            val timeFormatPref by AppPreferences.rememberPreference(AppPreferences.KEY_TIME_FORMAT) {
                AppPreferences.timeFormat
            }
            val timeFmt = remember(timeFormatPref) { java.time.format.DateTimeFormatter.ofPattern(TimeFormat.pattern()) }
            todayLogs.take(4).forEachIndexed { idx, log ->
                val act = allActivitiesById[log.activityId]
                val actAccent = act?.let { dayflowAccentColor(it.colorKey) } ?: accent
                val summary = if (act != null) {
                    ActivityInsights.formatLogSummary(act, log, Money::format)
                } else {
                    log.note.ifBlank { "Logged" }
                }
                val timeStr = Instant.ofEpochMilli(log.loggedAtMillis).atZone(zone).format(timeFmt)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditLog(log) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = activityIconFor(act?.iconKey ?: "star"),
                        accent = actAccent,
                        size = 30.dp,
                        iconSize = 16.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = act?.name ?: log.activityId,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall.tabularNums,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                if (idx < todayLogs.take(4).lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.extendedColors.divider,
                        modifier = Modifier.padding(start = 42.dp),
                    )
                }
            }
            if (todayLogs.size > 4) {
                Text(
                    text = "+${todayLogs.size - 4} more in Dayflow",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
        } else if (periodicSnapshots.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            HorizontalDivider(color = MaterialTheme.extendedColors.divider)
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = "Last recorded",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textMuted,
            )
            periodicSnapshots.forEach { (act, _, date) ->
                val actAccent = dayflowAccentColor(act.colorKey)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLogActivity(act) }
                        .padding(top = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = activityIconFor(act.iconKey),
                        accent = actAccent,
                        size = 28.dp,
                        iconSize = 15.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Text(
                        text = act.name,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ActivityInsights.formatRelativeDays(date, today),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun PomodoroCard(minutes: List<Long>, labels: List<String>, accent: Color, onOpen: () -> Unit) {
    val total = minutes.sum()
    val activeDays = minutes.count { it > 0 }
    AppCard {
        CardHeader(Icons.Rounded.Timer, accent, "Pomodoro", "Focus timer sessions, last 7 days", onOpen)
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth()) {
            Metric(formatMinutes(minutes.last()), "Today", Modifier.weight(1f), accent)
            Metric(formatMinutes(total), "This week", Modifier.weight(1f))
            Metric(if (activeDays == 0) "—" else formatMinutes(total / activeDays), "Daily avg", Modifier.weight(1f))
        }
        Spacer(Modifier.height(Spacing.lg))
        if (total == 0L) {
            EmptyHint("No focus sessions this week.", "Start a Pomodoro", accent, onOpen)
        } else {
            WeekBarChart(
                values = minutes.map { it.toFloat() },
                labels = labels,
                color = accent,
                maxValue = maxOf(minutes.max(), POMODORO_MINUTES).toFloat(),
            )
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
    }
}

@Composable
private fun MoodCard(
    week: List<LocalDate>,
    labels: List<String>,
    moods: Map<String, String>,
    todayDay: DayflowDayEntity?,
    accent: Color,
    onOpen: () -> Unit,
) {
    val todayMood = moods[week.last().toString()]
    val moodLabel = moodOptionFor(todayMood)?.label
    val hasJournal = todayDay != null && (todayDay.journalTitle.isNotBlank() || todayDay.journal.isNotBlank())
    val indigo = MaterialTheme.extendedColors.accents.indigo

    AppCard {
        CardHeader(
            Icons.Rounded.AutoAwesome,
            accent,
            "Mood & Journal",
            when {
                moodLabel != null -> "Feeling $moodLabel today"
                todayMood != null -> "Logged today"
                else -> "How are you feeling today?"
            },
            onOpen,
        )
        Spacer(Modifier.height(Spacing.md))
        Row(Modifier.fillMaxWidth()) {
            week.forEachIndexed { index, date ->
                val mood = moods[date.toString()]
                val isToday = index == week.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isToday) accent.asAccentContainer() else MaterialTheme.extendedColors.inputField)
                            .then(if (isToday && mood == null) Modifier.border(1.5.dp, accent, CircleShape) else Modifier)
                            .clickable(enabled = isToday, onClick = onOpen),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (mood != null) Text(mood, style = MaterialTheme.typography.titleMedium)
                        else if (isToday) Text("+", style = MaterialTheme.typography.titleMedium, color = accent)
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        labels[index],
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        HorizontalDivider(color = MaterialTheme.extendedColors.divider)
        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onOpen)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.EditNote,
                contentDescription = null,
                tint = indigo,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                if (hasJournal) {
                    val day = todayDay!!
                    Text(
                        text = day.journalTitle.ifBlank { "Today's journal" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (day.journal.isNotBlank()) {
                        Text(
                            text = day.journal,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = "Write today's journal entry",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ─────────────────────────────── Spending ───────────────────────────────

@Composable
private fun SpendingCard(
    total: Long,
    limit: Long,
    spentToday: Long,
    cumulative: List<Long>,
    daysInMonth: Int,
    categories: List<Pair<String, Long>>,
    onOpen: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val over = limit in 1 until total
    val lineColor = if (over) MaterialTheme.colorScheme.error else accents.pink
    AppCard {
        CardHeader(
            Icons.Rounded.AccountBalanceWallet, accents.pink, "Spending",
            when {
                limit <= 0L -> "No monthly limit set"
                over -> "${Money.format(total - limit)} over limit"
                else -> "${Money.format(limit - total)} left of ${Money.format(limit)}"
            },
            onOpen,
        )
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(Money.format(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(spentToday), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
            }
        }
        if (total == 0L) {
            Spacer(Modifier.height(Spacing.md))
            EmptyHint("Nothing spent yet this month.", "Add expense", accents.pink, onOpen)
            return@AppCard
        }
        Spacer(Modifier.height(Spacing.md))
        SpendTrendChart(
            cumulative = cumulative,
            daysInMonth = daysInMonth,
            limit = limit,
            color = lineColor,
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
        if (limit > 0) {
            Text(
                "Dashed line: even pace to your ${Money.compact(limit)} limit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        if (categories.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            HorizontalDivider(color = MaterialTheme.extendedColors.divider)
            Spacer(Modifier.height(Spacing.lg))
            val palette = listOf(accents.pink, accents.purple, accents.blue, accents.teal)
            val slices = categories.mapIndexed { i, (label, value) ->
                Slice(label, value, if (label == "Other") MaterialTheme.extendedColors.textMuted else palette[i % palette.size])
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(slices, Modifier.size(96.dp)) {
                    Text("${slices.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(Spacing.xl))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    slices.forEach { slice ->
                        val pct = ((slice.value.toDouble() / total.coerceAtLeast(1L).toDouble()) * 100.0)
                            .toInt()
                            .coerceIn(0, 100)
                        LegendRow(slice.color, slice.label, "$pct%")
                    }
                }
            }
        }
    }
}

// ─────────────────────────────── Helpers ───────────────────────────────

/** When this reminder next needs attention: a fired-but-unhandled or snoozed occurrence first. */
private fun Reminder.dueAt(): Long = pendingOccurrenceMillis ?: snoozedUntilMillis ?: scheduledAtMillis

private fun greetingFor(time: LocalTime): String = when (time.hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

private fun daySummary(planLeft: Int, habitsLeft: Int, remindersLeft: Int): String {
    val parts = buildList {
        if (planLeft > 0) add("$planLeft task${if (planLeft == 1) "" else "s"}")
        if (habitsLeft > 0) add("$habitsLeft habit${if (habitsLeft == 1) "" else "s"}")
        if (remindersLeft > 0) add("$remindersLeft reminder${if (remindersLeft == 1) "" else "s"}")
    }
    return if (parts.isEmpty()) "You're all clear for today." else "${parts.joinToString(", ")} left today."
}

private fun goalText(habit: Habit): String = when (habit.goalType) {
    HabitGoalType.Time -> "${habit.targetMinutes} min"
    HabitGoalType.Count -> "${habit.targetCount} ${habit.unitLabel.ifBlank { "times" }}"
    HabitGoalType.Check -> "Check-in"
}

private fun formatMinutes(minutes: Long): String =
    if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${(minutes % 60).toString().padStart(2, '0')}m"

private fun relativeTime(millis: Long, now: Long): String {
    val diff = millis - now
    val absMin = kotlin.math.abs(diff) / 60000
    val label = when {
        absMin < 1 -> return "now"
        absMin < 60 -> "$absMin min"
        absMin < 1440 -> "${absMin / 60} h"
        else -> "${absMin / 1440} d"
    }
    return if (diff >= 0) "in $label" else "$label ago"
}
