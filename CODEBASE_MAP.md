# CODEBASE_MAP.md — 말노트 (MalNote Android)

> Auto-indexed Line Map (`v0.3.0`, `versionCode = 4`). Refresh after edits with:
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
- `app/src/main/java/com/malnote/app/audio/AndroidAudioSessionController.kt` (330 L) - AndroidAudioSessionController(L24), pauseRecording(L101), resumeRecording(L115), discardRecording(L125), togglePausePlayback(L233), release(L278), startMeterLoop(L288), startPlaybackPoll(L307), releaseRecorder(L321)
- `app/src/main/java/com/malnote/app/audio/AudioDecoder16k.kt` (150 L) - AudioDecoder16k(L16), resampleLinear(L136)
- `app/src/main/java/com/malnote/app/audio/RecordingForegroundService.kt` (84 L) - RecordingForegroundService(L19), ensureChannel(L52), start(L71), stop(L78)
- `app/src/main/java/com/malnote/app/audio/TinyAsrEngine.kt` (117 L) - TinyAsrEngine(L26)
- `app/src/main/java/com/malnote/app/data/AndroidPlaceResolver.kt` (88 L) - ResolvedPlace(L18), AndroidPlaceResolver(L30), readLastKnownLocation(L67)
- `app/src/main/java/com/malnote/app/data/AppUpdater.kt` (187 L) - ReleaseInfo(L19), AppUpdater(L27), launchApkInstaller(L158), extractSemver(L172), compareSemver(L177)
- `app/src/main/java/com/malnote/app/data/MalNoteDatabaseHelper.kt` (74 L) - MalNoteDatabaseHelper(L7)
- `app/src/main/java/com/malnote/app/data/SqliteNoteSearchRepository.kt` (317 L) - SqliteNoteSearchRepository(L22), observePlaceAliases(L45), getPlaceAliasesSnapshot(L47), refreshCaches(L245), loadSegmentsSync(L294)
- `app/src/main/java/com/malnote/app/domain/DownloadProgressTracker.kt` (66 L) - DownloadProgressSnapshot(L9), DownloadProgressTracker(L25), computeRate(L31), formatBytesMb(L36), formatSpeed(L41), formatProgressLabel(L50), validateDownloadedApk(L61)
- `app/src/main/java/com/malnote/app/domain/MalNoteModels.kt` (90 L) - MalNoteTab(L3), TimeOfDayBucket(L9), fromHour(L16), PlaceAlias(L28), TranscriptSegment(L36), NoteSource(L44), VoiceNote(L49), NoteSearchFilter(L63), TimestampFormatter(L78), formatMs(L79)
- `app/src/main/java/com/malnote/app/domain/MalNoteSeams.kt` (72 L) - AsrEngine(L10), streamLiveCaptions(L13), release(L14), PlaceResolver(L21), PlaceSummary(L25), NoteSearchRepository(L34), observeNotes(L35), observeDayCounts(L36), observePlaces(L37), observeSegments(L38), AudioSessionPhase(L45), AudioSessionState(L53), AudioSessionController(L65)
- `app/src/main/java/com/malnote/app/domain/NoteSearchEngine.kt` (108 L) - NoteSearchEngine(L15), matches(L19), filterAndSort(L53), computeDayCounts(L59), summarizePlaces(L75), haversineMeters(L86), matchPlaceAlias(L95)
- `app/src/main/java/com/malnote/app/domain/TranscriptSegmentBuilder.kt` (97 L) - TranscriptSegmentBuilder(L7), buildSegments(L14), flush(L35), deriveAutoTitle(L83)
- `app/src/main/java/com/malnote/app/MainActivity.kt` (20 L) - MainActivity(L10)
- `app/src/main/java/com/malnote/app/ui/components/AppleMotionComponents.kt` (245 L) - ApplePressSurface(L56), MalNoteFloatingDock(L97), DockTabItem(L194)
- `app/src/main/java/com/malnote/app/ui/MalNoteApp.kt` (697 L) - MalNoteApp(L88), hasMicPermission(L116), hasLocationPermission(L119), requestPermissionsAndRecord(L141), MalNoteSettingsSheet(L505), SheetActionButton(L675)
- `app/src/main/java/com/malnote/app/ui/MalNoteViewModel.kt` (523 L) - UpdateUiState(L49), Idle(L50), Checking(L51), UpToDate(L52), Available(L53), Downloading(L54), ReadyToInstall(L55), Error(L56), DateRangePreset(L59), MalNoteViewModel(L67), selectTab(L143), clearToast(L147), setSearchQuery(L151), selectDatePreset(L155), selectPlaceFilter(L178), jumpToPlaceInNotes(L184), selectTimeOfDayFilter(L190), resetFilters(L196), stepCalendarMonth(L201), selectCalendarDay(L207), openNoteDetail(L211), closeNoteDetail(L215), startRecordingSession(L219), pauseRecording(L232), resumeRecording(L233), discardRecording(L235), stopAndSaveRecording(L240), retranscribeNote(L288), transcribeNoteInternal(L294), togglePlayNote(L334), playNoteAt(L345), seekPlayback(L351), skipPlaybackBy(L357), updateNoteMeta(L364), updateSegmentText(L371), addMemoSegment(L378), deleteNote(L386), registerCurrentPlaceAlias(L399), deletePlaceAlias(L423), copyNoteText(L430), shareNoteText(L437), buildExportText(L447), checkForUpdate(L458), startUpdateDownload(L480), cancelUpdateDownload(L510), installApk(L514)
- `app/src/main/java/com/malnote/app/ui/screens/CalendarAndPlacesUi.kt` (459 L) - CalendarTabContent(L61), PlacesTabContent(L251)
- `app/src/main/java/com/malnote/app/ui/screens/NotesAndDetailUi.kt` (1052 L) - NotesTabContent(L90), VoiceNoteCard(L332), MiniWaveAccent(L497), EmptyNotesCard(L518), NoteDetailSheet(L583), DetailBottomAction(L950), FilterChipButton(L976), SmallSelectPill(L1010), buildHighlightedText(L1032)
- `app/src/main/java/com/malnote/app/ui/screens/RecordingSheetUi.kt` (314 L) - LiveRecordingSheet(L53), LiveWaveformCanvas(L290)
- `app/src/main/java/com/malnote/app/ui/theme/MalNoteTheme.kt` (134 L) - MalNoteColors(L18), MalNoteSprings(L70), MalNoteTheme(L104)

