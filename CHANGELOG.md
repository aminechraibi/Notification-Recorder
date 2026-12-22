# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
