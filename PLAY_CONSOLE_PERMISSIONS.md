# DayKit — Play Console Permission Justifications

Review notes for the Google Play App content declarations and Data safety form for
`com.daykit`. DayKit stores records locally. Optional network features include
manual and scheduled Drive backups, verification and restore, and Open-Meteo city
searches and forecasts. Weather can refresh for widgets and live wallpapers.
Users may also export or share files with other apps or storage providers.

---

## 1. Sensitive / restricted permissions

These require a written justification in the Play Console (some trigger manual
review). Paste the "Justification" text into the corresponding declaration.

### `PACKAGE_USAGE_STATS` (Usage Access) — sensitive, expect manual review
**Features:** App Lock, Focus (daily limits & Minimal Focus Mode), Device Manager.
**Justification:** DayKit uses Usage Access for three user-facing features, all
processed only on the device:
1. **App Lock** — detects which app is in the foreground so the PIN/password
   challenge appears for the apps the user chose to lock. Android offers no other
   supported way to do this.
2. **Focus (daily limits & Minimal Focus Mode)** — measures today's time in the
   apps the user put under a daily limit, suggests limits from the past week's
   usage, and during an active Minimal Focus session redirects non-allowed apps
   back to DayKit's distraction-free Minimal Screen (while always keeping
   user-selected apps and emergency/phone dialers accessible).
3. **Device Manager** — shows the user their own most-used and least recently used
   apps (from the usage history Android keeps, up to ~90 days) to help them clean
   up unused apps.
Usage Access is requested from onboarding and from these screens, with an
explanation of why it is needed. Usage data is never uploaded, shared, sold, or
included in backups; DayKit stores only the lock list, allowed-app choices,
limits, and schedules the user sets.

