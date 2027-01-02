# B14: 60-Minute Meeting Pro Pipeline (`v2.7.0`, `versionCode = 15`)

- **Status**: Done (`v2.7.0`, `versionCode = 15`)
- **ADR**: `docs/adr/ADR-0008-60min-meeting-streaming-and-llm-summary.md`

## Checklist
1. Remove slow Kanana ASR (`KananaAsrBridge.kt`, `AsrModelPackManager.kt`, `libkanana_jni.so`, `kanana-jni/`, `scripts/build-kanana-android.sh`).
2. Cross-compile text-only `libmalnote_llm_jni.so` (`arm64-v8a`) via `scripts/build-llm-android.sh` (`llama.cpp` static, NDK r27c).
3. Upgrade `RecordingForegroundService` (`WAKE_LOCK`), `AndroidAudioSessionController` (`AudioRecord` crash-safe 16kHz WAV + `AudioFocus` auto-pause + `pcmChunks`), `AudioDecoder16k.decodeChunked16kMonoFloat`, and `TinyAsrEngine` (`transcribePcmSlice` + `diarizeFileWindowed`).
4. Implement `LocalLlmBridge.kt`, `LlmPackManager.kt`, `MeetingSummaryEngine.kt` (Map-Reduce), `NoteSummaryStore.kt` + unit tests (`LlmPackManagerTest.kt`, `MeetingSummaryEngineTest.kt`).
5. Wire live captions in `RecordingSheetUi.kt`, `전체 녹취 | 회의록 요약` + one-tap `화자 분리` in `NotesAndDetailUi.kt`, `AI 회의록 정리 모델` in `MalNoteApp.kt`, and progressive pipeline in `MalNoteViewModel.kt`.
6. Bump `v2.7.0` (`versionCode = 15`), run tests + APK audit + live emulator screenshots (`mn_v270_settings.png`, `mn_v270_detail.png`, `FATAL_COUNT=0`), commit/push, release `v2.7.0-debug` (prune 5/5), and attempt Google Drive sync.
