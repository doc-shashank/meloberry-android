# AGENTS.md — Meloberry Android Companion Guide

## Mandatory Agent Directives

1. **Unreleased Repository — Breaking Changes Allowed, Zero Backward Compatibility:** This repository is currently unreleased with no production user base. Breaking changes can happen and should be allowed to happen freely. There must be **no provision for maintaining backward compatibility** at all—do not add legacy Room schema migration chains, deprecated package aliases, fallback parsers, old-DTO shims, or retirement glue. Delete obsolete code outright and update callers/tests cleanly. (Note: **Desktop external wire contracts** listed under Invariant 4 must remain synchronized with Meloberry Desktop.)
2. **Keep `AGENTS.md` Synchronized:** Update this file whenever Gradle modules, top-level packages, architecture boundaries, or verification commands change.
3. **Strict Android Clean Architecture & Layer Isolation** (enforced by `modules/app/src/test/java/com/meloberry/android/architecture/ArchitectureRulesTest.kt`):
   - **`domain/`** (`com.meloberry.android.domain.{model,logic,repository,usecase}`): **Pure Kotlin only.** Zero `android.*`, `androidx.*`, `ui.*`, `data.db.*`, `data.source.*`, `data.repository.*`, or `data.mapper.*` imports. Holds immutable domain models (`ThemeMode`, `StudyPackage`, `StudySession`, `StudyProgress`, `PairedDesktop`, `AnalyticsDashboard`, `PlayableSlide`, `LoadedStudySession`, `SessionAnalysisReportDto`), pure evaluators and calculators (`SlideFlattener`, `StudyTimerTracker`, `TelemetryReportBuilder`, `Tier1Evaluators`, `Tier2Evaluators`, `CatalogSyncDiffCalculator`, `ExamTargetOfflineMerger`, `PairingUriParser`), domain repository interfaces (`ThemeRepository`, `PackageRepository`, `StudySessionRepository`, `LanSyncRepository`), and selective orchestration use cases (`ObserveLibraryCardsUseCase`, `ObserveReviewDashboardUseCase`, `CompleteStudySessionUseCase`, `PairAndSyncDesktopUseCase`).
   - **`data/model/`** (`MbypkgContentModels.kt`, `SpecPayloads.kt`): Pure-Kotlin read-only `.mbypkg` content & 18 interactive spec payload models. Zero `android.*`, `androidx.*`, or Room imports. Property declaration order in `PackageManifest` is frozen for canonical `manifest.json` SHA-256 verification.
   - **`data/db/`** (`Entities.kt`, `Daos.kt`, `MeloberryDatabase.kt`): Room offline-first SSOT (`meloberry_android.db`). Room `@Entity` and `@Dao` types must **never** leak outside `data/` (and `di/DatabaseModule.kt`).
   - **`data/source/{local,pkg,remote}/`**: Single-responsibility data sources encapsulating Android `Context`, `ContentResolver`, DataStore (`ThemePreferencesDataSource`), files/cache (`PackageFileDataSource`), Android Keystore (`TokenCipher`), hardened ZIP import (`MbypkgImporter`), OkHttp pinned-TLS calls (`LanSyncRemoteDataSource`, `PinnedTlsOkHttpFactory`, `LanSyncDtos`), and `NsdManager` (`MdnsDesktopDiscovery`). All blocking I/O must use injected `@IoDispatcher`.
   - **`data/mapper/`**: Pure boundary mappers (`LibraryMappers.kt`, `SyncMappers.kt`) translating Room entities and remote DTOs to immutable `domain/model/` types.
   - **`data/repository/`**: Implements `domain/repository/` interfaces (`DefaultThemeRepository`, `DefaultPackageRepository`, `DefaultStudySessionRepository`, `DefaultLanSyncRepository`). Zero `android.content.Context`, zero `okhttp3.*`, zero hardcoded `Dispatchers.*`, zero ad-hoc `CoroutineScope`. Durable writes/syncs run on injected `@ApplicationScope` (`externalScope`) with `Mutex` serialization where concurrent writes could collide.
   - **`ui/`**: Jetpack Compose + Material 3 + Hilt ViewModels following strict Unidirectional Data Flow (UDF).
     - `MainActivity` is a thin single-Activity host delegating theme and incoming `.mbypkg` `ACTION_VIEW` URI strings to `MainViewModel`.
     - `MeloberryApp` hosts a type-safe Jetpack Navigation `NavHost` (`MeloberryDestination.kt`) inside `NavigationSuiteScaffold` (hidden via `NavigationSuiteType.None` on `StudyPlayerDestination`), preserving back-stack state across tabs.
     - Every screen is split into a stateful `<Feature>Route` (Hilt ViewModel + lifecycle/side-effect wiring) and a stateless `<Feature>Screen(uiState, callbacks...)`.
     - ViewModels never reference `Context`, `View`, `Intent`, `Uri`, `FileProvider`, `NavController`, Room DAOs/entities, or OkHttp. They never expose `MutableStateFlow`, `Channel`, or `MutableSharedFlow` for one-shot events—model transient alerts as ID-backed `List<UserMessage>` and navigation/share intents as consumable `UiState` properties. Use `SharingStarted.WhileSubscribed(5_000)` and `SavedStateHandle` for process-death survival.
     - Compose UI always collects flows via `collectAsStateWithLifecycle()`, adapts to screen sizes via `currentWindowAdaptiveInfo()`, and performs **zero** main-thread disk existence checks (`File.exists()` / `canonicalFile`).
   - **`di/`** (`CoroutinesModule.kt`, `DatabaseModule.kt`, `RepositoryModule.kt`): Hilt composition root. The **only** package permitted to reference `Dispatchers.IO` / `Dispatchers.Default` directly.
