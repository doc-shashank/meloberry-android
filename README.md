# Meloberry Android

> **Pre-release notice:** Meloberry Android is under active early development. Features, file formats, and sync behavior may change without notice.

**Meloberry Android** is the native Android companion app for [Meloberry](https://github.com/doc-shashank/meloberry). It lets you read your study sessions, practice interactive questions, keep up with spaced-repetition reviews, and sync privately over Wi-Fi with Meloberry Studio on your computer — all offline-first, with no cloud account, no embedded web browser, and no Google Play Services required.

---

## What It Does

- **Study offline, anywhere:** Open `.mbypkg` study packages directly from your device's file manager, import them from inside the app, or pull them over Wi-Fi from Meloberry Studio. Everything is stored locally on your phone so you can study on a plane or without signal.
- **Native reading and math:** Articles, callouts, tables, expandable reveals, zoomable images, and mathematical formulas are rendered natively on Android rather than inside a web view, keeping scrolling and typing fast and battery-friendly.
- **All Meloberry question types:** Practice flashcards (with flip animations and 4-level recall ratings), multiple-choice questions, fill-in-the-blank, assertion-reason, numeric problems, spot-the-error, matching, classification, diagram exploration and relabeling, step-by-step mechanisms, side-by-side comparisons, and multi-part case studies.
- **Review and progress tracking:** Check what is due today, launch a one-tap daily review or cram session, view your 14-day review forecast, accuracy trend, topic mastery, and tricky ("leech") items, and add or update upcoming exam dates.
- **Private local Wi-Fi sync:** Pair your phone with Meloberry Studio by scanning a QR code in Studio's Settings. Study packages, attempt history, and exam targets sync directly between your phone and computer over your local network using encrypted, certificate-pinned connections — your study data never passes through a third-party server.
- **Four reading themes:** Switch between **Berry**, **Light**, **Dark**, **Paper**, or follow your phone's system theme.

---

## Requirements

- **Android device:** Android 8.0 (API 26) or newer.
- **Building from source:**
  - JDK 21
  - Android SDK 35 (Android 15)
  - Android Studio (recommended) or a local Gradle installation

---

## Building and Testing

Open this folder directly in **Android Studio**, or build from the command line using Gradle:

```bash
# Run unit tests
gradle :app:testDebugUnitTest

# Run Android lint checks
gradle :app:lintDebug

# Build a debug APK
gradle :app:assembleDebug
```

The built debug APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## How the Project Is Organized

- `app/src/main/java/com/meloberry/android/data/` — Local database (Room), `.mbypkg` package importer, theme settings, and encrypted local Wi-Fi sync.
- `app/src/main/java/com/meloberry/android/ui/` — Screens built with Jetpack Compose and Material 3:
  - `library/` — Your saved study sessions and package import.
  - `player/` — Slide-by-slide study player, study timer, resume bookmarks, and progress recording.
  - `richtext/` — Native Markdown parser and math formula renderer.
  - `specs/` — Native interactive views for all Meloberry article blocks and question types.
  - `review/` — Review dashboard, charts, topic mastery, and exam targets.
  - `sync/` — QR pairing scanner and local Wi-Fi sync controls.
  - `theme/` — Berry, Light, Dark, and Paper themes.
- `app/src/test/` — Unit tests covering package verification, Markdown/math parsing, question grading, study player logic, and LAN sync.

---

## Documentation Index

| Guide | Audience | Contents |
| :--- | :--- | :--- |
| [docs/README.md](docs/README.md) | Everyone | Documentation hub linking all Android architecture, UI/spec, sync, and build guides |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Contributors & Coding Agents | Clean Architecture, layer dependency matrix, Room SSOT, Hilt DI, UDF ViewModels, security & `ArchitectureRulesTest` |
| [docs/UI_AND_SPECS.md](docs/UI_AND_SPECS.md) | Contributors & Designers | Compose navigation, adaptive layouts, 4 themes, native Markdown/TeX renderer & all 18 content specs |
| [docs/SYNC_AND_PACKAGES.md](docs/SYNC_AND_PACKAGES.md) | Contributors & Integrators | `.mbypkg` v0 hardened importer, TLS-pinned LAN Sync `/api/lan/*`, mDNS, QR pairing & `SessionAnalysisReport` v1.0 |
| [docs/BUILD_AND_RELEASE.md](docs/BUILD_AND_RELEASE.md) | Maintainers | Gradle tasks, external `../scripts/` toolchain, R8 release builds, APK staging & fast delta deploy |
| [AGENTS.md](AGENTS.md) | Coding Agents | Android companion directives, architecture invariants, and verification commands |

---

## Copyright & License

Copyright (C) 2026-27 **Shashank Agrahari (doc-quartz)**

This program is free software: you can redistribute it and/or modify it under the terms of the **GNU Affero General Public License**, version 3 (or any later version), as published by the Free Software Foundation.

This program is distributed in the hope that it will be useful, but without any warranty. See [LICENSE](LICENSE) for the full license text and [NOTICE](NOTICE) for copyright details.
