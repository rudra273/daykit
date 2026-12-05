package com.daykit.feature.dayflow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.dayflow.data.DayflowDayEntity
import com.daykit.feature.dayflow.data.moodOptionFor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val journalDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault())

@Composable
fun JournalHistoryScreen(
    container: AppContainer,
    onOpenDate: ((LocalDate) -> Unit)? = null,
) {
    val entries by remember { container.dayflowRepository.observeJournalHistory() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (entries.isEmpty()) {
            item(key = "journal-hist-empty") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        icon = Icons.Rounded.EditNote,
                        title = "No journal entries yet",
                        description = "Your daily reflections will appear here.",
                        accent = MaterialTheme.extendedColors.accents.indigo,
                    )
                }
            }
        } else {
            items(entries, key = DayflowDayEntity::date) { entry ->
                val date = runCatching { LocalDate.parse(entry.date) }.getOrNull()
                val moodOpt = moodOptionFor(entry.mood)
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (onOpenDate != null && date != null) {
                        { onOpenDate(date) }
                    } else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = date?.format(journalDateFormatter) ?: entry.date,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.extendedColors.textMuted,
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.mood.isNotBlank()) {
                            val tint = moodOpt?.let { dayflowAccentColor(it.colorKey) }
                                ?: MaterialTheme.extendedColors.accents.purple
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tint.asAccentContainer())
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(entry.mood, style = MaterialTheme.typography.bodySmall)
                                if (moodOpt != null) {
                                    Text(
                                        text = moodOpt.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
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
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}
