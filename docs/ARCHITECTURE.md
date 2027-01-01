# Meloberry Android Architecture

Meloberry Android is an offline-first native Kotlin + Jetpack Compose companion app built around strict **Clean Architecture** and **Unidirectional Data Flow (UDF)**. Every layer boundary, concurrency rule, and main-safety invariant is enforced automatically on every JVM test run by `ArchitectureRulesTest`.

---

## 1. Layer Topology & Dependency Matrix

```text
modules/app/src/main/java/com/meloberry/android/
├── MainActivity.kt               # Thin single-Activity host delegating theme & .mbypkg ACTION_VIEW URIs
├── MeloberryApplication.kt       # @HiltAndroidApp + Coil 3 SVG ImageLoader factory
├── di/                           # Hilt composition root (CoroutinesModule, DatabaseModule, RepositoryModule)
├── domain/
│   ├── model/                    # Pure immutable domain models (ThemeMode, StudyPackage, StudySession, AnalyticsDashboard, ...)
│   ├── logic/                    # Pure evaluators, SlideFlattener, StudyTimerTracker, TelemetryReportBuilder, LAN diff/merger/parser
│   ├── repository/               # Domain repository interfaces (Theme, Package, StudySession, LanSync)
│   └── usecase/                  # Selective pure orchestration use cases
├── data/
│   ├── db/                       # Room offline-first SSOT (Entities, DAOs, MeloberryDatabase)
│   ├── model/                    # Pure-Kotlin .mbypkg & 18 spec payload models (PackageManifest order frozen)
│   ├── mapper/                   # Pure boundary mappers (Room/DTO <-> domain models)
│   ├── source/
│   │   ├── local/                # ThemePreferencesDataSource, PackageFileDataSource, LanSyncLocalDataSource, TokenCipher
│   │   ├── pkg/                  # Hardened MbypkgImporter
│   │   └── remote/               # LanSyncDtos, PinnedTlsOkHttpFactory, LanSyncRemoteDataSource, MdnsDesktopDiscovery
│   └── repository/               # Default*Repository implementations (zero Context, zero OkHttp)
└── ui/
    ├── MainViewModel.kt          # App-level theme, reader scale, nav badges + incoming .mbypkg URI state
    ├── MeloberryApp.kt           # Type-safe NavHost + Meloberry-styled NavigationSuiteScaffold
    ├── common/                   # ID-backed UserMessage
    ├── components/               # Shared Meloberry UI kit (MbyTopBar, MbyControls, MbyStudyCard, MbyAppearanceSheet)
    ├── navigation/               # @Serializable type-safe destinations
    ├── library/                  # LibraryRoute + LibraryScreen + HomeGreeting + LibraryViewModel
    ├── player/                   # StudyPlayerRoute/Screen + PlayerBottomDock + SlideGridSheet + CompletionSummaryView + ViewModel
    ├── review/                   # ReviewRoute + ReviewDashboardScreen + ReviewViewModel
    ├── sync/                     # SyncRoute + SyncScreen + SyncViewModel + QrScannerDialog
    ├── richtext/                 # Native Markdown + KaTeX-subset TeX renderer (ReaderScale-aware)
    ├── specs/                    # Native Compose renderers for all 18 content specs (tier1/, tier2/)
    └── theme/                    # Berry, Light, Dark, Paper + FollowSystem, Typography, Shapes & Motion
```

| Layer | Permitted Dependencies | Prohibited Dependencies |
| :--- | :--- | :--- |
| `domain/` | Kotlin stdlib, `kotlinx.coroutines`, `kotlinx.serialization`, `javax.inject`, `data/model/`, `di/` qualifiers | `android.*`, `androidx.*`, `ui.*`, `data/db/`, `data/source/`, `data/repository/`, `data/mapper/`, `okhttp3.*` |
| `data/model/` | Kotlin stdlib, `kotlinx.serialization` | `android.*`, `androidx.*`, Room, `ui.*` |
| `data/db/` | Room (`androidx.room.*`), `kotlinx.coroutines` | `ui.*`, `data/source/remote/` |
| `data/source/` | `domain/model/`, `data/model/`, `data/db/`, `data/mapper/`, Android SDK, DataStore, OkHttp, `di/` qualifiers | `ui.*`, `GlobalScope`, hardcoded `Dispatchers.*` |
| `data/repository/` | `domain/`, `data/db/`, `data/model/`, `data/mapper/`, `data/source/`, `di/` qualifiers | `android.content.*`, `android.os.*`, `android.net.*`, `okhttp3.*`, `ui.*`, `GlobalScope`, hardcoded `Dispatchers.*` |
| `ui/` | `domain/`, `data/model/`, Compose, Navigation, Hilt, Coil, CameraX/ZXing | `data/db/`, `data/source/`, `data/repository/`, `data/mapper/`, `okhttp3.*`, `GlobalScope`, hardcoded `Dispatchers.*`, bare `collectAsState()`, main-thread `File.exists()` |
| `di/` | Hilt/Dagger, `domain/repository/`, `data/` implementations & sources, `Dispatchers.*` | `ui.*` |

