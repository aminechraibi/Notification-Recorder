# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.4.0] - 2027-01-01

### Added
- Room Paging 3 infinite scrolling for the top-level **Apps** list and **App Detail → Chats** tab (completing pagination across Home/Timeline, Apps, App Notifications, App Chats, and Chat threads) with loading and retry footers.

### Changed
- Standardized default sorting to **newest on top** across every list: Home/Timeline, Apps (pinned favorites first, then most recent activity), App Detail Notifications & Chats, and Chat threads.

## [1.3.0] - 2027-01-01

### Added
- Immediate media attachment capture saving accessible image and video files (`EXTRA_PICTURE`, `EXTRA_PICTURE_ICON`, `MessagingStyle` `dataUri`, `EXTRA_HISTORIC_MESSAGES`, and media URI extras) into app-private `.nomedia` storage with SHA-256 deduplication and size caps.
- Room database `v3` (`MIGRATION_2_3`) adding `notification_attachments` metadata table with `ON DELETE SET NULL` foreign key so captured media files remain preserved even if the original notification is deleted, plus composite indexes for fast queries.
- Infinite Room Paging 3 (`PagingSource`) pagination across Timeline, App Detail notifications, and Chat threads with lazy date headers and loading/retry footers.
- Memory-bounded LRU thumbnail cache decoding downsampled images and video frames asynchronously off the main thread, plus compact bubble thumbnails and an in-app viewer dialog with `FileProvider` Open/Share actions.

### Fixed
- Excluded screenshot-generated notifications strictly from Android/System UI and OEM screenshot utilities (before extracting or saving any media), while preserving genuine media notifications (including shared screenshots) from messaging and other apps.

## [1.2.0] - 2026-12-23

### Added
- Shared compact, date-grouped message bubble component with real cached app icons, short `HH:mm` timestamps, clickable URLs, and full context menus across Timeline, Apps, and Chat threads.
- Interactive Regex Tester inside Exclusion Rules with live syntax validation, clickable example chips, an explicit Test button, and highlighted match spans.
- Compact single-line `48.dp` search bar and collapsible filter toggle with active filter count badge across Timeline, Apps, and Chat views.

### Fixed
- Filtered out redundant summary rows (such as `"3 messages from 3 chats"`, invisible Unicode bidi characters, and French summary variants) and blank app-name-only records both on capture and in existing history.
- Redesigned Apps & Chats cards and nested detail headers so metadata and search placeholders no longer wrap or crowd small screens.

## [1.1.0] - 2026-12-22

### Added
- Smart notification filtering to ignore group summaries (e.g., `"3 messages from 2 chats"`, `"X new messages"`) and extract real sender, conversation name, and per-message timestamps from `MessagingStyle`.
- Custom exclusion rules (keyword, exact match, and safe regex) stored in Room via non-destructive migration (`v1` -> `v2`).
- Quick `"Exclude Similar"` and `"Disable <App>"` actions in notification menus and full exclusion rule manager in Settings.
- Sender filter chip and minimalist date-grouped message bubbles on the Timeline screen.
- Persistent local async Diagnostics Logger capped strictly at 500 KB with error deduplication, occurrence counters, timestamps, credential redaction, and View/Copy/Save/Share/Clear UI in Settings.
- Storage Access Framework (SAF) JSON backup and restore with schema validation (excluding credentials and diagnostics logs).
- Custom minimalist flat adaptive launcher icon with monochrome layer and legacy PNG mipmaps across mdpi–xxxhdpi.
- Automated version-gated CI/CD release pipeline with R8 verification, `apksigner` fingerprint matching, APK metadata checks, and credential scanning.

### Changed
- Improved deduplication engine to suppress notification update churn while preserving genuinely new messages with identical text.
- Updated Settings About section to read actual app name and `versionName` from `PackageManager` instead of `BuildConfig`.
- Standardized the Support card copy and Ko-fi link behavior (opens via `Intent.ACTION_VIEW` with graceful fallback when no browser is available).
- Synchronized status and navigation bar icon contrast with Light (default), Dark, and System themes, plus matching light cold-launch window theme.
- Enabled R8 minification and resource shrinking for release builds with keep rules for Room, DataStore, and `NotificationListenerService`.
- Removed unused network, AI, and Secrets Gradle Plugin dependencies to minimize APK size and keep the app strictly offline.
- Hardened `.gitignore` and Android backup/data extraction rules.

### Fixed
- Enforced minimum `48.dp` touch targets on interactive icon buttons across Timeline, Apps, and Detail dialog screens.
- Fixed notification listener self-recording risk by ignoring the app's own package notifications.

## [1.0] - 2026-12-21

### Added
- Initial release with local Room notification history, chat threading, search, retention policies (`Temporary` default, `Permanent`, `Ignore`), TXT/CSV/JSON export, Light/Dark/System themes, and setup wizard.
