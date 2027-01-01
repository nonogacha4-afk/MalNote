# Ticket B11: Precision Diarization-First Pipeline (`v2.4.0`)

- **Status**: Done
- **Blocked By**: B10
- **Blocks**: None

## Acceptance Criteria
1. `blood-core/diarize.blood` adds `merge_speaker_turns`; `core_version = 20400`; exposed in `ffi.blood`; Blood tests (`14/14`) & C-ABI smoke pass; `arm64-v8a` `.so` rebuilt.
2. `AudioDecoder16k` separates raw DC-removed decoding from per-turn speech normalization and adds `gentlePeakNormalize`.
3. `SpeakerDiarizer` tightens Pyannote/CAM++ params (`0.25f`/`0.15f`/`0.55f`), honors `SpeakerCountHint`, and retries once on quiet audio.
4. `TinyAsrEngine` runs Diarization-First turn-aligned transcription for both `SenseVoice` and `BatiSay-ko-turbo` (`WhisperCppBridge.transcribeTurns`, single context load).
5. Settings sheet shows **`화자 수`** (`자동` | `2명` | `3명` | `4명`) with clean bottom gesture-bar clearance; `v2.4.0-debug` verified (`FATAL_COUNT=0`), released (5/5 pruned), and synced to Google Drive.
