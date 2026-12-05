@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daykit.feature.dayflow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.WeekDays
import com.daykit.feature.dayflow.data.moodOptionFor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

@Composable
fun MoodHistoryScreen(container: AppContainer) {
    val history by remember { container.dayflowRepository.observeMoodHistory() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthKey)
    val today = remember { LocalDate.now() }
    val entries = history.filter { entry ->
        runCatching { YearMonth.from(LocalDate.parse(entry.date)) == month }.getOrDefault(false)
    }
    val byDate = entries.associateBy { it.date }
    val moodBreakdown = entries.groupingBy { it.mood }.eachCount().entries.sortedByDescending { it.value }
    val weekStartsOn = WeekDays.firstDay()
    val firstDayOffset = WeekDays.leadingBlanks(month.atDay(1), weekStartsOn)
    val days: List<LocalDate?> = List(firstDayOffset) { null } +
        (1..month.lengthOfMonth()).map(month::atDay)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "mood-month-nav") {
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { monthKey = month.minusMonths(1).toString() }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = month.format(monthFormatter),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${entries.size} day${if (entries.size == 1) "" else "s"} logged",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                    IconButton(
                        onClick = { monthKey = month.plusMonths(1).toString() },
                        enabled = month.isBefore(YearMonth.from(today)),
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                    }
                }
            }
        }

        item(key = "mood-calendar") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth()) {
                    WeekDays.narrowLabels(weekStartsOn).forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                days.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val mood = byDate[date.toString()]?.mood
                                val isToday = date == today
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = date.dayOfMonth.toString(),
                                        color = if (isToday) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.extendedColors.textMuted,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        style = MaterialTheme.typography.labelSmall.tabularNums,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    mood != null -> (moodOptionFor(mood)?.let { dayflowAccentColor(it.colorKey) }
                                                        ?: MaterialTheme.extendedColors.accents.purple).asAccentContainer()
                                                    isToday -> MaterialTheme.colorScheme.primary.asAccentContainer()
                                                    else -> MaterialTheme.extendedColors.inputField.copy(alpha = 0.45f)
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (mood != null) {
                                            Text(mood, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        if (moodBreakdown.isNotEmpty()) {
            item(key = "mood-summary") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Monthly breakdown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        moodBreakdown.forEach { (emoji, count) ->
                            val opt = moodOptionFor(emoji)
                            val tint = opt?.let { dayflowAccentColor(it.colorKey) }
                                ?: MaterialTheme.extendedColors.accents.purple
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tint.asAccentContainer())
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(emoji, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${opt?.label ?: ""} · $count".trimStart(' ', '·', ' '),
                                    style = MaterialTheme.typography.labelMedium.tabularNums,
                                    color = tint,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
