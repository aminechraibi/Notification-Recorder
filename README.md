# Notification Recorder

A lightweight, private, offline Android notification recorder and deleted-message saver built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white)
![Offline](https://img.shields.io/badge/Network-No%20INTERNET%20Permission-00A859)

## Overview

**Notification Recorder** uses Android's native `NotificationListenerService` to capture incoming notifications locally on your device so you can search dismissed alerts and read messaging notifications (such as WhatsApp, Telegram, Signal, Messenger, Instagram, SMS, Discord, and Slack) even if a sender later edits or deletes them.

## Key Features

- **Smart Notification Capture:** Ignores group summary noise (e.g., `"3 messages from 2 chats"`, `"X new messages"`) and extracts real senders, conversation names, and per-message timestamps from `MessagingStyle` notifications.
- **Reliable Deduplication:** Suppresses repeated update churn for unchanged notifications while preserving genuinely new messages—even when their text is identical.
- **Custom Exclusion Rules:** Filter unwanted alerts (battery notices, downloads, background services, progress updates) with **keyword**, **exact match**, or **regex** rules—globally or scoped to a single app.
- **Quick Notification Actions:** Tap, long-press, or open the three-dot menu on any notification bubble to view full scrollable details (with clickable URLs), copy, share, filter by app or sender, exclude similar notifications, disable recording for that app, or delete.
- **Date-Grouped Minimalist Timeline:** Compact message bubbles grouped by date (`Today`, `Yesterday`, and full date headers) with fast search and filters by type, date, app, and sender.
- **Apps & Nested Chats:** Pin favorite apps to the top, browse conversations inside each app, and configure per-app or per-chat retention policies (`Temporary` default, `Permanent`, or `Ignore`).
- **Storage Management:** Automatic cleanup of expired records on launch and listener reconnect, manual clear-all confirmation, and **TXT / CSV / JSON** export.
- **SAF Backup & Restore:** Export and restore your local history, policies, preferences, and exclusion rules via Android's Storage Access Framework with strict JSON schema validation.
- **Diagnostics:** Lightweight persistent local error/crash logger strictly capped at **500 KB** with error deduplication, occurrence counts, timestamps, credential redaction, and View / Copy / Save / Share / Clear controls.
- **Themes & Support:** Material 3 design with **Light (default)**, **Dark**, and **System** theme options, matching light cold-launch window theme, and an About & Support card.

## Privacy & Permissions

- **No `INTERNET` permission:** The app makes zero network requests and contains no analytics, ads, or telemetry SDKs. External links (such as Ko-fi or URLs inside notifications) open only when tapped via `Intent.ACTION_VIEW`.
- **100% Local Storage:** Notifications, policies, and exclusion rules are stored on-device in a local Room SQLite database; preferences are stored in Jetpack DataStore.
- **Permissions declared in `AndroidManifest.xml`:**
  - `BIND_NOTIFICATION_LISTENER_SERVICE` (on the listener service, required to read incoming notifications once enabled by the user)
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (optional exemption so the OS does not kill the listener)
  - `RECEIVE_BOOT_COMPLETED` (to maintain service readiness after device restart)

## Requirements & Installation

- **Minimum Android version:** Android 7.0 Nougat (API 24)
- **Target Android version:** API 36
- Download the latest signed `.apk` and matching `.apk.sha256` file from this repository's **Releases** page once published.
- Verify the checksum before installing (replace `<file>` with the downloaded APK name):
  - **Linux:** `sha256sum -c <file>.sha256`
  - **macOS:** `shasum -a 256 -c <file>.sha256`
  - **Windows (PowerShell):** `Get-FileHash <file> -Algorithm SHA256` (compare with the hash inside `<file>.sha256`)
- Install the APK, open the app, and grant **Notification Access** in the Setup Wizard.

## Tech Stack

- Kotlin 2.2.10, JDK 21, AGP 9.1.1, Gradle Wrapper 9.3.1
- Jetpack Compose (Material 3) & Navigation Compose
- Room Database 2.7.0 (with KSP & non-destructive schema migrations)
- Jetpack DataStore Preferences 1.1.7
- Kotlin Coroutines & StateFlow
- JUnit 4 & Robolectric 4.16.1 for local JVM testing

## Building & Testing Locally

```bash
# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Run Android Lint
./gradlew :app:lintDebug

# Verify release R8 shrinking & obfuscation
./gradlew :app:minifyReleaseWithR8
```

## Automated CI/CD & Releases

The workflow at `.github/workflows/release.yml` runs debug builds, unit tests, and lint on pushes and pull requests. When pushed to `main`/`master` with an increased `versionName` and strictly greater `versionCode`, it builds a signed release APK, verifies the signing fingerprint and metadata, scans for accidental credentials, uploads the APK and `.sha256` checksum, and publishes a GitHub Release automatically.

Required repository secrets (for releases only): `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Do **not** manually create a `v<versionName>` git tag before CI runs.

## Keywords

`android notification recorder` `notification history log` `recover deleted messages` `whatsapp deleted message saver` `telegram notification logger` `offline notification archive` `jetpack compose` `room database` `privacy first android app` `custom exclusion rules` `regex notification filter`

---

## Support

Found this useful? A coffee goes a long way ☕

<a href='https://ko-fi.com/P5P21ZQGK2' target='_blank'><img height='72' style='border:0px;height:72px;' src='https://storage.ko-fi.com/cdn/kofi6.png?v=6' border='0' alt='Buy Me a Coffee at ko-fi.com' /></a>
