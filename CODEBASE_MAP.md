# CODEBASE_MAP.md — 말노트 (MalNote Android)

> Auto-indexed Line Map (`v0.1.1`, `versionCode = 2`). Refresh after edits with:
> `powershell -ExecutionPolicy Bypass -File scripts/update-map.ps1`

## Docs, Config & Scripts
- `DESIGN.md` — Apple Design System tokens, springs, translucent dock, optical typography
- `GLOSSARY.md` — Shared domain vocabulary
- `SPEC.md` — Full v1.0 specification & 4-seam testing contract
- `docs/adr/` — Architecture Decision Records (ADR-0001)
- `tickets/` — Tracer-bullet vertical slice tickets (01..07)
- `scripts/gdrive-folders.json` — Google Drive `Project/MalNote` folder IDs
- `scripts/sync-to-gdrive.ps1` — Sync docs, tickets, map, and optional APK to Google Drive

## App Sources
- `app/src/main/java/com/malnote/app/data/AppUpdater.kt` (187 L) - ReleaseInfo(L19), AppUpdater(L27), launchApkInstaller(L158), extractSemver(L172), compareSemver(L177)
- `app/src/main/java/com/malnote/app/domain/DownloadProgressTracker.kt` (66 L) - DownloadProgressSnapshot(L9), DownloadProgressTracker(L25), computeRate(L31), formatBytesMb(L36), formatSpeed(L41), formatProgressLabel(L50), validateDownloadedApk(L61)
- `app/src/main/java/com/malnote/app/domain/MalNoteModels.kt` (90 L) - MalNoteTab(L3), TimeOfDayBucket(L9), fromHour(L16), PlaceAlias(L28), TranscriptSegment(L36), NoteSource(L44), VoiceNote(L49), NoteSearchFilter(L63), TimestampFormatter(L78), formatMs(L79)
- `app/src/main/java/com/malnote/app/domain/MalNoteSeams.kt` (72 L) - AsrEngine(L10), streamLiveCaptions(L13), release(L14), PlaceResolver(L21), PlaceSummary(L25), NoteSearchRepository(L34), observeNotes(L35), observeDayCounts(L36), observePlaces(L37), observeSegments(L38), AudioSessionPhase(L45), AudioSessionState(L53), AudioSessionController(L65)
- `app/src/main/java/com/malnote/app/MainActivity.kt` (20 L) - MainActivity(L10)
- `app/src/main/java/com/malnote/app/ui/components/AppleMotionComponents.kt` (228 L) - ApplePressSurface(L53), MalNoteFloatingDock(L94), DockTabItem(L182)
- `app/src/main/java/com/malnote/app/ui/MalNoteApp.kt` (928 L) - Idle(L91), Checking(L92), UpToDate(L93), Available(L94), Downloading(L95), ReadyToInstall(L96), Error(L97), MalNoteApp(L101), checkForUpdate(L115), startDownload(L136), cancelDownload(L163), NotesTabShell(L372), FilterChipPill(L515), CalendarTabShell(L555), PlacesTabShell(L581), MalNoteSettingsSheet(L607), SheetActionButton(L846), RecordingPreviewSheet(L871)
- `app/src/main/java/com/malnote/app/ui/theme/MalNoteTheme.kt` (134 L) - MalNoteColors(L18), MalNoteSprings(L70), MalNoteTheme(L104)

## Unit Tests
- `app/src/test/java/com/malnote/app/AppUpdaterTest.kt` (81 L) - AppUpdaterTest(L11), extractSemver_parsesTaggedAndPreReleaseVersions(L14), compareSemver_comparesMajorMinorPatchAccurately(L21), extractThenCompare_ordersGithubReleaseTags(L29), computeRate_handlesZeroOrNegativeElapsedSafely(L36), formatSpeed_distinguishesKbAndMbPerSec(L44), formatProgressLabel_includesPercentSizeAndSpeedWhenKnown(L51), formatProgressLabel_fallsBackCleanlyWhenTotalUnknown(L63), validateDownloadedApk_rejectsEmptyOrTruncatedFiles(L75)
- `app/src/test/java/com/malnote/app/DomainModelsTest.kt` (46 L) - DomainModelsTest(L11), timeOfDayBucket_mapsAllHoursAndNormalizesOutOfRange(L14), timestampFormatter_formatsSubHourAndMultiHourAndClampsNegative(L28), noteSearchFilter_detectsAnyActiveFilterAccurately(L36)
