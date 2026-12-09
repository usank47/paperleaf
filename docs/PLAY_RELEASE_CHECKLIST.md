# Paperleaf — Google Play Release Checklist

## 1. Release Build & Shrinking
- [ ] `targetSdk` verified at **36** (meets current Google Play target API policy).
- [ ] `isMinifyEnabled = true` and `isShrinkResources = true` enabled in `release` buildType with `app/proguard-rules.pro`.
- [ ] Build release App Bundle: `./gradlew bundleRelease` and inspect actual `.aab` / base APK download size via `bundletool`.

## 2. Native `.so` & 16 KB Memory-Page Alignment Check
- [x] Inspected built debug APK (`app-debug.apk`) for native `.so` libraries. Paperleaf includes **zero** custom C/C++ code and **zero** third-party native PDF engines (no MuPDF, no bundled PDFium).
- [x] Verified that the only packaged `.so` libraries come from official AndroidX artifacts (`androidx.graphics`, `androidx.datastore`, `androidx.ink` via `androidx.pdf:pdf-ink`), all shipping 64-bit (`arm64-v8a`, `x86_64`) binaries:
  - `libandroidx.graphics.path.so`
  - `libdatastore_shared_counter.so`
  - `libgraphics-core.so`
  - `libink.so`
- [ ] Before Google Play upload, run Android Studio APK Analyzer / `llvm-objdump -p` on the signed release `.aab` to confirm **16 KB ELF LOAD segment alignment** across all four AndroidX `.so` binaries on a 16 KB page-size emulator.

## 3. Manifest & Offline Privacy Verification
- [ ] Inspect `app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml` to confirm **zero** `INTERNET`, `ACCESS_NETWORK_STATE`, or broad storage (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`) permissions exist.
- [ ] Confirm `android:allowBackup="false"` and `android:usesCleartextTraffic="false"`.
- [ ] Test full open / scroll / search / annotate / save-as-copy flow with **Airplane Mode** enabled.

## 4. Google Play Console Declarations
- [ ] **Privacy Policy**: Publish matching privacy policy confirming on-device-only PDF processing with zero uploads or tracking.
- [ ] **Data Safety Form**: Declare *No data collected* and *No data shared with third parties* (verify matches final release code).
- [ ] **App Metadata**: Title `Paperleaf` (≤ 30 chars, no emojis, no ALL CAPS, no promotional buzzwords); no Adobe trademark or iconography imitation.
- [ ] **Content Rating**: Complete IARC questionnaire truthfully.
- [ ] **Screenshots**: Capture clean light & dark mode screenshots across phone and tablet layouts using non-copyrighted sample PDFs.

## 5. Signing, Licences & Testing Tracks
- [ ] Verify all dependencies in `docs/DEPENDENCIES.md` and `LICENSES.md` match the resolved Gradle dependency graph (`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`).
- [ ] Confirm release upload keystore is stored securely outside version control and Play App Signing is enrolled.
- [ ] Run unit tests (`./gradlew :app:testDebugUnitTest`), Android Lint (`./gradlew :app:lintDebug`), and on-device instrumentation tests (`./gradlew :app:connectedDebugAndroidTest`).
- [ ] Upload release `.aab` to **Internal Testing** track and verify pre-launch report across API 28–36 devices (including 16 KB page-size emulators).
