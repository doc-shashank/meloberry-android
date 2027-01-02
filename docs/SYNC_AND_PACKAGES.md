# Packages (`.mbypkg`), Telemetry & LAN Sync Contract

Meloberry Android maintains strict wire-contract compatibility with **[Meloberry Desktop](https://github.com/doc-shashank/meloberry)** across `.mbypkg` archives, `SessionAnalysisReport` telemetry, TLS-pinned LAN Sync, and the ephemeral QR Phone Capture Bridge.

---

## 1. `.mbypkg` v0 Package Contract

- **Schema:** `packageVersion: "0.0"` matching Desktop's `Meloberry.Infrastructure.Packaging.MbypkgDtos.cs`.
- **Canonical Manifest Verification:** Property declaration order in `data/model/MbypkgContentModels.kt` (`PackageManifest`) is frozen so canonical `manifest.json` SHA-256 verification matches Desktop byte-for-byte.
- **Hardened Import (`data/source/pkg/MbypkgImporter.kt`):**
  - Enforces ZIP-slip path confinement inside `filesDir/packages/<packageId>/`.
  - Rejects archives exceeding **1,000 entries**, **50 MB per entry**, or **250 MB total uncompressed size**.
  - Strips UTF-8 BOMs from JSON entries.
  - Verifies every file with constant-time SHA-256 against `manifest.integrity` and rejects any unsigned stray files.
- **Entry Points:** Users can open `.mbypkg` files directly from any Android file manager (`ACTION_VIEW` intent filter in `AndroidManifest.xml`), pick them via the Library screen, or pull them over LAN Sync.

---

## 2. Telemetry (`SessionAnalysisReport` v1.0)

- Built by `domain/logic/TelemetryReportBuilder.kt` with `schemaVersion: "1.0"`.
- Completed study/review/cram sessions enqueue reports into the Room pending telemetry outbox (`CompleteStudySessionUseCase`).
- Reports upload automatically on the next LAN Sync (`/api/lan/telemetry`) or can be exported via `cacheDir/reports/` + `FileProvider` for manual import into Desktop (`mby review ingest`).

---

## 3. Private LAN Sync (`/api/lan/*`)

All sync traffic stays on the user's local Wi-Fi network with zero cloud servers.

### Pairing & Discovery
- **QR / Deep Link Format:** `meloberry://pair?...` parsed by `domain/logic/PairingUriParser.kt` (scanned via CameraX + ZXing in `QrScannerDialog.kt`), carrying desktop endpoint, one-time pairing code, and leaf TLS certificate SHA-256 fingerprint.
- **mDNS Discovery:** `MdnsDesktopDiscovery.kt` discovers paired Desktop instances advertising `_meloberry._tcp.` via Android `NsdManager`.
- **TLS Pinning & Token Storage:** `PinnedTlsOkHttpFactory.kt` enforces leaf-certificate SHA-256 pinning (`PinnedTlsCertificateVerifier`). Bearer tokens returned from pairing are encrypted at rest via Android Keystore AES-256-GCM (`TokenCipher.kt`).

### Desktop Wire Endpoints

| Endpoint | Purpose |
| :--- | :--- |
| `POST /api/lan/pair` | Exchange pairing ticket for bearer token and register companion device. |
| `POST /api/lan/telemetry` | Flush queued `SessionAnalysisReport` v1.0 attempt telemetry to Desktop SRS DB. |
| `GET /api/lan/review/dashboard` | Fetch hydrated review dashboard metrics (cached offline in Room). |
| `GET /api/lan/catalog` | Fetch Desktop session catalog for diffing (`CatalogSyncDiffCalculator`). |
| `GET /api/lan/sessions/{id}/package` | Download a `.mbypkg` bundle for a session. |
| `GET /api/lan/review/deck` | Pull a generated daily review or cram `.mbypkg` deck. |
| `PUT /api/lan/review/exams/{ws}` | Sync offline-merged exam target dates (`ExamTargetOfflineMerger`). |

---

## 4. Ephemeral QR Phone Capture Bridge

When attempting a Free Recall question on Desktop (in Studio or a standalone WebApp), the user can scan the one-time capture QR code from Meloberry Android (`ui/capture/DesktopCaptureScreen.kt`) to snap or pick handwritten answer photos and upload them directly to Desktop over pinned-TLS LAN (with live state sync, delete support, and a 30 MB total size cap).
