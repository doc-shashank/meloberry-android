# UI, Navigation, Themes & Content Specs

Meloberry Android renders every screen, rich-text block, math formula, and interactive question natively with **Jetpack Compose** and **Material 3** — with zero embedded WebViews.

---

## 1. Navigation & Adaptive Layout

- `MainActivity` is a thin single-Activity host forwarding theme state and incoming `.mbypkg` `ACTION_VIEW` URI strings to `MainViewModel`.
- `MeloberryApp` hosts a type-safe Jetpack Navigation `NavHost` (`ui/navigation/MeloberryDestination.kt`) inside `NavigationSuiteScaffold` (`currentWindowAdaptiveInfo()`), switching seamlessly between bottom navigation bar on compact phones and navigation rail on tablets/foldables while preserving tab back-stack state.
- Entering `StudyPlayerDestination` hides navigation chrome (`NavigationSuiteType.None`) for distraction-free reading and quizzing.

### Top-Level Screens

| Screen | Package | Purpose |
| :--- | :--- | :--- |
| **Library** | `ui/library/` | Browse imported study sessions, inspect progress, import `.mbypkg` files, delete packages, and switch themes. |
| **Study Player** | `ui/player/` | Slide-by-slide study player (`SlideFlattener`), active study timer (`StudyTimerTracker`), resume bookmarks, interactive grading, and `SessionAnalysisReport` recording/sharing. |
| **Review Dashboard** | `ui/review/` | Daily due count, one-tap Review & Cram launches, 14-day review forecast, accuracy trends, topic mastery, leech items, and offline-capable exam target management. |
| **LAN Sync** | `ui/sync/` | CameraX + ZXing QR pairing (`QrScannerDialog`), mDNS desktop discovery, certificate-pinned Wi-Fi sync, catalog pull, and telemetry outbox flush. |

---

## 2. Desktop-Parity Themes (`ui/theme/`)

Meloberry Android ships all **4 Desktop Studio themes** plus system-following mode:
- **Berry**
- **Light**
- **Dark**
- **Paper**
- **Follow System** (maps system light/dark to Light/Dark)

---

## 3. Native Rich Text & Math (`ui/richtext/`)

- `MarkdownMathParser.kt` + `MeloberryMarkdownText.kt` parse Markdown formatting (headings, lists, inline styles, code spans, links) alongside inline (`$...$`) and display (`$$...$$`) math delimiters.
- `NativeTeXParser.kt` + `NativeTeXRenderer.kt` render a KaTeX-compatible TeX subset natively in Compose (fractions, superscripts/subscripts, roots, Greek/math symbols, matrices/operators) without WebView overhead.
- Images and SVGs load asynchronously via Coil 3 (configured with SVG support in `MeloberryApplication`).

---

## 4. Interactive Content Specs (`ui/specs/`)

All **18 Meloberry content specs** are implemented natively across two tiers, backed by pure-Kotlin evaluators in `domain/logic/` (`Tier1Evaluators.kt`, `Tier2Evaluators.kt`):

### Article Blocks (7)
- **Tier 1 (`ui/specs/tier1/`):** `text` (`TextBlockView`), `image` (`ImageBlockView`), `callout` (`CalloutBlockView`), `table` (`TableBlockView`), `reveal` (`RevealBlockView`), `link` (`LinkBlockView`).
- **Tier 2 (`ui/specs/tier2/`):** `diagram-explore` (`DiagramExploreBlockView`).

### Interactive Questions (11) & Case Studies
- **Tier 1 (`ui/specs/tier1/`):** `mcq`, `flashcard` (4-level recall ratings), `fill-blank`, `assertion-reason`, `numeric`, `spot-error`.
- **Tier 2 (`ui/specs/tier2/`):** `match`, `classify`, `diff`, `mechanism`, `relabel`, plus multi-part `caseStudy` (`CaseStudyView`).
