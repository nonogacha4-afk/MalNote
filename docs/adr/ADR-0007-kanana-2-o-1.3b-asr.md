# ADR-0007: Kakao Kanana-2-o-1.3b On-Device Korean ASR (ONNX Encoder + llama.cpp GGUF)

## Status
Accepted (v2.6.0)

## Context
Founder tested `v2.5.0` on a **Galaxy Z Fold 6 (Snapdragon 8 Gen 3, arm64-v8a)** and reported that neither `Cohere 2.0 Nano` nor `Qwen3-ASR 0.6B` met expectations for real Korean speech quality. The Founder specifically requested **Kakao `Kanana-2-o-1.3b`** (`kakaocorp/kanana-2-o-1.3b`), which achieves state-of-the-art Korean CER on Ksponspeech / Korean conversational speech and has a proven Android CPU GGUF port (`JunhoKang/kanana-2-o-1.3b-asr-gguf`).

## Decision
- Replace `Cohere 2.0 Nano` and `Qwen3-ASR 0.6B` optional packs with a single high-precision **`Kanana 2.0`** (`KANANA_2`) pack (~1.08 GB total):
  1. **Audio Encoder (`kanana_audio_encoder.onnx` + `mel_filters.bin`)**: Exported from `audio_pack/weights.pt` (`Kanana2OAudioTower`) to ONNX (opset 17, dynamic length up to `T=3000` / 30s) and executed via the already-bundled `libonnxruntime.so` inside `sherpa-onnx-2.0.4.aar`. Hosted on a non-pruned GitHub Release tag (`kanana-pack-v1`).
  2. **Text Decoder (`decoder.gguf`, Q4_K_M, `946,011,552` bytes)**: Downloaded directly from `JunhoKang/kanana-2-o-1.3b-asr-gguf` and executed via a thin cross-compiled `llama.cpp` JNI library (`app/src/main/jniLibs/arm64-v8a/libkanana_jni.so`), with exact C++ `running_max_log_mel` feature extraction verified against PyTorch `audio_features.py`.
- Keep bundled `SenseVoiceSmall INT8` (`assets/sensevoice-ko/`), Blood native core (`libmalnote_core.so` / `bsqlite`), and `CAM++` Diarization-First pipeline (`<= 25s` silence-aligned turns) intact.
- Use `AsrModelMode` with 2 engines (`SenseVoice` | `Kanana 2.0`), releasing the inactive engine on switch to bound RAM.
- Update `scripts/prune-releases.ps1` to prune ONLY tags matching `^v\d+\.\d+\.\d+-debug$` so `kanana-pack-v1` is never deleted.

## Consequences
- Targets real flagship ARM64 devices (Galaxy Z Fold 6) with Kakao's best-in-class Korean ASR model.
- Zero extra `libonnxruntime.so` bloat (reuses `sherpa-onnx`'s bundled ORT 1.28.2 via `dlopen`).
- Resume-friendly `.part` multi-file downloader supports mixed origins (Hugging Face + GitHub Releases).
