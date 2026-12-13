# DayKit Utilities Upgrade Plan

> **Scope:** Full UI/UX and feature upgrade of DayKit's **Utilities** tools ([HomeTools.kt](app/src/main/java/com/daykit/feature/home/ui/HomeTools.kt)), ordered from highest impact to lowest polish pass.
> **Constraints:** Zero new Play Console restricted permissions, zero Room DB migrations required (unless opted in later), 100% compliant with DayKit's design system (`Flat` / `Clay` / `Liquid Glass` + wallpapers), manual DI (`AppContainer`), no ViewModels, and `expectingActivityResult = true` before every external launcher.

---

## 1. Priority Overview

| Phase | Tool | Current State | Upgrade Goal |
| :--- | :--- | :--- | :--- |
| **Phase 1** | **Device Manager** | Unstyled M3 widgets (`Button`, `OutlinedTextField`), long single scroll, broken wallpaper transparency | Complete Apple-grade visual rebuild with tabbed sections (**Overview · Apps · Files**), health gauges, persistent folder scan, and RAM/battery telemetry |
| **Phase 2** | **Document Scanner** | Single button that triggers ML Kit and immediately dumps to SAF | Full post-scan workspace (in-app PDF page preview via `PdfRenderer`, custom filename, Share, Save, Send to File Vault), scan options, and Recent Scans list |
| **Phase 3** | **Image Tool** | Plain form UI, no source thumbnail, no rotate/flip, no quality slider, crop resets on adjust | Visual editor layout with live source thumbnail, before/after savings badge, Rotate/Flip, Quality slider, EXIF metadata viewer, Save to Gallery, Batch mode, and crop-persistence fix |
| **Phase 4** | **DNS Manager** | Polished UI, but only 3 hardcoded providers and no active DNS check | Live Private DNS status card, expanded curated provider library (AdGuard, Cloudflare, Quad9, Mullvad, NextDNS, Control D, Family modes) with category chips, and saved custom hostnames |
| **Phase 5** | **Editor** | Clean minimalist writer, but silently drops unsaved edits and lacks core tools | Unsaved-changes guard, Undo/Redo stack, Find & Replace bar, Markdown preview toggle, Recent Files sheet, font size & family toggle, and draft autosave |
| **Phase 6** | **Reminders & Event Light** | Already strong & mature; minor UX friction | Reminders: tap-to-open action sheet (not long-press only), quick-time chips, customizable pre-alert offset, dead-code cleanup. Event Light: quick presets + brightness/opacity slider |

