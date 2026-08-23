<div align="center">

# 📱 Recal — Private Notification & Chat History Recorder
### *Never miss a notification. Recover deleted WhatsApp, Telegram, Signal & social messages.*

[![Android](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84.svg?style=for-the-badge&logo=android)](https://www.android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin%202.0-7F52FF.svg?style=for-the-badge&logo=kotlin)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4.svg?style=for-the-badge&logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![Room Database](https://img.shields.io/badge/Storage-100%25%20On--Device%20Room-FF6F00.svg?style=for-the-badge&logo=sqlite)](https://developer.android.com/training/data-storage/room)
[![Privacy First](https://img.shields.io/badge/Privacy-Zero%20Network%20%7C%20No%20Tracking-00C853.svg?style=for-the-badge&logo=adguard)](https://github.com)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge)](https://opensource.org/licenses/MIT)

</div>

---

## 🌟 Overview

**Recal** is a modern, lightweight, privacy-first Android notification recorder and deleted message saver. It operates quietly in the background using Android's native `NotificationListenerService` to capture, deduplicate, and catalog all incoming notifications and chats into a secure, on-device local database.

Have you ever accidentally dismissed an important notification? Or had someone send you a message on **WhatsApp, Telegram, Messenger, Instagram, or Discord** and immediately delete it before you had the chance to read it? **Recal records messages the moment they arrive**, preserving the full text, sender name, timestamp, and context forever on your device.

---

## 🚀 Key Features

- 💬 **Deleted Message Recovery & Chat Threading**:
  - Automatically reconstructs conversational threads from messaging apps (**WhatsApp**, **WhatsApp Business**, **Telegram**, **Signal**, **Facebook Messenger**, **Instagram Direct**, **Viber**, **SMS/RCS**, **Discord**, **Slack**, and more).
  - Preserves deleted messages even after "Delete for Everyone" is triggered by the sender.
  - Dedicated **Full Chat View** with chronological message ordering, message selection, copy, and export.

- 🔒 **100% Private, Offline & Secure**:
  - **Zero Network Calls**: No internet permissions (`android.permission.INTERNET`) used for data tracking.
  - **100% Local Storage**: All logs, chats, and metadata are securely stored on your device using Android Jetpack Room (SQLite).
  - **No Analytics / No Telemetry**: No third-party SDKs, tracking pixels, or external servers.

- ⚡ **Intelligent Deduplication & Streamlined Timeline**:
  - Automatic filtering and collapsing of spammy progress bars (download meters, sync bars, media player playback state changes).
  - Distinguishes between new conversations, incoming alerts, and system telemetry.

- 🔍 **Full-Text Search (FTS) & Advanced Filtering**:
  - Lightning-fast search across all logged notification contents, titles, and senders.
  - Granular filtering by Category (*Messaging*, *Progress*, *System*, *Standard*), App, and Date Ranges (*Today*, *Yesterday*, *Last 7 Days*, *All Time*).

- ⏱️ **Flexible Retention Policies & Storage Limits**:
  - Configure granular retention policies globally, per app, or per individual chat thread:
    - **Permanent**: Never expires until manually deleted.
    - **Temporary (Auto-Expire)**: Automatically purge logs after 1 Day, 3 Days, 7 Days, or 30 Days.
    - **Ignore**: Exclude privacy-sensitive apps (e.g. banking, password managers, 2FA authenticators) from recording.

- 📤 **Comprehensive Data Export**:
  - Export your notifications or specific chat threads into **TXT**, **CSV**, or **JSON** formats with a single tap.
  - Quick multi-select copy to clipboard for fast sharing.

- 🎨 **Modern Material Design 3 Interface**:
  - Clean, high-contrast layouts with distinct borders and subtle elevation.
  - Full support for **Light Mode (Default)**, **Dark Mode**, and **System Default**.

- 🔋 **Minimal Battery & Resource Footprint**:
  - Event-driven background architecture with coroutine flows and zero active battery polling.

---

## 🛠️ Architecture & Tech Stack

- **UI Framework**: Modern declarative UI built with **Jetpack Compose** and **Material Design 3 (M3)**.
- **Architecture**: **MVVM (Model-View-ViewModel)** with Kotlin Coroutines & StateFlow.
- **Local Persistence**: **Jetpack Room Database** with modern type converters and indexing.
- **Service Layer**: Native Android `NotificationListenerService` with auto-rebind health checks.
- **Settings Store**: **Jetpack DataStore** for persistent preferences (Theme, retention defaults, app policies).
- **CI/CD**: GitHub Actions automated pipeline for testing, linting, keystore signing, and GitHub release generation.

---

## 📱 Supported Apps & Use Cases

| Category | Supported Applications & Services |
| :--- | :--- |
| **Instant Messengers** | WhatsApp, WhatsApp Business, Telegram, Signal, Viber, WeChat, LINE, KakaoTalk |
| **Social Platforms** | Instagram Direct, Facebook Messenger, X / Twitter, Threads, Reddit, Discord, Snapchat |
| **Work & Productivity** | Slack, Microsoft Teams, Skype, Google Chat, Asana, Trello |
| **SMS & System** | Google Messages, Samsung Messages, Default SMS/MMS, Android System alerts, Package Installer |
| **Email & Delivery** | Gmail, Outlook, Yahoo Mail, Uber, Amazon, DoorDash, Food Delivery updates |

---

## 📥 Installation & Setup

1. Download the latest release APK from the [Releases](../../releases) tab.
2. Install the APK on your Android device (Android 8.0 Oreo or newer).
3. Open **Recal** and follow the step-by-step Setup Wizard to grant **Notification Listener Access** (`android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`).
4. Ensure battery optimization exceptions are granted for seamless 24/7 background recording.
5. You're all set! All incoming messages and alerts will be logged automatically.

---

## 🏷️ Keywords & SEO

`notification history log` • `whatsapp deleted messages recovery` • `recover deleted whatsapp messages` • `unseen messenger` • `notification saver` • `notification logger` • `anti-delete messages` • `save notifications android` • `chat history recorder` • `private notification log` • `read deleted messages` • `notification tracker` • `local room database` • `jetpack compose notification listener` • `android message backup`

---

## ☕ Support

Found this useful? A coffee goes a long way ☕

<a href='https://ko-fi.com/P5P21ZQGK2' target='_blank'><img height='72' style='border:0px;height:72px;' src='https://storage.ko-fi.com/cdn/kofi6.png?v=6' border='0' alt='Buy Me a Coffee at ko-fi.com' /></a>

---

## 📄 License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
