# Ticket B7: SenseVoiceSmall INT8 Korean ASR & Audio Pipeline Upgrade

- **Status**: Done
- **Blocked By**: B6
- **Blocks**: None

## Acceptance Criteria
1. Replace legacy `asr-ko/` (Zipformer) with `sensevoice-ko/` (`model.int8.onnx` + `tokens.txt`) via `scripts/fetch-tinyasr-deps.ps1`; update `.gitignore`.
2. `AndroidAudioSessionController.kt` records at `16kHz` (`VOICE_RECOGNITION` with `MIC` fallback, `48kbps`).
3. `AudioDecoder16k.kt` applies DC-offset removal, anti-aliased windowed downsampling, RMS normalization, and `computeFrameRms`.
4. `TinyAsrEngine.kt` uses `OfflineSenseVoiceModelConfig(language="ko", useInverseTextNormalization=true, numThreads=4)`, strips `<|...|>` tags, and splits chunks via Blood `find_silence_split_points`.
5. `AudioPipelineTest.kt` passes alongside all existing unit tests; `v2.1.0-debug` verified on emulator (`FATAL_COUNT=0`), released on GitHub (5/5 pruned), and synced to Google Drive.
