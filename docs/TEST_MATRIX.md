# Paperleaf — Test PDF Corpus Matrix

> **Redistribution Policy**: Do **not** commit copyrighted or third-party proprietary PDF files into this repository unless redistribution is explicitly permitted under an open licence. Maintain the QA corpus locally or in private CI storage.

## Required Manual & Automated QA Test Corpus

| # | Test File Category | Primary Verification Goals |
| :--- | :--- | :--- |
| 1 | **1-page text PDF** | Cold open speed (< 1s target), fit-width layout, page indicator `1 / 1`, clean close. |
| 2 | **1,000-page text PDF** | Lazy rendering only, bounded `PdfRenderCache` (≤ 24 MB), lazy thumbnail scrolling without OOM, fast jump-to-page, non-blocking search. |
| 3 | **100–500 MB image-heavy PDF** | Seekable `ParcelFileDescriptor` streaming (no `ByteArray` full read), `onTrimMemory` eviction, steady-state memory stability. |
| 4 | **Scanned / image-only PDF** | Clean bitmap rendering, zero crash on search returning 0 matches (no unsolicited OCR). |
| 5 | **Password-protected PDF** | Obscured password prompt, wrong-password retry, cancel flow, never logged or persisted. |
| 6 | **AcroForm PDF** | Text, checkbox, radio, and dropdown filling on Android 12+ (S-Ext 13+), Save As Copy & reopen verification. |
| 7 | **Mixed portrait / landscape PDF** | Per-page aspect ratio calculation without stretching or clipping during scroll and rotation. |
| 8 | **Mixed page sizes PDF** | Varying dimensions (e.g., A4 + A3 + Letter + receipt strip) render proportionally. |
| 9 | **Internal / external-link PDF** | Safe hyperlink and internal GoTo navigation where exposed by AndroidX PDF. |
| 10 | **Large vector PDF** | Complex CAD/map vector paths render smoothly off main thread without UI freeze. |
| 11 | **Rotated pages PDF** | Pages with 90°/180°/270° `/Rotate` metadata display upright cleanly. |
| 12 | **Unicode PDF** | Emoji, CJK, Cyrillic, accented Latin characters render and search accurately. |
| 13 | **Devanagari text PDF** | Complex Indic ligatures and matras render cleanly and match native search queries. |
| 14 | **RTL text PDF** | Arabic / Hebrew right-to-left text rendering, selection, and RTL app chrome layout. |
| 15 | **Malformed PDF** | Invalid cross-reference tables / syntax errors surface `CORRUPT_PDF` error UI—never crash. |
| 16 | **Truncated PDF** | Cut-off stream / missing `%%EOF` fails cleanly on open and is rejected by `PdfOutputValidator` on save. |
| 17 | **Extreme-dimension PDF** | Ultra-wide or ultra-tall page boxes clamped safely at `2048 px` max dimension without OOM. |
