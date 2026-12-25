# Screen Time

[![Build](https://github.com/arvanyS/screentime-android/actions/workflows/android.yml/badge.svg)](https://github.com/arvanyS/screentime-android/actions/workflows/android.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-34A853?logo=android&logoColor=white)
![Min SDK](https://img.shields.io/badge/minSdk-26-blue)
![License](https://img.shields.io/badge/license-MIT-green)

An Android app that helps you cut down on distracting apps and filters out the blue light that disrupts your sleep at night. Set time limits, opening limits and forbidden hours per app, and earn extra time only by solving a challenge — a math quiz, typing a text, walking, scanning a barcode, or just waiting.

<p align="center">
  <img src="docs/screenshots/home.jpg" width="200"/>
  <img src="docs/screenshots/rule1.jpg" width="200"/>
  <img src="docs/screenshots/rule2.jpg" width="200"/>
  <img src="docs/screenshots/sleep.jpg" width="200"/>
</p>

## Features

- **Per-app limits** — daily / weekly screen time, daily / weekly number of opens
- **Forbidden hours** — block an app during set time ranges (e.g. 22:00–07:00) on chosen days
- **Unlock challenges** — get past a limit only by completing math questions, typing a text, walking a number of steps, scanning a registered barcode, or waiting
- **Sleep mode** — turns the screen black and white, dims it or warms its colors (blue light filter) during the hours you choose
- **Tamper protection** — detects attempts to uninstall, force-stop or disable the app and puts a challenge in front of them; optional strict mode and hidden launcher icon
- **Statistics** — daily and weekly usage charts per app
- **Extras** — warnings before time runs out, live countdown, Quick Settings tile, backup & restore, light / dark theme, English and Turkish

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3, Navigation Compose
- **Data:** Room (KSP), Kotlinx Serialization
- **Background:** AccessibilityService, WorkManager
- **Camera:** CameraX + ML Kit Barcode Scanning
- **Sensors:** Step counter / step detector

## How It Works

The app uses Android's **Usage Access** to read screen time and an **Accessibility Service** to detect which app is in the foreground. When a rule is broken, a block screen is shown on top of the app. Sleep mode dims and warms the screen with a tint layer. With a one-time **ADB permission** (`WRITE_SECURE_SETTINGS`, granted from a computer), it uses the system's own grayscale, Extra dim and Night Light instead, which also makes black and white available. The app includes a step-by-step guide for granting it. Rules, usage history and settings are stored only on the device.

## Download

Get the latest APK from [Releases](../../releases/latest).

Requires Android 8.0 (API 26) or newer. You need to allow installing from unknown sources, then grant Usage Access and enable the accessibility service on first launch. The ADB permission for sleep mode is optional.

## Build from Source

1. Clone the repo: `git clone https://github.com/arvanyS/screentime-android.git`
2. Open it in Android Studio
3. Run ▶ (debug build — no extra setup needed)

## Project Structure

```
app/src/main/java/com/mctech/screentime/
├── core/      # Helpers: permissions, time, text normalization
├── data/      # Room database, repositories, backup
├── domain/    # Rule engine and sleep schedule: decide when an app is blocked and when sleep mode is on
├── service/   # Accessibility service, block overlay, sleep mode screen filters, tamper detection, QS tile
├── ui/        # Compose screens: home, rule editor, sleep mode, ADB guide, challenges, stats, settings
└── work/      # Daily background jobs (WorkManager)
```

## License

MIT — see [LICENSE](LICENSE).
