@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daykit.feature.dayflow.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.DestructiveButton
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.Money
import com.daykit.core.util.TimeFormat
import com.daykit.feature.dayflow.data.ActivityCatalog
import com.daykit.feature.dayflow.data.ActivityCategory
import com.daykit.feature.dayflow.data.ActivityDefinition
import com.daykit.feature.dayflow.data.ActivityInputType
import com.daykit.feature.dayflow.data.ActivityInsights
import com.daykit.feature.dayflow.data.DayflowActivityLogEntity
import com.daykit.feature.dayflow.data.DayflowPlanItemEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val fullPickerDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
private fun logTimeFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern(TimeFormat.pattern())

// ─────────────────────────────── Daily Plan Sheet ───────────────────────────────

@Composable
fun PlanItemSheet(
    today: LocalDate,
    initialDate: LocalDate,
    existing: DayflowPlanItemEntity?,
    onSave: (date: LocalDate, title: String, note: String, priority: Int) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val tomorrow = today.plusDays(1)
    var targetDate by remember(existing, initialDate) {
        mutableStateOf(
            existing?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: initialDate,
        )
    }
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var highPriority by remember(existing) { mutableStateOf((existing?.priority ?: 0) > 0) }
    var showDatePicker by remember { mutableStateOf(false) }
    val accents = MaterialTheme.extendedColors.accents

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = when {
                    existing != null -> "Edit task"
                    targetDate == tomorrow -> "Plan for tomorrow"
                    targetDate == today -> "Add to today's plan"
                    else -> "Plan for ${targetDate.format(shortDateFormatter)}"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            // Quick date switcher: Today / Tomorrow / Calendar picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChipButton(
                    text = "Today",
                    selected = targetDate == today,
                    onClick = { targetDate = today },
                )
                FilterChipButton(
                    text = "Tomorrow",
                    selected = targetDate == tomorrow,
                    onClick = { targetDate = tomorrow },
                )
                Spacer(Modifier.weight(1f))
                CalendarDatePill(
                    date = targetDate,
                    today = today,
                    highlighted = targetDate != today && targetDate != tomorrow,
                    onClick = { showDatePicker = true },
                )
            }

            AppTextField(
                value = title,
                onValueChange = { title = it },
                label = "What needs to happen?",
                placeholder = if (targetDate == tomorrow) "e.g. Service bike, review notes..." else "e.g. Finish report, call dentist...",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            AppTextField(
                value = note,
                onValueChange = { note = it },
                label = "Notes (optional)",
                placeholder = "Add details or context",
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            AppCard(contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = Icons.Rounded.Star,
                        accent = accents.orange,
                        size = 32.dp,
                        iconSize = 18.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text("Top priority", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Pin near the top of your day",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                    AppSwitch(checked = highPriority, onCheckedChange = { highPriority = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (existing != null && onDelete != null) {
                    DestructiveButton(
                        text = "Delete",
                        onClick = onDelete,
                    )
                }
                PrimaryButton(
                    text = when {
                        existing != null -> "Save changes"
                        targetDate == tomorrow -> "Add to tomorrow"
                        targetDate == today -> "Add to today"
                        else -> "Save task"
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSave(targetDate, title.trim(), note.trim(), if (highPriority) 1 else 0)
                    },
                )
            }
        }
    }

    if (showDatePicker) {
        DayflowDatePickerDialog(
            initialDate = targetDate,
            onSelect = { picked ->
                targetDate = picked
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

// ─────────────────────────────── Smart Activity Log Sheet ───────────────────────────────

@Composable
fun LogActivitySheet(
    activity: ActivityDefinition,
    today: LocalDate,
    initialDate: LocalDate,
    existing: DayflowActivityLogEntity?,
    onSave: (
        date: LocalDate,
        spanDays: Int,
        value: Double?,
        secondaryValue: Double?,
        unit: String,
        tag: String,
        costMinor: Long?,
        note: String,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val accent = dayflowAccentColor(activity.colorKey)
    var logDate by remember(existing, initialDate) {
        mutableStateOf(
            existing?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: initialDate,
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var cycleSpanDays by remember(existing) { mutableIntStateOf(1) }
    var primaryText by remember(existing, activity) {
        mutableStateOf(
            when {
                existing?.value != null -> ActivityInsights.formatNumber(existing.value)
                activity.inputType == ActivityInputType.Counter -> ActivityInsights.formatNumber(activity.stepAmount)
                activity.inputType == ActivityInputType.Duration -> "30"
                activity.inputType == ActivityInputType.Workout -> "30"
                else -> ""
            },
        )
    }
    var secondaryText by remember(existing) {
        mutableStateOf(existing?.secondaryValue?.let { ActivityInsights.formatNumber(it) }.orEmpty())
    }
    var selectedTag by remember(existing, activity) {
        mutableStateOf(
            existing?.tag?.takeIf { it.isNotBlank() }
                ?: if (activity.inputType == ActivityInputType.Cycle) "Medium" else "",
        )
    }
    var selectedSymptoms by remember(existing) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var costText by remember(existing) {
        mutableStateOf(
            existing?.costMinor?.let { minor -> formatMinorCost(minor) }.orEmpty(),
        )
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }

    val systolic = primaryText.toIntOrNull()
    val diastolic = secondaryText.toIntOrNull()
    val bpLevel = if (activity.inputType == ActivityInputType.BloodPressure &&
        systolic != null && diastolic != null && systolic in 50..260 && diastolic in 30..180
    ) {
        ActivityInsights.classifyBloodPressure(systolic, diastolic)
    } else null

    val canSave = when (activity.inputType) {
        ActivityInputType.BloodPressure -> systolic != null && diastolic != null && systolic > 0 && diastolic > 0
        ActivityInputType.Counter, ActivityInputType.Number -> primaryText.toDoubleOrNull()?.let { it.isFinite() && it > 0.0 } == true
        ActivityInputType.Duration -> primaryText.toDoubleOrNull()?.let { it.isFinite() && it > 0.0 } == true
        ActivityInputType.Workout -> (primaryText.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0) > 0.0 ||
            (secondaryText.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0) > 0.0
        ActivityInputType.Cycle, ActivityInputType.Event, ActivityInputType.Maintenance -> true
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIconTile(
                    icon = activityIconFor(activity.iconKey),
                    accent = accent,
                    size = 42.dp,
                    iconSize = 22.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (existing != null) "Edit ${activity.name}" else "Log ${activity.name}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = activity.category.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }

            // Date selector with full Calendar picker (supports any past date: last month, last year, etc.)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChipButton(
                        text = "Today",
                        selected = logDate == today,
                        onClick = { logDate = today },
                    )
                    FilterChipButton(
                        text = "Yesterday",
                        selected = logDate == today.minusDays(1),
                        onClick = { logDate = today.minusDays(1) },
                    )
                    Spacer(Modifier.weight(1f))
                    CalendarDatePill(
                        date = logDate,
                        today = today,
                        highlighted = logDate != today && logDate != today.minusDays(1),
                        onClick = { showDatePicker = true },
                    )
                }
                if (logDate != today) {
                    val endHint = if (existing == null && activity.inputType == ActivityInputType.Cycle && cycleSpanDays > 1) {
                        val end = logDate.plusDays((cycleSpanDays - 1).toLong())
                        " → ${end.format(shortDateFormatter)} ($cycleSpanDays days)"
                    } else ""
                    Text(
                        text = "Logging for ${logDate.format(fullPickerDateFormatter)}$endHint · ${ActivityInsights.formatRelativeDays(logDate, today)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // Smart typed input controls
            when (activity.inputType) {
                ActivityInputType.BloodPressure -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        AppTextField(
                            value = primaryText,
                            onValueChange = { primaryText = it.filter(Char::isDigit).take(3) },
                            label = "Systolic (top)",
                            placeholder = "120",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        AppTextField(
                            value = secondaryText,
                            onValueChange = { secondaryText = it.filter(Char::isDigit).take(3) },
                            label = "Diastolic (bottom)",
                            placeholder = "80",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    if (bpLevel != null) {
                        val levelColor = bloodPressureColor(bpLevel)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(levelColor.asAccentContainer())
                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "$systolic / $diastolic mmHg",
                                style = MaterialTheme.typography.titleSmall.tabularNums,
                                fontWeight = FontWeight.SemiBold,
                                color = levelColor,
                            )
                            Text(
                                text = bpLevel.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = levelColor,
                            )
                        }
                    }
                }

                ActivityInputType.Workout -> {
                    if (activity.quickValues.isNotEmpty()) {
                        QuickValueChips(
                            values = activity.quickValues,
                            suffix = " min",
                            currentValue = primaryText.toDoubleOrNull(),
                            onSelect = { primaryText = ActivityInsights.formatNumber(it) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        AppTextField(
                            value = primaryText,
                            onValueChange = { primaryText = sanitizeDecimal(it) },
                            label = "Duration (min)",
                            placeholder = "30",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        AppTextField(
                            value = secondaryText,
                            onValueChange = { secondaryText = sanitizeDecimal(it) },
                            label = "Distance (km, opt.)",
                            placeholder = "3.5",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }

                ActivityInputType.Duration -> {
                    if (activity.quickValues.isNotEmpty()) {
                        QuickValueChips(
                            values = activity.quickValues,
                            suffix = " min",
                            currentValue = primaryText.toDoubleOrNull(),
                            onSelect = { primaryText = ActivityInsights.formatNumber(it) },
                        )
                    }
                    AppTextField(
                        value = primaryText,
                        onValueChange = { primaryText = sanitizeDecimal(it) },
                        label = "Duration (minutes)",
                        placeholder = "45",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }

                ActivityInputType.Counter, ActivityInputType.Number -> {
                    if (activity.quickValues.isNotEmpty()) {
                        val suffix = if (activity.unit.isNotBlank()) " ${activity.unit}" else ""
                        QuickValueChips(
                            values = activity.quickValues,
                            suffix = suffix,
                            currentValue = primaryText.toDoubleOrNull(),
                            onSelect = { primaryText = ActivityInsights.formatNumber(it) },
                        )
                    }
                    val unitLabel = activity.unit.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    AppTextField(
                        value = primaryText,
                        onValueChange = { primaryText = sanitizeDecimal(it) },
                        label = "Amount$unitLabel",
                        placeholder = if (activity.stepAmount > 0) ActivityInsights.formatNumber(activity.stepAmount) else "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }

                ActivityInputType.Cycle -> {
                    if (existing == null) {
                        Text(
                            text = "Period length (from start date)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            listOf(1, 3, 4, 5, 6).forEach { days ->
                                FilterChipButton(
                                    text = if (days == 1) "1 day" else "$days days",
                                    selected = cycleSpanDays == days,
                                    onClick = { cycleSpanDays = days },
                                )
                            }
                        }
                    }
                    Text(
                        text = "Flow intensity",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        activity.quickTags.forEach { flow ->
                            FilterChipButton(
                                text = flow,
                                selected = selectedTag == flow,
                                onClick = { selectedTag = flow },
                            )
                        }
                    }
                    Text(
                        text = "Symptoms (optional)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        ActivityCatalog.CYCLE_SYMPTOMS.forEach { symptom ->
                            val picked = symptom in selectedSymptoms
                            FilterChipButton(
                                text = symptom,
                                selected = picked,
                                onClick = {
                                    selectedSymptoms = if (picked) selectedSymptoms - symptom else selectedSymptoms + symptom
                                },
                            )
                        }
                    }
                }

                ActivityInputType.Maintenance -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        AppTextField(
                            value = secondaryText,
                            onValueChange = { secondaryText = sanitizeDecimal(it) },
                            label = "Odometer (km, opt.)",
                            placeholder = "42500",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                        AppTextField(
                            value = costText,
                            onValueChange = { costText = sanitizeDecimal(it) },
                            label = "Cost (optional)",
                            placeholder = "0",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }

                ActivityInputType.Event -> {
                    if (activity.supportsCost) {
                        AppTextField(
                            value = costText,
                            onValueChange = { costText = sanitizeDecimal(it) },
                            label = "Cost (optional)",
                            placeholder = "0",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
            }

            // Quick tag chips (non-cycle types)
            if (activity.inputType != ActivityInputType.Cycle && activity.quickTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    activity.quickTags.forEach { tag ->
                        FilterChipButton(
                            text = tag,
                            selected = selectedTag == tag,
                            onClick = { selectedTag = if (selectedTag == tag) "" else tag },
                        )
                    }
                }
            }

            AppTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note (optional)",
                placeholder = when (activity.id) {
                    ActivityCatalog.ID_VEHICLE_SERVICE -> "Workshop, oil brand, next service due..."
                    ActivityCatalog.ID_HAIRCUT -> "Barber, style, clippers..."
                    ActivityCatalog.ID_TRAVEL -> "Destination, highlights..."
                    ActivityCatalog.ID_MEDICATION -> "Medicine name, dosage..."
                    ActivityCatalog.ID_BLOOD_PRESSURE -> "Pulse (bpm), arm, context..."
                    else -> "Add details..."
                },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (existing != null && onDelete != null) {
                    DestructiveButton(text = "Delete", onClick = onDelete)
                }
                PrimaryButton(
                    text = if (existing != null) "Update log" else "Save log",
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val mergedNote = if (activity.inputType == ActivityInputType.Cycle && selectedSymptoms.isNotEmpty()) {
                            val symptomText = selectedSymptoms.joinToString(", ")
                            if (note.isBlank()) symptomText else "$symptomText · ${note.trim()}"
                        } else {
                            note.trim()
                        }
                        val costMinor = parseMinorCost(costText)
                        onSave(
                            logDate,
                            if (existing == null && activity.inputType == ActivityInputType.Cycle) cycleSpanDays else 1,
                            primaryText.toDoubleOrNull()?.takeIf { it.isFinite() },
                            secondaryText.toDoubleOrNull()?.takeIf { it.isFinite() },
                            activity.unit,
                            selectedTag,
                            costMinor,
                            mergedNote,
                        )
                    },
                )
            }
        }
    }

    if (showDatePicker) {
        DayflowDatePickerDialog(
            initialDate = logDate,
            onSelect = { picked ->
                logDate = picked
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
private fun QuickValueChips(
    values: List<Double>,
    suffix: String,
    currentValue: Double?,
    onSelect: (Double) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        values.forEach { v ->
            FilterChipButton(
                text = "${ActivityInsights.formatNumber(v)}$suffix",
                selected = currentValue != null && kotlin.math.abs(currentValue - v) < 0.01,
                onClick = { onSelect(v) },
            )
        }
    }
}

@Composable
private fun CalendarDatePill(
    date: LocalDate,
    today: LocalDate,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (highlighted) accent.asAccentContainer() else MaterialTheme.extendedColors.inputField
    val fg = if (highlighted) accent else MaterialTheme.colorScheme.onSurface
    val label = when {
        date == today -> "Pick date"
        date.year != today.year -> date.format(fullPickerDateFormatter)
        else -> date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .then(if (highlighted) Modifier.border(1.dp, accent, CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CalendarMonth,
            contentDescription = "Choose date from calendar",
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Full Material 3 calendar dialog for picking any past or future date (e.g. last month's
 * period start date, past haircut, or last vehicle service). Converts via UTC midnight to
 * avoid timezone off-by-one shifts.
 */
@Composable
private fun DayflowDatePickerDialog(
    initialDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialUtcMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    val picked = if (millis != null) {
                        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    } else {
                        initialDate
                    }
                    onSelect(picked)
                },
            ) {
                Text("Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    ) {
        DatePicker(state = state)
    }
}

// ─────────────────────────────── Activity Detail & History Sheet ───────────────────────────────

@Composable
fun ActivityDetailSheet(
    activity: ActivityDefinition,
    logs: List<DayflowActivityLogEntity>,
    today: LocalDate,
    onLogNow: () -> Unit,
    onEditLog: (DayflowActivityLogEntity) -> Unit,
    onDeleteLog: (DayflowActivityLogEntity) -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onHideTracker: () -> Unit,
    onEditActivity: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val accent = dayflowAccentColor(activity.colorKey)
    val zone = ZoneId.systemDefault()
    val sortedDates = logs.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
    val latest = logs.firstOrNull()
    val latestDate = latest?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() }
    val avgInterval = ActivityInsights.averageIntervalDays(sortedDates)
    val cycleSummary = if (activity.inputType == ActivityInputType.Cycle) {
        ActivityInsights.computeCycleSummary(logs, today)
    } else null

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIconTile(
                    icon = activityIconFor(activity.iconKey),
                    accent = accent,
                    size = 46.dp,
                    iconSize = 24.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = activity.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${activity.category.label} · ${activity.inputType.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                if (onEditActivity != null) {
                    IconButton(onClick = onEditActivity) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit tracker")
                    }
                }
            }

            // Stats card
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    when {
                        cycleSummary != null -> {
                            DetailMetric(
                                value = if (cycleSummary.isOnPeriod && cycleSummary.periodDay != null) {
                                    "Day ${cycleSummary.periodDay}"
                                } else {
                                    "Day ${cycleSummary.cycleDay}"
                                },
                                label = if (cycleSummary.isOnPeriod) "Period" else "Cycle day",
                                color = accent,
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = "${cycleSummary.averageCycleLength}d",
                                label = "Avg cycle",
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = when {
                                    cycleSummary.daysUntilNext == 0 -> "Today"
                                    cycleSummary.daysUntilNext > 0 -> "In ${cycleSummary.daysUntilNext}d"
                                    else -> "${-cycleSummary.daysUntilNext}d late"
                                },
                                label = "Next est.",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        activity.inputType == ActivityInputType.Counter && activity.dailyGoal != null -> {
                            val todaySum = ActivityInsights.dailySum(logs, activity.id, today)
                            DetailMetric(
                                value = "${ActivityInsights.formatNumber(todaySum)} ${activity.unit}".trim(),
                                label = "Today",
                                color = accent,
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = "${ActivityInsights.formatNumber(activity.dailyGoal)} ${activity.unit}".trim(),
                                label = "Daily goal",
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = logs.size.toString(),
                                label = "Logs",
                                modifier = Modifier.weight(1f),
                            )
                        }

                        else -> {
                            DetailMetric(
                                value = latestDate?.let { ActivityInsights.formatRelativeDays(it, today) } ?: "—",
                                label = "Last done",
                                color = accent,
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = avgInterval?.let { "~${it}d" } ?: "—",
                                label = "Avg interval",
                                modifier = Modifier.weight(1f),
                            )
                            DetailMetric(
                                value = logs.size.toString(),
                                label = "Total logs",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Pin to Today quick-log bar + Hide tracker option
            AppCard(contentPadding = PaddingValues(vertical = Spacing.xs)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = Icons.Rounded.PushPin,
                        accent = accent,
                        size = 32.dp,
                        iconSize = 17.dp,
                        vibrant = false,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text("Pin to Today quick-log", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "One-tap access from your Dayflow home",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                    AppSwitch(checked = activity.pinned, onCheckedChange = onTogglePin)
                }
                HorizontalDivider(
                    color = MaterialTheme.extendedColors.divider,
                    modifier = Modifier.padding(start = 58.dp, end = Spacing.md),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onHideTracker)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = Icons.Rounded.VisibilityOff,
                        accent = MaterialTheme.extendedColors.textMuted,
                        size = 32.dp,
                        iconSize = 17.dp,
                        vibrant = false,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text("Turn off tracker", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Hide from Dayflow (keeps past logs safe)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                }
            }

            PrimaryButton(
                text = "Log ${activity.name}",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = onLogNow,
            )

            // History list
            DayflowSectionTitle(title = "History (${logs.size})")
            if (logs.isEmpty()) {
                Text(
                    text = "No entries recorded yet. Tap Log above to start tracking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            } else {
                AppCard(contentPadding = PaddingValues(vertical = Spacing.xs)) {
                    logs.take(25).forEachIndexed { index, entry ->
                        val dateObj = runCatching { LocalDate.parse(entry.date) }.getOrNull()
                        val dateLabel = dateObj?.format(shortDateFormatter) ?: entry.date
                        val relLabel = dateObj?.let { ActivityInsights.formatRelativeDays(it, today) }.orEmpty()
                        val timeLabel = Instant.ofEpochMilli(entry.loggedAtMillis)
                            .atZone(zone)
                            .format(logTimeFormatter())
                        val headline = ActivityInsights.formatLogSummary(activity, entry, Money::format)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditLog(entry) }
                                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "$dateLabel · $relLabel · $timeLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.extendedColors.textMuted,
                                )
                                if (entry.note.isNotBlank()) {
                                    Text(
                                        text = entry.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteLog(entry) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete log",
                                    tint = MaterialTheme.extendedColors.textMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (index < logs.take(25).lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.extendedColors.divider,
                                modifier = Modifier.padding(horizontal = Spacing.md),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.tabularNums,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extendedColors.textMuted,
            maxLines = 1,
        )
    }
}

// ─────────────────────────────── Create / Edit Custom Activity Sheet ───────────────────────────────

@Composable
fun CustomActivitySheet(
    existing: ActivityDefinition?,
    onSave: (
        id: String?,
        name: String,
        category: ActivityCategory,
        inputType: ActivityInputType,
        iconKey: String,
        colorKey: String,
        unit: String,
        stepAmount: Double,
        dailyGoal: Double?,
        pinned: Boolean,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember(existing) { mutableStateOf(existing?.category ?: ActivityCategory.Custom) }
    var inputType by remember(existing) { mutableStateOf(existing?.inputType ?: ActivityInputType.Event) }
    var iconKey by remember(existing) { mutableStateOf(existing?.iconKey ?: "star") }
    var colorKey by remember(existing) { mutableStateOf(existing?.colorKey ?: "blue") }
    var unit by remember(existing) { mutableStateOf(existing?.unit.orEmpty()) }
    var goalText by remember(existing) {
        mutableStateOf(existing?.dailyGoal?.let { ActivityInsights.formatNumber(it) }.orEmpty())
    }
    var pinned by remember(existing) { mutableStateOf(existing?.pinned ?: true) }
    val accent = dayflowAccentColor(colorKey)

    val selectableTypes = listOf(
        ActivityInputType.Event,
        ActivityInputType.Counter,
        ActivityInputType.Number,
        ActivityInputType.Duration,
        ActivityInputType.Workout,
        ActivityInputType.Maintenance,
    )

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentIconTile(
                    icon = activityIconFor(iconKey),
                    accent = accent,
                    size = 42.dp,
                    iconSize = 22.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Text(
                    text = if (existing != null) "Edit activity" else "New custom activity",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            AppTextField(
                value = name,
                onValueChange = { name = it },
                label = "Activity name",
                placeholder = "e.g. Guitar, Pet care, Protein, Skincare...",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )

            Text("Category", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extendedColors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                ActivityCategory.entries.forEach { cat ->
                    FilterChipButton(
                        text = cat.label,
                        selected = category == cat,
                        onClick = { category = cat },
                    )
                }
            }

            if (existing == null || !existing.isBuiltIn) {
                Text("Tracking style", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extendedColors.textMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    selectableTypes.forEach { type ->
                        FilterChipButton(
                            text = type.label,
                            selected = inputType == type,
                            onClick = {
                                inputType = type
                                if (type == ActivityInputType.Duration && unit.isBlank()) unit = "min"
                            },
                        )
                    }
                }
            }

            if (inputType == ActivityInputType.Counter || inputType == ActivityInputType.Number || inputType == ActivityInputType.Duration) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    AppTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = "Unit",
                        placeholder = if (inputType == ActivityInputType.Duration) "min" else "e.g. ml, g, pages",
                        modifier = Modifier.weight(1f),
                    )
                    AppTextField(
                        value = goalText,
                        onValueChange = { goalText = sanitizeDecimal(it) },
                        label = "Daily goal (opt.)",
                        placeholder = "e.g. 2000",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }

            Text("Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extendedColors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CUSTOM_ACTIVITY_COLOR_KEYS.forEach { key ->
                    val dotColor = dayflowAccentColor(key)
                    val selected = colorKey == key
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .then(
                                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier,
                            )
                            .clickable { colorKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Text("Icon", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extendedColors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CUSTOM_ACTIVITY_ICON_KEYS.forEach { key ->
                    val selected = iconKey == key
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) accent.asAccentContainer() else MaterialTheme.extendedColors.inputField)
                            .then(if (selected) Modifier.border(1.5.dp, accent, RoundedCornerShape(12.dp)) else Modifier)
                            .clickable { iconKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = activityIconFor(key),
                            contentDescription = null,
                            tint = if (selected) accent else MaterialTheme.extendedColors.textMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AppCard(contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Pin to Today quick-log", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Show on your Dayflow Today card",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                    AppSwitch(checked = pinned, onCheckedChange = { pinned = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (existing != null && !existing.isBuiltIn && onDelete != null) {
                    DestructiveButton(text = "Delete", onClick = onDelete)
                }
                PrimaryButton(
                    text = if (existing != null) "Save changes" else "Create activity",
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val goal = goalText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                        val step = when (inputType) {
                            ActivityInputType.Counter -> existing?.stepAmount ?: 1.0
                            ActivityInputType.Duration -> 15.0
                            else -> 1.0
                        }
                        onSave(
                            existing?.id,
                            name.trim(),
                            category,
                            inputType,
                            iconKey,
                            colorKey,
                            unit.trim(),
                            step,
                            goal,
                            pinned,
                        )
                    },
                )
            }
        }
    }
}

private fun sanitizeDecimal(raw: String): String {
    var seenDot = false
    return buildString {
        raw.forEach { ch ->
            when {
                ch in '0'..'9' -> append(ch)
                (ch == '.' || ch == ',') && !seenDot -> {
                    seenDot = true
                    append('.')
                }
            }
        }
    }.take(10)
}

private fun formatMinorCost(minor: Long): String {
    val absMinor = kotlin.math.abs(minor)
    val whole = absMinor / 100L
    val cents = absMinor % 100L
    val prefix = if (minor < 0L) "-" else ""
    return if (cents == 0L) "$prefix$whole" else "$prefix$whole.${cents.toString().padStart(2, '0')}"
}

private fun parseMinorCost(raw: String): Long? {
    val decimal = raw.replace(',', '.').toBigDecimalOrNull() ?: return null
    if (decimal <= java.math.BigDecimal.ZERO) return null
    return runCatching {
        decimal.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
}
