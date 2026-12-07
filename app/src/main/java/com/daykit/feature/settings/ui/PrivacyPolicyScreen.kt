package com.daykit.feature.settings.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors

private const val PRIVACY_POLICY_URL = "https://rosmox.com/products/daykit/privacy-policy"

@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val scrollState = rememberScrollState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Privacy Policy",
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = Spacing.lg)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            PolicyHeader()
            PolicySection(
                title = "Overview",
                body = listOf(
                    "DayKit is a local-first privacy utility. The app is designed to keep user-created data on the device unless the user intentionally creates an encrypted local backup or connects Google Drive backup.",
                    "This policy explains what data the app accesses, how the data is used, what is stored locally, what may be placed into encrypted backup files, and how optional permissions are used.",
                ),
            )
            PolicySection(
                title = "Data Stored On The Device",
                body = listOf(
                    "Master credential: DayKit is unlocked with a numeric PIN or an alphanumeric password chosen by the user. The app stores only a salted, hardware-bound hash for verifying it. The original PIN or password is not stored.",
                    "Key Store: saved key names, labels, and values are stored in the encrypted local database.",
                    "Secure Notes: note titles, content, attached images, labels, and timestamps are stored in the encrypted local database.",
                    "Dayflow: daily plans, journal entries, moods, Pomodoro sessions, and optional wellness or life-event logs (such as hydration, sleep, weight, blood pressure, medication, or cycle tracking) are stored locally in the encrypted database.",
                    "Expenses, Habits, Reminders, and Focus: tracker entries, monthly bills, habit logs, reminder schedules, Focus blocks, routines, daily limits, and Short Video Blocker rules are stored locally on your device.",
                    "App Lock: selected locked package names and app labels are stored locally so App Lock can continue working after app restart or device reboot.",
                    "Canvas, Weather, Steps, and Wallpapers: selected city/rounded coordinates and cached forecasts for the Glass Weather widget, daily step counts/sessions for the Steps Tracker widget, and user-chosen wallpaper photos (re-encoded without EXIF metadata) are stored locally on the device.",
                    "Settings: tool-lock preferences, backup preferences, selected Google account email for Drive backup, theme preferences, widget preferences, and local app configuration may be stored on the device.",
                    "File Vault: selected media files are encrypted with AES-256 and stored in the app's private storage on the device, where other apps and file managers cannot read them. Each file has its own key, and those keys are protected by a key derived from the master PIN or password, so vault files cannot be decrypted without it.",
                ),
            )
            PolicySection(
                title = "Backup And Google Drive",
                body = listOf(
                    "Backups are encrypted on the device before they are saved or uploaded. The backup password is used to derive the backup encryption key, and backup content is encrypted before it leaves the device.",
                    "Key Store and Secure Notes (including note images) are always included in encrypted backup files. Dayflow, Focus, Expenses, Habits, Reminders, App Lock selections, Event Light settings, app preferences, and File Vault are optional toggles—all off by default in Backup & Restore—so you control exactly what is backed up.",
                    "Restoring a backup requires both your DayKit master PIN or password and the backup decryption password, because restoring merges or updates data on the device.",
                    "DNS choices, step-counter history, weather cache, and editor files are not included. App Lock backups contain selections, not the master PIN or Android permission grants. Restoring preferences does not enable backup options or connect a Google account.",
                    "When Google Drive backup is enabled, DayKit requests access to create and manage its own backup files in the user's Google Drive. The app uploads encrypted backup files; it does not upload plaintext Key Store values, notes, Dayflow logs, expenses, or habits.",
                    "Google account authorization is used only for the backup and restore actions chosen by the user or for automatic backup when the user enables it.",
                ),
            )
            PolicySection(
                title = "Accessibility Service (DayKit Short Video Blocker)",
                body = listOf(
                    "DayKit includes an optional Accessibility Service named \"DayKit Short Video Blocker\" (off by default) for users who choose to block or set a daily time allowance for YouTube Shorts, Instagram Reels, or Facebook Reels while keeping the rest of those apps usable.",
                    "When enabled by the user after an explicit in-app disclosure, Android grants the service access to view IDs and on-screen structure strictly inside the selected target apps (YouTube, Instagram, and Facebook) solely to recognize when a Shorts or Reels viewer is open, measure the user's daily short-video allowance on-device, and automatically tap Home or perform Back navigation when blocked or when the daily allowance runs out.",
                    "No screen content, messages, typed text, passwords, or personal information is ever recorded, logged, stored, or transmitted off the device. DayKit does not use Accessibility to read notifications, perform actions in other apps, or bypass system security.",
                ),
            )
            PolicySection(
                title = "Usage Access, Overlay, Activity Recognition, Notifications, And Alarms",
                body = listOf(
                    "Usage Access is optional and used only on the device, for three features: App Lock (to detect which app is currently open so a lock challenge can be shown for locked apps), Focus (to measure today's time in apps the user put under a daily limit, suggest limits from recent usage, and return non-allowed apps to the Minimal Focus screen during an active Minimal Focus session), and Device Manager (to show the user their most-used and least recently used apps, based on the usage history Android keeps, up to about 90 days).",
                    "App usage information is never uploaded, shared, or included in backups. Focus stores only the allowed-app list, limits, and schedules the user sets.",
                    "Overlay permission is optional and used to display a lock challenge over selected locked apps and, for Event Light, a colored border on screen during video calls.",
                    "Physical Activity Recognition (ACTIVITY_RECOGNITION) is optional and requested only if you enable the Steps Tracker widget or live-wallpaper step counter. Step counts are read from the device's hardware step sensor and stay strictly on your device.",
                    "Wallpaper permission (SET_WALLPAPER) is used only when you choose to apply a wallpaper or DayKit Live Canvas from Wallpaper Studio.",
                    "App Lock is a deterrent, not a guarantee. Because Android limits what one app can do to another, a determined person with physical access may bypass App Lock (for example via the recent-apps screen, safe mode, by revoking DayKit's permissions, or during the brief moment an app opens). App Lock does not encrypt the locked apps' own data. For strongest protection, also use your device's screen lock and, where available, per-app protections such as Secure Folder.",
                    "Notification permission is used for reminders, habits, Focus alerts, and optional Event Light camera prompts when the user enables those features. DayKit keeps a local 30-day log of its own alerts in the encrypted database so you can review them in the in-app Notification Center; Key Store expiry alerts never record card or document names.",
                    "Exact alarms and full-screen notifications are used only to fire reminders and Focus schedules at the time the user chose. Full-screen reminder alerts can be turned off in DayKit's notification settings.",
                ),
            )
            PolicySection(
                title = "Network And Third Parties",
                body = listOf(
                    "DayKit uses internet access for two user-initiated purposes: (1) Google Drive backup and restore when you connect a Google account, and (2) fetching live weather forecasts and city search results from Open-Meteo (api.open-meteo.com and geocoding-api.open-meteo.com) when you use the Glass Weather widget, Solar Arc widget, or Weather live wallpaper.",
                    "Approximate location (ACCESS_COARSE_LOCATION) is optional and requested only if you tap auto-detect in the weather widget. Rounded city-level coordinates (~1 km precision) are sent to Open-Meteo to fetch local forecasts and to Android's Geocoder service to resolve the city name; periodic background weather refreshes run only while a weather widget or weather live wallpaper is active. Coordinates are never stored on a DayKit server or shared for advertising, and you can always pick a city manually without granting location access.",
                    "The app uses Google sign-in/authorization components and Google Drive APIs for Drive backup operations.",
                    "The Document Scanner uses Google Play services' ML Kit document scanner. Pages are captured and processed on the device, and DayKit does not upload scanned documents.",
                    "The app does not sell user data. The app does not use advertising identifiers for ad targeting. The app does not intentionally share user-created vault data with third parties except when the user stores an encrypted backup in Google Drive.",
                ),
            )
            PolicySection(
                title = "Security Measures",
                body = listOf(
                    "The local database is encrypted with SQLCipher. The database passphrase is randomly generated and protected using Android Keystore.",
                    "Key Store entries, Secure Notes, and File Vault keys are additionally encrypted with a key derived from the master PIN or password, which is removed from memory shortly after DayKit is closed or the screen turns off.",
                    "Backup files are encrypted with a password chosen by the user. If the backup password is forgotten, the backup cannot be restored.",
                    "The app sets secure window flags on the main activity to reduce screenshots of sensitive screens where supported by Android.",
                ),
            )
            PolicySection(
                title = "Retention And Deletion",
                body = listOf(
                    "Data remains on the device until the user deletes it inside the app, clears app data, or uninstalls the app.",
                    "Encrypted Google Drive backup files remain in the user's Google Drive until deleted by the user or by backup retention behavior. DayKit keeps only recent backup files when it creates new Drive backups.",
                    "Uninstalling the app or clearing app data removes local app data from the device. It does not automatically delete backup files already stored in Google Drive.",
                ),
            )
            PolicySection(
                title = "User Choices",
                body = listOf(
                    "Users can choose whether to enable the optional DayKit Short Video Blocker accessibility service, Usage Access, Overlay permission, Physical Activity Recognition, Approximate Location for weather, notifications, exact alarms, Google Drive backup, automatic backup, and optional backup toggles for Dayflow, Focus, Expenses, Habits, Reminders, File Vault, App Lock selections, Event Light settings, and app preferences.",
                    "Users can use local encrypted backup without Google Drive by creating a local backup file.",
                    "Users can stop future Drive backups by turning automatic backup off or removing the backup password.",
                ),
            )
            PolicySection(
                title = "Children",
                body = listOf(
                    "DayKit is a general utility app and is not directed to children. The app does not knowingly collect children's personal information.",
                ),
            )
            PolicySection(
                title = "Changes And Contact",
                body = listOf(
                    "This privacy policy may be updated as the app changes. The current policy should be available inside the app and through the Google Play listing.",
                    "For privacy questions, use the developer contact information provided on the Google Play Store listing for DayKit.",
                ),
            )
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun PolicyHeader() {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "DayKit Privacy Policy",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "Effective date: December 8, 2026",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "This policy is written for the DayKit Android app.",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "Public policy URL: $PRIVACY_POLICY_URL",
            modifier = Modifier.clickable {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
                }
            },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = TextDecoration.Underline,
        )
    }
}

@Composable
private fun PolicySection(
    title: String,
    body: List<String>,
) {
    SectionHeader(text = title)
    Column(modifier = Modifier.fillMaxWidth()) {
        body.forEachIndexed { index, paragraph ->
            if (index > 0) Spacer(Modifier.height(Spacing.sm))
            Text(
                paragraph,
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
