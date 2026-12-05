package com.daykit.feature.dayflow.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.HomeRepairService
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.dayflow.data.ActivityCategory
import com.daykit.feature.dayflow.data.BloodPressureLevel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

val CUSTOM_ACTIVITY_ICON_KEYS: List<String> = listOf(
    "star", "water_drop", "bedtime", "monitor_weight", "favorite", "cycle",
    "medication", "walk", "run", "bike", "gym", "haircut",
    "shaving", "spa", "medical", "book", "meditation", "travel",
    "car", "build", "home", "coffee", "pets", "music",
    "code", "brush", "shopping", "fuel", "bolt", "work",
)

val CUSTOM_ACTIVITY_COLOR_KEYS: List<String> = listOf(
    "blue", "cyan", "mint", "teal", "green",
    "indigo", "purple", "pink", "red", "orange", "yellow",
)

fun activityIconFor(iconKey: String): ImageVector = when (iconKey) {
    "water_drop" -> Icons.Rounded.WaterDrop
    "bedtime" -> Icons.Rounded.Bedtime
    "monitor_weight" -> Icons.Rounded.MonitorWeight
    "favorite" -> Icons.Rounded.Favorite
    "cycle" -> Icons.Rounded.MonitorHeart
    "medication" -> Icons.Rounded.Medication
    "walk" -> Icons.AutoMirrored.Rounded.DirectionsWalk
    "run" -> Icons.AutoMirrored.Rounded.DirectionsRun
    "bike" -> Icons.AutoMirrored.Rounded.DirectionsBike
    "gym" -> Icons.Rounded.FitnessCenter
    "haircut" -> Icons.Rounded.ContentCut
    "shaving" -> Icons.Rounded.Face
    "spa" -> Icons.Rounded.Spa
    "medical" -> Icons.Rounded.LocalHospital
    "book" -> Icons.AutoMirrored.Rounded.MenuBook
    "meditation" -> Icons.Rounded.SelfImprovement
    "travel" -> Icons.Rounded.Flight
    "car" -> Icons.Rounded.DirectionsCar
    "build" -> Icons.Rounded.Build
    "home" -> Icons.Rounded.HomeRepairService
    "coffee" -> Icons.Rounded.Coffee
    "pets" -> Icons.Rounded.Pets
    "music" -> Icons.Rounded.MusicNote
    "code" -> Icons.Rounded.Code
    "brush" -> Icons.Rounded.Brush
    "shopping" -> Icons.Rounded.ShoppingBag
    "fuel" -> Icons.Rounded.LocalGasStation
    "bolt" -> Icons.Rounded.Bolt
    "work" -> Icons.Rounded.WorkOutline
    "check" -> Icons.Rounded.CheckCircle
    "star" -> Icons.Rounded.Star
    else -> Icons.Rounded.AutoAwesome
}

@Composable
fun dayflowAccentColor(colorKey: String): Color {
    val accents = MaterialTheme.extendedColors.accents
    return when (colorKey) {
        "blue" -> accents.blue
        "teal" -> accents.teal
        "green" -> accents.green
        "red" -> accents.red
        "orange" -> accents.orange
        "yellow" -> accents.yellow
        "purple" -> accents.purple
        "pink" -> accents.pink
        "indigo" -> accents.indigo
        "cyan" -> accents.cyan
        "mint" -> accents.mint
        else -> accents.blue
    }
}

@Composable
fun categoryAccentColor(category: ActivityCategory): Color {
    val accents = MaterialTheme.extendedColors.accents
    return when (category) {
        ActivityCategory.BodyVitals -> accents.pink
        ActivityCategory.Fitness -> accents.green
        ActivityCategory.PersonalCare -> accents.purple
        ActivityCategory.MindLifestyle -> accents.indigo
        ActivityCategory.VehicleHome -> accents.orange
        ActivityCategory.Custom -> accents.blue
    }
}

@Composable
fun bloodPressureColor(level: BloodPressureLevel): Color {
    val ext = MaterialTheme.extendedColors
    return when (level) {
        BloodPressureLevel.Normal -> ext.success
        BloodPressureLevel.Elevated -> ext.warning
        BloodPressureLevel.HighStage1 -> ext.accents.orange
        BloodPressureLevel.HighStage2 -> ext.danger
    }
}

@Composable
fun DayflowCardHeader(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentIconTile(icon = icon, accent = accent, size = 34.dp, iconSize = 19.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun DayflowSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs, start = 4.dp, end = 4.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.extendedColors.textMuted,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
fun DayflowProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val track = MaterialTheme.extendedColors.inputField
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape),
    ) {
        drawRect(track)
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped > 0f) {
            drawRect(color = color, size = Size(size.width * clamped, size.height))
        }
    }
}

data class DayStripIndicators(
    val hasPlan: Boolean = false,
    val hasActivity: Boolean = false,
    val hasMoodOrJournal: Boolean = false,
)

/**
 * Interactive 7-day strip covering 5 recent days + Today + Tomorrow, so switching
 * between recent days, Today, and Tomorrow takes a single tap.
 */
@Composable
fun DayflowDateStrip(
    dates: List<LocalDate>,
    selectedDate: LocalDate,
    today: LocalDate,
    indicators: Map<LocalDate, DayStripIndicators>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = MaterialTheme.extendedColors.accents
    val ext = MaterialTheme.extendedColors
    val tomorrow = today.plusDays(1)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        dates.forEach { date ->
            val selected = date == selectedDate
            val isToday = date == today
            val isTomorrow = date == tomorrow
            val dayInd = indicators[date]
            val shape = RoundedCornerShape(14.dp)

            val container = when {
                selected -> MaterialTheme.colorScheme.primary
                isToday -> MaterialTheme.colorScheme.primary.asAccentContainer()
                else -> Color.Transparent
            }
            val labelColor = when {
                selected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                isTomorrow -> accents.indigo
                isToday -> MaterialTheme.colorScheme.primary
                else -> ext.textMuted
            }
            val numberColor = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(container)
                    .then(
                        if (!selected && isTomorrow) {
                            Modifier.border(1.dp, accents.indigo.copy(alpha = 0.35f), shape)
                        } else Modifier,
                    )
                    .clickable(role = Role.Tab) { onSelectDate(date) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = when {
                        isTomorrow -> "Tmrw"
                        isToday -> "Today"
                        else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected || isToday || isTomorrow) FontWeight.SemiBold else FontWeight.Normal,
                    color = labelColor,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleSmall.tabularNums,
                    fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Medium,
                    color = numberColor,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.height(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dayInd?.hasPlan == true) {
                        Box(
                            Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.onPrimary else accents.blue),
                        )
                    }
                    if (dayInd?.hasActivity == true) {
                        Box(
                            Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else accents.teal),
                        )
                    }
                    if (dayInd?.hasMoodOrJournal == true) {
                        Box(
                            Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else accents.purple),
                        )
                    }
                }
            }
        }
    }
}
