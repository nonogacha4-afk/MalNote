# 03: Foreground M4A Recording, 150m GPS Place Tagging & 0.1s Seek Playback

**What to build:** Implement `AudioSessionController` (foreground service M4A recording surviving screen-off up to 2h+, graceful pause/stop, `seekTo(startMs)` playback) and `PlaceResolver` (150m `PlaceAlias` priority + Android `Geocoder` 구/동 fallback with zero third-party POI API calls).

**Blocked by:** 01, 02

**Status:** done

- [x] 1-tap recording from floating dock captures M4A audio reliably with screen off (foreground service)
- [x] GPS coordinates resolve automatically to saved `PlaceAlias` (within 150m) or 구/동 address, gracefully falling back if permission denied
- [x] Note detail player jumps to exact segment `startMs` on tap within 0.1s
- [x] Unit tests verify `PlaceResolver` radius priority and audio/search logic (`NoteSearchEngineTest`)
