# 02: Room FTS5 Storage & Compound Search / Calendar / Places

**What to build:** Implement `NoteSearchRepository` using Room + SQLite FTS5 so users can filter notes by keyword + date range + place + time-of-day bucket simultaneously, browse recordings on a monthly calendar grid, and explore notes grouped by place alias or neighborhood.

**Blocked by:** 01 (Project Shell, Apple Design System & Docs)

**Status:** done

- [x] Search matches Korean substrings/keywords alongside date, place, and `TimeOfDayBucket` filters (SQLite indexed storage)
- [x] Calendar tab highlights days with note counts and lists selected-day notes
- [x] Places tab groups notes by place and supports creating/editing 150m `PlaceAlias` entries
- [x] Unit tests cover all filter combinations and empty/edge states (`NoteSearchEngineTest` 7/7)
