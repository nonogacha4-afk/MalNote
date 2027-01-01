# Ticket B5: Wire Kotlin Bridge, Settings Badge, Verify & Release v2.0.0

- **Status**: Done
- **Blocked By**: B4
- **Blocks**: None

## Acceptance Criteria
1. Add `BloodNativeBridge.kt` and wire it into `NoteSearchEngine`, `TranscriptSegmentBuilder`, `NoteExportFormatter`, `DownloadProgressTracker`, `AppUpdater`, and `MalNoteModels` with exact-parity JVM fallback.
2. Settings sheet displays **`코어 엔진` → `Blood 0.0.30 Native`** (or active runtime status).
3. Bump version to `versionCode = 8`, `versionName = "2.0.0"`.
4. All unit tests (`./gradlew testDebugUnitTest`), `assembleDebug`, APK `.so` packaging check, and emulator smoke test pass (`FATAL_COUNT=0`).
5. Push `v2.0.0-debug` GitHub Release, prune releases to max 5, and sync docs/tickets/APK to Google Drive `Project/MalNote`.
