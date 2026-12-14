package com.daykit.feature.settings.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.R
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.extendedColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PRIVACY_POLICY_URL = "https://rosmox.com/products/daykit/privacy-policy"

// The bundled Markdown is also the source for the public policy. Keep the full text available offline.
internal data class PolicyTopic(val title: String, val paragraphs: List<String>)

internal fun parsePolicy(markdown: String): List<PolicyTopic> =
    markdown.replace("\r\n", "\n").trim().split("\n## ").map { section ->
        val blocks = section.trim().split("\n\n")
        PolicyTopic(blocks.first().removePrefix("# "), blocks.drop(1))
    }

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val policy by produceState<List<PolicyTopic>>(emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            context.resources.openRawResource(R.raw.daykit_privacy).bufferedReader().use { parsePolicy(it.readText()) }
        }
    }
    val page = Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = 640.dp).fillMaxWidth()
    val body = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp)
    val textColor = MaterialTheme.colorScheme.onSurface
    SettingsSubPage(title = "Privacy Policy", onBack = onBack) {
        val intro = policy.firstOrNull()
        if (intro == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@SettingsSubPage
        }
        item("overview") {
            Column(page.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    intro.paragraphs.first(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.extendedColors.textMuted,
                )
                intro.paragraphs.drop(1).forEach { Text(it, style = body, color = textColor) }
            }
        }
        itemsIndexed(policy.drop(1), key = { _, topic -> topic.title }) { index, topic ->
            Column(page.padding(top = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    text = "${index + 1}. ${topic.title}",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = textColor,
                )
                topic.paragraphs.forEach { Text(it, style = body, color = textColor) }
            }
        }
        item("links") {
            Column(page.padding(top = Spacing.lg)) {
                HorizontalDivider(color = MaterialTheme.extendedColors.divider)
                PolicyLink("Read on rosmox.com", PRIVACY_POLICY_URL)
                PolicyLink("App support on Google Play", "https://play.google.com/store/apps/details?id=" + context.packageName)
            }
        }
    }
}

@Composable
private fun PolicyLink(label: String, url: String) {
    val context = LocalContext.current
    TextButton(
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = Spacing.sm),
        onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                .onFailure { Toast.makeText(context, "Couldn’t open the link.", Toast.LENGTH_LONG).show() }
        },
    ) {
        Text(label, textDecoration = TextDecoration.Underline)
    }
}
