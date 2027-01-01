# Ticket B10: `batiai/batisay-ko-turbo` via `whisper.cpp` JNI (`arm64-v8a` + `x86_64`)

- **Status**: Done
- **Blocked By**: B8
- **Blocks**: None

## Acceptance Criteria
1. Cross-compile `ggml-org/whisper.cpp` with `whisper-jni/whisper_jni.c` into `libwhisper_jni.so` for both `arm64-v8a` and `x86_64`.
2. Implement `WhisperCppBridge.kt` and switch `WhisperPackManager.kt` to single-file `ggml-batisay-ko-turbo-q5_0.bin` (~547 MB).
3. Wire into `TinyAsrEngine.kt` (`고정밀 (BatiSay)`) and verify `v2.3.0` builds, tests pass, emulator runs cleanly (`FATAL_COUNT=0`), GitHub release pruned 5/5, and synced to Google Drive.
