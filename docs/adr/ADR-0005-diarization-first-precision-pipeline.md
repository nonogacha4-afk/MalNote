# ADR-0005: MalNote v2.4.0 — Diarization-First Precision Pipeline (CAM++ + Blood)

- **Status**: Accepted
- **Date**: 2027-01-02
- **Extends**: `ADR-0004`

## Context
The founder reported that speaker diarization (`화자 구분`) in `v2.3.0` failed to separate speakers accurately in real recordings. Diagnosis identified three root causes:
1. **ASR-First Order**: Running ASR on 18–26s chunks first produced long multi-speaker segments (especially with SenseVoice), collapsing distinct voices into a single `화자 1`.
2. **Pre-Diarization Over-Normalization**: Boosting background noise up to `8x` before Pyannote/CAM++ flattened speech-vs-silence contrast.
3. **Coarse Clustering & Missing Count Hint**: `minDurationOff = 0.5f` blended rapid Korean turns, and users could not hint `2명`/`3명`/`4명` for calls or meetings.

## Decisions
1. **Diarization-First Turn-Aligned ASR**:
   - Decode raw DC-removed 16kHz PCM (`decodeRaw16kMonoFloat`, no 8x noise boost) for `Pyannote 3.0 + CAM++` (`minDurationOn = 0.25f`, `minDurationOff = 0.15f`, `threshold = 0.55f`, gentle peak-normalized retry if 0 turns on >= 3s audio).
   - Merge/filter/normalize turns inside pure Blood (`diarize.blood::merge_speaker_turns`: drop `< 250ms` blips, merge same-speaker gaps `<= 600ms` up to `25s`, re-number `화자 1, 2…`).
   - Run `BatiSay-ko-turbo` (single context load via `WhisperCppBridge.transcribeTurns`) or `SenseVoice` **per speaker turn** with `120ms` boundary padding + per-turn `normalizeSpeechPcm`.
2. **Speaker Count Hint (`화자 수`)**:
   - Add `SpeakerCountHint` (`자동` / `2명` / `3명` / `4명`) persisted in `malnote_prefs` and surfaced inside Settings when `화자 구분 (CAM++)` is enabled.
