# ADR-0004: MalNote v2.3.0 — `batisay-ko-turbo` (`whisper.cpp`) + `CAM++` Speaker Diarization

- **Status**: Accepted
- **Date**: 2027-01-01
- **Extends**: `ADR-0002`, `ADR-0003`

## Context
The founder requested two major upgrades:
1. **Offline speaker diarization (`화자 구분`)** using **CAM++** (`3D-Speaker`) so meeting and call recordings distinguish who spoke when.
2. **Korean-specialized `batisay-ko-turbo`** (fine-tuned `Whisper large-v3-turbo` by BatiAI for Korean meetings & 8kHz/16kHz calls) instead of generic 988 MB ONNX Whisper Turbo.

## Decisions
1. **BatiSay-ko-turbo Q5_0 via cross-compiled `whisper.cpp` JNI (`libwhisper_jni.so`)**:
   - Download `batiai/batisay-ko-turbo/ggml-batisay-ko-turbo-q5_0.bin` (`574 MB`, single file) on demand into `filesDir/models/batisay-ko-turbo/` (0 MB base APK bloat, 440 MB smaller than ONNX Whisper Turbo).
   - Cross-compile `ggml-org/whisper.cpp` with Android NDK r27c for **both** `arm64-v8a` and `x86_64` (`libwhisper_jni.so`).
2. **100% Offline CAM++ + Pyannote Speaker Diarization**:
   - Bundle `3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx` (~28 MB) + `pyannote-segmentation-3.0/model.int8.onnx` (~1.6 MB) under `assets/diarization-campp/`.
   - Run natively via `sherpa-onnx-2.0.4.aar` `OfflineSpeakerDiarization` (already included in AAR, zero new dependency).
   - Expose **`화자 구분 (CAM++)`** toggle in Settings (default ON).
3. **Blood Speaker Attribution (`blood-core/diarize.blood`)**:
   - Assign speaker IDs to transcript segments in pure Blood via max-overlap matching (1.5s nearest-turn fallback), normalized to `화자 1`, `화자 2`, ...
   - Store `[화자 N] ` prefix inside `TranscriptSegment.text` so existing SQLite schema, FTS/search, and plain-text/Markdown exports work seamlessly with zero destructive migration.
   - Render colored Apple pill badges (`화자 1`, `화자 2`, ...) in `NotesAndDetailUi.kt`.
