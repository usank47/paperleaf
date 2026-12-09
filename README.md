# Paperleaf

**Paperleaf** is a lightweight, fast, privacy-focused, completely offline native Android PDF reader and annotation editor built with Kotlin, Jetpack Compose, Material 3, and AndroidX PDF.

## Project Purpose

- Open, read, search, bookmark, fill forms in, and annotate PDF documents locally on Android without accounts, cloud backends, analytics, advertisements, or network permissions.
- Isolate untrusted PDF parsing via AndroidX `SandboxedPdfLoader` on supported runtimes while providing a genuine Android `PdfRenderer` fallback on older Android versions.
- Preserve user documents strictly through staged, integrity-validated **Save As Copy** writes via the Android Storage Access Framework (SAF).

## Supported Android Versions

- **Minimum SDK**: Android 9.0 (API 28) — required by `androidx.pdf:pdf-core:1.0.0-beta01`; verified basic PDF viewing via `NativePdfEngine` (`android.graphics.pdf.PdfRenderer`).
- **Recommended SDK for Full Features**: Android 12+ (API 31+) with **SDK Extension 13+** — enables the primary `AndroidXPdfEngine` (`SandboxedPdfLoader`, native async search, text selection, links, interactive form filling, and ink annotations via `EditablePdfViewerFragment`).
- **Target & Compile SDK**: Android API 36 (minor API level 1).

## How to Open in Android Studio

1. Export or clone this project folder locally.
2. Open **Android Studio** (supporting AGP 9.1.1 / Gradle 9.x / JDK 17+).
3. Select **File → Open** and choose the project root directory containing `settings.gradle.kts`.
4. Wait for Gradle Sync to download pinned dependencies from Google Maven and Maven Central.
5. Select an Android device or emulator (API 28+; API 31+ with S-Ext 13+ to exercise AndroidX PDF editing) and click **Run**.

## Build Commands

Run from the project root directory (use `gradle` if using a system Gradle installation, or `./gradlew` in Android Studio):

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
  Output: `app/build/outputs/bundle/release/app-release.aab`

## Test Commands

- **Local JVM & Robolectric Unit Tests**:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- **Android Lint**:
  ```bash
  ./gradlew :app:lintDebug
  ```
- **On-Device / Emulator Instrumentation Tests** (run locally in Android Studio):
  ```bash
  ./gradlew :app:connectedDebugAndroidTest
  ```

## Known Limitations

- Annotation editing, form filling, text search, and text selection require Android 12+ with SDK Extension 13+. Older devices gracefully fall back to reading-only mode via `NativePdfEngine`.
- Structural page manipulation (reorder, rotate, delete, merge, split, crop) is defined cleanly as a Phase 2 `PdfDocumentProcessor` interface and intentionally not exposed in MVP UI.
- True existing PDF text/image content editing, verified secure redaction, on-device OCR, handwritten signature pad, and cryptographic (PAdES) digital certificate signing are deferred. See [`docs/FEATURE_LIMITATIONS.md`](docs/FEATURE_LIMITATIONS.md).

## Documentation Index

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Dual-engine architecture, manual DI, safe save pipeline, and profiling guide.
- [`docs/FEATURE_LIMITATIONS.md`](docs/FEATURE_LIMITATIONS.md) — Capability matrix and explicit engineering boundaries.
- [`docs/DEPENDENCIES.md`](docs/DEPENDENCIES.md) — Complete dependency list, pinned versions, and licences.
- [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) — Test PDF corpus specification.
- [`docs/PLAY_RELEASE_CHECKLIST.md`](docs/PLAY_RELEASE_CHECKLIST.md) — Google Play release & 16 KB page-size verification checklist.
- [`LICENSES.md`](LICENSES.md) — Open source licence summary.