4. **Permanent Architecture & Contract Invariants**:
   - **Zero-exception architecture rules**: `ArchitectureRulesTest` enforces all 11 static boundary, concurrency, state, and main-safety checks on every JVM test run. Never weaken or bypass any rule.
   - **Desktop wire-contract compatibility**:
     - `.mbypkg` v0 (`packageVersion: "0.0"`) canonical `manifest.json` SHA-256 verification and content schema matching `Meloberry.Infrastructure.Packaging.MbypkgDtos.cs`.
     - LAN Sync `/api/lan/*` TLS-pinned HTTP contract (`/api/lan/pair`, `/api/lan/telemetry`, `/api/lan/review/dashboard`, `/api/lan/catalog`, `/api/lan/sessions/{id}/package`, `/api/lan/review/deck`, `/api/lan/review/exams/{ws}`), mDNS `_meloberry._tcp.`, and `meloberry://pair?...` QR/link format.
     - `SessionAnalysisReport` schema v1.0 (`schemaVersion: "1.0"`).
   - **Local storage SSOT**: Room `meloberry_android.db` (packages, sessions, progress, pending telemetry outbox, paired desktop, cached dashboard, offline exam target mutations), DataStore `meloberry_preferences` (theme mode), internal storage `filesDir/packages/`, and shareable reports in `cacheDir/reports/` via `FileProvider`.
   - **Zero warnings & R8 release readiness**: `modules/app/build.gradle.kts` enforces `kotlin { compilerOptions { allWarningsAsErrors.set(true) } }` and Release R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) with `modules/app/proguard-rules.pro`. Never disable warnings globally or weaken existing unit/architecture tests.
   - **Security invariants**: Preserve ZIP-slip path confinement, 1,000-entry / 50 MB per-entry / 250 MB total archive limits, UTF-8 BOM stripping, constant-time SHA-256 verification against `manifest.integrity` (rejecting unsigned stray files), Android Keystore AES-256-GCM bearer token encryption (`TokenCipher`), leaf certificate SHA-256 TLS pinning (`PinnedTlsCertificateVerifier`), `android:allowBackup="false"`, and `usesCleartextTraffic="false"`.
   - **Scoped changes & verification**: Run `.\gradlew.bat :app:testDirectDebugUnitTest :app:testPlayDebugUnitTest`, `.\gradlew.bat :app:lintDirectDebug :app:lintPlayDebug`, `.\gradlew.bat :app:assembleDirectDebug :app:assembleDirectRelease`, and `.\gradlew.bat :app:bundlePlayRelease` (or `../scripts/master_script.ps1 a verify`) with 0 warnings and 0 failures before finishing.

---

## Repository Topology

