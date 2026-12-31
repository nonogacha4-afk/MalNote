# 04: Bundled 36MB Korean TinyASR Hybrid Engine

**What to build:** Embed the `Apache-2.0` Korean `TinyASR` (`36MB`) model inside the APK and wire the real `AsrEngine` implementation with hybrid timing: live streaming captions while screen stays ON, and fast batch transcription on stop when screen was OFF.

**Blocked by:** 03

**Status:** ready-for-agent

- [ ] Works 100% offline in airplane mode immediately after installation (no separate model download)
- [ ] Live captions update smoothly during foreground recording and finalize with accurate `TranscriptSegment` timestamps
- [ ] Screen-off long recording batch-transcribes upon stop without OOM or ANR
- [ ] End-to-end contract tests verify segment ordering, monotonic timestamps, and error recovery
