# 07: Optional On-Device Korean Analysis LLM Pack

**What to build:** Add an optional in-app downloadable offline Korean SLM pack (`Kanana Nano 2.1B` or `Qwen 3 1.7B` INT4, `Apache-2.0`) providing 100% offline 3-line summary, automatic note title suggestion, and action-item extraction inside `VoiceNote` detail view.

**Blocked by:** 06

**Status:** ready-for-agent

- [ ] Model pack downloads on user demand with live MB/speed progress, cancel, and clean memory release after inference
- [ ] Generates structured Korean 3-line summary, suggested title, and extracted action items strictly offline
- [ ] Works seamlessly with zero crashes on devices that choose not to download the pack
