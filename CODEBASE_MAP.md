# CODEBASE_MAP.md — 말노트 (MalNote Android)

> Auto-indexed Line Map (`v0.2.0`, `versionCode = 3`). Refresh after edits with:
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
- `app/src/main/java/com/malnote/app/audio/RecordingForegroundService.kt` (84 L) - RecordingForegroundService(L19), ensureChannel(L52), start(L71), stop(L78)
- `app/src/main/java/com/malnote/app/data/AndroidPlaceResolver.kt` (88 L) - ResolvedPlace(L18), AndroidPlaceResolver(L30), readLastKnownLocation(L67)
- `app/src/main/java/com/malnote/app/data/AppUpdater.kt` (187 L) - ReleaseInfo(L19), AppUpdater(L27), launchApkInstaller(L158), extractSemver(L172), compareSemver(L177)
- `app/src/main/java/com/malnote/app/data/MalNoteDatabaseHelper.kt` (74 L) - MalNoteDatabaseHelper(L7)
- `app/src/main/java/com/malnote/app/data/SqliteNoteSearchRepository.kt` (283 L) - SqliteNoteSearchRepository(L22), observePlaceAliases(L45), getPlaceAliasesSnapshot(L47), refreshCaches(L211), loadSegmentsSync(L260)
- `app/src/main/java/com/malnote/app/domain/DownloadProgressTracker.kt` (66 L) - DownloadProgressSnapshot(L9), DownloadProgressTracker(L25), computeRate(L31), formatBytesMb(L36), formatSpeed(L41), formatProgressLabel(L50), validateDownloadedApk(L61)
- `app/src/main/java/com/malnote/app/domain/MalNoteModels.kt` (90 L) - MalNoteTab(L3), TimeOfDayBucket(L9), fromHour(L16), PlaceAlias(L28), TranscriptSegment(L36), NoteSource(L44), VoiceNote(L49), NoteSearchFilter(L63), TimestampFormatter(L78), formatMs(L79)
- `app/src/main/java/com/malnote/app/domain/MalNoteSeams.kt` (72 L) - AsrEngine(L10), streamLiveCaptions(L13), release(L14), PlaceResolver(L21), PlaceSummary(L25), NoteSearchRepository(L34), observeNotes(L35), observeDayCounts(L36), observePlaces(L37), observeSegments(L38), AudioSessionPhase(L45), AudioSessionState(L53), AudioSessionController(L65)
- `app/src/main/java/com/malnote/app/domain/NoteSearchEngine.kt` (108 L) - NoteSearchEngine(L15), matches(L19), filterAndSort(L53), computeDayCounts(L59), summarizePlaces(L75), haversineMeters(L86), matchPlaceAlias(L95)
- `app/src/main/java/com/malnote/app/MainActivity.kt` (20 L) - MainActivity(L10)
- `app/src/main/java/com/malnote/app/ui/components/AppleMotionComponents.kt` (228 L) - ApplePressSurface(L53), MalNoteFloatingDock(L94), DockTabItem(L182)
- `app/src/main/java/com/malnote/app/ui/MalNoteApp.kt` (677 L) - MalNoteApp(L87), hasMicPermission(L114), hasLocationPermission(L117), requestPermissionsAndRecord(L139), MalNoteSettingsSheet(L485), SheetActionButton(L655)
- `app/src/main/java/com/malnote/app/ui/MalNoteViewModel.kt` (469 L) - UpdateUiState(L47), Idle(L48), Checking(L49), UpToDate(L50), Available(L51), Downloading(L52), ReadyToInstall(L53), Error(L54), DateRangePreset(L57), MalNoteViewModel(L65), selectTab(L137), clearToast(L141), setSearchQuery(L145), selectDatePreset(L149), selectPlaceFilter(L172), jumpToPlaceInNotes(L178), selectTimeOfDayFilter(L184), resetFilters(L190), stepCalendarMonth(L195), selectCalendarDay(L201), openNoteDetail(L205), closeNoteDetail(L209), startRecordingSession(L213), pauseRecording(L226), resumeRecording(L227), discardRecording(L229), stopAndSaveRecording(L234), togglePlayNote(L281), playNoteAt(L292), seekPlayback(L298), skipPlaybackBy(L304), updateNoteMeta(L311), updateSegmentText(L318), addMemoSegment(L325), deleteNote(L333), registerCurrentPlaceAlias(L346), deletePlaceAlias(L370), copyNoteText(L377), shareNoteText(L384), buildExportText(L394), checkForUpdate(L405), startUpdateDownload(L427), cancelUpdateDownload(L457), installApk(L461)
- `app/src/main/java/com/malnote/app/ui/screens/CalendarAndPlacesUi.kt` (459 L) - CalendarTabContent(L61), PlacesTabContent(L251)
- `app/src/main/java/com/malnote/app/ui/screens/NotesAndDetailUi.kt` (999 L) - NotesTabContent(L88), VoiceNoteCard(L328), MiniWaveAccent(L473), EmptyNotesCard(L494), NoteDetailSheet(L559), DetailBottomAction(L897), FilterChipButton(L923), SmallSelectPill(L957), buildHighlightedText(L979)
- `app/src/main/java/com/malnote/app/ui/screens/RecordingSheetUi.kt` (314 L) - LiveRecordingSheet(L53), LiveWaveformCanvas(L290)
- `app/src/main/java/com/malnote/app/ui/theme/MalNoteTheme.kt` (134 L) - MalNoteColors(L18), MalNoteSprings(L70), MalNoteTheme(L104)

## Unit Tests
- `app/src/test/java/com/malnote/app/AppUpdaterTest.kt` (81 L) - AppUpdaterTest(L11), extractSemver_parsesTaggedAndPreReleaseVersions(L14), compareSemver_comparesMajorMinorPatchAccurately(L21), extractThenCompare_ordersGithubReleaseTags(L29), computeRate_handlesZeroOrNegativeElapsedSafely(L36), formatSpeed_distinguishesKbAndMbPerSec(L44), formatProgressLabel_includesPercentSizeAndSpeedWhenKnown(L51), formatProgressLabel_fallsBackCleanlyWhenTotalUnknown(L63), validateDownloadedApk_rejectsEmptyOrTruncatedFiles(L75)
- `app/src/test/java/com/malnote/app/DomainModelsTest.kt` (46 L) - DomainModelsTest(L11), timeOfDayBucket_mapsAllHoursAndNormalizesOutOfRange(L14), timestampFormatter_formatsSubHourAndMultiHourAndClampsNegative(L28), noteSearchFilter_detectsAnyActiveFilterAccurately(L36)
- `app/src/test/java/com/malnote/app/NoteSearchEngineTest.kt` (130 L) - NoteSearchEngineTest(L17), millis(L21), sampleNotes(L24), matches_findsKoreanSubstringsInsideCompounds(L58), matches_supportsMultiTokenAndCompoundFilters(L66), filterAndSort_ordersNewestFirst(L80), computeDayCounts_aggregatesPerDayWithinSelectedMonth(L86), summarizePlaces_groupsByPlaceAndSortsByCountThenRecency(L93), haversineMeters_returnsAccurateShortDistance(L111), matchPlaceAlias_returnsNearestAliasWithin150Meters(L118)