```text
Project-Andorid/
├── .github/
│   └── workflows/                           # GitHub Actions CI (hygiene + JDK 21/Gradle 9.9.4 verify) & CI-gated vX.Y.Z auto-tagger
├── AGENTS.md                                # Android architecture, permanent invariants & agent directives (this file)
├── README.md                                # Companion overview, features & build quick start
├── docs/                                    # Architecture, UI/Specs, Sync/Packages & Build/Release documentation hub
├── settings.gradle.kts                      # Single-module Gradle settings (:app -> modules/app)
├── build.gradle.kts                         # Root plugins + centralized build/<module> output layout
├── gradle.properties                        # JVM & AndroidX build flags
├── gradle/
│   └── libs.versions.toml                   # Version catalog (Compose BOM, Adaptive, Navigation, Room, Hilt, OkHttp, Coil 3, CameraX, ZXing)
├── build/                                   # (gitignored) Centralized ephemeral Gradle build intermediates & reports
├── artifacts/                               # (gitignored) Persistent deliverables: packages/ (.apk/.aab/.sha256) & native/jniLibs/
└── modules/
    └── app/
        ├── build.gradle.kts                 # :app config (compileSdk 35, minSdk 26, Java 21, -Pmeloberry.abis, R8 Release, auto-mirror to artifacts/packages)
        ├── proguard-rules.pro               # R8 rules for kotlinx.serialization, Room, OkHttp, Coil 3 SVG, CameraX/ZXing
        ├── schemas/                         # Room exported schema JSONs
        └── src/
            ├── debug/res/values/strings.xml # Distinct "Meloberry Debug" label for side-by-side debug installs
            ├── main/
        │   ├── AndroidManifest.xml          # Single-activity host, .mbypkg VIEW intent filter, FileProvider, allowBackup=false
        │   ├── res/                         # Resources, XML network security config, FileProvider paths
        │   └── java/com/meloberry/android/
        │       ├── MainActivity.kt          # Thin single-Activity host delegating to MainViewModel
        │       ├── MeloberryApplication.kt  # @HiltAndroidApp + Coil 3 SVG ImageLoader factory
        │       ├── di/                      # CoroutinesModule, DatabaseModule, RepositoryModule
        │       ├── domain/
        │       │   ├── model/               # Pure immutable domain models (ThemeMode, ReaderScale, Library, Sync, StudyContent)
        │       │   ├── logic/               # Pure evaluators, SlideFlattener, StudyTimerTracker, TelemetryReportBuilder, LAN diff/merger/parser
        │       │   ├── repository/          # Domain repository interfaces (Theme, Package, StudySession, LanSync)
        │       │   └── usecase/             # Selective pure orchestration use cases
        │       ├── data/
        │       │   ├── db/                  # Room Entities, DAOs, MeloberryDatabase
        │       │   ├── model/               # Pure-Kotlin .mbypkg & 18 spec payload models
        │       │   ├── mapper/              # Boundary mappers (Room/DTO <-> domain models)
        │       │   ├── source/
        │       │   │   ├── local/           # ThemePreferencesDataSource, PackageFileDataSource, LanSyncLocalDataSource, TokenCipher
        │       │   │   ├── pkg/             # Hardened MbypkgImporter
        │       │   │   └── remote/          # LanSyncDtos, PinnedTlsOkHttpFactory, LanSyncRemoteDataSource, MdnsDesktopDiscovery
        │       │   └── repository/          # Default*Repository implementations (zero Context, injected dispatchers + @ApplicationScope)
        │       └── ui/
        │           ├── MainViewModel.kt     # App-level theme, reader scale, nav badges + incoming .mbypkg URI state
        │           ├── MeloberryApp.kt      # Type-safe NavHost + Meloberry-styled NavigationSuiteScaffold + Appearance sheet
        │           ├── common/              # ID-backed UserMessage
        │           ├── components/          # Shared Meloberry UI kit (MbyTopBar, MbyControls, MbyStudyCard, MbyAppearanceSheet)
        │           ├── navigation/          # @Serializable type-safe destinations
        │           ├── library/             # LibraryUiState, LibraryViewModel (SavedStateHandle), HomeGreeting, LibraryRoute + LibraryScreen
        │           ├── player/              # StudyPlayerUiState, StudyPlayerViewModel, StudyPlayerRoute/Screen, PlayerBottomDock, SlideGridSheet, CompletionSummaryView
        │           ├── review/              # ReviewUiState, ReviewViewModel, ReviewRoute + ReviewDashboardScreen
        │           ├── sync/                # SyncUiState, SyncViewModel, SyncRoute + SyncScreen + QrScannerDialog
        │           ├── richtext/            # Native Markdown + KaTeX-subset TeX renderer (ReaderScale-aware)
        │           ├── specs/               # Tier 1 & Tier 2 native Compose renderers for all 18 content specs
        │           └── theme/               # 4 desktop-parity themes (Berry, Light, Dark, Paper) + FollowSystem, Typography, Shapes & Motion
        └── test/java/com/meloberry/android/
            ├── architecture/                # ArchitectureRulesTest (11 automated layer/concurrency/UDF/main-safety rules)
            ├── fakes/                       # MainDispatcherRule, FakeRepositories, FakeDataSources
            ├── domain/usecase/              # UseCase unit tests
            ├── data/                        # MbypkgImporter, SpecPayload, LanSyncAndReview, Default*Repository tests
            └── ui/                          # ViewModel, RichText, Tier 1/2 Evaluator, StudyPlayerCore & Theme tests
```

