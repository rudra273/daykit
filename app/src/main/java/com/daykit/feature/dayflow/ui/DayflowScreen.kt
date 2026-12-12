@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.daykit.feature.dayflow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.MinTouchTarget
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppSearchBar
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.AppTopBarCompactHeight
import com.daykit.core.designsystem.components.AppTopBarHeight
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.components.ditheredGlow
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.components.rememberKeyboardBringIntoViewSpec
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.Money
import com.daykit.core.util.TimeFormat
import com.daykit.feature.dayflow.data.ActivityCatalog
import com.daykit.feature.dayflow.data.ActivityCategory
import com.daykit.feature.dayflow.data.ActivityDefinition
import com.daykit.feature.dayflow.data.ActivityInputType
import com.daykit.feature.dayflow.data.ActivityInsights
import com.daykit.feature.dayflow.data.DAYFLOW_MOODS
import com.daykit.feature.dayflow.data.DayflowActivityLogEntity
import com.daykit.feature.dayflow.data.DayflowDayEntity
import com.daykit.feature.dayflow.data.DayflowPlanItemEntity
import com.daykit.feature.dayflow.data.moodOptionFor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DayflowTab(val label: String) {
    Today("Today"),
    Activities("Activities"),
    Journal("Journal"),
}

private val fullDayFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
private val shortMonthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private fun entryTimeFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern(TimeFormat.pattern())