### `SYSTEM_ALERT_WINDOW` (Display over other apps / Overlay)
**Feature:** App Lock + Event Light.
**Justification:** Used to (a) draw the PIN lock challenge over a locked app the
moment it comes to the foreground, and (b) show a colored border overlay ("Event
Light") to illuminate the user's face during video calls. Requested only when the
user enables one of these features. No overlay is shown at any other time and no
content from other apps is read.

### `SCHEDULE_EXACT_ALARM` (user-granted; `USE_EXACT_ALARM` is not requested)
**Features:** Reminders and Focus routines.
**Justification:** DayKit fires user-set reminders and alarm-style notifications
at an exact time chosen by the user. Inexact alarms would cause reminders to fire
late, which defeats the feature (e.g. a bill-due or medication reminder). Focus routines use exact
alarms to start and end a scheduled block on time. The Dayflow widget also schedules alarms for user-started timer sessions.
The app keeps working without this permission and warns the user instead.

### `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` — manual review
**Feature:** App Lock monitor service and Event Light service.
**Justification (App Lock):** A foreground service continuously checks the
foreground app so the lock challenge can be presented reliably; this cannot be
done from a background-limited worker. Declared subtype: "Monitors the foreground
app to show a PIN challenge for user-locked apps."
**Justification (Event Light):** A foreground service keeps the border-light
overlay visible during a call. Declared subtype: "Shows a colored border overlay
to light the user's face during video calls."
Both services run only while their feature is enabled and show an ongoing
notification. No standard foreground-service type fits these uses, hence
`specialUse`.

### `BIND_ACCESSIBILITY_SERVICE` (Accessibility API — `DayKit Short Video Blocker`) — expect manual review
**Feature:** Focus → Shorts tab (**DayKit Short Video Blocker**, optional, off by default).
**Service Label in Android Settings:** `DayKit Short Video Blocker` (`com.daykit.feature.focus.service.ShortVideoBlockerService`).
**Justification:** DayKit helps users manage screen time and reduce compulsive short-form video consumption without forcing them to block entire communication or educational apps. When a user explicitly opts into **DayKit Short Video Blocker** after reading the prominent in-app disclosure dialog and manually enabling **DayKit Short Video Blocker** in Android Accessibility Settings (*Settings → Accessibility → Installed apps → DayKit Short Video Blocker*), the service monitors only the user-selected supported apps (`com.google.android.youtube`, `com.instagram.android`, `com.facebook.katana`). It inspects visible view IDs/labels strictly on-device to detect when a Shorts or Reels full-screen player is active, counts daily short-video watch time against the user's chosen daily allowance, and performs a single Home-tab click or `GLOBAL_ACTION_BACK` when blocked or when the daily limit is reached—leaving normal feeds, search, and messages usable. No screen text, messages, credentials, or personal data are ever stored, logged, or transmitted off the device.
**Reviewer notes (how to test):** Open DayKit → Focus → Shorts tab → tap **Open Accessibility Settings** → accept disclosure → in Android Settings open **Installed apps** → enable **DayKit Short Video Blocker** → return to DayKit, set YouTube Shorts to "Block all", then open YouTube and tap Shorts to verify automatic exit back to Home.

### `ACCESS_COARSE_LOCATION` (optional, foreground-only)
**Feature:** Canvas — Glass Weather widget, Solar Arc widget & DayKit Live Canvas wallpaper.
**Justification:** Requested only when the user taps "Use current location" in
Canvas → Daily Widgets to detect their city and fetch live local weather from
Open-Meteo (with city-name lookup via Android Geocoder). Coordinates are rounded
to city-level accuracy (~1 km), never collected in the background for tracking,
never shared for ads, and users can search and pick a city manually without
granting this permission. Periodic weather refreshes stop automatically when no
weather widget or weather live wallpaper is active.

### `ACTIVITY_RECOGNITION` (optional)
**Feature:** Canvas — Steps Tracker home-screen widget & live-wallpaper step counter.
**Justification:** Requested only when the user taps the Steps Tracker widget or
enables step tracking in Canvas → Daily Widgets. Reads the device's hardware
step counter sensor to show daily steps and walk/run sessions locally on the
device. Step counts never leave the device and are not included in backups.

### `SET_WALLPAPER` (standard / optional)
**Feature:** Canvas — Wallpaper Studio & DayKit Live Canvas.
**Justification:** Used only when the user taps "Apply wallpaper" inside Wallpaper
Studio to set a procedural/photo wallpaper or open the system Live Wallpaper
chooser for DayKit Live Canvas.

### Device Admin (`BIND_DEVICE_ADMIN`) — NOT in the first production release
Anti-theft protection (device admin + Settings locked behind the PIN) is switched
off for v1 (`AntiTheftProtection.AVAILABLE = false`, receiver removed from the
manifest) to avoid the likeliest Play rejection. Nothing to declare for v1. The
text below is kept for when it returns in a later update.

<details><summary>Saved justification for the later release</summary>

**Feature:** Anti-theft protection (optional, off by default).
**Justification:** DayKit's App Lock protects the user's apps from someone else
using their phone. Without anti-theft protection, that person could simply
uninstall DayKit to get around it. When the user turns this on, DayKit registers
as a Device Administrator (so it cannot be uninstalled) and locks the system
Settings app behind the DayKit PIN (so the admin cannot be deactivated by someone
else). It requests no device-admin policies (`<uses-policies />` is empty) and
accesses no personal files, messages, location, or camera.

The owner can always remove it:
- **Normally:** DayKit > Settings > Security & Privacy > Anti-theft Protection,
  confirmed with the DayKit PIN.
- **If the PIN is forgotten:** the Settings lock screen shows "Forgot PIN?", which
  verifies the phone's own screen lock (Android BiometricPrompt with
  `DEVICE_CREDENTIAL`) and then turns protection off without erasing any data.

Before activation the user sees an in-app disclosure explaining exactly what is
locked and how to turn it off, then confirms on the system device-admin screen.
It can't be enabled unless the phone has a screen lock, so the forgot-PIN path
always works.

**Reviewer notes (paste into App access):** Test PIN: `<fill in>`. To uninstall
after enabling: open DayKit > Settings > Security & Privacy > turn off
Anti-theft Protection > enter the PIN. Or open the phone's Settings, tap
"Forgot PIN?" and confirm the device screen lock.

</details>

### `RECEIVE_BOOT_COMPLETED`
**Feature:** App Lock persistence.
**Justification:** Restarts the App Lock monitor service after a reboot or app
update so locked apps stay locked. The receiver validates the action and does no
sensitive work on a spoofed intent.

