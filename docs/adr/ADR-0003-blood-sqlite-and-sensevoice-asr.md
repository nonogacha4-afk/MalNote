# ADR-0003: MalNote v2.1.0 — Blood SQLite Storage (Phase 2) & SenseVoice Korean ASR

- **Status**: Accepted
- **Date**: 2027-01-01
- **Extends**: `ADR-0002` (Blood Native Core)

## Context
1. The founder approved **Phase 2** of the Blood native overhaul: moving the SQLite persistence layer (`malnote.db`) inside `blood-core/` so Kotlin retains only UI, Android OS permissions/services, microphone capture, and ASR runtime invocation.
2. The founder reported underwhelming Korean transcription quality in `v1.0.0–v2.0.0`:
   - `v0.4.1` had switched to `k2-fsa/sherpa-onnx-zipformer-korean-2024-06-24` (older Zeroth read-speech model) because `sherpa-onnx-2.0.4.aar` lacked `tiny_asr` C++ support.
   - Recording used `MediaRecorder.AudioSource.MIC` at `44.1kHz`, decoded via naive linear interpolation (aliasing) without DC-offset removal or RMS normalization.
   - Audio was hard-sliced every 28s mid-word with `greedy_search`.

## Decisions
1. **Blood SQLite Persistence (`blood-core/db.blood`)**:
   - Move all CRUD operations on `malnote.db` (`voice_notes`, `transcript_segments`, `place_aliases` with `PRAGMA foreign_keys = ON`) into Blood using first-party `bsqlite`, exposed via `malnote_dispatch_json` (`core_version = 20100`).
   - Keep `SqliteNoteSearchRepository.kt` as a reactive Flow facade calling `BloodNativeBridge` on `arm64-v8a` (falling back to Android `SQLiteOpenHelper` on `x86_64`/JVM).
2. **Blood Silence-Boundary Audio Chunker (`blood-core/audio.blood`)**:
   - Add `find_silence_split_points` so long recordings split at quiet pauses (`18–26s`) rather than mid-word.
3. **SenseVoiceSmall INT8 Korean ASR (`csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17`)**:
   - Verified `OfflineSenseVoiceModelConfig` exists inside bundled `sherpa-onnx-2.0.4.aar`.
   - Switch from legacy Zipformer (`asr-ko/`) to `sensevoice-ko/model.int8.onnx` (`language = "ko"`, `useInverseTextNormalization = true`, `numThreads = 4`) for much higher Korean conversational accuracy, automatic punctuation, Konglish/English support, and noise robustness.
   - Remove dead `asr-ko/` weights so APK carries only the new model.
4. **Clean 16kHz Speech Recording & Decoding Pipeline**:
   - Record with `VOICE_RECOGNITION` (fallback `MIC`) at `16_000 Hz`, `48_000 bps`.
   - Decode with DC-offset removal, anti-aliased windowed downsampling (when source != 16kHz), and safe RMS normalization (target `0.10`, max gain `8.0x`, clamp `[-0.98f, 0.98f]`).
   - Strip SenseVoice `<|...|>` tags cleanly before building segments.

## Consequences
- Kotlin retains zero domain logic and zero direct SQLite queries on `arm64-v8a` devices.
- Higher Korean transcription accuracy with natural punctuation and pause-aligned chunks.
- APK increases by ~150MB net (SenseVoice INT8 ~228MB replaces Zipformer ~76MB); acceptable for 100% offline privacy-first sideload APK.
