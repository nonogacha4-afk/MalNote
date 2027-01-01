# Ticket B6: Blood SQLite Storage Engine & Smart Silence Chunker

- **Status**: Done
- **Blocked By**: B5
- **Blocks**: B7 (partial / shared bridge)

## Acceptance Criteria
1. Tracer bullet proves `bsqlite` compiles cleanly for `--target android-arm64 --emit cdylib` inside `@export` (or fallback plan triggered immediately if refused).
2. `blood-core/db.blood` implements all 11 CRUD operations matching existing `malnote.db` schema (`voice_notes`, `transcript_segments`, `place_aliases`, foreign keys ON).
3. `blood-core/audio.blood` implements `find_silence_split_points`.
4. `core_version = 20100`; Blood unit tests + C-ABI smoke test verify full DB CRUD & silence splitting; `libmalnote_core.so` & `libmalnote_jni.so` rebuilt for `arm64-v8a`.
5. `BloodNativeBridge.kt` and `SqliteNoteSearchRepository.kt` route all DB ops through Blood on `arm64-v8a` with exact-parity `SQLiteOpenHelper` fallback on `x86_64`/JVM.
