# Ticket B3: Blood C-ABI `@export` Layer & JSON Dispatcher

- **Status**: Done
- **Blocked By**: B2
- **Blocks**: B4

## Acceptance Criteria
1. Implement `blood-core/ffi.blood` exporting scalar functions and `malnote_dispatch_json` covering all 15 ops defined in `SPEC-BLOOD.md`.
2. Caller-allocated buffer contract returns `-needed_bytes` when output buffer is too small, `>= 0` written bytes on success, and `-1` on malformed JSON/unknown op.
3. Verified on Linux x64 via `blood-core/jni/test_c_abi.c` linked directly against `libmalnote_core.so`.
