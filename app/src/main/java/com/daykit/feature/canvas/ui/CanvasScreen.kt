package com.daykit.feature.canvas.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.BetaBadge
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.isAppInDarkTheme
import com.daykit.feature.eventlight.data.EventLightGradientStops
import com.daykit.feature.eventlight.service.EventLightRingCanvas
import com.daykit.feature.widget.DayflowWidgetProvider
import com.daykit.feature.widget.EventLightWidgetProvider
import com.daykit.feature.widget.ExpenseQuickAddWidgetProvider
import com.daykit.feature.widget.HabitCheckInWidgetProvider
import com.daykit.feature.widget.ReminderWidgetProvider
import kotlinx.coroutines.launch

private enum class CanvasSection(val label: String) {
    Wallpapers("Wallpapers"),
    Widgets("Widgets"),
}

private enum class WidgetCategoryFilter(val label: String) {
    ALL("All"),
    DAYKIT("DayKit"),
    DAILY("Daily"),
}

private data class CanvasWidgetItem(
    val id: String,
    val title: String,
    val toolName: String,
    val description: String,
    val sizeLabel: String,
    val icon: ImageVector,
    val accent: @Composable () -> Color,
    val providerClass: Class<*>,
)

@Composable
fun CanvasScreen(
    onBack: (() -> Unit)?,
    onOpenWallpaperStudio: () -> Unit = {},
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedSection by rememberSaveable { mutableStateOf(CanvasSection.Wallpapers) }
    var selectedWidgetCategory by rememberSaveable { mutableStateOf(WidgetCategoryFilter.ALL) }
    var selectedDailyFilter by rememberSaveable { mutableStateOf(DailyWidgetFilter.ALL) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    // Refresh active widget counts when returning from the home screen pin dialog.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dayKitWidgets = remember {
        listOf(
            CanvasWidgetItem(
                id = "dayflow",
                title = "Focus Timer",
                toolName = "Focus",
                description = "Start, pause, or track Pomodoro and Minimal Screen focus sessions with a live progress ring on your home screen.",
                sizeLabel = "2 × 3",
                icon = Icons.Rounded.HourglassTop,
                accent = { MaterialTheme.extendedColors.accents.red },
                providerClass = DayflowWidgetProvider::class.java,
            ),
            CanvasWidgetItem(
                id = "habits",
                title = "Today's Habits",
                toolName = "Habits",
                description = "View active daily habits and tap to check in or update progress without opening the app.",
                sizeLabel = "2 × 2",
                icon = Icons.Rounded.TrackChanges,
                accent = { MaterialTheme.extendedColors.accents.green },
                providerClass = HabitCheckInWidgetProvider::class.java,
            ),
            CanvasWidgetItem(
                id = "expenses",
                title = "Quick Expense",
                toolName = "Expenses",
                description = "One-tap shortcut that opens a lightweight quick-add dialog over your home screen.",
                sizeLabel = "2 × 1",
                icon = Icons.Rounded.Payments,
                accent = { MaterialTheme.extendedColors.accents.pink },
                providerClass = ExpenseQuickAddWidgetProvider::class.java,
            ),
            CanvasWidgetItem(
                id = "reminders",
                title = "Upcoming Reminders",
                toolName = "Reminders",
                description = "Scrollable list of upcoming and overdue reminders with instant Complete and Snooze actions.",
                sizeLabel = "3 × 3",
                icon = Icons.Rounded.NotificationsActive,
                accent = { MaterialTheme.extendedColors.accents.orange },
                providerClass = ReminderWidgetProvider::class.java,
            ),
            CanvasWidgetItem(
                id = "eventlight",
                title = "Edge Light",
                toolName = "Event Light",
                description = "Compact glowing icon to toggle Edge Light on/off. Stretch it horizontally to reveal thickness and color controls.",
                sizeLabel = "2 × 1",
                icon = Icons.Rounded.WbSunny,
                accent = { MaterialTheme.extendedColors.accents.teal },
                providerClass = EventLightWidgetProvider::class.java,
            ),
        )
    }

    val activeCounts = remember(refreshTrigger, dayKitWidgets) {
        val manager = AppWidgetManager.getInstance(context)
        dayKitWidgets.associate { item ->
            val count = runCatching {
                manager.getAppWidgetIds(ComponentName(context, item.providerClass)).size
            }.getOrDefault(0)
            item.id to count
        }
    }

    fun showSnack(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun requestPinProvider(providerClass: Class<*>) {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) {
            showSnack("Your launcher doesn't support pinning from apps. Long-press your home screen and choose Widgets.")
            return
        }
        val provider = ComponentName(context, providerClass)
        val requested = runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
        if (!requested) {
            showSnack("Could not open widget pin prompt. Long-press your home screen and choose Widgets.")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Canvas",
                onBack = onBack,
                titleContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Canvas",
                            style = if (onBack == null) {
                                MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        BetaBadge()
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SegmentedControl(
                items = CanvasSection.entries.map { it.label },
                selectedIndex = CanvasSection.entries.indexOf(selectedSection).coerceAtLeast(0),
                onSelect = { index -> selectedSection = CanvasSection.entries[index] },
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )

            when (selectedSection) {
                CanvasSection.Wallpapers -> {
                    WallpaperGallerySection(
                        refreshTrigger = refreshTrigger,
                        onOpenStudio = onOpenWallpaperStudio,
                        onShowMessage = ::showSnack,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CanvasSection.Widgets -> {
                    CanvasWidgetsTab(
                        dayKitWidgets = dayKitWidgets,
                        dayKitActiveCounts = activeCounts,
                        refreshTrigger = refreshTrigger,
                        selectedCategory = selectedWidgetCategory,
                        onSelectCategory = { selectedWidgetCategory = it },
                        dailyFilter = selectedDailyFilter,
                        onSelectDailyFilter = { selectedDailyFilter = it },
                        onPinProvider = ::requestPinProvider,
                        onShowMessage = ::showSnack,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CanvasWidgetsTab(
    dayKitWidgets: List<CanvasWidgetItem>,
    dayKitActiveCounts: Map<String, Int>,
    refreshTrigger: Int,
    selectedCategory: WidgetCategoryFilter,
    onSelectCategory: (WidgetCategoryFilter) -> Unit,
    dailyFilter: DailyWidgetFilter,
    onSelectDailyFilter: (DailyWidgetFilter) -> Unit,
    onPinProvider: (Class<*>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val dailyState = rememberDailyWidgetsGalleryState(
        refreshTrigger = refreshTrigger,
        filter = dailyFilter,
        onShowMessage = onShowMessage,
    )

    val dayKitPinnedTypes = remember(dayKitActiveCounts) {
        dayKitActiveCounts.values.count { it > 0 }
    }
    val showDayKit = selectedCategory == WidgetCategoryFilter.ALL || selectedCategory == WidgetCategoryFilter.DAYKIT
    val showDaily = selectedCategory == WidgetCategoryFilter.ALL || selectedCategory == WidgetCategoryFilter.DAILY

    Column(modifier = modifier) {
        // Quick category filter bar: jump between All, DayKit Tools, and Daily Widgets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetCategoryFilter.entries.forEach { category ->
                val count = when (category) {
                    WidgetCategoryFilter.ALL -> dayKitWidgets.size + dailyState.allWidgets.size
                    WidgetCategoryFilter.DAYKIT -> dayKitWidgets.size
                    WidgetCategoryFilter.DAILY -> dailyState.allWidgets.size
                }
                FilterChipButton(
                    text = "${category.label} ($count)",
                    selected = selectedCategory == category,
                    onClick = {
                        if (selectedCategory != category) {
                            onSelectCategory(category)
                            scope.launch { listState.scrollToItem(0) }
                        }
                    },
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.xs,
                bottom = Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (showDayKit) {
                item(key = "section-daykit-banner") {
                    WidgetSectionBanner(
                        title = "DayKit Tools",
                        subtitle = "Home screen controls for your DayKit tools",
                        icon = Icons.Rounded.Widgets,
                        accent = MaterialTheme.extendedColors.accents.purple,
                        totalCount = dayKitWidgets.size,
                        pinnedCount = dayKitPinnedTypes,
                    )
                }

                items(dayKitWidgets, key = { "daykit-${it.id}" }) { widget ->
                    WidgetCatalogCard(
                        item = widget,
                        pinnedCount = dayKitActiveCounts[widget.id] ?: 0,
                        onPin = { onPinProvider(widget.providerClass) },
                    )
                }
            }

            if (showDayKit && showDaily) {
                item(key = "section-divider") {
                    WidgetSectionDivider()
                }
            }

            if (showDaily) {
                item(key = "section-daily-banner") {
                    WidgetSectionBanner(
                        title = "Daily Widgets",
                        subtitle = "Live weather, clocks, solar arc, steps & more",
                        icon = Icons.Rounded.AutoAwesome,
                        accent = MaterialTheme.extendedColors.accents.blue,
                        totalCount = dailyState.allWidgets.size,
                        pinnedCount = dailyState.totalPinnedTypes,
                        footer = {
                            DailyWidgetStyleToggle(
                                filter = dailyFilter,
                                totalCount = dailyState.allWidgets.size,
                                glassCount = dailyState.glassCount,
                                solidCount = dailyState.solidCount,
                                onSelect = onSelectDailyFilter,
                            )
                        },
                    )
                }

                items(dailyState.filteredWidgets, key = { "daily-${it.id}" }) { type ->
                    DailyWidgetShowcaseCard(
                        type = type,
                        state = dailyState,
                        onPinProvider = onPinProvider,
                    )
                }
            }

            item(key = "how-to-add-widgets") {
                HowToAddWidgetCard()
            }
        }
    }

    DailyWeatherStudioSheetIfOpen(
        state = dailyState,
        onPinProvider = onPinProvider,
        onShowMessage = onShowMessage,
    )
}

@Composable
private fun WidgetSectionBanner(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    totalCount: Int,
    pinnedCount: Int,
    footer: (@Composable () -> Unit)? = null,
) {
    val ext = MaterialTheme.extendedColors
    val tintAlpha = if (ext.isDark) 0.12f else 0.06f

    AppCard(contentPadding = PaddingValues(0.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = tintAlpha))
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentIconTile(
                    icon = icon,
                    accent = accent,
                    size = 40.dp,
                    iconSize = 21.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                if (pinnedCount > 0) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ext.successContainer)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ext.success),
                        )
                        Text(
                            text = "$pinnedCount/$totalCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.success,
                            maxLines = 1,
                        )
                    }
                } else {
                    BadgePill(
                        text = "$totalCount widgets",
                        containerColor = ext.inputField,
                        contentColor = ext.textMuted,
                    )
                }
            }
            if (footer != null) {
                Spacer(Modifier.height(Spacing.md))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(ext.divider),
                )
                Spacer(Modifier.height(Spacing.md))
                footer()
            }
        }
    }
}

@Composable
private fun WidgetSectionDivider() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sm, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(0.5.dp)
                .background(MaterialTheme.extendedColors.divider),
        )
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.extendedColors.textTertiary.copy(alpha = 0.5f)),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(0.5.dp)
                .background(MaterialTheme.extendedColors.divider),
        )
    }
}

