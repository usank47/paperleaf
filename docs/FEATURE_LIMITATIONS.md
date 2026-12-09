# Paperleaf — Feature Capabilities & Limitations

## Engineering Note on True PDF Content Editing

> Paperleaf uses Apache PDFBox-Android (`PDFStreamParser` + `ContentStreamWriter`) to inspect and rewrite actual `Tj` / `TJ` PDF text operators and replace `PDImageXObject` resources in-place (saving non-destructively via Save As Copy). It **never** fakes text editing by drawing opaque white boxes over existing PDF text. Note that subsetted CID-keyed fonts or scanned image PDFs may require running Offline OCR or inserting a new native Helvetica text run.

## Feature Compatibility Matrix

| Capability | Android 12+ (S-Ext 13+) — AndroidX PDF + PDFBox | Android 9.0–12 (< S-Ext 13) — `PdfRenderer` + PDFBox | Status |
| :--- | :--- | :--- | :--- |
| **VIEW & READING MODES** (Continuous, Single-Page Horizontal, Two-Page Spread, Reflow Reader) | Yes | Yes | Implemented |
| **DISPLAY & ACCESSIBILITY** (Sepia Paper, Night-Inverted Ink, Offline Read Aloud TTS) | Yes | Yes | Implemented |
| **PRINTING** (Native Android `PrintManager`) | Yes | Yes | Implemented |
| **TABS & SPLIT-SCREEN COMPARE** (Multi-tab bar + dual-pane synced scroll) | Yes | Yes | Implemented |
| **SEARCH & TEXT COPY** | Yes (AndroidX PDF) | Yes (Offline PDFBox text layer) | Implemented |
| **INK ANNOTATION & ACROFORM FILL** | Yes (`EditablePdfViewerFragment`) | No (gracefully disabled with notice) | Implemented on AndroidX |
| **PAGE ORGANIZER** (Rotate, Reorder, Delete, Duplicate, Insert Blank, Crop, Extract) | Yes (Apache PDFBox-Android) | Yes (Apache PDFBox-Android) | Implemented |
| **MERGE, SPLIT, COMPRESS & AES PASSWORD SECURITY** | Yes (Apache PDFBox-Android) | Yes (Apache PDFBox-Android) | Implemented |
| **CAMERA SCANNER, IMAGES → PDF, EXPORT PNG/JPEG/TXT/HTML** | Yes (CameraX + Photo Picker) | Yes (CameraX + Photo Picker) | Implemented |
| **OFFLINE OCR** (Bundled ML Kit Latin Text Recognition + Invisible Text Layer) | Yes (100% Offline) | Yes (100% Offline) | Implemented |
| **TRUE CONTENT-STREAM TEXT & EMBEDDED IMAGE EDITING** | Yes (`PDFStreamParser` + `PDImageXObject`) | Yes (`PDFStreamParser` + `PDImageXObject`) | Implemented |
| **HANDWRITTEN SIGNATURE** (Visual ink signature pad) | Deferred | Deferred | Deferred |
| **REDACTION** (Verified removal of underlying text/image streams) | No | No | Intentionally Deferred |
| **DIGITAL CERTIFICATE SIGNATURE** (Cryptographic PKI / PAdES signing) | No | No | Intentionally Deferred |

## Explicit Non-Fake Guarantees

- Paperleaf **never** implements "text editing" by drawing an opaque box over existing PDF text.
- Paperleaf **never** labels a black rectangle "Redaction". Verified redaction requires removing underlying text/image/metadata streams so text extraction, search, and selection cannot recover them.
- Paperleaf **never** labels a handwritten visual signature as a "Digital Certificate Signature" or claims legal/cryptographic verification.
- Paperleaf strips `INTERNET` and `ACCESS_NETWORK_STATE` via `tools:node="remove"` so every operation remains strictly offline on-device.
