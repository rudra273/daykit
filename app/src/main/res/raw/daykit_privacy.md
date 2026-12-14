# DayKit Privacy Policy

Updated December 13, 2026

DayKit for Android by ROSMOX stores your records on your device. You choose whether to use Google Drive, request weather, export files or share content. DayKit does not sell your data or use advertising IDs to target ads.

## Personal records and files

The encrypted database holds Key Store entries, Secure Notes and images, expenses and bills, habits, reminders and Focus settings. Dayflow can include plans, journal entries, moods, timers and personal logs such as sleep, weight, blood pressure, medication and menstrual cycles.

File Vault encrypts imported photos and videos with separate file keys. An original can remain outside the vault if DayKit cannot remove it. Check the original location and any synced copies.

Ordinary app storage also holds settings, app selections, editor drafts, recent file references, scan history, wallpaper images and widget caches. These do not all have the extra encryption used by File Vault. Home screen widgets and notifications can show information outside DayKit.

## Unlocking and encryption

DayKit stores a salted verifier and a protected copy of the key that unlocks your sensitive data. It does not save your original master PIN or password. Android Keystore protects the SQLCipher database key. Hardware protection for your credential varies by device and upgrade status.

On supported upgrades, entering your existing master credential can update its protection. DayKit can retain the older protected records until a later unlock confirms the upgrade. Optional fingerprint unlock uses Android authentication. DayKit receives no fingerprint image or template.

DayKit clears its cached key on lock. Key Store, Secure Notes and File Vault also lock on leaving the app and restrict screen capture. You can require an extra identity check when opening Key Store, control screenshots elsewhere and set a timer to clear copied secrets. Other apps may read copied text before it clears.

DayKit records timestamps for up to 20 failed unlock attempts locally. You can clear the history in Security & Privacy.

## Local and Google Drive backups

DayKit encrypts backups on your phone with a separate backup password before saving or uploading them. For repeat or scheduled backups, DayKit stores an encrypted copy of the password locally. Keep your own copy safe. Changing the password does not change older files.

Backups include Key Store and Secure Notes with images. Dayflow, Focus, expenses, habits, reminders, App Lock selections, app preferences and vault files are optional and off by default. Enabling Dayflow includes your personal logs. Focus and App Lock can include app names or identifiers and your rules.

Backups exclude your master credential, Android permission grants, recently deleted records, scanner history, editor drafts, DNS settings, step history, weather cache and short-video usage counters. New backups exclude Event Light. Restoring preferences does not connect a Google account or turn on backups.

You can save an encrypted file without Google Drive. If you connect Drive, DayKit stores the selected email and backup status locally. Google handles authorization. DayKit requests access to Drive files it creates or you open or share with it, to list, upload, download and manage backups. Google can see file metadata such as names, sizes and dates.

Scheduled backups run when due after you unlock DayKit. Turn off automatic backup or remove the saved backup password to stop future scheduled uploads. After checking a new upload by downloading it, DayKit tries to keep the three newest backups. Older files may remain if cleanup fails.

## Verification and restore

Verification downloads or reads the selected file, decrypts it with its backup password and tests it in temporary storage on the phone. The trial uses an in-memory database and temporary encrypted vault files. DayKit removes trial files after the check and retries cleanup at startup. The preview is encrypted in memory. Tap Done to leave your records unchanged.

Applying a restore requires a fresh identity check. DayKit adds missing records, keeps existing and recently deleted records, and replaces supported preferences only if you choose. Older backups can include Event Light settings.

During restore, DayKit keeps an encrypted recovery file with preference changes and new vault filenames. A database transaction protects record changes. After completion or an interruption, DayKit uses the recovery file to finish cleanup or roll back changes, then removes it. Keep your backup until you have checked the result.

## App Lock, Focus and Accessibility

Optional Usage Access lets DayKit identify foreground apps for App Lock, measure time and enforce limits or Minimal Focus, and show recent usage in Device Manager. Android usage history stays on your phone. App Lock adds an access check without encrypting other apps. You can turn off Usage Access and overlay access in Android settings.

The optional DayKit Short Video Blocker Accessibility service is off by default. After the in-app disclosure, you can enable it in Android Accessibility settings and select supported apps. It examines visible screen structure, view IDs, labels and descriptions in YouTube, Instagram or Facebook to detect Shorts or Reels.

The service counts viewing time locally. When a rule blocks viewing or your allowance runs out, it can select the app’s Home tab or perform Back. It does not save or send screen text, messages or passwords. Disable the service in Android Accessibility settings at any time.

Overlay access allows lock prompts and the Event Light border. Event Light uses Android front camera availability signals for optional prompts. It does not capture camera images.

## Weather, location and steps

City searches send your query to Open-Meteo. Forecast requests send coordinates rounded to two decimal places. Use current location requests approximate location and can pass rounded coordinates to Android’s geocoder for a city name. You can select a city without granting location permission.

DayKit stores your selection and cached forecast locally. Weather and Solar Arc widgets and weather-enabled live wallpapers can refresh in the background. Open-Meteo says its free service logs may include coordinates and are deleted after 90 days.

Optional physical activity access reads the step sensor for widgets and live wallpapers. Step counts and sessions stay on the device. Wallpaper access lets DayKit apply a wallpaper you select.

## Documents, exports and sharing

Google Play services provides the ML Kit document scanner. Pages are processed on the device. DayKit saves scanned PDFs and their index in app storage. You can remove scans from history.

DayKit uses files and folders you select for editing, image processing, storage tools and exports. Sharing can create temporary copies. Exported or shared files, including media restored to your gallery, may be readable outside DayKit. Your chosen apps, cloud providers or sync settings determine what happens to those copies.

## Notifications and alarms

Notifications can show reminders, habits, Focus alerts, backup status, key expiry and Event Light prompts. DayKit keeps a local history of its own alerts in the encrypted database for up to 30 days before cleanup. Key expiry alerts omit card and document names.

Exact alarms support reminders, Focus schedules and Dayflow timers. You can turn off full-screen reminder alerts in DayKit. Review permissions and special access in Android settings.

## Retention and deletion

Local records remain until you delete them or remove app data, subject to the cleanup periods described here. Recently Deleted keeps trashed Key Store entries, Secure Notes and vault files for 30 days. DayKit purges expired items on a later startup. You can permanently delete them sooner.

Clearing app storage or uninstalling removes local app data. This does not erase saved backups, exports, shared copies or files in Google Drive. Delete those separately from their destinations. An older backup can still contain records you later deleted.

## Children and contact

DayKit is a general utility for Android and is not directed to children. DayKit does not knowingly collect children’s personal information.

This policy may change as DayKit evolves. For privacy questions or deletion help, use the developer contact under App support on DayKit’s Google Play listing. Never send a PIN, password, backup or private document with your request.
