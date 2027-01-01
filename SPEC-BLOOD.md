# SPEC-BLOOD.md — MalNote v2.0.0 Blood Native Core Specification

## Module Map (`blood-core/`)
| File | Responsibility |
| :--- | :--- |
| `package.blood` | Package manifest (`name: "malnote_core"`, `ffi: Ffi { symbols: [...] }`) |
| `lib.blood` | Root module re-exporting core engines + version constant (`20000`) |
| `time.blood` | `time_of_day_from_hour`, `time_of_day_label`, `format_ms`, `format_storage_mb`, `epoch_ms_to_ymd_hms`, `ymd_hms_to_epoch_ms` |
| `geo.blood` | `haversine_meters`, `match_place_alias_index` |
| `search.blood` | `matches`, `filter_and_sort`, `compute_day_counts`, `summarize_places` |
| `segment.blood` | `build_segments`, `derive_auto_title` |
| `export.blood` | `strip_audio_extension`, `parse_date_millis_from_filename`, `format_plain_text`, `format_markdown` |
| `updater.blood` | `extract_semver`, `compare_semver`, `compute_rate`, `format_bytes_mb`, `format_speed`, `format_progress_label`, `validate_downloaded_apk` |
| `ffi.blood` | `@export` C-ABI scalar functions + `malnote_dispatch_json` caller-buffered dispatcher |
| `jni/malnote_jni.c` | Thin Android JNI wrapper targeting `com.malnote.app.bridge.BloodNativeBridge` |
| `jni/test_c_abi.c` | Native Linux x64 C-ABI smoke test linked against `libmalnote_core.so` |

## C-ABI Contract (`malnote_core.h`)
### Direct Scalar Exports
- `int32_t malnote_core_version(void)` -> `20000` (`2.0.0`)
- `int32_t malnote_time_of_day_from_hour(int32_t hour)` -> `0..3` (`DAWN`, `MORNING`, `AFTERNOON`, `EVENING`)
- `double malnote_haversine_meters(double lat1, double lon1, double lat2, double lon2)` -> geodesic meters
- `int32_t malnote_validate_apk(int64_t actual_bytes, int64_t expected_bytes)` -> `1` valid, `0` invalid
- `int64_t malnote_compute_rate(int64_t downloaded_bytes, int64_t elapsed_ms)` -> bytes/sec (`0` if invalid)

### Caller-Allocated JSON Dispatcher
- `int32_t malnote_dispatch_json(const uint8_t *req_ptr, size_t req_len, uint8_t *out_ptr, size_t out_len)`
  - Returns `>= 0`: UTF-8 JSON response byte count written to `out_ptr`.
  - Returns `< -1`: required buffer size is `-ret` bytes (caller allocates and retries once).
  - Returns `-1`: malformed JSON or unknown `op`.

### Supported Ops
1. `format_ms` — `{ "op": "format_ms", "ms": 225000 }` -> `{ "text": "03:45" }`
2. `format_storage_mb` — `{ "op": "format_storage_mb", "bytes": 524288 }` -> `{ "text": "512 KB" }`
3. `extract_semver` — `{ "op": "extract_semver", "raw": "v2.0.0-debug" }` -> `{ "version": "2.0.0" }`
4. `compare_semver` — `{ "op": "compare_semver", "a": "2.0.0", "b": "1.0.0" }` -> `{ "cmp": 1 }`
5. `format_progress_label` — `{ "op": "format_progress_label", "downloaded": ..., "total": ..., "rate": ... }` -> `{ "text": "..." }`
6. `strip_audio_extension` — `{ "op": "strip_audio_extension", "fileName": "..." }` -> `{ "name": "..." }`
7. `parse_filename_date` — `{ "op": "parse_filename_date", "fileName": "...", "tzOffsetMin": 540 }` -> `{ "millis": ... }` or `{ "millis": null }`
8. `derive_auto_title` — `{ "op": "derive_auto_title", "transcript": "...", "fallback": "..." }` -> `{ "title": "..." }`
9. `build_segments` — `{ "op": "build_segments", "tokens": [...], "timestamps": [...], "chunkOffsetMs": 0, "fallbackText": "", "chunkDurationMs": 0 }` -> `{ "segments": [{ "startMs": ..., "endMs": ..., "text": "..." }] }`
10. `format_plain_text` — `{ "op": "format_plain_text", "note": {...}, "segments": [...], "tzOffsetMin": 540 }` -> `{ "text": "..." }`
11. `format_markdown` — `{ "op": "format_markdown", "note": {...}, "segments": [...], "tzOffsetMin": 540 }` -> `{ "text": "..." }`
12. `match_place_alias` — `{ "op": "match_place_alias", "lat": ..., "lon": ..., "aliases": [...] }` -> `{ "index": 0 }` or `{ "index": null }`
13. `filter_notes` — `{ "op": "filter_notes", "notes": [...], "filter": {...} }` -> `{ "ids": [...] }`
14. `compute_day_counts` — `{ "op": "compute_day_counts", "notes": [...], "year": 2026, "month": 12, "tzOffsetMin": 540 }` -> `{ "counts": { "5": 2 } }`
15. `summarize_places` — `{ "op": "summarize_places", "notes": [...] }` -> `{ "places": [{ "placeLabel": "...", "noteCount": ..., "latestMillis": ... }] }`

## Kotlin Bridge (`BloodNativeBridge.kt`)
- Safe lazy loader: `System.loadLibrary("malnote_core")` then `System.loadLibrary("malnote_jni")`.
- Exposes `isNativeActive: Boolean` and `engineDescription: String`.
- Settings screen displays **`코어 엔진` → `Blood 0.0.30 Native`** (when loaded) or **`JVM Fallback`** (on unsupported ABI such as `x86_64` emulator if Blood lacks `android-x86_64`).