## Unit Tests
- `app/src/test/java/com/malnote/app/AppUpdaterTest.kt` (81 L) - AppUpdaterTest(L11), extractSemver_parsesTaggedAndPreReleaseVersions(L14), compareSemver_comparesMajorMinorPatchAccurately(L21), extractThenCompare_ordersGithubReleaseTags(L29), computeRate_handlesZeroOrNegativeElapsedSafely(L36), formatSpeed_distinguishesKbAndMbPerSec(L44), formatProgressLabel_includesPercentSizeAndSpeedWhenKnown(L51), formatProgressLabel_fallsBackCleanlyWhenTotalUnknown(L63), validateDownloadedApk_rejectsEmptyOrTruncatedFiles(L75)
- `app/src/test/java/com/malnote/app/DomainModelsTest.kt` (46 L) - DomainModelsTest(L11), timeOfDayBucket_mapsAllHoursAndNormalizesOutOfRange(L14), timestampFormatter_formatsSubHourAndMultiHourAndClampsNegative(L28), noteSearchFilter_detectsAnyActiveFilterAccurately(L36)
- `app/src/test/java/com/malnote/app/NoteSearchEngineTest.kt` (130 L) - NoteSearchEngineTest(L17), millis(L21), sampleNotes(L24), matches_findsKoreanSubstringsInsideCompounds(L58), matches_supportsMultiTokenAndCompoundFilters(L66), filterAndSort_ordersNewestFirst(L80), computeDayCounts_aggregatesPerDayWithinSelectedMonth(L86), summarizePlaces_groupsByPlaceAndSortsByCountThenRecency(L93), haversineMeters_returnsAccurateShortDistance(L111), matchPlaceAlias_returnsNearestAliasWithin150Meters(L118)
- `app/src/test/java/com/malnote/app/TranscriptSegmentBuilderTest.kt` (62 L) - TranscriptSegmentBuilderTest(L8), buildSegments_joinsSentencePieceTokensAndAppliesChunkOffset(L11), buildSegments_splitsOnPunctuationAndLongSilenceGaps(L22), buildSegments_fallsBackCleanlyWhenTokensEmpty(L35), buildSegments_returnsEmptyWhenBothTokensAndFallbackEmpty(L50), deriveAutoTitle_usesFirstClauseAndTruncatesLongText(L55)
