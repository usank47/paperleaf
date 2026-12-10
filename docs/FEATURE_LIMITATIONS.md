# Paperleaf — Feature Capabilities & Limitations

## Engineering Note on True PDF Content Editing

> Paperleaf uses Apache PDFBox-Android (`PDFStreamParser` + `ContentStreamWriter`) to inspect and rewrite actual `Tj` / `TJ` PDF text operators and replace `PDImageXObject` resources in-place (saving non-destructively via Save As Copy). It **never** fakes text editing by drawing opaque white boxes over existing PDF text.
>
> To prevent glyph corruption, `PdfContentEditor` inspects every text run's active `Tf` font and **refuses** direct rewriting on CID/`PDType0Font`, embedded subset (`ABCDEF+...`), Symbol/ZapfDingbats, or custom non-standard encoding fonts. When replacing an embedded image, shared page `/Resources` and `/XObject` dictionaries are cloned first so other pages sharing the same resource dictionary remain untouched.

## Feature Compatibility Matrix

| Capability | Android 12+ (S-Ext 13+) — AndroidX PDF + PDFBox | Android 9.0–12 (< S-Ext 13) — `PdfRenderer` + PDFBox | Status |
| :--- | :--- | :--- | :--- |
| **VIEW & READING MODES** (Continuous, Single-Page, Two-Page Spread, Reflow with font/line-spacing controls) | Yes | Yes | Implemented |
| **DISPLAY & ACCESSIBILITY** (Sepia Paper, Night-Inverted Ink, Offline-Only Read Aloud TTS, Keyboard Shortcuts, Adaptive Tablet Rail) | Yes | Yes | Implemented (visual/TalkBack checks pending device run) |
| **PRINTING & SHARING** (Android `PrintManager` with permission check, local `ACTION_SEND`, Settings APK Share/Save) | Yes | Yes | Implemented |
| **NAVIGATION** (Bookmarks, Nested Outlines, Internal GoTo Links, Thumbnails, Multi-Tabs, Split-Screen Compare) | Yes | Yes | Implemented |
| **SEARCH & TEXT COPY** (Cancellable progress search + per-document copy permission gating) | Yes (AndroidX + PDFBox) | Yes (Offline PDFBox) | Implemented |
| **ISO 32000-1 ANNOTATIONS** (Ink, Move/Resize/Restyle, Snap-to-Shape Line/Square, Highlight/Underline/StrikeOut with `QuadPoints`, `/CA` opacity, Sticky & Attached Notes, Independent Note Clear, File-Backed Undo/Redo) | Yes (PDFBox + AndroidX Ink Canvas) | Yes (PDFBox Annotations Studio) | Implemented & Verified |
| **INTERACTIVE ACROFORMS** (Text, Checkbox, Dropdown with clean `/AP /N`, Prev/Next navigation, ReadOnly enforcement, Single/All Reset, XFA detection) | Yes (PDFBox — never silently flattened) | Yes (PDFBox — never silently flattened) | Implemented & Verified |
| **PAGE ORGANIZER & TOOLS** (Rotate, Reorder, Delete, Duplicate, Insert Blank, Crop, Extract, Merge, Split, Compress, AES-128 Encrypt/Unlock) | Yes | Yes | Implemented & Verified |
| **CAMERA SCANNER, IMAGES → PDF, STANDALONE IMAGE VIEWER, EXPORT PNG/JPEG/TXT/HTML** | Yes | Yes | Implemented (CameraX preview pending device run) |
| **OFFLINE OCR** (Bundled ML Kit Latin model + Unicode/WinAnsi rotated/cropped invisible text layer; non-Latin scripts honestly marked unavailable) | Yes (Latin bundled) | Yes (Latin bundled) | Implemented (live ML Kit inference pending device run) |
| **FONT-AWARE CONTENT-STREAM TEXT & EMBEDDED IMAGE EDITING** | Yes | Yes | Implemented & Verified |
| **LOCAL LIBRARY & SPACES** (Recents, Starred metadata, Local Spaces collections, Rename, Metadata Remove vs Confirmed Permanent Delete) | Yes | Yes | Implemented & Verified |
| **SIGNING & FILL AND SIGN** (Visual signatures, initials, Fill & Sign, PKI/PAdES certificates) | Deferred | Deferred | Intentionally Deferred |
| **REDACTION** (Verified removal of underlying text/image streams) | Deferred | Deferred | Intentionally Deferred |
| **OFFICE EXPORT** (DOCX / XLSX / PPTX) | Deferred | Deferred | Intentionally Deferred |

## Explicit Non-Fake & Safety Guarantees

- Paperleaf **never** implements "text editing" by drawing an opaque white rectangle over existing PDF text.
- Paperleaf **never** labels a black rectangle "Redaction". Verified redaction requires removing underlying text/image/metadata streams so extraction, search, and selection cannot recover them.
- Paperleaf **never** labels a visual signature as a cryptographic "Digital Certificate Signature".
- Paperleaf **never** claims SAF destination writes are atomic POSIX renames; it stages and validates complete PDFs first (including strict `Inflater` Flate checks), verifies destination readback via SHA-256 when supported, preserves the original source untouched, and reports interrupted writes honestly.
- Paperleaf strips `INTERNET` and `ACCESS_NETWORK_STATE` via `tools:node="remove"` so every operation remains strictly offline on-device.

For the full 148-entry canonical scope matrix, see [`../FEATURE_STATUS.md`](../FEATURE_STATUS.md).
