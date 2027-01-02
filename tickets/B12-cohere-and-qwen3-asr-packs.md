# B12: Replace BatiSay/whisper.cpp with Cohere 2.0 Nano & Qwen3-ASR 0.6B Packs

- **Status**: Done (`v2.5.0`, `versionCode = 13`)
- **ADR**: `docs/adr/ADR-0006-cohere-nano-and-qwen3-asr.md`

## Checklist
1. Remove superseded `whisper.cpp` JNI bridge, `WhisperPackManager`, `libwhisper_jni.so` (`arm64-v8a` & `x86_64`), `whisper-jni/`, and build scripts (~37 MB base APK savings).
2. Update `AsrModelMode` to 3 engines: `FAST_SENSEVOICE("SenseVoice")`, `COHERE_NANO("Cohere 2.0")`, `QWEN3_ASR("Qwen3-ASR")`.
3. Implement unified `AsrModelPackManager.kt` supporting multi-file `.part` resume-friendly download, nested `tokenizer/` directory, atomic rename, cancellation, integrity validation, and deletion + JVM unit tests (`AsrModelPackManagerTest.kt`).
4. Update `TinyAsrEngine.kt` with single active `OfflineRecognizer` slot switching cleanly across SenseVoice / Cohere 2.0 Nano / Qwen3-ASR 0.6B while preserving `CAM++` Diarization-First and <=25s turn chunking.
5. Update `MalNoteViewModel.kt` and `MalNoteApp.kt` Settings `음성인식 엔진` card with 3-way segmented capsule and 2 compact pack rows (`Cohere 2.0 Nano`, `Qwen3-ASR 0.6B`), preserving `화자 구분 (CAM++)` toggle and `화자 수` selector.
6. Bump `v2.5.0` (`versionCode = 13`), run `testDebugUnitTest assembleDebug`, verify shrunk APK & live emulator Settings UI (`FATAL_COUNT=0`), commit/push, create GitHub Release (prune 5/5), and sync to Google Drive.
