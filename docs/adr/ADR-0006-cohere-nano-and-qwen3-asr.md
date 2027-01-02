# ADR-0006: Replace BatiSay/whisper.cpp with Cohere Transcribe 2.0 Nano INT8 & Qwen3-ASR 0.6B INT8

## Status
Accepted (v2.5.0)

## Context
Founder testing on `v2.4.0` showed that `batiai/batisay-ko-turbo` (Whisper large-v3-turbo Q5_0 via `whisper.cpp`) frequently mis-transcribes numbers (mixing Hangul-spelled words vs digits), whereas bundled `SenseVoiceSmall INT8` transcribes digits accurately.
Meanwhile, the bundled `sherpa-onnx-2.0.4.aar` already ships native C++ support for both:
1. `OfflineCohereTranscribeModelConfig` — `MerriWit/sherpa-onnx-cohere-transcribe-2.0-nano-int8-android` (~530 MB, Apache-2.0, `MatMulNBits` -> `MatMul` fixed for Android ARM64, built-in `usePunct = true` & `useItn = true` for crisp numbers/punctuation, requires `language = "ko"`, <=35s per call, no token timestamps).
2. `OfflineQwen3AsrModelConfig` — `csukuangfj2/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25` (~941 MB, LLM-backed contextual ASR with strong Korean context and digit accuracy).

## Decision
- Remove `whisper.cpp` (`libwhisper_jni.so` for `arm64-v8a` & `x86_64`, ~37 MB saved from base APK), `WhisperCppBridge.kt`, `WhisperPackManager.kt`, `whisper-jni/`, and `scripts/build-whisper-android.*`.
- Keep bundled `SenseVoiceSmall INT8` (`assets/sensevoice-ko/`), Blood native core (`libmalnote_core.so` / `bsqlite`), and `CAM++` Diarization-First pipeline intact.
- Replace `WhisperPackManager` with a unified `AsrModelPackManager` supporting both `COHERE_NANO` (`555,294,343` bytes across 5 files) and `QWEN3_ASR` (`987,015,347` bytes across 6 files including `tokenizer/` subdirectory) under `filesDir/models/`.
- Use a single lazy `OfflineRecognizer` slot in `TinyAsrEngine` guarded by `initMutex`, releasing the previous recognizer when switching `AsrModelMode` to keep RAM bounded.
- Split any single speaker turn longer than 25s into silence-aligned sub-slices (via Blood/JVM `findSplitPoints`) so `Cohere 2.0 Nano` never exceeds its 35s window.
- Coerce legacy `HIGH_PRECISION_WHISPER` preference safely to `FAST_SENSEVOICE`.

## Consequences
- Base APK shrinks by ~37 MB (no `libwhisper_jni.so`).
- Users choose among 3 offline Korean ASR engines (`SenseVoice` | `Cohere 2.0` | `Qwen3-ASR`), all sharing `CAM++` Diarization-First speaker attribution.
- Both new high-precision packs keep full ITN/digit quality without adding any new native `.so` libraries.
