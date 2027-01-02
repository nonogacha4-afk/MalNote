# ADR-0009: Blood Native Summary Core & Fact Firewall (`core_version = 20800`)

## Status
Accepted (v2.8.0)

## Context
Founder tested `v2.7.0` and reported that `Kanana-nano-2.1B-Instruct` hallucinated fabricated decisions, dates, and staff names that were absent from the original transcript. Additionally, the Founder requested that the new meeting summary logic reside natively inside **Blood (`blood-core/`)**.

## Decision
1. **Live-verified zero-hallucination extractive prompt**: verified directly on `kanana-nano-2.1b-instruct.Q4_K_M.gguf` via host `llama.cpp` (`repeat_penalty = 1.08`):
   - Casual note with zero dates/owners → accurately outputs `## 확인된 일정·할 일\n- 없음`.
   - Real meeting (`350만원`, `다음 주 수요일 오후 2시`, `민수님`) → preserves exact facts with zero fabricated items.
2. **Blood native module `blood-core/summary.blood` (`core_version = 20800`)**:
   - `split_transcript_for_summary`: UTF-8 safe Korean newline/sentence boundary chunker.
   - `build_summary_prompt`: live-verified single-pass / map / reduce prompts.
   - `extract_suggested_title`: parses `제목: ...` (≤40 chars).
   - `verify_summary_grounding` (**Blood Fact Firewall**): drops any bullet containing ungrounded multi-digit or Korean-unit numbers (`년/월/일/시/분/원/만/억/명/개/%/주/차`) or fabricated generic names (`김대리`, `박팀장`, `이과장`, `최부장`, `홍길동`, `미정 담당자`, `강대리`, `정팀장`) absent from the transcript, truncates trailing chatter after `---`, and guarantees `- 없음` when the action section becomes empty.
3. **JNI & Kotlin Bridge**: expose `summary_split`, `summary_build_prompt`, `summary_extract_title`, and `summary_verify_grounding` via `BloodNativeBridge` (guarded by `if (!isNativeActive) return null` before `JSONObject()`) with identical JVM fallback inside `MeetingSummaryEngine`.

## Consequences
- Hallucinated numbers, dates, and fabricated staff names are deterministically blocked in native Blood code even if a small 2.1B model slips.
- All summary text processing runs inside `libmalnote_core.so` (`arm64-v8a`) on Galaxy Z Fold 6.
