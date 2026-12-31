# 05: Audio File Import, Inline Editing & Share/Export

**What to build:** Allow importing existing phone audio files (call recordings, M4A, MP3) into `MalNote` with automatic file-date tagging and optional place selection, inline transcript editing that preserves `startMs`/`endMs` audio jump links, and plain-text / Markdown copy & share.

**Blocked by:** 04

**Status:** done

- [x] Android file picker imports M4A/MP3/WAV recordings and runs batch `AsrEngine` transcription
- [x] Users can edit transcript segment text inline without losing timestamp jump playback
- [x] Search index updates immediately after editing a segment
- [x] Copy and Share export clean Korean text / Markdown with date, place, and time-of-day header (`NoteExportFormatterTest` 6/6)
