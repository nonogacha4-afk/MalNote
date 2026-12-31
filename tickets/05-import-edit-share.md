# 05: Audio File Import, Inline Editing & Share/Export

**What to build:** Allow importing existing phone audio files (call recordings, M4A, MP3) into `MalNote` with automatic file-date tagging and optional place selection, inline transcript editing that preserves `startMs`/`endMs` audio jump links, and plain-text / Markdown copy & share.

**Blocked by:** 04

**Status:** ready-for-agent

- [ ] Android file picker imports M4A/MP3/WAV recordings and runs batch `AsrEngine` transcription
- [ ] Users can edit transcript segment text inline without losing timestamp jump playback
- [ ] Search index (FTS5) updates immediately after editing a segment
- [ ] Copy and Share export clean Korean text / Markdown with date, place, and time-of-day header
