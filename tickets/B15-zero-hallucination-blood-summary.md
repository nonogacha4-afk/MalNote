# B15: Zero-Hallucination Blood Summary Core (`v2.8.0`, `versionCode = 16`)

- **Status**: Done (`v2.8.0`, `versionCode = 16`, Blood `core_version = 20800`)
- **ADR**: `docs/adr/ADR-0009-blood-summary-core-and-grounding-guard.md`

## Checklist
1. Live-verify extractive few-shot Korean prompt against real `kanana-nano-2.1b-instruct.Q4_K_M.gguf` via host `llama.cpp` (Case A casual note & Case B real meeting).
2. Implement `blood-core/summary.blood` (`split_transcript_for_summary`, `build_summary_prompt`, `extract_suggested_title`, `verify_summary_grounding`), expose in `ffi.blood`, bump `core_version = 20800`, pass `blood check`, `blood test`, C-ABI smoke, and rebuild `libmalnote_core.so` / `libmalnote_jni.so`.
3. Update `llm-jni/malnote_llm_jni.cpp` (`kRepeatPenalty = 1.08f`) and rebuild `libmalnote_llm_jni.so`.
4. Wire `BloodNativeBridge` into `MeetingSummaryEngine` with identical JVM fallback + automatic grounding firewall on single-pass and Map-Reduce outputs.
5. Expand `MeetingSummaryEngineTest.kt` for hallucination filtering & grounded preservation.
6. Bump `v2.8.0` (`versionCode = 16`), run unit tests + APK verification, clean WSL2 `/tmp/*`, commit/push, release `v2.8.0-debug` (prune 5/5), and attempt Google Drive sync.