@Composable
fun DayflowScreen(container: AppContainer, onBack: (() -> Unit)?) {
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val errors = rememberErrorReporter()
    val zone = remember { ZoneId.systemDefault() }

    var today by remember { mutableStateOf(LocalDate.now()) }
    val tomorrow = remember(today) { today.plusDays(1) }
    val yesterday = remember(today) { today.minusDays(1) }
    val stripDates = remember(today) { (-5L..1L).map { today.plusDays(it) } }

    var selectedDateStr by rememberSaveable { mutableStateOf(today.toString()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowDate = LocalDate.now()
                if (nowDate != today) {
                    val wasOnOldToday = selectedDateStr == today.toString()
                    today = nowDate
                    if (wasOnOldToday) selectedDateStr = nowDate.toString()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val selectedDate = remember(selectedDateStr) {
        runCatching { LocalDate.parse(selectedDateStr) }.getOrElse { today }
    }
    var selectedTab by rememberSaveable { mutableStateOf(DayflowTab.Today) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showManageTrackers by rememberSaveable { mutableStateOf(false) }

    // Inline Today / Tomorrow toggle inside the Daily Plan card when viewing Today or Tomorrow.
    var planCardTomorrow by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedDate) {
        if (selectedDate == tomorrow) planCardTomorrow = true
        else if (selectedDate == today) planCardTomorrow = false
    }

    // Active sheets
    var planSheetState by remember { mutableStateOf<Pair<LocalDate, DayflowPlanItemEntity?>?>(null) }
    var logSheetActivity by remember { mutableStateOf<Triple<ActivityDefinition, LocalDate, DayflowActivityLogEntity?>?>(null) }
    var detailSheetActivityId by remember { mutableStateOf<String?>(null) }
    var customActivitySheetTarget by remember { mutableStateOf<ActivityDefinition?>(null) }
    var customActivitySheetOpen by remember { mutableStateOf(false) }

    // Activities tab filter/search
    var activitySearch by rememberSaveable { mutableStateOf("") }
    var selectedCategoryKey by rememberSaveable { mutableStateOf<String?>(null) }

    // Observed repositories
    val allDays by remember { container.dayflowRepository.observeAllDays() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allPlanItems by remember { container.dayflowRepository.observeAllPlanItems() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allActivities by remember { container.dayflowRepository.observeAllActivitiesCatalog() }
        .collectAsStateWithLifecycle(initialValue = ActivityCatalog.mergeAllWithStored(emptyList()))
    val allActivityLogs by remember { container.dayflowRepository.observeAllActivityLogs() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val daysByDate = remember(allDays) { allDays.associateBy { it.date } }
    val activities = remember(allActivities) { allActivities.filter { it.enabled } }
    val disabledActivities = remember(allActivities) { allActivities.filter { !it.enabled } }
    val allActivitiesById = remember(allActivities) { allActivities.associateBy { it.id } }
    val activitiesById = remember(activities) { activities.associateBy { it.id } }

    val selectedDay = daysByDate[selectedDate.toString()]
    val selectedDayLogs = remember(allActivityLogs, selectedDate) {
        val key = selectedDate.toString()
        allActivityLogs.filter { it.date == key }
    }

    // Active plan date: when browsing Today/Tomorrow, the Plan Card toggle lets you flip
    // between Today and Tomorrow inline; on earlier dates, it shows that date's plan.
    val activePlanDate = when {
        selectedDate == today || selectedDate == tomorrow -> if (planCardTomorrow) tomorrow else today
        else -> selectedDate
    }
    val activePlanItems = remember(allPlanItems, activePlanDate) {
        val key = activePlanDate.toString()
        allPlanItems.filter { it.date == key }
    }
    val todayPlanItems = remember(allPlanItems, today) {
        val key = today.toString()
        allPlanItems.filter { it.date == key }
    }
    val tomorrowPlanItems = remember(allPlanItems, tomorrow) {
        val key = tomorrow.toString()
        allPlanItems.filter { it.date == key }
    }
    val yesterdayUnfinishedCount = remember(allPlanItems, yesterday) {
        val key = yesterday.toString()
        allPlanItems.count { it.date == key && !it.completed }
    }

    val indicators = remember(stripDates, allPlanItems, allActivityLogs, daysByDate) {
        val planDates = allPlanItems.map { it.date }.toSet()
        val activityDates = allActivityLogs.map { it.date }.toSet()
        stripDates.associateWith { date ->
            val key = date.toString()
            val d = daysByDate[key]
            DayStripIndicators(
                hasPlan = key in planDates,
                hasActivity = key in activityDates,
                hasMoodOrJournal = d != null && (d.mood.isNotBlank() || d.journal.isNotBlank() || d.journalTitle.isNotBlank()),
            )
        }
    }

    // Journal draft synced cleanly per selectedDate
    var journalTitleDraft by rememberSaveable(selectedDateStr) { mutableStateOf("") }
    var journalBodyDraft by rememberSaveable(selectedDateStr) { mutableStateOf("") }
    var journalDirty by rememberSaveable(selectedDateStr) { mutableStateOf(false) }
    var journalLoadedDate by rememberSaveable { mutableStateOf<String?>(null) }
    var journalSavedBanner by remember(selectedDateStr) { mutableStateOf(false) }

    LaunchedEffect(selectedDateStr, selectedDay) {
        if (journalLoadedDate != selectedDateStr || (!journalDirty && selectedDay != null)) {
            journalTitleDraft = selectedDay?.journalTitle.orEmpty()
            journalBodyDraft = selectedDay?.journal.orEmpty()
            journalLoadedDate = selectedDateStr
            journalDirty = false
        }
    }

    BackHandler(showManageTrackers) { showManageTrackers = false }
    BackHandler(!showManageTrackers && showHistory) { showHistory = false }
    BackHandler(!showManageTrackers && !showHistory && onBack != null) { onBack?.invoke() }

    if (showManageTrackers) {
        ManageTrackersScreen(
            container = container,
            onBack = { showManageTrackers = false },
            onCreateCustom = {
                customActivitySheetTarget = null
                customActivitySheetOpen = true
            },
            onEditCustom = { target ->
                customActivitySheetTarget = target
                customActivitySheetOpen = true
            },
        )
        if (customActivitySheetOpen) {
            CustomActivitySheet(
                existing = customActivitySheetTarget,
                onSave = { id, name, category, inputType, iconKey, colorKey, unit, step, goal, pinned ->
                    customActivitySheetOpen = false
                    customActivitySheetTarget = null
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    errors.launchGuarded("Couldn't save activity.") {
                        container.dayflowRepository.saveCustomActivity(
                            id = id,
                            name = name,
                            category = category,
                            inputType = inputType,
                            iconKey = iconKey,
                            colorKey = colorKey,
                            unit = unit,
                            stepAmount = step,
                            dailyGoal = goal,
                            pinned = pinned,
                        )
                    }
                },
                onDelete = customActivitySheetTarget?.takeIf { !it.isBuiltIn }?.let { target ->
                    {
                        customActivitySheetOpen = false
                        customActivitySheetTarget = null
                        errors.launchGuarded("Couldn't delete activity.") {
                            container.dayflowRepository.deleteCustomActivity(target.id)
                        }
                    }
                },
                onDismiss = {
                    customActivitySheetOpen = false
                    customActivitySheetTarget = null
                },
            )
        }
        return
    }

    if (showHistory) {
        DayflowHistoryScreen(
            container = container,
            onBack = { showHistory = false },
            onSelectDate = { picked ->
                selectedDateStr = picked.toString()
                showHistory = false
                selectedTab = DayflowTab.Journal
            },
        )
        return
    }

    val topSubtitle = when (selectedDate) {
        today -> "Today · ${today.format(shortMonthDayFormatter)}"
        tomorrow -> "Tomorrow · ${tomorrow.format(shortMonthDayFormatter)}"
        yesterday -> "Yesterday · ${yesterday.format(shortMonthDayFormatter)}"
        else -> selectedDate.format(fullDayFormatter)
    }

    val pinnedActivities = remember(activities) { activities.filter { it.pinned } }
    val activeCategories = remember(activities) {
        ActivityCategory.entries.filter { cat -> activities.any { it.category == cat } }
    }
    LaunchedEffect(activeCategories, selectedCategoryKey) {
        if (selectedCategoryKey != null && activeCategories.none { it.storageKey == selectedCategoryKey }) {
            selectedCategoryKey = null
        }
    }
    val waterActivity = remember(activitiesById) { activitiesById[ActivityCatalog.ID_WATER] }
    val periodActivity = remember(activitiesById) { activitiesById[ActivityCatalog.ID_PERIOD] }

    fun quickLogWater(amountMl: Double) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        errors.launchGuarded("Couldn't log water intake.") {
            container.dayflowRepository.logActivity(
                activityId = ActivityCatalog.ID_WATER,
                date = selectedDate,
                value = amountMl,
                unit = waterActivity?.unit ?: "ml",
            )
            errors.show("+${ActivityInsights.formatNumber(amountMl)} ml water logged")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = {
            AppTopBar(
                title = "Dayflow",
                subtitle = topSubtitle,
                onBack = onBack,
                height = if (onBack == null) AppTopBarCompactHeight else AppTopBarHeight,
                actions = {
                    if (selectedTab == DayflowTab.Activities) {
                        IconButton(onClick = { showManageTrackers = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Manage trackers")
                        }
                    }
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Rounded.History, contentDescription = "View Dayflow history")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            DayflowDateStrip(
                dates = stripDates,
                selectedDate = selectedDate,
                today = today,
                indicators = indicators,
                onSelectDate = { picked -> selectedDateStr = picked.toString() },
            )

            SegmentedControl(
                items = DayflowTab.entries.map { it.label },
                selectedIndex = DayflowTab.entries.indexOf(selectedTab).coerceAtLeast(0),
                onSelect = { idx -> selectedTab = DayflowTab.entries[idx] },
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )

            val bringIntoViewSpec = rememberKeyboardBringIntoViewSpec()
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = Spacing.xs,
                        bottom = innerPadding.calculateBottomPadding() + Spacing.xxl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                when (selectedTab) {
                    DayflowTab.Today -> {
                        val dayPlanForHero = allPlanItems.filter { it.date == selectedDate.toString() }
                        val doneHero = dayPlanForHero.count { it.completed }
                        item(key = "hero") {
                            DayPulseHeroCard(
                                selectedDate = selectedDate,
                                today = today,
                                tomorrow = tomorrow,
                                planDone = doneHero,
                                planTotal = dayPlanForHero.size,
                                tomorrowPlanCount = tomorrowPlanItems.size,
                                activitiesLoggedCount = selectedDayLogs.size,
                                moodEmoji = selectedDay?.mood.orEmpty(),
                                onBackToToday = { selectedDateStr = today.toString() },
                                onPlanTomorrow = {
                                    planCardTomorrow = true
                                    if (tomorrowPlanItems.isEmpty()) {
                                        planSheetState = tomorrow to null
                                    } else {
                                        selectedDateStr = tomorrow.toString()
                                    }
                                },
                            )
                        }

                        item(key = "plan") {
                            DailyPlanCard(
                                today = today,
                                tomorrow = tomorrow,
                                selectedDate = selectedDate,
                                activePlanDate = activePlanDate,
                                showingTomorrow = planCardTomorrow,
                                items = activePlanItems,
                                todayCount = todayPlanItems.count { !it.completed },
                                tomorrowCount = tomorrowPlanItems.count { !it.completed },
                                yesterdayUnfinishedCount = if (activePlanDate == today) yesterdayUnfinishedCount else 0,
                                onToggleTodayTomorrow = { showTmrw -> planCardTomorrow = showTmrw },
                                onQuickAdd = { title ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't add task.") {
                                        container.dayflowRepository.addPlanItem(activePlanDate, title)
                                    }
                                },
                                onOpenAddSheet = { date -> planSheetState = date to null },
                                onEditItem = { item ->
                                    val date = runCatching { LocalDate.parse(item.date) }.getOrElse { activePlanDate }
                                    planSheetState = date to item
                                },
                                onToggleItem = { item ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't update task.") {
                                        container.dayflowRepository.togglePlanItem(item.id, !item.completed)
                                    }
                                },
                                onMoveItem = { item, target ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't move task.") {
                                        container.dayflowRepository.movePlanItemToDate(item.id, target)
                                        errors.show(if (target == tomorrow) "Moved to tomorrow" else "Moved to today")
                                    }
                                },
                                onCarryOverYesterday = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't move yesterday's tasks.") {
                                        val moved = container.dayflowRepository.carryOverUnfinished(yesterday, today)
                                        if (moved > 0) errors.show("Moved $moved task${if (moved == 1) "" else "s"} to today")
                                    }
                                },
                            )
                        }

                        item(key = "mood") {
                            MoodCheckInCard(
                                selectedMood = selectedDay?.mood.orEmpty(),
                                onSelectMood = { emoji ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't save mood.") {
                                        container.dayflowRepository.saveMood(selectedDate, emoji)
                                    }
                                },
                            )
                        }

                        item(key = "day-activities") {
                            DayActivitiesCard(
                                selectedDate = selectedDate,
                                today = today,
                                pinnedActivities = pinnedActivities,
                                dayLogs = selectedDayLogs,
                                allLogs = allActivityLogs,
                                activitiesById = allActivitiesById,
                                zone = zone,
                                onQuickLogWater = { quickLogWater(waterActivity?.stepAmount ?: 250.0) },
                                onOpenLogSheet = { act -> logSheetActivity = Triple(act, selectedDate, null) },
                                onEditLog = { log ->
                                    val act = allActivitiesById[log.activityId]
                                    if (act != null) {
                                        val logDate = runCatching { LocalDate.parse(log.date) }.getOrElse { selectedDate }
                                        logSheetActivity = Triple(act, logDate, log)
                                    }
                                },
                                onOpenAllActivities = { selectedTab = DayflowTab.Activities },
                            )
                        }

                        item(key = "journal-preview") {
                            JournalPreviewCard(
                                day = selectedDay,
                                onOpenJournal = { selectedTab = DayflowTab.Journal },
                            )
                        }
                    }

                    DayflowTab.Activities -> {
                        item(key = "act-search") {
                            AppSearchBar(
                                query = activitySearch,
                                onQueryChange = { activitySearch = it },
                                placeholder = "Search or enable (period, bp, shaving, car...)",
                            )
                        }

                        if (activeCategories.size > 1) {
                            item(key = "act-cats") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    item(key = "cat-all") {
                                        FilterChipButton(
                                            text = "All",
                                            selected = selectedCategoryKey == null,
                                            onClick = { selectedCategoryKey = null },
                                        )
                                    }
                                    items(activeCategories, key = { it.storageKey }) { cat ->
                                        FilterChipButton(
                                            text = cat.label,
                                            selected = selectedCategoryKey == cat.storageKey,
                                            onClick = {
                                                selectedCategoryKey =
                                                    if (selectedCategoryKey == cat.storageKey) null else cat.storageKey
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        val showHighlights = activitySearch.isBlank() &&
                            (selectedCategoryKey == null || selectedCategoryKey == ActivityCategory.BodyVitals.storageKey)

                        if (showHighlights && waterActivity != null) {
                            item(key = "highlight-water") {
                                HydrationHighlightCard(
                                    waterActivity = waterActivity,
                                    todayTotal = ActivityInsights.dailySum(allActivityLogs, waterActivity.id, selectedDate),
                                    dateLabel = if (selectedDate == today) "Today" else selectedDate.format(shortMonthDayFormatter),
                                    onQuickAdd = { ml -> quickLogWater(ml) },
                                    onOpenDetail = { detailSheetActivityId = waterActivity.id },
                                )
                            }
                        }

                        if (showHighlights && periodActivity != null) {
                            val periodLogs = allActivityLogs.filter { it.activityId == periodActivity.id }
                            item(key = "highlight-cycle") {
                                CycleHighlightCard(
                                    periodActivity = periodActivity,
                                    summary = ActivityInsights.computeCycleSummary(periodLogs, today),
                                    onLogPeriod = { logSheetActivity = Triple(periodActivity, selectedDate, null) },
                                    onOpenDetail = { detailSheetActivityId = periodActivity.id },
                                )
                            }
                        }

                        val q = activitySearch.trim().lowercase(Locale.getDefault())
                        val filtered = activities.filter { act ->
                            val matchesCat = selectedCategoryKey == null || act.category.storageKey == selectedCategoryKey
                            val matchesQuery = q.isEmpty() ||
                                act.name.lowercase(Locale.getDefault()).contains(q) ||
                                act.category.label.lowercase(Locale.getDefault()).contains(q) ||
                                act.quickTags.any { it.lowercase(Locale.getDefault()).contains(q) }
                            matchesCat && matchesQuery
                        }
                        val matchingDisabled = if (q.isEmpty()) {
                            emptyList()
                        } else {
                            disabledActivities.filter { act ->
                                act.name.lowercase(Locale.getDefault()).contains(q) ||
                                    act.category.label.lowercase(Locale.getDefault()).contains(q) ||
                                    act.quickTags.any { it.lowercase(Locale.getDefault()).contains(q) }
                            }
                        }

                        if (filtered.isEmpty() && matchingDisabled.isEmpty()) {
                            item(key = "act-empty") {
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    EmptyState(
                                        icon = Icons.Rounded.AutoGraph,
                                        title = if (activities.isEmpty()) "No trackers enabled" else "No matching trackers",
                                        description = if (activities.isEmpty()) {
                                            "Turn on the trackers you want to use or create a custom one."
                                        } else {
                                            "Enable more built-in trackers or create a custom activity."
                                        },
                                        actionText = "Manage trackers",
                                        onAction = { showManageTrackers = true },
                                    )
                                }
                            }
                        } else {
                            val grouped = ActivityCategory.entries.mapNotNull { cat ->
                                val list = filtered.filter { it.category == cat }
                                if (list.isEmpty()) null else cat to list
                            }
                            grouped.forEach { (cat, list) ->
                                item(key = "cat-header-${cat.storageKey}") {
                                    DayflowSectionTitle(title = cat.label)
                                }
                                val rows = list.chunked(2)
                                items(rows.size, key = { idx -> "cat-row-${cat.storageKey}-$idx" }) { rowIdx ->
                                    val pair = rows[rowIdx]
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                                    ) {
                                        pair.forEach { act ->
                                            ActivityTrackerGridCard(
                                                activity = act,
                                                allLogs = allActivityLogs,
                                                today = today,
                                                selectedDate = selectedDate,
                                                onOpenDetail = { detailSheetActivityId = act.id },
                                                onQuickLog = {
                                                    if (act.id == ActivityCatalog.ID_WATER) {
                                                        quickLogWater(act.stepAmount)
                                                    } else {
                                                        logSheetActivity = Triple(act, selectedDate, null)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        if (matchingDisabled.isNotEmpty()) {
                            item(key = "act-disabled-matches-hdr") {
                                DayflowSectionTitle(title = "Available to enable")
                            }
                            item(key = "act-disabled-matches-card") {
                                AppCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = Spacing.xs),
                                ) {
                                    matchingDisabled.forEachIndexed { idx, act ->
                                        val actAccent = dayflowAccentColor(act.colorKey)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AccentIconTile(
                                                icon = activityIconFor(act.iconKey),
                                                accent = actAccent,
                                                size = 34.dp,
                                                iconSize = 18.dp,
                                                vibrant = false,
                                            )
                                            Spacer(Modifier.width(Spacing.md))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = act.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                Text(
                                                    text = act.category.label,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.extendedColors.textMuted,
                                                )
                                            }
                                            SecondaryButton(
                                                text = "Enable",
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    errors.launchGuarded("Couldn't enable ${act.name}.") {
                                                        container.dayflowRepository.setActivityEnabled(act, true)
                                                        errors.show("${act.name} enabled")
                                                    }
                                                },
                                            )
                                        }
                                        if (idx < matchingDisabled.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.extendedColors.divider,
                                                modifier = Modifier.padding(start = 60.dp, end = Spacing.md),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "act-manage-and-custom") {
                            AppCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = Spacing.xs),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showManageTrackers = true }
                                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AccentIconTile(
                                        icon = Icons.Rounded.Tune,
                                        accent = MaterialTheme.extendedColors.accents.indigo,
                                        size = 38.dp,
                                        iconSize = 20.dp,
                                    )
                                    Spacer(Modifier.width(Spacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Manage trackers",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${activities.size} enabled · Turn on Period, BP, Weight, Shaving, Travel & more",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.extendedColors.textMuted,
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.extendedColors.textMuted,
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.extendedColors.divider,
                                    modifier = Modifier.padding(start = 64.dp, end = Spacing.md),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            customActivitySheetTarget = null
                                            customActivitySheetOpen = true
                                        }
                                        .padding(horizontal = Spacing.md, vertical = Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AccentIconTile(
                                        icon = Icons.Rounded.AddCircleOutline,
                                        accent = MaterialTheme.extendedColors.accents.blue,
                                        size = 38.dp,
                                        iconSize = 20.dp,
                                    )
                                    Spacer(Modifier.width(Spacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Create custom activity",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Track hobbies, chores, pets, or anything else",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.extendedColors.textMuted,
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.extendedColors.textMuted,
                                    )
                                }
                            }
                        }
                    }

                    DayflowTab.Journal -> {
                        item(key = "journal-editor") {
                            val hasSavedJournal = !selectedDay?.journal.isNullOrBlank() ||
                                !selectedDay?.journalTitle.isNullOrBlank()
                            JournalEditorCard(
                                selectedDate = selectedDate,
                                today = today,
                                moodEmoji = selectedDay?.mood.orEmpty(),
                                titleDraft = journalTitleDraft,
                                bodyDraft = journalBodyDraft,
                                hasSavedEntry = hasSavedJournal,
                                dirty = journalDirty,
                                saved = journalSavedBanner,
                                onTitleChange = {
                                    journalTitleDraft = it
                                    journalDirty = true
                                    journalSavedBanner = false
                                },
                                onBodyChange = {
                                    journalBodyDraft = it
                                    journalDirty = true
                                    journalSavedBanner = false
                                },
                                onSave = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    errors.launchGuarded("Couldn't save journal entry.") {
                                        container.dayflowRepository.saveJournal(
                                            selectedDate,
                                            journalTitleDraft,
                                            journalBodyDraft,
                                        )
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        journalDirty = false
                                        journalSavedBanner = true
                                    }
                                },
                            )
                        }

                        val journalEntries = allDays.filter {
                            it.journal.isNotBlank() || it.journalTitle.isNotBlank()
                        }
                        item(key = "journal-recent-header") {
                            DayflowSectionTitle(
                                title = "Recent entries (${journalEntries.size})",
                            )
                        }
                        if (journalEntries.isEmpty()) {
                            item(key = "journal-recent-empty") {
                                AppCard(modifier = Modifier.fillMaxWidth()) {
                                    EmptyState(
                                        icon = Icons.Rounded.EditNote,
                                        title = "Your journal is blank",
                                        description = "Write a quick reflection above — every entry is encrypted on device.",
                                        accent = MaterialTheme.extendedColors.accents.indigo,
                                    )
                                }
                            }
                        } else {
                            items(journalEntries.take(20), key = { "j-${it.date}" }) { entry ->
                                val parsed = runCatching { LocalDate.parse(entry.date) }.getOrNull()
                                JournalHistoryCard(
                                    entry = entry,
                                    isSelected = entry.date == selectedDateStr,
                                    onClick = {
                                        if (parsed != null) selectedDateStr = parsed.toString()
                                    },
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // ─────────────────────────────── Modals / Sheets ───────────────────────────────

    planSheetState?.let { (initialDate, existingItem) ->
        PlanItemSheet(
            today = today,
            initialDate = initialDate,
            existing = existingItem,
            onSave = { date, title, note, priority ->
                planSheetState = null
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                errors.launchGuarded("Couldn't save task.") {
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
            },
            onDelete = if (existingItem != null) {
                {
                    val targetId = existingItem.id
                    planSheetState = null
                    errors.launchGuarded("Couldn't delete task.") {
                        container.dayflowRepository.deletePlanItem(targetId)
                    }
                }
            } else null,
            onDismiss = { planSheetState = null },
        )
    }

    logSheetActivity?.let { (activity, initialDate, existingLog) ->
        LogActivitySheet(
            activity = activity,
            today = today,
            initialDate = initialDate,
            existing = existingLog,
            onSave = { date, spanDays, value, secondaryValue, unit, tag, costMinor, note ->
                logSheetActivity = null
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                errors.launchGuarded("Couldn't save ${activity.name}.") {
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
                        errors.show("Logged $spanDays days starting ${date.format(shortMonthDayFormatter)}")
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
            },
            onDelete = if (existingLog != null) {
                {
                    val logId = existingLog.id
                    logSheetActivity = null
                    errors.launchGuarded("Couldn't delete log.") {
                        container.dayflowRepository.deleteActivityLog(logId)
                    }
                }
            } else null,
            onDismiss = { logSheetActivity = null },
        )
    }

    detailSheetActivityId?.let { actId ->
        val act = allActivitiesById[actId]
        if (act != null) {
            val actLogs = remember(allActivityLogs, actId) {
                allActivityLogs.filter { it.activityId == actId }
            }
            ActivityDetailSheet(
                activity = act,
                logs = actLogs,
                today = today,
                onLogNow = {
                    detailSheetActivityId = null
                    logSheetActivity = Triple(act, selectedDate, null)
                },
                onEditLog = { entry ->
                    detailSheetActivityId = null
                    val logDate = runCatching { LocalDate.parse(entry.date) }.getOrElse { selectedDate }
                    logSheetActivity = Triple(act, logDate, entry)
                },
                onDeleteLog = { entry ->
                    errors.launchGuarded("Couldn't delete log.") {
                        container.dayflowRepository.deleteActivityLog(entry.id)
                    }
                },
                onTogglePin = { pinned ->
                    errors.launchGuarded("Couldn't update pin.") {
                        container.dayflowRepository.setActivityPinned(act, pinned)
                    }
                },
                onHideTracker = {
                    detailSheetActivityId = null
                    errors.launchGuarded("Couldn't turn off ${act.name}.") {
                        container.dayflowRepository.setActivityEnabled(act, false)
                        errors.show("${act.name} turned off · Re-enable in Manage trackers")
                    }
                },
                onEditActivity = {
                    detailSheetActivityId = null
                    customActivitySheetTarget = act
                    customActivitySheetOpen = true
                },
                onDismiss = { detailSheetActivityId = null },
            )
        } else {
            detailSheetActivityId = null
        }
    }

    if (customActivitySheetOpen) {
        CustomActivitySheet(
            existing = customActivitySheetTarget,
            onSave = { id, name, category, inputType, iconKey, colorKey, unit, step, goal, pinned ->
                customActivitySheetOpen = false
                customActivitySheetTarget = null
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                errors.launchGuarded("Couldn't save activity.") {
                    container.dayflowRepository.saveCustomActivity(
                        id = id,
                        name = name,
                        category = category,
                        inputType = inputType,
                        iconKey = iconKey,
                        colorKey = colorKey,
                        unit = unit,
                        stepAmount = step,
                        dailyGoal = goal,
                        pinned = pinned,
                    )
                }
            },
            onDelete = customActivitySheetTarget?.takeIf { !it.isBuiltIn }?.let { target ->
                {
                    customActivitySheetOpen = false
                    customActivitySheetTarget = null
                    errors.launchGuarded("Couldn't delete activity.") {
                        container.dayflowRepository.deleteCustomActivity(target.id)
                    }
                }
            },
            onDismiss = {
                customActivitySheetOpen = false
                customActivitySheetTarget = null
            },
        )
    }
}

// ─────────────────────────────── Today Tab Cards ───────────────────────────────

@Composable
private fun DayPulseHeroCard(
    selectedDate: LocalDate,
    today: LocalDate,
    tomorrow: LocalDate,
    planDone: Int,
    planTotal: Int,
    tomorrowPlanCount: Int,
    activitiesLoggedCount: Int,
    moodEmoji: String,
    onBackToToday: () -> Unit,
    onPlanTomorrow: () -> Unit,
) {
    val moodOpt = moodOptionFor(moodEmoji)
    val accents = MaterialTheme.extendedColors.accents
    val glowAccent = moodOpt?.let { dayflowAccentColor(it.colorKey) } ?: accents.indigo
    val heading = when (selectedDate) {
        today -> "Today's Flow"
        tomorrow -> "Tomorrow's Plan"
        today.minusDays(1) -> "Yesterday"
        else -> selectedDate.format(fullDayFormatter)
    }
    val subheading = when (selectedDate) {
        today -> today.format(fullDayFormatter)
        tomorrow -> "${tomorrow.format(fullDayFormatter)} · Plan ahead"
        else -> "${selectedDate.format(fullDayFormatter)} · Past day"
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ditheredGlow(glowAccent, alpha = 0.14f)
                .padding(Spacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subheading,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                if (selectedDate != today) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.asAccentContainer())
                            .clickable(onClick = onBackToToday)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Back to Today",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                HeroStatPill(
                    label = "Plan",
                    value = if (planTotal == 0) "—" else "$planDone/$planTotal",
                    accent = accents.blue,
                    modifier = Modifier.weight(1f),
                )
                HeroStatPill(
                    label = "Activities",
                    value = if (activitiesLoggedCount == 0) "—" else "$activitiesLoggedCount",
                    accent = accents.teal,
                    modifier = Modifier.weight(1f),
                )
                HeroStatPill(
                    label = "Mood",
                    value = if (moodOpt != null) "${moodOpt.emoji} ${moodOpt.label}" else moodEmoji.ifBlank { "—" },
                    accent = accents.purple,
                    modifier = Modifier.weight(1f),
                )
            }

            if (selectedDate == today) {
                Spacer(Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(accents.indigo.asAccentContainer())
                        .clickable(onClick = onPlanTomorrow)
                        .padding(horizontal = Spacing.md, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.EventNote,
                        contentDescription = null,
                        tint = accents.indigo,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = if (tomorrowPlanCount == 0) {
                            "Plan tomorrow"
                        } else {
                            "Plan tomorrow · $tomorrowPlanCount task${if (tomorrowPlanCount == 1) "" else "s"} ready"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accents.indigo,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = accents.indigo,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.extendedColors.inputField.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabularNums,
            fontWeight = FontWeight.SemiBold,
            color = if (value == "—") MaterialTheme.extendedColors.textMuted else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.extendedColors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DailyPlanCard(
    today: LocalDate,
    tomorrow: LocalDate,
    selectedDate: LocalDate,
    activePlanDate: LocalDate,
    showingTomorrow: Boolean,
    items: List<DayflowPlanItemEntity>,
    todayCount: Int,
    tomorrowCount: Int,
    yesterdayUnfinishedCount: Int,
    onToggleTodayTomorrow: (Boolean) -> Unit,
    onQuickAdd: (String) -> Unit,
    onOpenAddSheet: (LocalDate) -> Unit,
    onEditItem: (DayflowPlanItemEntity) -> Unit,
    onToggleItem: (DayflowPlanItemEntity) -> Unit,
    onMoveItem: (DayflowPlanItemEntity, LocalDate) -> Unit,
    onCarryOverYesterday: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val isTodayOrTomorrow = selectedDate == today || selectedDate == tomorrow
    val doneCount = items.count { it.completed }
    var quickInput by remember(activePlanDate) { mutableStateOf("") }

    AppCard(modifier = Modifier.fillMaxWidth()) {
        DayflowCardHeader(
            icon = Icons.Rounded.Checklist,
            accent = if (activePlanDate == tomorrow) accents.indigo else accents.blue,
            title = when (activePlanDate) {
                today -> "Today's Plan"
                tomorrow -> "Tomorrow's Plan"
                else -> "Plan · ${activePlanDate.format(shortMonthDayFormatter)}"
            },
            subtitle = when {
                items.isEmpty() && activePlanDate == tomorrow -> "Decide what matters before tomorrow starts"
                items.isEmpty() -> "Nothing lined up yet"
                doneCount == items.size -> "All ${items.size} done"
                else -> "$doneCount of ${items.size} done"
            },
            trailing = if (isTodayOrTomorrow) {
                {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.extendedColors.inputField)
                            .padding(2.dp),
                    ) {
                        MiniSwitchPill(
                            text = if (todayCount > 0) "Today ($todayCount)" else "Today",
                            selected = !showingTomorrow,
                            onClick = { onToggleTodayTomorrow(false) },
                        )
                        MiniSwitchPill(
                            text = if (tomorrowCount > 0) "Tmrw ($tomorrowCount)" else "Tmrw",
                            selected = showingTomorrow,
                            onClick = { onToggleTodayTomorrow(true) },
                        )
                    }
                }
            } else null,
        )

        if (yesterdayUnfinishedCount > 0) {
            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(accents.orange.asAccentContainer())
                    .padding(horizontal = Spacing.md, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$yesterdayUnfinishedCount unfinished from yesterday",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = accents.orange,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Move to today",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accents.orange,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onCarryOverYesterday)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        if (items.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            items.forEachIndexed { index, item ->
                PlanItemRow(
                    item = item,
                    accent = if (activePlanDate == tomorrow) accents.indigo else accents.blue,
                    moveLabel = if (activePlanDate == tomorrow) "Today" else "Tmrw",
                    showMove = !item.completed && isTodayOrTomorrow,
                    onToggle = { onToggleItem(item) },
                    onEdit = { onEditItem(item) },
                    onMove = {
                        val dest = if (activePlanDate == tomorrow) today else tomorrow
                        onMoveItem(item, dest)
                    },
                )
                if (index < items.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.extendedColors.divider,
                        modifier = Modifier.padding(start = 42.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        // Fast inline add row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            AppTextField(
                value = quickInput,
                onValueChange = { quickInput = it },
                placeholder = if (activePlanDate == tomorrow) "Add a task for tomorrow..." else "Add a task for today...",
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (quickInput.isNotBlank()) {
                            onQuickAdd(quickInput)
                            quickInput = ""
                        }
                    },
                ),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (quickInput.isNotBlank()) MaterialTheme.extendedColors.actionFill
                        else MaterialTheme.extendedColors.inputField,
                    )
                    .clickable(enabled = quickInput.isNotBlank()) {
                        onQuickAdd(quickInput)
                        quickInput = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add task",
                    tint = if (quickInput.isNotBlank()) MaterialTheme.extendedColors.onActionFill
                    else MaterialTheme.extendedColors.textTertiary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AppTextButton(
                text = "+ Detailed task",
                onClick = { onOpenAddSheet(activePlanDate) },
            )
            if (isTodayOrTomorrow && !showingTomorrow) {
                SecondaryButton(
                    text = "Plan tomorrow",
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        onToggleTodayTomorrow(true)
                        if (tomorrowCount == 0) onOpenAddSheet(tomorrow)
                    },
                )
            } else if (isTodayOrTomorrow && showingTomorrow) {
                AppTextButton(
                    text = "Back to today",
                    onClick = { onToggleTodayTomorrow(false) },
                )
            }
        }
    }
}

@Composable
private fun MiniSwitchPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.extendedColors.card else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.extendedColors.textMuted
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun PlanItemRow(
    item: DayflowPlanItemEntity,
    accent: Color,
    moveLabel: String,
    showMove: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMove: () -> Unit,
) {
    val fill by animateColorAsState(if (item.completed) accent else Color.Transparent, label = "planCheckFill")
    val orange = MaterialTheme.extendedColors.accents.orange

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(MinTouchTarget)
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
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

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (item.priority > 0 && !item.completed) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Top priority",
                        tint = orange,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (item.completed) MaterialTheme.extendedColors.textMuted else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.note.isNotBlank()) {
                Text(
                    text = item.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showMove) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.extendedColors.inputField)
                    .clickable(onClick = onMove)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = moveLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Move to $moveLabel",
                    tint = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun MoodCheckInCard(
    selectedMood: String,
    onSelectMood: (String) -> Unit,
) {
    val moodOpt = moodOptionFor(selectedMood)
    val accent = moodOpt?.let { dayflowAccentColor(it.colorKey) } ?: MaterialTheme.extendedColors.accents.purple

    AppCard(modifier = Modifier.fillMaxWidth()) {
        DayflowCardHeader(
            icon = Icons.Rounded.Mood,
            accent = accent,
            title = "Mood",
            subtitle = moodOpt?.let { "Feeling ${it.label}" } ?: "How are you feeling?",
        )
        Spacer(Modifier.height(Spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            DAYFLOW_MOODS.chunked(5).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    row.forEach { option ->
                        val picked = selectedMood == option.emoji
                        val chipAccent = dayflowAccentColor(option.colorKey)
                        val shape = RoundedCornerShape(14.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(shape)
                                .background(
                                    if (picked) chipAccent.asAccentContainer()
                                    else MaterialTheme.extendedColors.inputField.copy(alpha = 0.55f),
                                )
                                .then(
                                    if (picked) Modifier.border(1.5.dp, chipAccent, shape) else Modifier,
                                )
                                .clickable(role = Role.RadioButton) { onSelectMood(option.emoji) }
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(option.emoji, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (picked) chipAccent else MaterialTheme.extendedColors.textMuted,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayActivitiesCard(
    selectedDate: LocalDate,
    today: LocalDate,
    pinnedActivities: List<ActivityDefinition>,
    dayLogs: List<DayflowActivityLogEntity>,
    allLogs: List<DayflowActivityLogEntity>,
    activitiesById: Map<String, ActivityDefinition>,
    zone: ZoneId,
    onQuickLogWater: () -> Unit,
    onOpenLogSheet: (ActivityDefinition) -> Unit,
    onEditLog: (DayflowActivityLogEntity) -> Unit,
    onOpenAllActivities: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents

    AppCard(modifier = Modifier.fillMaxWidth()) {
        DayflowCardHeader(
            icon = Icons.Rounded.AutoGraph,
            accent = accents.teal,
            title = "Activities",
            subtitle = if (dayLogs.isEmpty()) "Quick-log your day" else "${dayLogs.size} logged ${if (selectedDate == today) "today" else "this day"}",
            trailing = {
                AppTextButton(text = "All trackers", onClick = onOpenAllActivities)
            },
        )

        if (pinnedActivities.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(pinnedActivities, key = { it.id }) { act ->
                    val actAccent = dayflowAccentColor(act.colorKey)
                    val isWater = act.id == ActivityCatalog.ID_WATER
                    val waterTotal = if (isWater) ActivityInsights.dailySum(allLogs, act.id, selectedDate) else 0.0
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.extendedColors.inputField)
                            .clickable {
                                if (isWater) onQuickLogWater() else onOpenLogSheet(act)
                            }
                            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        AccentIconTile(
                            icon = activityIconFor(act.iconKey),
                            accent = actAccent,
                            size = 26.dp,
                            iconSize = 15.dp,
                        )
                        Text(
                            text = if (isWater) {
                                if (waterTotal > 0) "+${ActivityInsights.formatNumber(act.stepAmount)}ml (${ActivityInsights.formatNumber(waterTotal)})"
                                else "+${ActivityInsights.formatNumber(act.stepAmount)} ml"
                            } else {
                                act.name
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.md))

        if (dayLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.extendedColors.inputField.copy(alpha = 0.65f))
                    .clickable(onClick = onOpenAllActivities)
                    .padding(Spacing.md),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Tap any quick tracker above or open All trackers to record workouts, vitals, grooming & maintenance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        } else {
            HorizontalDivider(color = MaterialTheme.extendedColors.divider)
            dayLogs.forEachIndexed { index, log ->
                val act = activitiesById[log.activityId]
                val accent = act?.let { dayflowAccentColor(it.colorKey) } ?: accents.blue
                val summary = if (act != null) {
                    ActivityInsights.formatLogSummary(act, log, Money::format)
                } else {
                    log.note.ifBlank { "Logged" }
                }
                val timeText = Instant.ofEpochMilli(log.loggedAtMillis)
                    .atZone(zone)
                    .format(entryTimeFormatter())

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditLog(log) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = activityIconFor(act?.iconKey ?: "star"),
                        accent = accent,
                        size = 34.dp,
                        iconSize = 18.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = act?.name ?: log.activityId,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (log.note.isNotBlank()) "$summary · ${log.note}" else summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall.tabularNums,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                if (index < dayLogs.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.extendedColors.divider,
                        modifier = Modifier.padding(start = 46.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun JournalPreviewCard(
    day: DayflowDayEntity?,
    onOpenJournal: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val hasContent = day != null && (day.journalTitle.isNotBlank() || day.journal.isNotBlank())
    val words = remember(day?.journal) {
        day?.journal.orEmpty().trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenJournal) {
        DayflowCardHeader(
            icon = Icons.Rounded.EditNote,
            accent = accents.indigo,
            title = "Journal",
            subtitle = if (hasContent) "$words word${if (words == 1) "" else "s"}" else "Reflect on your day",
            trailing = {
                Text(
                    text = if (hasContent) "Edit" else "Write",
                    style = MaterialTheme.typography.labelLarge,
                    color = accents.indigo,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
        Spacer(Modifier.height(Spacing.sm))
        if (hasContent) {
            val contentDay = day!!
            if (contentDay.journalTitle.isNotBlank()) {
                Text(
                    text = contentDay.journalTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
            }
            if (contentDay.journal.isNotBlank()) {
                Text(
                    text = contentDay.journal,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = "Tap to capture a highlight, gratitude, or thought from today.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
    }
}

// ─────────────────────────────── Activities Tab Cards ───────────────────────────────

@Composable
private fun HydrationHighlightCard(
    waterActivity: ActivityDefinition,
    todayTotal: Double,
    dateLabel: String,
    onQuickAdd: (Double) -> Unit,
    onOpenDetail: () -> Unit,
) {
    val cyan = MaterialTheme.extendedColors.accents.cyan
    val goal = waterActivity.dailyGoal?.takeIf { it.isFinite() && it > 0.0 } ?: 2500.0
    val progress = (todayTotal / goal).toFloat().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val percent = (progress * 100).toInt()

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        onClick = onOpenDetail,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ditheredGlow(cyan, alpha = 0.12f)
                .padding(Spacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIconTile(icon = Icons.Rounded.WaterDrop, accent = cyan, size = 38.dp, iconSize = 20.dp)
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Water Intake · $dateLabel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${ActivityInsights.formatNumber(todayTotal)} / ${ActivityInsights.formatNumber(goal)} ${waterActivity.unit}",
                        style = MaterialTheme.typography.bodySmall.tabularNums,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cyan.asAccentContainer())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium.tabularNums,
                        fontWeight = FontWeight.SemiBold,
                        color = cyan,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.md))
            DayflowProgressBar(progress = progress, color = cyan, height = 8.dp)
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SecondaryButton(
                    text = "+250 ml",
                    modifier = Modifier.weight(1f),
                    onClick = { onQuickAdd(250.0) },
                )
                SecondaryButton(
                    text = "+500 ml",
                    modifier = Modifier.weight(1f),
                    onClick = { onQuickAdd(500.0) },
                )
            }
        }
    }
}

@Composable
private fun CycleHighlightCard(
    periodActivity: ActivityDefinition,
    summary: com.daykit.feature.dayflow.data.CycleSummary?,
    onLogPeriod: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val pink = MaterialTheme.extendedColors.accents.pink
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        onClick = onOpenDetail,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .ditheredGlow(pink, alpha = 0.12f)
                .padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentIconTile(icon = Icons.Rounded.MonitorHeart, accent = pink, size = 40.dp, iconSize = 21.dp)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = periodActivity.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (summary != null) {
                    val primaryLine = if (summary.isOnPeriod && summary.periodDay != null) {
                        "Period day ${summary.periodDay} · Avg ${summary.averageCycleLength}d cycle"
                    } else {
                        "Cycle day ${summary.cycleDay} · Avg ${summary.averageCycleLength}d"
                    }
                    val nextLine = when {
                        summary.daysUntilNext == 0 -> "Next period estimated today"
                        summary.daysUntilNext > 0 -> "Next est. ${summary.predictedNextStart.format(shortMonthDayFormatter)} (in ${summary.daysUntilNext}d)"
                        else -> "Estimated ${-summary.daysUntilNext}d ago"
                    }
                    Text(primaryLine, style = MaterialTheme.typography.bodySmall, color = pink, fontWeight = FontWeight.Medium)
                    Text(nextLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
                } else {
                    Text(
                        text = "Log period days to track cycle length & estimates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            SecondaryButton(text = "Log", onClick = onLogPeriod)
        }
    }
}

@Composable
private fun ActivityTrackerGridCard(
    activity: ActivityDefinition,
    allLogs: List<DayflowActivityLogEntity>,
    today: LocalDate,
    selectedDate: LocalDate,
    onOpenDetail: () -> Unit,
    onQuickLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = dayflowAccentColor(activity.colorKey)
    val status = remember(activity, allLogs, today) {
        ActivityInsights.trackerStatusLine(activity, allLogs, today, Money::format)
    }
    val goalProgress = if (activity.dailyGoal != null && activity.dailyGoal.isFinite() && activity.dailyGoal > 0.0) {
        (ActivityInsights.dailySum(allLogs, activity.id, selectedDate) / activity.dailyGoal)
            .toFloat()
            .takeIf { it.isFinite() }
            ?.coerceIn(0f, 1f) ?: 0f
    } else null

    AppCard(
        modifier = modifier,
        onClick = onOpenDetail,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AccentIconTile(
                icon = activityIconFor(activity.iconKey),
                accent = accent,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.asAccentContainer())
                    .clickable(role = Role.Button, onClick = onQuickLog),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Log ${activity.name}",
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = activity.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = if (status == "Not logged yet") MaterialTheme.extendedColors.textTertiary else MaterialTheme.extendedColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (goalProgress != null) {
            Spacer(Modifier.height(8.dp))
            DayflowProgressBar(progress = goalProgress, color = accent, height = 4.dp)
        }
    }
}

// ─────────────────────────────── Journal Tab Cards ───────────────────────────────

@Composable
private fun JournalEditorCard(
    selectedDate: LocalDate,
    today: LocalDate,
    moodEmoji: String,
    titleDraft: String,
    bodyDraft: String,
    hasSavedEntry: Boolean,
    dirty: Boolean,
    saved: Boolean,
    onTitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val moodOpt = moodOptionFor(moodEmoji)
    val wordCount = remember(bodyDraft) {
        bodyDraft.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    AppCard(modifier = Modifier.fillMaxWidth()) {
        DayflowCardHeader(
            icon = Icons.Rounded.EditNote,
            accent = accents.indigo,
            title = if (selectedDate == today) "Today's Journal" else selectedDate.format(fullDayFormatter),
            subtitle = if (wordCount > 0) "$wordCount word${if (wordCount == 1) "" else "s"}" else "Private · encrypted on device",
            trailing = moodOpt?.let {
                {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(dayflowAccentColor(it.colorKey).asAccentContainer())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(it.emoji, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            it.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = dayflowAccentColor(it.colorKey),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(Spacing.md))
        AppTextField(
            value = titleDraft,
            onValueChange = onTitleChange,
            placeholder = "Title (optional)",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(Spacing.sm))
        AppTextField(
            value = bodyDraft,
            onValueChange = onBodyChange,
            placeholder = "Write your thoughts, wins, or reflections...",
            singleLine = false,
            modifier = Modifier.height(176.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            val clearingSaved = hasSavedEntry && titleDraft.isBlank() && bodyDraft.isBlank()
            PrimaryButton(
                text = if (clearingSaved) "Clear entry" else "Save entry",
                enabled = titleDraft.isNotBlank() || bodyDraft.isNotBlank() || (clearingSaved && dirty),
                onClick = onSave,
            )
            if (saved) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.success,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Saved",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extendedColors.success,
                    )
                }
            }
        }
    }
}

@Composable
private fun JournalHistoryCard(
    entry: DayflowDayEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val date = runCatching { LocalDate.parse(entry.date) }.getOrNull()
    val moodOpt = moodOptionFor(entry.mood)
    val accents = MaterialTheme.extendedColors.accents

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) Modifier.border(1.dp, accents.indigo.copy(alpha = 0.55f), MaterialTheme.shapes.large)
                else Modifier,
            ),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = date?.format(fullDayFormatter) ?: entry.date,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) accents.indigo else MaterialTheme.extendedColors.textMuted,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (entry.mood.isNotBlank()) {
                Text(
                    text = moodOpt?.let { "${it.emoji} ${it.label}" } ?: entry.mood,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }
        if (entry.journalTitle.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = entry.journalTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (entry.journal.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = entry.journal,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendedColors.textMuted,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
