# SPEC.md — 말노트 (MalNote) v1.0 Specification

## Problem Statement
Users recording meetings, hospital visits, consultations, and quick everyday thoughts face three frustrations:
1. Cloud transcription apps (e.g., Clova Note) impose monthly minute limits (300–600 min/month) and upload private audio to external servers.
2. On-device recorders (e.g., Google Recorder) are Pixel-centric with limited Korean precision and lack combined **date + place + time-of-day** filtering.
3. Finding the exact sentence inside dozens of long recordings requires scrubbing blindly instead of filtering by context and tapping a word to jump straight to that moment.

## Solution
**말노트 (MalNote)** is a 100% offline Android native app featuring:
- Bundled `36MB` Korean `TinyASR` (`Apache-2.0`) speech recognition — unlimited, zero server audio uploads, works in airplane mode from launch.
- Unified **1-second quick memo + 2-hour screen-off recording** with compressed local M4A storage.
- Automatic **date, time-of-day bucket, and GPS place (구/동 + 150m user alias)** tagging.
- Instant **compound search (`keyword + date range + place + time-of-day`)**, **calendar view**, and **place-grouped view**, with **tap-to-seek (0.1s precision)** from any transcript segment.
- **Audio file import** (call recordings, M4A/MP3) plus inline transcript editing and copy/share.
- Fluid **Apple Design System** interaction (`apple-design` springs, instant pointer-down feedback, same-frame haptics, translucent floating dock, optical typography with tabular numerals).

## User Stories
1. As a user, I want to start a voice note in one tap from the floating bottom dock so that fleeting ideas are captured within 1 second.
2. As a user, I want recording to continue reliably when my screen turns off for up to 2 hours so that long meetings and consultations are never lost.
3. As a user, I want to see live Korean captions while keeping the recording screen open so that I can verify speech is being captured clearly.
4. As a user, I want recording to conserve battery when the screen is off and batch-transcribe rapidly when I stop so that long sessions drain minimal battery.
5. As a user, I want the `36MB` Korean speech model bundled in the APK so that transcription works in airplane mode immediately after installing.
6. As a user, I want every recording automatically tagged with its local date, hour-derived `TimeOfDayBucket` (`새벽/오전/오후/저녁`), and place (구/동 address) without calling third-party POI APIs.
7. As a user, I want to assign a friendly `PlaceAlias` (e.g., `집`, `회사`, `병원`) with a `150m` radius so future recordings there are automatically grouped under that name.
8. As a user, I want to search across all transcripts using any combination of **keyword**, **date range**, **place**, and **time-of-day** so that I can locate a note in seconds.
9. As a user, I want a **Calendar view (`달력`)** showing which dates have recordings so that I can browse by day effortlessly.
10. As a user, I want a **Places view (`장소`)** grouping recordings by alias or neighborhood so that I can review all hospital or office notes together.
11. As a user, I want to tap any transcript sentence or search highlight and immediately jump M4A playback to that exact `0.1s` timestamp.
12. As a user, I want to import existing audio files (call recordings, M4A, MP3) with creation date metadata and optional manual place tagging so that old recordings become searchable.
13. As a user, I want to edit misrecognized words inline while preserving original segment timestamps so that my notes stay accurate without breaking audio jump.
14. As a user, I want to copy or share full transcripts as plain text or Markdown.
15. As a user, I want all interactions to respond instantly on touch-down with matching haptics, critically damped springs, and smooth interruptible sheets matching Apple Design principles.
16. As a user (Phase `T7`), I want to optionally download an on-device Korean LLM pack (`Kanana Nano 2.1B` / `Qwen 3 1.7B`) to generate offline 3-line summaries, auto-titles, and action items.

## Implementation Decisions
- **Minimal 4-Seam Deep Module Architecture**:
  1. `AsrEngine`: Live PCM stream + file batch transcription returning timestamped `TranscriptSegment` items.
  2. `PlaceResolver`: `150m` `PlaceAlias` override → Android `Geocoder` 구/동 fallback → offline coordinate preservation.
  3. `NoteSearchRepository`: `Room + SQLite FTS5` backing compound filtering (`NoteSearchFilter`), calendar day counts, and place grouping.
  4. `AudioSessionController`: Foreground M4A recording service + synchronized playback seeking (`seekTo(startMs)`).
- **Google Drive Sync**: Canonical archive lives at `Google Drive / Project / MalNote` (`docs`, `tickets`, `releases`). Local workspace holds only the lean Android project needed for Gradle compilation.
- **No Unnecessary Permissions**: Request microphone & location only when recording; work gracefully even if location permission is denied (`장소 미지정`).

## Testing Decisions
- Test **external behavior only** across the 4 module seams using JUnit on JVM (red-green-refactor TDD).
- `DomainModelsTest` (`T1`), `NoteSearchRepositoryTest` (`T2`), `PlaceResolverTest` (`T3`), `AsrEngineContractTest` (`T4`), `TranscriptEditAndImportTest` (`T5`), and full emulator visual + E2E QA (`T6`).

## Out of Scope (v1.0)
- Spoken-text future date/place NLP extraction (`Q2 = A` — recording-time metadata only).
- Third-party POI store-name lookup (`Q3 = A` — zero external POI server calls).
- Custom auto-replace proper-noun dictionary (`Q8 = B` — deferred to v2).
- Multi-speaker diarization (TinyASR engine limitation).
- Cloud sync of audio files (strictly local M4A storage).
- On-device Korean LLM summary pack (`T7` — executed right after `T1–T6` MVP is solid).
