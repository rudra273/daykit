@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.focus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppIconOrMonogram
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.applock.domain.InstalledApp
import com.daykit.feature.focus.data.FocusModeSnapshot
import com.daykit.feature.focus.data.FocusUnlockStyle
import java.util.Locale

private enum class MinimalSetupSection(val label: String) {
    Unlock("Unlock & Peek"),
    Apps("Allowed Apps"),
}

/**
 * Bottom sheet for configuring Minimal Focus Mode: choose one of the 3 cool
 * unlock styles (with interactive preview), toggle 5-min Quick Peek, and pick
 * which apps remain available on the Minimal Screen.
 */
@Composable
fun FocusMinimalSetupSheet(
    snapshot: FocusModeSnapshot,
    installedApps: List<InstalledApp>?,
    onSelectUnlockStyle: (FocusUnlockStyle) -> Unit,
    onToggleQuickPeek: (Boolean) -> Unit,
    onUpdateAllowedPackages: (Set<String>) -> Unit,
    onPreviewUnlockStyle: (FocusUnlockStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var section by remember { mutableStateOf(MinimalSetupSection.Unlock) }
    var search by remember { mutableStateOf("") }
    var selectedPackages by remember(snapshot.allowedPackages) {
        mutableStateOf(snapshot.allowedPackages)
    }

    val filteredApps = remember(installedApps, search, selectedPackages) {
        val q = search.trim()
        installedApps.orEmpty()
            .filter {
                q.isBlank() ||
                    it.label.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<InstalledApp> { it.packageName in selectedPackages }
                    .thenBy { it.label.lowercase(Locale.getDefault()) },
            )
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Minimal Focus setup",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.extendedColors.accents.indigo.asAccentContainer())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${selectedPackages.size} apps",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.extendedColors.accents.indigo,
                    )
                }
            }

            SegmentedControl(
                items = MinimalSetupSection.entries.map { it.label },
                selectedIndex = MinimalSetupSection.entries.indexOf(section),
                onSelect = { idx -> section = MinimalSetupSection.entries[idx] },
            )

            when (section) {
                MinimalSetupSection.Unlock -> {
                    val accents = MaterialTheme.extendedColors.accents
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            text = "Choose how you unlock Minimal Screen early",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                        FocusUnlockStyle.entries.forEach { style ->
                            val selected = snapshot.unlockStyle == style
                            UnlockStyleOptionRow(
                                style = style,
                                selected = selected,
                                accent = accents.indigo,
                                onSelect = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectUnlockStyle(style)
                                },
                                onPreview = { onPreviewUnlockStyle(style) },
                            )
                        }

                        Spacer(Modifier.height(Spacing.xs))

                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.md),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = accents.blue,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "5-min Quick Peek",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Offer a brief break after unlocking (e.g. for an OTP) before Focus resumes",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.extendedColors.textMuted,
                                    )
                                }
                                AppSwitch(
                                    checked = snapshot.quickPeekEnabled,
                                    onCheckedChange = onToggleQuickPeek,
                                )
                            }
                        }
                    }
                }

                MinimalSetupSection.Apps -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.extendedColors.accents.green.asAccentContainer())
                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.extendedColors.accents.green,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Phone & Emergency calls are always accessible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    AppTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = "Search apps to allow",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    when {
                        installedApps == null -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }

                        filteredApps.isEmpty() -> EmptyState(
                            icon = Icons.Rounded.SearchOff,
                            title = "No matching apps",
                        )

                        else -> LazyColumn(
                            modifier = Modifier.heightIn(max = 340.dp),
                            contentPadding = PaddingValues(bottom = Spacing.xs),
                        ) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val checked = app.packageName in selectedPackages
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val updated = if (checked) {
                                                selectedPackages - app.packageName
                                            } else {
                                                selectedPackages + app.packageName
                                            }
                                            selectedPackages = updated
                                            onUpdateAllowedPackages(updated)
                                        }
                                        .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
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
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            val updated = if (isChecked) {
                                                selectedPackages + app.packageName
                                            } else {
                                                selectedPackages - app.packageName
                                            }
                                            selectedPackages = updated
                                            onUpdateAllowedPackages(updated)
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.extendedColors.accents.indigo,
                                        ),
                                    )
                                }
                                RowDivider(startIndent = 52.dp)
                            }
                        }
                    }
                }
            }

            PrimaryButton(
                text = "Done",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
            Spacer(Modifier.height(Spacing.xs))
        }
    }
}

@Composable
private fun UnlockStyleOptionRow(
    style: FocusUnlockStyle,
    selected: Boolean,
    accent: Color,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) accent.asAccentContainer() else MaterialTheme.extendedColors.inputField)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.extendedColors.divider,
                shape = shape,
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = Spacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) accent else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (selected) accent else MaterialTheme.extendedColors.textMuted,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = style.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = style.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.extendedColors.card)
                .border(1.dp, MaterialTheme.extendedColors.divider, CircleShape)
                .clickable(onClick = onPreview)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            Text(
                text = "Try",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
        }
    }
}

/** Full-screen dialog for test-driving an unlock style from Minimal Focus setup. */
@Composable
fun FocusUnlockPreviewDialog(
    style: FocusUnlockStyle,
    onSolved: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        FocusUnlockChallengeOverlay(
            style = style,
            isPreview = true,
            onUnlocked = onSolved,
            onCancel = onDismiss,
        )
    }
}