---

## 2. Offline-First Storage SSOT

- **Room Database (`meloberry_android.db`):** Single source of truth for imported study packages, sessions, study progress/bookmarks, pending telemetry outbox, paired desktop metadata, cached review dashboard, and offline exam target mutations. Room `@Entity` and `@Dao` types never leak outside `data/` (and `di/DatabaseModule.kt`).
- **Preferences DataStore (`meloberry_preferences`):** Persists user `ThemeMode` (`Berry`, `Light`, `Dark`, `Paper`, `FollowSystem`) and `ReaderScale` (`90%`, `100%`, `115%`, `130%`) selections.
- **Internal File Storage (`filesDir/packages/`):** Stores verified, extracted `.mbypkg` content and media assets confined within per-package directories.
- **Shareable Reports (`cacheDir/reports/`):** Temporary `SessionAnalysisReport` JSON exports exposed via Android `FileProvider` for manual sharing when not syncing over LAN.

---

## 3. Concurrency, State & UDF Rules

- **Injected Dispatchers & Application Scope:** Only `di/CoroutinesModule.kt` may reference `Dispatchers.IO` or `Dispatchers.Default` directly. All blocking disk/network work runs on `@IoDispatcher`; durable writes and LAN sync operations run on `@ApplicationScope` (`externalScope`) with `Mutex` serialization where concurrent writes could collide.
- **Route / Screen Split:** Every feature is split into a stateful `<Feature>Route` (Hilt ViewModel + lifecycle wiring) and a stateless `<Feature>Screen(uiState, callbacks...)`.
- **ViewModel Purity:** ViewModels never reference `Context`, `View`, `Intent`, `Uri`, `FileProvider`, `NavController`, Room types, or OkHttp. Flows are exposed with `SharingStarted.WhileSubscribed(5_000)`, process-death state uses `SavedStateHandle`, and transient alerts/events are modeled as ID-backed `List<UserMessage>` or consumable `UiState` properties rather than `Channel`/`MutableSharedFlow`.
- **Main-Safety:** Compose UI always collects flows via `collectAsStateWithLifecycle()` and performs zero main-thread filesystem existence checks.

---

## 4. Security Architecture

- **Archive Hardening:** `MbypkgImporter` enforces ZIP-slip path confinement, 1,000-entry / 50 MB per-entry / 250 MB total archive limits, UTF-8 BOM stripping, and constant-time SHA-256 verification against `manifest.integrity` (rejecting any unsigned stray files).
- **Credential Protection:** LAN Sync bearer tokens are encrypted at rest with Android Keystore AES-256-GCM (`TokenCipher`).
- **Transport Security:** `PinnedTlsOkHttpFactory` enforces leaf-certificate SHA-256 TLS pinning against the paired Desktop certificate. `AndroidManifest.xml` enforces `android:allowBackup="false"` and `usesCleartextTraffic="false"`.

---

## 5. Automated Verification Suites

`modules/app/src/test/java/com/meloberry/android/` contains:
- `architecture/ArchitectureRulesTest.kt` — 11 static rules enforcing layer isolation, dispatcher injection, UDF state discipline, and main-safety.
- `domain/usecase/` — Pure use-case orchestration tests.
- `data/` — `MbypkgImporter`, `SpecPayload`, `LanSyncAndReview`, and `Default*Repository` tests.
- `ui/` — ViewModel, RichText (Markdown + TeX), Tier 1/Tier 2 evaluator, `StudyPlayerCore`, and Theme tests.
- `fakes/` — `MainDispatcherRule`, `FakeRepositories`, and `FakeDataSources`.
