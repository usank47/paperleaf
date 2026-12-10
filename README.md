# Paperleaf

**Paperleaf** is a privacy-focused, completely offline native Android PDF reader, annotator, form filler, and document toolbox built with Kotlin, Jetpack Compose, Material 3, AndroidX PDF, Apache PDFBox-Android, CameraX, and bundled offline ML Kit Latin OCR.

## Core Guarantees

- **100% Offline**: `INTERNET`, `ACCESS_NETWORK_STATE`, and background telemetry/transport components are explicitly stripped via `tools:node="remove"` in `AndroidManifest.xml`. Zero accounts, zero cloud sync, zero AI services, zero analytics, and zero ads.
- **Original-Preservation Save Pipeline**: Working edits live in an isolated ViewModel-scoped draft session (`DraftSessionManager`) with real file-backed Undo/Redo snapshots. Saving writes via staged validation (PDFBox structural parse + strict `Inflater` Flate stream checks), streams to user-chosen SAF destinations, verifies destination readback via SHA-256 when supported, and never silently mutates the original source PDF.
- **Honest Capability Boundaries**: Features that are deferred (signing, Fill & Sign, verified redaction, Office export, non-Latin offline OCR models) are clearly labeled or omitted rather than faked.

## Supported Android Versions

- **Minimum SDK**: Android 9.0 (API 28) — full PDF viewing, Reading Modes (Continuous, Single-Page, Two-Page Spread, Reflow), Sepia/Night-Inverted page filters, Offline Read Aloud TTS, full-document cancellable search, nested outlines, internal links, ISO 32000-1 PDFBox annotations, interactive AcroForm filling, Page Organizer, Merge/Split/Compress/Encrypt, Camera Scanner, Offline Latin OCR, and Font-Aware Content-Stream editing.
- **Recommended SDK**: Android 12+ (API 31+) with **SDK Extension 13+** — additionally enables AndroidX `SandboxedPdfLoader` and `EditablePdfViewerFragment` native ink canvas.
- **Target & Compile SDK**: Android API 36 (minor API level 1).
- **Application ID**: `com.aistudio.paperleaf.k7m2vx`.

## How to Open in Android Studio

1. Open the project root directory containing `settings.gradle.kts` in Android Studio (AGP 9.1.1 / Gradle 9.x / JDK 17+).
2. Sync Gradle and select a physical Android device or emulator (API 28+; API 31+ with S-Ext 13+ to test the AndroidX PDF fragment alongside PDFBox authoring).
3. Run `:app`.

## Build & Test Commands

- **Debug APK**:
  ```bash
  ./gradlew assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **Release APK** (R8 minification + resource shrinking enabled):
  ```bash
  ./gradlew assembleRelease
  ```
- **Google Play Release App Bundle (AAB)**:
  ```bash
  ./gradlew bundleRelease
  ```
- **Local JVM & Robolectric Unit Tests** (49 verified tests):
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- **Compile Instrumentation Tests**:
  ```bash
  ./gradlew :app:compileDebugAndroidTestKotlin
  ```
- **Run On-Device / Emulator Instrumentation Tests** (requires local device/emulator):
  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

## Feature Status & Known Limitations

See [`FEATURE_STATUS.md`](FEATURE_STATUS.md) for the complete **148-entry canonical scope & verification matrix** and [`docs/FEATURE_LIMITATIONS.md`](docs/FEATURE_LIMITATIONS.md) for detailed engine boundaries.

## Documentation Index

- [`FEATURE_STATUS.md`](FEATURE_STATUS.md) — Complete 148-entry canonical feature status, repair verification, and honest limits.
- [`docs/FEATURE_LIMITATIONS.md`](docs/FEATURE_LIMITATIONS.md) — Capability matrix and explicit non-fake guarantees.
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Dual-engine architecture, manual DI, safe save pipeline, and profiling guide.
- [`docs/DEPENDENCIES.md`](docs/DEPENDENCIES.md) — Dependency list, pinned versions, and licences.
- [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) — Test PDF corpus specification.
- [`docs/PLAY_RELEASE_CHECKLIST.md`](docs/PLAY_RELEASE_CHECKLIST.md) — Google Play release & 16 KB page-size verification checklist.
- [`LICENSES.md`](LICENSES.md) — Open source licence summary.