---

## Layer & Package Dependency Matrix

| Package Layer | Permitted Dependencies | Prohibited Dependencies |
| :--- | :--- | :--- |
| `domain/` | Kotlin stdlib, `kotlinx.coroutines`, `kotlinx.serialization`, `javax.inject`, `data/model/`, `di/` qualifiers | `android.*`, `androidx.*`, `ui.*`, `data/db/`, `data/source/`, `data/repository/`, `data/mapper/`, `okhttp3.*` |
| `data/model/` | Kotlin stdlib, `kotlinx.serialization` | `android.*`, `androidx.*`, Room, `ui.*` |
| `data/db/` | Room (`androidx.room.*`), `kotlinx.coroutines` | `ui.*`, `data/source/remote/` |
| `data/source/` | `domain/model/`, `data/model/`, `data/db/`, `data/mapper/`, Android SDK, DataStore, OkHttp, `di/` qualifiers | `ui.*`, `GlobalScope`, hardcoded `Dispatchers.*` |
| `data/repository/` | `domain/`, `data/db/`, `data/model/`, `data/mapper/`, `data/source/`, `di/` qualifiers | `android.content.*`, `android.os.*`, `android.net.*`, `okhttp3.*`, `ui.*`, `GlobalScope`, hardcoded `Dispatchers.*` |
| `ui/` | `domain/model/`, `domain/logic/`, `domain/repository/`, `domain/usecase/`, `data/model/`, Compose, Navigation, Hilt, Coil, CameraX/ZXing | `data/db/`, `data/source/`, `data/repository/`, `data/mapper/`, `okhttp3.*`, `GlobalScope`, hardcoded `Dispatchers.*`, bare `collectAsState()`, main-thread `File.exists()` |
| `di/` | Hilt/Dagger, `domain/repository/`, `data/` implementations & sources, `Dispatchers.*` | `ui.*` |

---

## Verification Commands

Run from `Project-Andorid/`:

```powershell
# 1. Run all JVM unit tests and ArchitectureRulesTest across both flavors (0 failures, 0 warnings)
.\gradlew.bat :app:testDirectDebugUnitTest :app:testPlayDebugUnitTest

# 2. Run Android Lint across both flavors
.\gradlew.bat :app:lintDirectDebug :app:lintPlayDebug

# 3. Build Direct Debug & R8-minified Release APKs
.\gradlew.bat :app:assembleDirectDebug :app:assembleDirectRelease

# 4. Build R8-minified Play Release App Bundle (.aab)
.\gradlew.bat :app:bundlePlayRelease
```

Or drive the full verification, APK staging, ADB install/run, version bump, and cleanup workflows from the sibling `../scripts/` workspace REPL:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ../scripts/master_script.ps1 a verify
```

---

## Versioning Policy (Single SemVer Track: `MAJOR.MINOR.PATCH`)

Meloberry Android tracks releases in `modules/app/build.gradle.kts` (`versionName` and monotonically increasing `versionCode`):

| Source of Truth | **MAJOR (`X.0.0`)** — Breaking | **MINOR (`0.Y.0`)** — Feature | **PATCH (`0.0.Z`)** — Fix / Polish |
| :--- | :--- | :--- | :--- |
| `modules/app/build.gradle.kts` | Breaking `.mbypkg` or LAN Sync wire-protocol bump, major UX redesign, or minSdk raise | New interactive content spec, offline analytics/sync capability, adaptive layout, or theme | Bug fix in importer, evaluator, TeX/Markdown renderer, LAN sync client, or Compose UI polish |

**Release Strategy:**
- Tag Android companion releases as `vX.Y.Z` (created automatically by `.github/workflows/auto-tag.yml` after `CI` passes on `main` whenever `versionName` increases). Every release must pass `testDebugUnitTest`, `lintDebug`, and R8-enabled `assembleRelease`.
