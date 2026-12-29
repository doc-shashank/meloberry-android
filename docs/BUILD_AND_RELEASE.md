# Build, Deploy & Release Guide

---

## Prerequisites

- **JDK 21** (`compileOptions` / `kotlinOptions` target Java 21 with `allWarningsAsErrors = true`)
- **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
- **Gradle** on `PATH` (or Android Studio)
- **Android CLI (`android`) / Platform Tools (`adb`)** for device deployment

---

## External Workspace Scripts (`../scripts/`)

Developer build, test, lint, APK staging, fast delta deployment, versioning, and cleanup scripts live in the sibling `../scripts/` folder alongside `Project/` (Desktop) and `Project-Andorid/` (Android).

Launch the interactive REPL (`..\scripts\master_script.bat`) or run one-shot commands via `../scripts/master_script.ps1`:

| Command | Script | Purpose |
| :--- | :--- | :--- |
| `a test` | `../scripts/android/verify.ps1 -Mode test` | Runs `:app:testDebugUnitTest` (unit tests + `ArchitectureRulesTest`). |
| `a lint` | `../scripts/android/verify.ps1 -Mode lint` | Runs `:app:lintDebug`. |
| `a build [debug\|release\|both]` | `../scripts/android/verify.ps1 -Mode build` | Assembles Debug and/or R8-minified Release APK(s). |
| `a verify` | `../scripts/android/verify.ps1 -Mode verify` | Full verification gate: version check + `testDebugUnitTest` + `lintDebug` + `assembleDebug` + `assembleRelease`. |
| `a stage [release\|debug]` (alias `a installer`) | `../scripts/android/stage-apk.ps1` | Builds & stages `Meloberry-Android-v<ver>-c<code>-<variant>.apk` + `.sha256` into `dist/`, and silently installs onto a connected device via fast delta deploy (pass `-NoInstall` to skip). |
| `a devices` | `../scripts/android/adb.ps1 -Action devices` | Lists connected Android devices/emulators. |
| `a install [debug\|release]` | `../scripts/android/adb.ps1 -Action install` | Fast delta-installs APK (`android install --use-delta-install` / `adb install -r --fastdeploy`). |
| `a run [debug\|release]` | `../scripts/android/adb.ps1 -Action run` | Fast delta-installs and launches `com.meloberry.android/.MainActivity`. |
| `a logcat [-Clear]` | `../scripts/android/adb.ps1 -Action logcat` | Streams PID-filtered logcat for `com.meloberry.android`. |
| `version set android <X.Y.Z>` | `../scripts/common/version.ps1` | Bumps `versionName` and auto-increments `versionCode` in `app/build.gradle.kts`. |
| `closing android [-WhatIf] [-DeepGradle]` | `../scripts/common/closing.ps1` | Cleans `build/`, `app/build/`, `.kotlin/` (and optionally `.gradle/`) while preserving `dist/`. |

### Direct Gradle Commands

Run directly from `Project-Andorid/`:

```powershell
# 1. Unit tests + ArchitectureRulesTest (0 warnings, 0 failures)
gradle :app:testDebugUnitTest

# 2. Android Lint
gradle :app:lintDebug

# 3. Debug APK -> app/build/outputs/apk/debug/app-debug.apk
gradle :app:assembleDebug

# 4. R8-minified Release APK (verifies app/proguard-rules.pro)
gradle :app:assembleRelease
```

---

## Release Build & R8 Minification

`app/build.gradle.kts` enables `isMinifyEnabled = true` and `isShrinkResources = true` for `release` builds, with keep rules in `app/proguard-rules.pro` covering `kotlinx.serialization`, Room, OkHttp, Coil 3 SVG, and CameraX/ZXing. Always run `a verify` (which includes `:app:assembleRelease`) before releasing.

---

## Versioning & Release Checklist

Meloberry Android tracks releases in `app/build.gradle.kts` (`versionName` SemVer `MAJOR.MINOR.PATCH` and monotonically increasing `versionCode`):

1. Bump version: `..\scripts\master_script.ps1 version set android <X.Y.Z>` (auto-increments `versionCode`, or pass `-VersionCode <N>`).
2. Confirm sync: `..\scripts\master_script.ps1 version`.
3. Run full verification gate: `..\scripts\master_script.ps1 a verify` (0 warnings, 0 failures).
4. Stage & test APK: `..\scripts\master_script.ps1 a stage release` (outputs versioned APK + `.sha256` to `dist/`).
5. Merge to `main`: GitHub Actions `CI` (`.github/workflows/ci.yml`) runs allowed-files hygiene + full Gradle verification, and upon success `Auto-Tag` (`.github/workflows/auto-tag.yml`) automatically creates and pushes the annotated `vX.Y.Z` tag whenever `versionName` increases above the highest existing `v*.*.*` tag.
