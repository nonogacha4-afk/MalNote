# Ticket B8: Pure Blood Speaker Attribution (`blood-core/diarize.blood`)

- **Status**: Done
- **Blocked By**: B7
- **Blocks**: B9

## Acceptance Criteria
1. Implement `blood-core/diarize.blood` (`assign_speakers` with max-overlap, 1.5s nearest-turn fallback, appearance-order normalization to `1..N`, idempotent `[화자 N] ` stripping/prefixing).
2. Bump `core_version` to `20300`, expose `"assign_speakers"` in `ffi.blood`, pass `blood check`, `blood test`, `test_c_abi`, and rebuild `arm64-v8a` `.so`.
3. Add `SpeakerAttributionEngine.kt` (delegates to Blood on `arm64-v8a`, exact-parity JVM fallback + `parseSpeakerPrefix`).