*(**Canvas** is already DayKit's most polished utility and is intentionally excluded from this cycle.)*

---

## 2. Phase-by-Phase Plan

### Phase 1 — Device Manager Overhaul (Visual Rebuild + UX Architecture)
**Files:**
- `[MODIFY]` `app/src/main/java/com/daykit/feature/devicemanager/data/DeviceSnapshot.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/devicemanager/ui/DeviceManagerScreen.kt`
- `[NEW]` `app/src/test/java/com/daykit/feature/devicemanager/data/DeviceFormattingTest.kt`

**Data & Telemetry Enhancements (`DeviceSnapshot.kt`):**
- Add zero-permission device metrics already available on API 31+:
  - **Battery:** temperature (°C), voltage (mV), power source (`AC` / `USB` / `Wireless` / `Unplugged`), and low-power / health severity enum (`Good`, `Warning`, `Critical`).
  - **Memory (RAM):** `ActivityManager.MemoryInfo` (`totalMem`, `availMem`, `lowMemory`).
  - **Storage:** `StatFs` used/free/total bytes + warning threshold (`>= 85%` warning, `>= 95%` critical).
  - **Usage Timeframe:** support `7 days` and `30 days` (plus `Today`) for Most Used Apps instead of hardcoded 7 days / `.take(10)`.
  - **Persistent Folder Scan:** call `takePersistableUriPermission` on the SAF tree URI and save the last scanned folder URI + display name in plain prefs (`AppPreferences`), with a "Change folder" / "Clear" option and file-category tagging (Video, Audio, Image, Archive, APK, Document, Other).

**UI Rebuild (`DeviceManagerScreen.kt`):**
- Fix `Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) })` so wallpaper backgrounds and snackbar error reporting work consistently.
- Replace **all** raw Material3 `Button` and `OutlinedTextField` instances with `PrimaryButton`, `SecondaryButton`, `FilterChipButton`, and `AppCard`.
- Add top `SegmentedControl` with 3 focused views instead of one giant scroll column:
  1. **Overview:** 2-column Bento metric hero cards (**Battery** gauge + charging/temp pill, **Storage** ring/bar + free space, **RAM** bar + available memory) using `AccentIconTile`, `TabularNumeric`, and semantic colors (`success` / `warning` / `error`), plus a clean `"System Battery Usage"` action row.
  2. **Apps:** Usage Access gate card (styled with `AccentIconTile` + `PrimaryButton` when missing), followed by a compact sub-filter (`Most Used` · `Largest` · `Least Used`), timeframe chips (`Today` / `7d` / `30d`), and count chips (`Top 10` / `25` / `All`) replacing the awkward `"Show how many"` text inputs. Add color-coded proportional progress bars with `drawStopIndicator = {}` (no M3 stray dot).
  3. **Files:** Remembers last picked folder with `"Rescan"` / `"Choose folder"` buttons, file-type `AccentIconTile` badges, sort/count chips (`Top 10` / `25` / `50`), and clean overflow/inline Open · Share · Delete actions.

---

### Phase 2 — Document Scanner Upgrade (From Launcher to Complete Tool)
**Files:**
- `[NEW]` `app/src/main/java/com/daykit/feature/scanner/data/ScanHistoryStore.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/scanner/ui/DocumentScannerScreen.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/AppContainer.kt` *(only if wiring File Vault helper)*
- `[NEW]` `app/src/test/java/com/daykit/feature/scanner/data/ScanHistoryStoreTest.kt`

**Capabilities:**
- **Pre-Scan Configuration Card (Compact):**
  - Output format chips: `PDF` (multi-page) or `JPEG Pages`.
  - Scanner mode chips: `Full (Auto-clean)` / `Base (Crop & rotate)`.
  - Toggle: `Allow gallery import` (default ON).
- **Post-Scan Workspace Sheet / State:**
  - Instead of immediately throwing away the ML Kit result into SAF, copy the scanned PDF into app-private `filesDir/scans/` (or `cacheDir/scans/` with user opt-in to keep recent scans), render crisp page-1 thumbnail + page count + file size using Android's built-in `PdfRenderer`, and present a clean post-scan card/sheet with:
    - Editable filename field (defaults to human-readable `Scan_2026-12-13_12-15.pdf` instead of raw epoch milliseconds).
    - **Save to Device** (SAF `CreateDocument`).
    - **Share** (via existing `FileProvider`).
    - **Preview Pages** (simple full-screen swipeable `PdfRenderer` viewer).
    - **Send to File Vault** (optional quick-handoff using `runWhenUnlocked` if the user wants private storage, respecting `SensitiveKeyManager`).
- **Recent Scans List:**
  - Show locally kept recent scans (with thumbnail, title, page count, file size, date) below the compact scan CTA, with swipe/menu actions for Share, Save Copy, Rename, and Delete (plus a `"Clear all"` option so storage stays clean).
- **Visual Consistency:**
  - Align accent color with [HomeTools.kt](app/src/main/java/com/daykit/feature/home/ui/HomeTools.kt#L75) (`accents.blue`), remove redundant heavy outer card chrome when empty (matching `UI_UX_CHANGES.md`), and add `expectingActivityResult = true` before every external share/save intent.

---

### Phase 3 — Image Tool Upgrade (Visual Editor + Everyday Photo Actions)
**Files:**
- `[MODIFY]` `app/src/main/java/com/daykit/feature/imagetool/domain/ImageProcessor.kt`
- `[NEW]` `app/src/main/java/com/daykit/feature/imagetool/domain/ImageExifReader.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/imagetool/ui/ImageCropDialog.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/imagetool/ui/ImageToolScreen.kt`
- `[MODIFY]` `app/src/test/java/com/daykit/feature/imagetool/domain/ImageMathTest.kt` *(or `[NEW]`)*

**Engine & Bug Fixes (`ImageProcessor.kt`, `ImageCropDialog.kt`):**
- **Fix Crop Reset Bug:** Pass `initialCrop: CropRect?` into `ImageCropDialog` so tapping `"Adjust crop"` restores the existing crop box instead of resetting to full image.
- **Add Rotate & Flip Transforms:** Extend `ImageOptions` with `rotationDegrees: Int` (`0 / 90 / 180 / 270`), `flipHorizontal: Boolean`, and `flipVertical: Boolean`, applied cleanly via `Matrix` before crop/resize.
- **Manual Quality Slider:** Add `quality: Int = 92` (`10..100`) to `ImageOptions` for lossy formats (`JPEG`, `WebP`) when `targetBytes == null`.
- **Custom Max Dimension:** Allow entering a custom pixel edge in addition to presets (`Original`, `640`, `1080`, `1600`, `2048`, `Custom`).
- **EXIF Metadata Reader (`ImageExifReader.kt`):** Use built-in `android.media.ExifInterface` (API 31+) to inspect and summarize stripped metadata (GPS coordinates present, camera make/model, capture date, orientation) so the user actually sees what privacy data is being removed.
- **Save to Gallery (`MediaStore`):** One-tap save directly to `Pictures/DayKit` via `MediaStore.Images.Media` (zero storage permissions needed on API 31+), alongside `"Save As…"` (SAF) and `"Share"`.
- **Batch Mode (Optional Toggle / Multi-Pick):** Use `PickMultipleVisualMedia(maxItems = 20)` to let users batch-compress / strip EXIF / convert multiple photos with a live progress indicator and save all to `Pictures/DayKit`.

**UI Upgrade (`ImageToolScreen.kt`):**
- **Polished Empty State:** Replace plain text + secondary button with DayKit's `EmptyState` (accent halo icon + concise privacy subtitle + `"Choose photo"` primary CTA + `"Batch photos"` secondary action).
- **Live Source Preview Card:** Show the selected photo thumbnail immediately upon picking, with dimensions, original size, and an expandable `"Metadata found"` privacy pill (e.g., `GPS + Camera EXIF detected · Will be stripped`).
- **Quick Transform Bar:** Compact icon button row right under the preview: `Crop`, `Rotate 90°`, `Flip H`, `Flip V`, `Reset`.
- **Before → After Result Card:** Prominent savings pill (e.g., `4.2 MB → 186 KB · 96% smaller` in `extendedColors.success`), side-by-side or tap-to-compare preview, and **Save to Gallery** + **Share** + **Save As…** actions.

---

### Phase 4 — DNS Manager Upgrade (Live Status + Rich Provider Directory)
**Files:**
- `[NEW]` `app/src/main/java/com/daykit/feature/dns/data/DnsCatalog.kt`
- `[NEW]` `app/src/main/java/com/daykit/feature/dns/data/PrivateDnsStatusReader.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/dns/ui/DnsManagerScreen.kt`
- `[NEW]` `app/src/test/java/com/daykit/feature/dns/data/DnsCatalogTest.kt`

**Capabilities:**
- **Live Private DNS Status Banner (`PrivateDnsStatusReader.kt`):**
  - Read `Settings.Global.getString(resolver, "private_dns_mode")` (`off`, `opportunistic`, `hostname`) and `"private_dns_specifier"` on resume (`Lifecycle.Event.ON_RESUME`).
  - Show a live status card at the top:
    - **Active (Custom):** green shield + active hostname + matched provider name (e.g., `"Protected · AdGuard DNS"`).
    - **Automatic:** neutral/blue badge (`"Automatic (Opportunistic DoT)"`).
    - **Off / Unavailable:** amber notice with one-tap `"Open Private DNS settings"` CTA.
- **Expanded Curated Providers + Filter Chips (`DnsCatalog.kt`):**
  - Filter tabs/chips: `All` · `Ad Block` · `Privacy` · `Family` · `Speed`.
  - Curated DoT hostnames:
    - **AdGuard DNS** (`dns.adguard-dns.com`) — Ad Block
    - **AdGuard Family** (`family.adguard-dns.com`) — Family + Ad Block
    - **Mullvad Adblock** (`adblock.dns.mullvad.net`) — Privacy + Ad Block
    - **Mullvad Base** (`dns.mullvad.net`) — Privacy
    - **Quad9** (`dns.quad9.net`) — Security / Malware Block
    - **Cloudflare** (`one.one.one.one`) — Speed / Privacy
    - **Cloudflare Malware & Adult** (`family.cloudflare-dns.com`) — Family
    - **Control D Free Adblock** (`p2.freedns.controld.com`) — Ad Block
    - **Google DNS** (`dns.google`) — Speed
  - Highlight the currently active provider card with an `"Active"` pill badge.
- **Saved Custom Hostnames:**
  - Persist user-added custom hostnames (e.g., personal **NextDNS** `<id>.dns.nextdns.io` or **Control D** endpoints) in plain prefs (`AppPreferences`) with optional label, quick copy, and delete.

---

### Phase 5 — Editor Upgrade (Safety + Real Writing/Code Essentials)
**Files:**
- `[NEW]` `app/src/main/java/com/daykit/feature/editor/data/EditorStorage.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/editor/ui/EditorScreen.kt`
- `[NEW]` `app/src/test/java/com/daykit/feature/editor/data/EditorStorageTest.kt`

**Capabilities:**
- **Unsaved-Changes Protection:**
  - Intercept `BackHandler`, `"New document"`, and `"Open…"` when `isDirty == true` with an `AppAlertDialog` (`Save` / `Discard` / `Cancel`) so edits are never silently lost.
  - Auto-save untitled/dirty draft to app-private cache (`filesDir/editor_draft.txt` + metadata) with debounced writes, offering clean recovery on reopen.
- **Undo / Redo:**
  - Lightweight bounded text-history stack (e.g., 50 snapshots coalesced by word/pause) with crisp Undo & Redo buttons in the top bar or slim formatting/action bar above the keyboard.
- **Find & Replace Bar:**
  - Collapsible inline search bar (`Search`, match count `2 / 14`, Next/Prev navigation, optional Replace / Replace All, case-sensitivity toggle).
- **Markdown Preview Mode:**
  - Quick toggle icon in the top bar (especially handy for `.md` files) that renders headings, bold/italic, inline code, bullet/numbered lists, checkboxes, and horizontal rules cleanly in Compose without adding external dependencies.
- **Recent Files Sheet:**
  - Store the last 10 opened/saved persistable SAF URIs + display names + timestamps in `EditorStorage` so users can reopen recent documents in one tap from the `"Document"` sheet (auto-pruning revoked URIs gracefully).
- **Typography & Footer Polish:**
  - Compact view preferences in the menu: font size (`Small / Medium / Large`), font family (`Monospace / Sans-serif`), and word-wrap toggle.
  - Show `Lines · Words · Chars` in the bottom status bar using `TabularNumeric`.
  - Keep `"Images to PDF"` accessible, and consider cross-linking it from Document Scanner / Image Tool so users can discover it naturally.

---

### Phase 6 — Reminders & Event Light Polish Pass
**Files:**
- `[MODIFY]` `app/src/main/java/com/daykit/feature/reminder/ui/ReminderScreen.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/eventlight/ui/EventLightScreen.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/eventlight/data/EventLightStore.kt`
- `[MODIFY]` `app/src/main/java/com/daykit/feature/eventlight/service/EventLightOverlayController.kt`

**Reminders (`ReminderScreen.kt`):**
- **Discoverable Actions:** Wire `onClick` on `ReminderRow` ([L438](app/src/main/java/com/daykit/feature/reminder/ui/ReminderScreen.kt#L438)) to open `ReminderActionSheet` (keep long-press working too) instead of a no-op `onClick = {}`.
- **Quick-Time Chips in `ReminderFormSheet`:** Add one-tap presets (`+15 min`, `+1 hr`, `Tonight 8 PM`, `Tomorrow 9 AM`) above the date/time buttons to cut reminder creation to 2 taps.
- **Inline Search / Filter Bar:** Appear automatically when total reminders exceed 6 (filter by title or status: Active / Completed).
- **Cleanup:** Remove unused `UpNextCard` dead code ([L388-L427](app/src/main/java/com/daykit/feature/reminder/ui/ReminderScreen.kt#L388-L427)).

**Event Light (`EventLightScreen.kt`, `EventLightStore.kt`, `EventLightOverlayController.kt`):**
- **Quick Color Presets:** Row of 4 compact swatch pills below the temperature slider (`Candle`, `Warm`, `Daylight`, `Cool Studio`) for one-tap switching.
- **Intensity / Opacity Slider:** Optional 3rd macOS-style slider controlling ring glow alpha (`30%–100%`) so users can soften the light in dark rooms.
- **Backup Compatibility:** If adding opacity to `EventLightStore`, default safely to `1.0f` and bump `EventLightBackupContributor.schemaVersion` only if persisted in backups (or read optionally with default `1.0f` so old backups stay compatible).

---

## 3. Verification Checklist (After Every Phase)

1. **JVM Build & Unit Tests:**
   ```bash
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```
2. **Design System & Appearance Matrix:**
   - Verify Light Mode & Dark Mode.
   - Verify all 3 card styles: **Flat**, **Clay**, and **Liquid Glass**.
   - Verify over **Plain** and **Wallpaper** backgrounds (no opaque `colorScheme.background` leaks; `SolidPage` preserved on `EditorScreen`).
   - Verify enlarged font scale (`>= 1.3x`) and Reduce Motion (`LocalReduceMotion`).
3. **Security & Lifecycle Checks:**
   - Confirm `container.sensitiveKeyManager.expectingActivityResult = true` is set before every SAF picker, share chooser, Settings jump, or ML Kit launch.
   - Confirm zero new restricted permissions in `AndroidManifest.xml` (and keep `PLAY_CONSOLE_PERMISSIONS.md` in sync if anything changes).
   - Confirm `BackupContributor` schema versions remain backward-compatible or are explicitly bumped if payload shapes change.
