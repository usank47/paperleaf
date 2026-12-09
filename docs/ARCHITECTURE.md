# Paperleaf — Architecture & Profiling Guide

## Overview

Paperleaf is a single-module (`:app`) native Android application structured around MVVM, immutable `StateFlow`, unidirectional data flow, and **manual dependency injection** (`AppContainer` instantiated in `PaperleafApplication`)—avoiding Hilt/Dagger overhead and keeping startup fast and APK size minimal.

## Core Components

1. **`PdfEngine` & `PdfDocumentSession`** (`com.example.paperleaf.pdf`): Engine-agnostic contracts decoupling all Compose screens and ViewModels from concrete PDF implementations.
2. **`PdfCapabilityDetector`**: Inspects `Build.VERSION.SDK_INT` and `SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S)` at runtime to select `PdfBackend.ANDROIDX` (API 31+, S-Ext 13+) or `PdfBackend.NATIVE_RENDERER`, exposing an exhaustive 13-item capability matrix.
3. **`SandboxedPdfLoader`** (`com.example.paperleaf.security`): Wraps `androidx.pdf.SandboxedPdfLoader` on `Dispatchers.IO` so untrusted PDFs are parsed in an isolated sandboxed process. Never executes PDF JavaScript and never logs or persists passwords.
4. **`AndroidXPdfEngine` & `PaperleafEditablePdfFragment`**: Primary engine backed by `androidx.pdf:1.0.0-beta01` (`pdf-viewer`, `pdf-viewer-fragment`, `pdf-document-service`, `pdf-ink`), providing sandboxed viewing, batched asynchronous search, text selection, hyperlinks, supported forms, and `EditablePdfViewerFragment` ink annotations.
5. **`NativePdfEngine`**: Fallback engine backed by `android.graphics.pdf.PdfRenderer` with `Mutex`-serialized page access, 2048 px bitmap dimension cap, OOM guard, and `TemporaryFileManager` spill support for non-seekable document providers.
6. **`CompositePdfEngine`**: Selects primary or fallback backend based on runtime capabilities while preserving password/permission/corrupt error fidelity.
7. **`PdfRenderCache`**: Bounded LRU bitmap cache (24 MB default budget) using `Bitmap.allocationByteCount`. Hooked into `PaperleafApplication.onTrimMemory` / `onLowMemory` and intentionally avoids forcible `bitmap.recycle()` on eviction so Compose frames never encounter recycled bitmaps.
8. **`EditHistoryManager`**: Tracks annotation tool selection, undo/redo depth, and dirty state. Applying draft edits (`markDraftAppliedPendingSave`) intentionally keeps `hasUnsavedChanges == true` until `markFileSaveVerified()` runs after validated destination output.
9. **`PdfSaveManager`**: Enforces a 7-step original-preserving pipeline:
   - Open original PDF read-only
   - Maintain draft edits in editing session
   - Apply draft edits (`EditablePdfViewerFragment.applyDraftEdits()` → `PdfWriteHandle`)
   - Write complete output to a private staging file (`TemporaryFileManager`)
   - Flush, close, and validate `%PDF-` header + structural reopenability (`PdfOutputValidator`)
   - Stream verified output to user-selected SAF destination (`ACTION_CREATE_DOCUMENT` — **Save As Copy**)
   - Delete temporary files in `finally` (and purge orphaned staging files on app startup crash recovery)
10. **`UriPermissionGuard`**: Requests SAF persistable read grants safely without broad storage permissions, checks accessibility on resume, and handles revoked/moved/deleted documents cleanly.
11. **`TemporaryFileManager`**: Isolates staging files under `cacheDir/paperleaf_tmp/` with cleanup on completion, cancellation, and startup crash recovery.
12. **`PdfDocumentProcessor`**: Phase 2 architectural interface for structural page operations (`rotate`, `reorder`, `delete`, `extract`, `merge`, `split`, `crop`) wired to `UnsupportedPdfDocumentProcessor` until a verified permissive-licensed module is added.
13. **Local DataStore Repositories**: `RecentDocumentsRepository`, `BookmarksRepository` (privacy-safe SHA-256 `DocumentKey` stripping URI query parameters), and `UserPreferencesRepository`—storing only lightweight metadata and preferences, never copying full PDFs into private storage.

## Network & Privacy Hardening

- `AndroidManifest.xml` explicitly declares `tools:node="remove"` for `INTERNET` and `ACCESS_NETWORK_STATE`, sets `android:allowBackup="false"`, and sets `android:usesCleartextTraffic="false"`.
- Zero Firebase, HTTP/Retrofit/OkHttp, analytics, crash-reporting, or advertising SDKs are included.

## Profiling Guide

Measure real metrics on physical representative hardware using Android Studio Profiler (release/profileable builds, never debuggable builds):

- **Cold Startup**: Run `adb shell am start-activity -W -n <applicationId>/com.example.MainActivity` (or Macrobenchmark `StartupTimingMetric` in a future benchmark module) and verify `TotalTime` p50/p95 against engineering targets.
- **Allocations & Bitmap Memory**: Use Android Studio **Memory Profiler** while scrolling a 500–1,000 page PDF and opening the lazy thumbnail sheet; verify heap remains bounded (`PdfRenderCache` ≤ 24 MB) and does not scale linearly with page count.
- **Frame Jank**: Use **CPU / System Trace (Perfetto)** during continuous vertical scrolling and pinch-zoom to confirm zero PDF parsing/rendering on the main thread and smooth 60 Hz+ frame pacing.
- **CPU & Battery**: Verify idle state in **Energy Profiler** shows zero background work, zero periodic polling, and zero wakelocks when *Keep screen awake while reading* is off.