### `USE_FULL_SCREEN_INTENT`
**Feature:** Reminder alarms.
**Declaration:** choose the alarm use case.
**Justification:** Shows a full-screen alarm UI (with screen-on) when a reminder
the user set as an alarm goes off, matching alarm-clock behavior. Users can turn
full-screen alerts off in Settings > Notifications. If Play does not approve
default access, Android 14+ users grant it themselves from that same screen and
reminders still arrive as normal high-priority notifications.

### `USE_BIOMETRIC`, `POST_NOTIFICATIONS`, `INTERNET`, `HIDE_OVERLAY_WINDOWS`
Standard permissions. Biometric = optional unlock for locked tools.
Notifications include reminders, habits, Focus, backup status, key expiry and optional Event Light alerts.
Internet = optional manual and scheduled encrypted Google Drive backups, verification, restore and
Open-Meteo weather forecast/city search. Hide overlay windows = while a PIN or
password prompt is on screen, DayKit hides other apps' overlays so they cannot
draw a fake keypad over it (normal permission, granted at install, no declaration needed).

---

## 2. Data safety form — summary answers

**Data collected / shared with third parties:** None for advertising, analytics,
or profiling. No advertising ID. No data sold.
- **Approximate location (optional):** "Use current location" sends rounded
  coordinates (~1 km) to Android Geocoder to resolve the city name and over HTTPS
  to **Open-Meteo** for forecasts. A manually selected city can also supply forecast
  coordinates. When a weather widget or weather-enabled wallpaper is active,
  DayKit can refresh the forecast in the background using saved coordinates.
  Open-Meteo is an independent data controller and says its free API logs can
  contain coordinates and are deleted after 90 days.
  [Open-Meteo privacy terms](https://open-meteo.com/en/terms#privacy)
- In Play Data Safety under *Location → Approximate location*, select
  **Collected: Yes**, **Shared: Yes**, **Processed ephemerally: No**,
  **Required: No**, and **Purpose: App functionality**. The forecast provider
  receives coordinates during automatic refreshes as well as manual requests.
  [Google Play Data Safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469)
- **Google Account email (local / optional):** Stored locally in encrypted
  settings only if the user connects Google Drive backup.

**Data handling:**
- The SQLCipher database holds records including Key Store, notes, Dayflow
  wellness logs, expenses, habits and reminders. Sensitive records and per-file
  vault keys have additional protection using a random master key. App selections,
  some settings, scanner history, editor drafts and widget caches use separate app storage.
- Encrypted local and Drive backups include Key Store and Secure Notes with images.
  Dayflow, Focus, Expenses, Habits, Reminders, App Lock selections, preferences and
  File Vault are opt-in. Event Light is only supported when reading older backups.
  The backup password is stored encrypted locally for repeat use. Verification
  runs a temporary on-device restore. Applying changes requires authentication
  and uses a temporary encrypted recovery journal.
- Separately, users can export or share files outside the app, including readable
  copies of documents, images and media. Review the selected destinations and
  SDK behavior when completing the form.

**Encryption in transit** uses HTTPS for Drive and Open-Meteo.
**Deletion** is available in the app or through Android settings. Recently Deleted
retains notes, Key Store entries and vault files for 30 days before startup cleanup.
Users can delete them sooner. Uninstalling does not remove exports or Drive copies.
After checking a new upload, DayKit attempts to retain the three newest Drive backups.

**Third parties** include Google authorization, Drive (`drive.file` for files created
by or shared with DayKit), Google Play services for on-device document scanning,
Android geocoding and Open-Meteo weather services.

---

## 3. Pre-upload checklist
- [ ] Release keystore created and `local.properties` signing vars filled in.
- [ ] `./gradlew :app:bundleRelease` (AAB) or `assembleRelease` produces a signed artifact.
- [ ] Privacy policy URL live: https://rosmox.com/products/daykit/privacy-policy
      (publish and verify the same [policy source](app/src/main/res/raw/daykit_privacy.md) bundled in the app).
- [ ] Data safety form completed per section 2, including non-ephemeral processing of optional approximate location by Open-Meteo.
- [ ] Permission declarations submitted per section 1 (expect manual review for
      AccessibilityService + special-use FGS + full-screen intent + usage access; attach Short Video Blocker demo video).
- [ ] Android OAuth client for the **Play app signing** SHA-1 added in Google Cloud,
      and the OAuth consent screen published to "In production".
- [ ] `versionCode` / `versionName` bumped as intended (now `14` / `"1.3.0"`).
