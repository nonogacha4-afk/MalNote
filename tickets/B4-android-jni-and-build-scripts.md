# Ticket B4: Android JNI Bridge & Reproducible Build Scripts

- **Status**: Done
- **Blocked By**: B3
- **Blocks**: B5

## Acceptance Criteria
1. Implement `blood-core/jni/malnote_jni.c` bridging `com.malnote.app.bridge.BloodNativeBridge` to `malnote_core.h` with automatic buffer-grow retry on `malnote_dispatch_json`.
2. Add `scripts/build-blood-android.sh` and `scripts/build-blood-android.ps1` producing `app/src/main/jniLibs/arm64-v8a/libmalnote_core.so` and `libmalnote_jni.so`.
3. `readelf -h` confirms both `.so` libraries are valid `ELF64 AArch64` shared objects.
