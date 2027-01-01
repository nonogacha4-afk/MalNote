# Ticket B1: Install Linux Android NDK & Verify Blood `android-arm64` Tracer Bullet

- **Status**: Done
- **Blocked By**: None
- **Blocks**: B2

## Acceptance Criteria
1. Official Linux Android NDK r27c (API 28+) installed in WSL2 `SpannerCG-Local` at `/opt/android-ndk-r27c` with `clang`, `ld.lld`, `sysroot/usr/include`, and `crtbegin_so.o` verified.
2. Minimal `blood-core/` package (`package.blood`, `lib.blood`) passes `blood check` and native `blood test`.
3. `blood build --release --target android-arm64 --emit cdylib --emit-header` produces a valid ARM AArch64 ELF `.so` and C header.
4. Probe whether `x86_64-linux-android` compiles in Blood `v0.0.30` and document result.
