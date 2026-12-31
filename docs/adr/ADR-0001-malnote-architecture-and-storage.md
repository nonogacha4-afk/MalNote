# ADR-0001: MalNote Architecture, Offline AI Stack & Google Drive Storage Strategy

- **Status**: Accepted
- **Date**: 2026-12-31

## Context
The founder wants a new privacy-first Android voice-to-text & search app (**말노트 / MalNote**) inspired by `TelegramMessenger/TinyASR` (`36MB` Korean quantized Zipformer model, `Apache-2.0`, `2.96%` CER on FLEURS Korean, character/word timestamps, `<200MB` RAM). Primary pains in incumbent apps (Clova Note, Google Recorder) are monthly minute caps, mandatory cloud uploads, weak Korean support on non-Pixel phones, and lacking compound date/place/time-of-day search.

## Decisions
1. **Native Android (Kotlin + Jetpack Compose + Material 3 foundation styled via Apple Design System)**: Ensures uninterrupted screen-off foreground recording (2h+), direct microphone/GPS access, and fast local Room/FTS5 indexing.
2. **Bundled Korean `TinyASR` (`36MB`, `Apache-2.0`)**: Embedded directly inside the APK (`T4`) so airplane-mode transcription works immediately on first launch with zero downloads and zero server audio uploads.
3. **Hybrid Transcription Timing**: Live streaming captions while the recording screen stays ON; battery-saving recording-only while screen is OFF followed by fast batch transcription upon stop (and for imported audio files).
4. **Offline Context Tagging (Recording-Time Metadata Only)**: Store recording timestamp, `TimeOfDayBucket`, and location resolved strictly via 150m `PlaceAlias` match or Android `Geocoder` (구/동). No spoken-text future date/place NLP extraction in MVP (`Q2 = A`, `Q3 = A`).
5. **Local M4A Retention**: Keep compressed M4A audio locally (`15–25MB/hr`) to power 0.1s tap-to-seek playback from any `TranscriptSegment` (`Q5 = A`).
6. **Canonical Archive in Google Drive (`Project/MalNote`)**: Keep only the minimal Gradle build workspace locally at `C:\Users\cail0\AndroidStudioProjects\MalNote`; sync specs, ADRs, tickets, codebase maps, and release APKs to Google Drive (`Project/MalNote`, folder ID `1QZzuAes-4hrE9bXrQAdwb72AZ2s5mnxZ`) via `scripts/sync-to-gdrive.ps1`.
7. **Deferred Optional On-Device Korean LLM (`T7`)**: After `T1–T6` ship cleanly, add an optional user-downloaded offline Korean SLM pack (`Kanana Nano 2.1B` or `Qwen 3 1.7B`, both `Apache-2.0`) for 3-line summary, auto-title, and action items.

## Consequences
- Zero cloud operating cost and strict 0-byte audio upload privacy guarantee.
- Initial APK size increases by ~36MB once `T4` bundles the Korean model.
- Google Drive remains the single canonical backup/archive across machines while local Gradle stays fast and minimal.
