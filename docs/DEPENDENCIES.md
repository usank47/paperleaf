# Paperleaf — Dependencies & Licences

All runtime dependencies are open-source, actively maintained, and use permissive **Apache License 2.0**. **Zero AGPL, GPL, or commercial SDK dependencies are included.**

Unused template dependencies (Firebase, Retrofit, OkHttp, Moshi, Room, Coil, CameraX, Play Services Location, Material Icons Extended) are disabled to keep Paperleaf offline-only and lightweight.

## Runtime Dependencies

| Dependency | Pinned Version | Homepage / Repository | Licence | Why It Is Used |
| :--- | :--- | :--- | :--- | :--- |
| `androidx.pdf:pdf-viewer` | `1.0.0-beta01` | https://developer.android.com/jetpack/androidx/releases/pdf | Apache 2.0 | Core Jetpack PDF viewing, search, and interaction APIs |
| `androidx.pdf:pdf-viewer-fragment` | `1.0.0-beta01` | https://developer.android.com/jetpack/androidx/releases/pdf | Apache 2.0 | Embeddable `PdfViewerFragment` host UI |
| `androidx.pdf:pdf-document-service` | `1.0.0-beta01` | https://developer.android.com/jetpack/androidx/releases/pdf | Apache 2.0 | `SandboxedPdfLoader` isolated-process PDF parsing & rendering |
| `androidx.pdf:pdf-ink` | `1.0.0-beta01` | https://developer.android.com/jetpack/androidx/releases/pdf | Apache 2.0 | `EditablePdfViewerFragment` ink annotations & draft editing |
| `androidx.compose:compose-bom` (UI, Graphics, Material 3, Icons Core) | `2024.09.00` | https://developer.android.com/jetpack/compose | Apache 2.0 | Native Material 3 declarative UI (core icons only + small custom vectors) |
| `androidx.activity:activity-compose` | `1.10.1` | https://developer.android.com/jetpack/androidx/releases/activity | Apache 2.0 | Edge-to-edge, SAF activity result launchers, and `BackHandler` |
| `androidx.appcompat:appcompat` | `1.7.1` | https://developer.android.com/jetpack/androidx/releases/appcompat | Apache 2.0 | `AppCompatActivity` required to host AndroidX PDF fragments |
| `androidx.fragment:fragment-ktx` & `fragment-compose` | `1.8.6` | https://developer.android.com/jetpack/androidx/releases/fragment | Apache 2.0 | Hosting `EditablePdfViewerFragment` seamlessly inside Compose |
| `androidx.navigation:navigation-compose` | `2.8.9` | https://developer.android.com/jetpack/androidx/releases/navigation | Apache 2.0 | Type-safe `@Serializable` single-activity navigation |
| `androidx.datastore:datastore-preferences` | `1.1.7` | https://developer.android.com/topic/libraries/architecture/datastore | Apache 2.0 | Lightweight local metadata & preferences persistence |
| `androidx.lifecycle:*` (runtime-ktx, runtime-compose, viewmodel-compose) | `2.8.7` | https://developer.android.com/jetpack/androidx/releases/lifecycle | Apache 2.0 | Lifecycle-aware `StateFlow` collection and MVVM `ViewModel`s |
| `androidx.core:core-ktx` | `1.18.0` | https://developer.android.com/jetpack/androidx/releases/core | Apache 2.0 | Kotlin extensions & `FileProvider` support |
| `androidx.documentfile:documentfile` | `1.1.0` | https://developer.android.com/jetpack/androidx/releases/documentfile | Apache 2.0 | SAF document metadata interoperability |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` & `-android` | `1.10.2` | https://github.com/Kotlin/kotlinx.coroutines | Apache 2.0 | Off-main-thread rendering, search debouncing, and cancellation |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.8.1` | https://github.com/Kotlin/kotlinx.serialization | Apache 2.0 | Compact JSON encoding for local recents/bookmarks & nav routes |

## Test-Only Dependencies

| Dependency | Pinned Version | Licence | Purpose |
| :--- | :--- | :--- | :--- |
| `junit:junit` | `4.13.2` | Eclipse Public License 1.0 | Local JVM unit tests |
| `org.robolectric:robolectric` | `4.16.1` | MIT License | Fast local Android JVM tests (manifest, DataStore, cache, save failures) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.10.2` | Apache 2.0 | Deterministic coroutine testing |
| `androidx.test:*` & `androidx.compose.ui:ui-test-junit4` | `1.6.1` / `1.6.2` / `1.3.0` / BOM | Apache 2.0 | Compose UI & instrumentation test suite |
