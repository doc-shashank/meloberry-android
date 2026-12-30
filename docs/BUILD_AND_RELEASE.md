# Build, Deploy & Release Guide

---

## Prerequisites

- **JDK 21+** (`compileOptions` / `kotlin.compilerOptions` target Java 21 with `allWarningsAsErrors = true`)
- **Android SDK 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
- **Gradle Wrapper** (`.\gradlew.bat` / `./gradlew`, pinned to Gradle 9.9.4) or Android Studio
- **Android CLI (`android`) / Platform Tools (`adb`)** for device deployment

---

## External Workspace Scripts (`../scripts/`)

Developer build, test, lint, APK staging, fast delta deployment, versioning, and cleanup scripts live in the sibling `../scripts/` folder alongside `Project/` (Desktop) and `Project-Andorid/` (Android).

Launch the interactive REPL (`..\scripts\master_script.bat`) or run one-shot commands via `../scripts/master_script.ps1`:

| Command | Script | Purpose |
| :--- | :--- | :--- |
| `a test [direct\|play\|all]` | `../scripts/android/verify.ps1 -Mode test` | Runs `:app:test<Flavor>DebugUnitTest` (unit tests + `ArchitectureRulesTest`). |
| `a lint [direct\|play\|all]` | `../scripts/android/verify.ps1 -Mode lint` | Runs `:app:lint<Flavor>Debug`. |
| `a build [direct\|play\|all] [debug\|release\|both]` | `../scripts/android/verify.ps1 -Mode build` | Assembles APK(s) and/or Play Release `.aab` (honoring `-Pmeloberry.abis` from local artifact settings). |
| `a verify [direct\|play\|all]` | `../scripts/android/verify.ps1 -Mode verify` | Full verification gate: version check + unit tests + lint + builds (defaults from local artifact settings). |
| `a stage [direct\|play] [debug\|release]` (alias `a installer`) | `../scripts/android/stage-apk.ps1` | Builds & stages `Meloberry-Android-v<ver>-c<code>-<flavor>-<variant>.{apk,aab}` + `.sha256` into `artifacts/packages/`, verifies APK signature, and silently installs onto a connected device (`-NoInstall` to skip). |
| `a artifacts [show\|preset\|set\|prune\|reset]` (alias `a art`) | `../scripts/android/artifacts.ps1` | Manages local ABI/flavor/variant defaults (`single-debug`, `slim`, `full`), inspects disk sizes/APKs, and prunes stale outputs. |
| `a devices` | `../scripts/android/deploy.ps1 -Action devices` | Lists connected Android devices/emulators. |
| `a deploy [direct\|play] [debug\|release]` (alias `a install`) | `../scripts/android/deploy.ps1 -Action install` | Fast delta-installs APK (falls back to `artifacts/packages/` if `build/` was cleaned). |
| `a run [direct\|play] [debug\|release]` | `../scripts/android/deploy.ps1 -Action run` | Fast delta-installs and launches `com.meloberry.android[.debug]/.MainActivity`. |
| `a logcat [debug\|release] [-Clear]` | `../scripts/android/deploy.ps1 -Action logcat` | Streams PID-filtered logcat for `com.meloberry.android[.debug]`. |
| `version set android <X.Y.Z>` | `../scripts/common/version.ps1` | Bumps `versionName` and auto-increments `versionCode` in `modules/app/build.gradle.kts`. |
| `closing android [-WhatIf] [-DeepGradle] [-GitGc]` | `../scripts/common/closing.ps1` | Cleans `build/` and `.kotlin/` (and optionally `.gradle/`) while preserving `artifacts/packages/` & `artifacts/native/`. |

### Direct Gradle Commands

Run directly from `Project-Andorid/`:

```powershell
# 1. Unit tests + ArchitectureRulesTest (0 warnings, 0 failures)
.\gradlew.bat :app:testDirectDebugUnitTest :app:testPlayDebugUnitTest

# 2. Android Lint
.\gradlew.bat :app:lintDirectDebug :app:lintPlayDebug

# 3. Single signed Debug APK (direct, arm64-v8a) -> build/app/outputs/apk/direct/debug/ & artifacts/packages/
.\gradlew.bat :app:assembleDirectDebug "-Pmeloberry.abis=arm64-v8a"

# 4. R8-minified Release APK & Play App Bundle (verifies modules/app/proguard-rules.pro)
.\gradlew.bat :app:assembleDirectRelease :app:bundlePlayRelease
```

---

## Release Build, Signing & R8 Minification

`modules/app/build.gradle.kts` enables `isMinifyEnabled = true` and `isShrinkResources = true` for `release` builds, with keep rules in `modules/app/proguard-rules.pro` covering `kotlinx.serialization`, Room, OkHttp, Coil 3 SVG, and CameraX/ZXing. Optional release signing is loaded from gitignored `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or `MELOBERRY_KEYSTORE_*` environment variables; without credentials, release tasks produce unsigned packages cleanly. Always run `a verify all both` before releasing.

---

## Versioning & Release Checklist

Meloberry Android tracks releases in `modules/app/build.gradle.kts` (`versionName` SemVer `MAJOR.MINOR.PATCH` and monotonically increasing `versionCode`, currently `0.1.1` / `versionCode 2`):

1. Bump version: `..\scripts\master_script.ps1 version set android <X.Y.Z>` (auto-increments `versionCode`, or pass `-VersionCode <N>`).
2. Confirm sync: `..\scripts\master_script.ps1 version`.
3. Run full verification gate: `..\scripts\master_script.ps1 a verify all both` (0 warnings, 0 failures).
4. Stage & test APK/AAB: `..\scripts\master_script.ps1 a stage direct release` / `a stage play release` (outputs versioned package + `.sha256` to `artifacts/packages/`).
5. Merge to `main`: GitHub Actions `CI` (`.github/workflows/ci.yml`) runs allowed-files hygiene + full Gradle verification, and upon success `Auto-Tag` (`.github/workflows/auto-tag.yml`) automatically creates and pushes the annotated `vX.Y.Z` tag whenever `versionName` increases above the highest existing `v*.*.*` tag.
