# 04: Bundled 36MB Korean TinyASR Hybrid Engine

**What to build:** Embed the `Apache-2.0` Korean `TinyASR` (`36MB`) model inside the APK and wire the real `AsrEngine` implementation with hybrid timing: live streaming captions while screen stays ON, and fast batch transcription on stop when screen was OFF.

**Blocked by:** 03

**Status:** done

- [x] Works 100% offline in airplane mode immediately after installation (bundled Korean TinyASR INT8 ONNX + sherpa-onnx 2.0.4)
- [x] Finalizes recorded audio with monotonic `TranscriptSegment` timestamps and auto-derived Korean title
- [x] Chunks long recordings in 28-second slices to avoid OOM/ANR on 2h+ audio
- [x] Unit tests verify segment ordering, punctuation/pause splitting, chunk offsets, and fallback (`TranscriptSegmentBuilderTest` 5/5)
