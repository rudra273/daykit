package com.daykit.feature.settings.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Policy
import com.daykit.BuildConfig
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daykit.R
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppListRow
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors

private data class AboutFeatureItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
)

@Composable
fun AboutAppScreen(
    onBack: () -> Unit,
    onSecurity: () -> Unit,
    onPrivacy: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents

    SettingsSubPage(title = "About DayKit", onBack = onBack) {
        item("brand") { AboutBrandHero() }
        item("privacy") {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                AppListRow(
                    headline = "How Secure Is DayKit?",
                    leadingIcon = Icons.Rounded.VerifiedUser,
                    leadingAccent = accents.green,
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                    onClick = onSecurity,
                )
                RowDivider()
                AppListRow(
                    headline = "Privacy Policy",
                    leadingIcon = Icons.Rounded.Policy,
                    leadingAccent = accents.indigo,
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                    onClick = onPrivacy,
                )
            }
        }
        item("features") {
            SectionHeader("Inside DayKit")
            AboutFeatureGroupCard(listOf(
                AboutFeatureItem("Private storage", "Key Store, encrypted notes and File Vault", Icons.Rounded.Key, accents.indigo),
                AboutFeatureItem("Backup & Restore", "Verify local or Drive backups before restoring missing records", Icons.Rounded.CloudUpload, accents.blue),
                AboutFeatureItem("App Lock & Focus", "App access checks, time limits and short-video blocking", Icons.Rounded.HourglassTop, accents.red),
                AboutFeatureItem("Daily planning", "Dayflow, habits, reminders and expenses", Icons.Rounded.TaskAlt, accents.green),
                AboutFeatureItem("Canvas & widgets", "Weather, steps and live wallpapers", Icons.Rounded.Widgets, accents.purple),
                AboutFeatureItem("Tools", "Scanner, editor, images, Event Light, DNS and Device Manager", Icons.Rounded.DocumentScanner, accents.mint),
            ))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutBrandHero() {
    val ext = MaterialTheme.extendedColors
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = Spacing.xl, horizontal = Spacing.lg),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFF8F3EB))
                    .border(0.5.dp, ext.divider, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_daykit_mark),
                    contentDescription = "DayKit",
                    modifier = Modifier.size(48.dp),
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = "DayKit",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}" + if (BuildConfig.DEBUG) " · Debug" else "",
                style = MaterialTheme.typography.labelMedium,
                color = ext.textMuted,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = "Private storage, daily planning and tools for your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                TrustBadge(icon = Icons.Rounded.WifiOff, label = "Local first", accent = ext.accents.mint)
                TrustBadge(icon = Icons.Rounded.Shield, label = "Encrypted vault", accent = ext.accents.blue)
                TrustBadge(icon = Icons.Rounded.VerifiedUser, label = "Backup checks", accent = ext.accents.indigo)
            }
        }
    }
}

@Composable
private fun TrustBadge(icon: ImageVector, label: String, accent: Color) {
    val isDark = MaterialTheme.extendedColors.isDark
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
        )
    }
}

@Composable
private fun AboutFeatureGroupCard(items: List<AboutFeatureItem>) {
    AppCard(contentPadding = PaddingValues(0.dp)) {
        items.forEachIndexed { index, item ->
            AppListRow(
                headline = item.title,
                supporting = item.subtitle,
                leadingIcon = item.icon,
                leadingAccent = item.accent,
            )
            if (index < items.lastIndex) RowDivider()
        }
    }
}
