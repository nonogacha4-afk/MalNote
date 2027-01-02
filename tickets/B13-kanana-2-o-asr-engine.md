# B13: Kakao Kanana-2-o-1.3b On-Device Korean ASR (`v2.6.0`)

- **Status**: Done (`v2.6.0`, `versionCode = 14`)
- **Target Device**: Galaxy Z Fold 6 (Snapdragon 8 Gen 3, `arm64-v8a`)
- **ADR**: `docs/adr/ADR-0007-kanana-2-o-1.3b-asr.md`

## Checklist
1. Export `Kanana2OAudioTower` (`audio_pack/weights.pt`) to ONNX (opset 17, dynamic `T <= 3000`) + verify parity vs PyTorch (`max_abs_diff < 1e-3`, `cosine_sim > 0.9999`), quantize/select winning encoder + `mel_filters.bin`.
2. Cross-compile `libkanana_jni.so` (`arm64-v8a`) with NDK r27c + `llama.cpp` + ORT C API (`dlopen("libonnxruntime.so")`), and verify C++ `running_max_log_mel` parity vs PyTorch (`max_abs_diff < 1e-4`).
3. Update `scripts/prune-releases.ps1` to match only `^v\d+\.\d+\.\d+-debug$` and publish `kanana-pack-v1` asset release (`kanana_audio_encoder.onnx`, `mel_filters.bin`).
4. Wire `KANANA_2` into `MalNoteModels.kt`, `AsrModelPackManager.kt`, `KananaAsrBridge.kt`, `TinyAsrEngine.kt`, `MalNoteViewModel.kt`, `MalNoteApp.kt`, and `AsrModelPackManagerTest.kt`.
5. Bump `v2.6.0` (`versionCode = 14`), pass unit tests + APK verification + live emulator Settings check (`FATAL_COUNT=0`), commit/push, release `v2.6.0-debug` (prune 5/5 app releases keeping `kanana-pack-v1`), and sync to Google Drive.
