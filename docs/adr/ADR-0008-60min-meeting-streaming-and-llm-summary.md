# ADR-0008: 60-Minute Meeting Pro Pipeline (Crash-Safe WAV + Progressive SenseVoice + Kanana-nano Map-Reduce Summary)

## Status
Accepted (v2.7.0)

## Context
Founder tested `v2.6.0` on Galaxy Z Fold 6 and confirmed:
- `SenseVoice` is fast and accurate for Korean speech (including numbers).
- `Kanana-2-o-1.3b` ASR is too slow for long real-world recordings.
- For **60-minute meetings**, the Founder needs: (1) crash-safe recording with **live captions** and **1–3s completion** when stopping a 60-minute meeting, (2) **one-tap `CAM++` speaker separation** without OOM, and (3) **offline structured meeting minutes** via a lightweight Korean text LLM (`Kanana-nano-2.1B-Instruct`, Q4_K_M ~1.30 GB, Apache-2.0) using Map-Reduce so long transcripts are never truncated.

## Decision
1. **Remove slow Kanana ASR**: delete `libkanana_jni.so`, `KananaAsrBridge.kt`, `AsrModelPackManager.kt`, `kanana-jni/`, and `scripts/build-kanana-android.sh`. `SenseVoiceSmall INT8` becomes the single fast bundled ASR engine.
2. **Crash-safe 16kHz PCM WAV recording (`AudioRecord`)**: replace `MediaRecorder` with `AudioRecord` + periodic 44-byte RIFF header patching every ~4s, `PARTIAL_WAKE_LOCK` in `RecordingForegroundService` (4h safety timeout), and `AudioFocus` auto-pause on incoming calls.
3. **Live captions & progressive background transcription**: emit ~0.5s 16kHz float chunks via `pcmChunks: SharedFlow<FloatArray>`; update live caption preview every ~3.5s and commit finalized `SenseVoice` segments every ~20s during recording so stopping a 60-min meeting finishes in 1–3s.
4. **OOM-free streaming decoding & 5-minute windowed `CAM++` diarization**: add `AudioDecoder16k.decodeChunked16kMonoFloat` (WAV direct stream ~3 MB heap; `MediaCodec` streaming <=15 MB heap) and `TinyAsrEngine.diarizeFileWindowed` (5-min windows).
5. **Offline Map-Reduce meeting minutes (`Kanana-nano-2.1B-Instruct` via `libmalnote_llm_jni.so`)**: text-only `llama.cpp` JNI (`n_ctx=4096`), `LlmPackManager` (resume-friendly `.part` download, `1,393,493,664` bytes), `MeetingSummaryEngine` (1-pass `<=2500` chars, Map-Reduce `2200`-char chunks for 60-min meetings), and standalone `NoteSummaryStore` (`malnote_summaries.db`, zero changes to Blood `bsqlite` `malnote.db`).

## Consequences
- 60-minute meetings survive crashes/calls, consume ~15 MB peak heap instead of ~700 MB, finish transcription in ~1–3s on stop, and generate structured Korean minutes (`제목`, `핵심 요약`, `주요 결정사항`, `할 일 및 일정`) 100% offline.
- `SenseVoice` is released before loading `Kanana-nano-2.1B`, and the LLM is released right after generating minutes to protect RAM.
