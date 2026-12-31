# GLOSSARY.md — 말노트 (MalNote) Shared Domain Vocabulary

| Term | Definition |
| :--- | :--- |
| **VoiceNote** | A single recorded or imported audio entry stored locally on-device. Holds creation timestamp, duration, `TimeOfDayBucket`, resolved place label & optional GPS coords, M4A audio file path, full transcript text, and edit/source metadata. |
| **TranscriptSegment** | A timestamped slice of a `VoiceNote` transcript (`startMs`, `endMs`, `text`). Tapping any segment jumps audio playback directly to `startMs` (0.1s precision). |
| **PlaceAlias** | A user-named geographic anchor (`label`, `latitude`, `longitude`, `radiusMeters`, default `150m`) such as `집`, `회사`, or `병원`. Automatically overrides raw district/neighborhood names when recording within radius. |
| **TimeOfDayBucket** | Four fixed buckets derived from local recording hour: `DAWN` (00–05시, 새벽), `MORNING` (06–11시, 오전), `AFTERNOON` (12–17시, 오후), `EVENING` (18–23시, 저녁/밤). |
| **NoteSearchFilter** | Immutable compound query combining optional full-text `query`, inclusive date range (`startDateMillis`..`endDateMillis`), `placeLabel`, and `TimeOfDayBucket`. |
| **AsrEngine** | Narrow seam interface converting live audio streams or local audio files into `TranscriptSegment` lists. Production implementation uses bundled Korean `TinyASR` (`36MB`, `Apache-2.0`). |
| **PlaceResolver** | Narrow seam interface mapping GPS coordinates to a human-readable place label (150m `PlaceAlias` match first, then on-device Android `Geocoder` 구/동 fallback, zero third-party POI API calls). |
| **NoteSearchRepository** | Narrow seam interface backed by `Room + SQLite FTS5` for millisecond compound search, calendar day counts, and place-grouped note aggregations. |
| **AudioSessionController** | Narrow seam interface managing foreground M4A recording (survives screen-off up to 2h+) and precise `seekTo(startMs)` playback synchronized with `TranscriptSegment` selection. |
| **AnalysisPack** | Optional downloadable on-device Korean SLM pack (`T7`, e.g., `Kanana Nano 2.1B` or `Qwen 3 1.7B` INT4) for offline 3-line summary, auto-title, and action-item extraction. |