@Composable
private fun WidgetCatalogCard(
    item: CanvasWidgetItem,
    pinnedCount: Int,
    onPin: () -> Unit,
) {
    val accent = item.accent()
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentIconTile(
                icon = item.icon,
                accent = accent,
                size = 42.dp,
                iconSize = 22.dp,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = item.toolName,
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                )
            }
            BadgePill(
                text = item.sizeLabel,
                containerColor = MaterialTheme.extendedColors.inputField,
                contentColor = MaterialTheme.extendedColors.textMuted,
            )
        }

        Spacer(Modifier.height(Spacing.md))

        DayKitToolMiniPreview(widgetId = item.id, accent = accent)

        Spacer(Modifier.height(Spacing.md))

        Text(
            text = item.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extendedColors.textMuted,
        )

        Spacer(Modifier.height(Spacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (pinnedCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.accents.green,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (pinnedCount == 1) "Added to Home" else "$pinnedCount on Home",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extendedColors.accents.green,
                    )
                }
            } else {
                Text(
                    text = "Resizable widget",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }

            PrimaryButton(
                text = if (pinnedCount > 0) "Add another" else "Add to Home",
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onPin,
            )
        }
    }
}

@Composable
private fun DayKitToolMiniPreview(
    widgetId: String,
    accent: Color,
) {
    val isDark = isAppInDarkTheme()
    val cardBg = if (isDark) Color(0xFF17191D) else Color(0xFFF7F7F5)
    val fg = if (isDark) Color(0xFFF3F4F6) else Color(0xFF14161A)
    val muted = if (isDark) Color(0xFF8E95A2) else Color(0xFF7B808A)
    val track = if (isDark) Color(0xFF2A2E35) else Color(0xFFE5E7EC)
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg)
            .border(1.dp, if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        when (widgetId) {
            "dayflow" -> {
                // Editorial 60-tick radial Focus Timer preview (inspired by Reference Image 5)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val outer = size.minDimension * 0.48f
                            val inner = size.minDimension * 0.36f
                            for (i in 0 until 40) {
                                val deg = -90.0 + i * (360.0 / 40.0)
                                val rad = Math.toRadians(deg)
                                drawLine(
                                    color = if (i < 16) accent else track,
                                    start = Offset(cx + (kotlin.math.cos(rad) * inner).toFloat(), cy + (kotlin.math.sin(rad) * inner).toFloat()),
                                    end = Offset(cx + (kotlin.math.cos(rad) * outer).toFloat(), cy + (kotlin.math.sin(rad) * outer).toFloat()),
                                    strokeWidth = if (i % 5 == 0) 3.2f else 2f,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Text(text = "24:43", color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).background(accent, CircleShape))
                            Text("Focus timer", color = muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("Deep work", color = fg, style = MaterialTheme.typography.titleSmall)
                        Text("Tap Start 25m or Break 5m right on Home", color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            "habits" -> {
                // Clean bento bar checklist preview
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).background(accent, CircleShape))
                        Text("Today's habits", color = muted, style = MaterialTheme.typography.labelSmall)
                    }
                    listOf("Hydrate · 6/8" to 0.78f, "Read 20m · Done" to 1.0f).forEachIndexed { idx, (label, frac) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label, color = fg, style = MaterialTheme.typography.labelMedium)
                                Text("${(frac * 100).toInt()}%", color = muted, style = MaterialTheme.typography.labelSmall)
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(track)) {
                                Box(Modifier.fillMaxWidth(frac).height(5.dp).clip(CircleShape).background(if (idx == 0) accent else fg))
                            }
                        }
                    }
                }
            }

            "expenses" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).background(accent, CircleShape))
                            Text("Quick expense", color = muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("Instant one-tap entry", color = fg, style = MaterialTheme.typography.titleSmall)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            "eventlight" -> {
                // Wide expanded preview: glowing rectangle icon on left + both macOS sliders on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF0C0E12))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EventLightRingCanvas(
                            thicknessDp = 4.5f,
                            colorTemp = 0.20f,
                            cornerRadiusDp = 10.dp,
                            edgeInsetDp = 4.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.WbSunny,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.94f),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "ON",
                                color = Color(0xFFFFE4BA),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(42.dp)
                            .background(Color.White.copy(alpha = 0.12f)),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Mini thickness slider
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3E424B)),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.42f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFA4A9B4)),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(start = 52.dp)
                                    .size(width = 18.dp, height = 13.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }

                        // Mini yellow -> blue color temp slider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(EventLightGradientStops)),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 20.dp)
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFC168))
                                    .border(2.dp, Color.White, CircleShape),
                            )
                        }
                    }
                }
            }

            else -> {
                // Editorial timeline preview for Reminders
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).background(accent, CircleShape))
                        Text("Upcoming", color = muted, style = MaterialTheme.typography.labelSmall)
                    }
                    listOf("10:00" to "Pay utility bill", "16:30" to "Evening walk").forEachIndexed { idx, (time, title) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(time, color = muted, style = MaterialTheme.typography.labelSmall)
                            Box(Modifier.width(2.5.dp).height(16.dp).clip(CircleShape).background(if (idx == 0) accent else track))
                            Text(title, color = fg, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            if (idx == 0) {
                                Box(Modifier.clip(CircleShape).background(accent).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                    Text("Soon", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .background(containerColor, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}

@Composable
private fun HowToAddWidgetCard() {
    val steps = listOf(
        "Tap \"Add to Home\" on any widget above to pin it directly.",
        "Or long-press an empty space on your phone's home screen and tap Widgets.",
        "Find DayKit in the list and drag a widget where you want it.",
    )
    AppCard(modifier = Modifier.padding(top = Spacing.xs)) {
        Text(
            text = "How widgets work",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Spacing.md))
        steps.forEachIndexed { index, step ->
            if (index > 0) Spacer(Modifier.height(Spacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(MaterialTheme.colorScheme.primary.asAccentContainer(), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(Spacing.md))
                Text(
                    text = step,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
