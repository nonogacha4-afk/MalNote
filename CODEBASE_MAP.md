# CODEBASE_MAP.md — 말노트 (MalNote Android)

> Auto-indexed Line Map (`v2.0.0`, `versionCode = 8`). Refresh after edits with:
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
- `app/src/main/java/com/malnote/app/audio/AudioImportHelper.kt` (96 L) - ImportedAudioFile(L14), AudioImportHelper(L25), readDurationMs(L85)
- `app/src/main/java/com/malnote/app/audio/RecordingForegroundService.kt` (84 L) - RecordingForegroundService(L19), ensureChannel(L52), start(L71), stop(L78)
- `app/src/main/java/com/malnote/app/audio/TinyAsrEngine.kt` (127 L) - TinyAsrEngine(L28)
- `app/src/main/java/com/malnote/app/bridge/BloodNativeBridge.kt` (288 L) - BloodNativeBridge(L18), dispatch(L56), timeOfDayFromHour(L67), haversineMeters(L70), validateDownloadedApk(L73), computeRate(L76), formatMs(L79), formatStorageMb(L82), extractSemver(L85), compareSemver(L88), formatProgressLabel(L92), stripAudioExtension(L101), parseDateMillisFromFileName(L105), deriveAutoTitle(L115), buildSegments(L123), formatPlainText(L157), formatMarkdown(L168), matchPlaceAliasIndex(L179), filterNoteIds(L203), computeDayCounts(L222), summarizePlaces(L242), noteToJson(L264), notesToJson(L274), segmentsToJson(L277)
- `app/src/main/java/com/malnote/app/data/AndroidPlaceResolver.kt` (88 L) - ResolvedPlace(L18), AndroidPlaceResolver(L30), readLastKnownLocation(L67)
- `app/src/main/java/com/malnote/app/data/AppUpdater.kt` (189 L) - ReleaseInfo(L19), AppUpdater(L27), launchApkInstaller(L158), extractSemver(L172), compareSemver(L178)
- `app/src/main/java/com/malnote/app/data/MalNoteDatabaseHelper.kt` (74 L) - MalNoteDatabaseHelper(L7)
- `app/src/main/java/com/malnote/app/data/SqliteNoteSearchRepository.kt` (317 L) - SqliteNoteSearchRepository(L22), observePlaceAliases(L45), getPlaceAliasesSnapshot(L47), refreshCaches(L245), loadSegmentsSync(L294)
- `app/src/main/java/com/malnote/app/domain/DownloadProgressTracker.kt` (71 L) - DownloadProgressSnapshot(L9), DownloadProgressTracker(L25), computeRate(L31), formatBytesMb(L37), formatSpeed(L42), formatProgressLabel(L51), validateDownloadedApk(L65)
- `app/src/main/java/com/malnote/app/domain/MalNoteModels.kt` (118 L) - MalNoteTab(L3), TimeOfDayBucket(L9), fromHour(L16), PlaceAlias(L31), TranscriptSegment(L39), NoteSource(L47), VoiceNote(L52), NoteSearchFilter(L66), TimestampFormatter(L81), formatMs(L82), ThemePreference(L96), StorageStatsHelper(L102), formatStorageMb(L106), findAudioFilesOlderThan(L116)
- `app/src/main/java/com/malnote/app/domain/MalNoteSeams.kt` (72 L) - AsrEngine(L10), streamLiveCaptions(L13), release(L14), PlaceResolver(L21), PlaceSummary(L25), NoteSearchRepository(L34), observeNotes(L35), observeDayCounts(L36), observePlaces(L37), observeSegments(L38), AudioSessionPhase(L45), AudioSessionState(L53), AudioSessionController(L65)
- `app/src/main/java/com/malnote/app/domain/NoteExportFormatter.kt` (120 L) - NoteExportFormatter(L13), formatPlainText(L20), formatMarkdown(L47), stripAudioExtension(L75), parseDateMillisFromFileName(L83), toEpochSafely(L109)
- `app/src/main/java/com/malnote/app/domain/NoteSearchEngine.kt` (123 L) - NoteSearchEngine(L15), matches(L19), filterAndSort(L53), computeDayCounts(L64), summarizePlaces(L84), haversineMeters(L97), matchPlaceAlias(L107)
- `app/src/main/java/com/malnote/app/domain/TranscriptSegmentBuilder.kt` (101 L) - TranscriptSegmentBuilder(L7), buildSegments(L14), flush(L38), deriveAutoTitle(L86)
- `app/src/main/java/com/malnote/app/MainActivity.kt` (26 L) - MainActivity(L14)
- `app/src/main/java/com/malnote/app/ui/components/AppleMotionComponents.kt` (245 L) - ApplePressSurface(L56), MalNoteFloatingDock(L97), DockTabItem(L194)
- `app/src/main/java/com/malnote/app/ui/MalNoteApp.kt` (926 L) - MalNoteApp(L98), hasMicPermission(L138), hasLocationPermission(L141), requestPermissionsAndRecord(L163), MalNoteSettingsSheet(L609), SheetActionButton(L904)
- `app/src/main/java/com/malnote/app/ui/MalNoteViewModel.kt` (618 L) - UpdateUiState(L54), Idle(L55), Checking(L56), UpToDate(L57), Available(L58), Downloading(L59), ReadyToInstall(L60), Error(L61), DateRangePreset(L64), MalNoteViewModel(L72), setThemePreference(L160), refreshAudioStorageBytes(L165), cleanupAudioOlderThanDays(L177), selectTab(L197), clearToast(L201), setSearchQuery(L205), selectDatePreset(L209), selectPlaceFilter(L232), jumpToPlaceInNotes(L238), selectTimeOfDayFilter(L244), resetFilters(L250), stepCalendarMonth(L255), selectCalendarDay(L261), openNoteDetail(L265), closeNoteDetail(L269), startRecordingSession(L273), pauseRecording(L286), resumeRecording(L287), discardRecording(L289), stopAndSaveRecording(L294), retranscribeNote(L343), importAudioUri(L349), transcribeNoteInternal(L388), togglePlayNote(L428), playNoteAt(L439), seekPlayback(L445), skipPlaybackBy(L451), updateNoteMeta(L458), updateSegmentText(L465), addMemoSegment(L472), deleteNote(L480), registerCurrentPlaceAlias(L494), deletePlaceAlias(L518), copyNoteText(L525), shareNoteText(L532), checkForUpdate(L553), startUpdateDownload(L575), cancelUpdateDownload(L605), installApk(L609)
- `app/src/main/java/com/malnote/app/ui/screens/CalendarAndPlacesUi.kt` (459 L) - CalendarTabContent(L61), PlacesTabContent(L251)
- `app/src/main/java/com/malnote/app/ui/screens/NotesAndDetailUi.kt` (1134 L) - NotesTabContent(L91), VoiceNoteCard(L335), MiniWaveAccent(L519), EmptyNotesCard(L540), NoteDetailSheet(L624), DetailBottomAction(L1032), FilterChipButton(L1058), SmallSelectPill(L1092), buildHighlightedText(L1114)
- `app/src/main/java/com/malnote/app/ui/screens/RecordingSheetUi.kt` (314 L) - LiveRecordingSheet(L53), LiveWaveformCanvas(L290)
- `app/src/main/java/com/malnote/app/ui/theme/MalNoteTheme.kt` (157 L) - MalNoteColors(L22), MalNoteSprings(L75), MalNoteTheme(L109)

## Unit Tests
- `app/src/test/java/com/malnote/app/AppUpdaterTest.kt` (81 L) - AppUpdaterTest(L11), extractSemver_parsesTaggedAndPreReleaseVersions(L14), compareSemver_comparesMajorMinorPatchAccurately(L21), extractThenCompare_ordersGithubReleaseTags(L29), computeRate_handlesZeroOrNegativeElapsedSafely(L36), formatSpeed_distinguishesKbAndMbPerSec(L44), formatProgressLabel_includesPercentSizeAndSpeedWhenKnown(L51), formatProgressLabel_fallsBackCleanlyWhenTotalUnknown(L63), validateDownloadedApk_rejectsEmptyOrTruncatedFiles(L75)
- `app/src/test/java/com/malnote/app/DomainModelsTest.kt` (74 L) - DomainModelsTest(L14), timeOfDayBucket_mapsAllHoursAndNormalizesOutOfRange(L17), timestampFormatter_formatsSubHourAndMultiHourAndClampsNegative(L31), noteSearchFilter_detectsAnyActiveFilterAccurately(L39), themePreference_exposesKoreanLabelsInExpectedOrder(L51), storageStatsHelper_formatsZeroKbAndMbAccurately(L56), storageStatsHelper_findsOnlyNotesOlderThanCutoffWithAudioPath(L64)
- `app/src/test/java/com/malnote/app/NoteExportFormatterTest.kt` (95 L) - NoteExportFormatterTest(L17), sampleNote(L21), formatPlainText_includesHeaderAndTimestampedSegments(L34), formatMarkdown_formatsTitleBlockquoteAndBulletTimestamps(L47), formatMarkdown_fallsBackToTranscriptTextWhenSegmentsEmpty(L58), stripAudioExtension_removesLastExtensionSafely(L64), parseDateMillisFromFileName_parsesGalaxy6DigitAnd8DigitPatterns(L71), parseDateMillisFromFileName_returnsNullForNonDateOrInvalidDates(L91)
- `app/src/test/java/com/malnote/app/NoteSearchEngineTest.kt` (130 L) - NoteSearchEngineTest(L17), millis(L21), sampleNotes(L24), matches_findsKoreanSubstringsInsideCompounds(L58), matches_supportsMultiTokenAndCompoundFilters(L66), filterAndSort_ordersNewestFirst(L80), computeDayCounts_aggregatesPerDayWithinSelectedMonth(L86), summarizePlaces_groupsByPlaceAndSortsByCountThenRecency(L93), haversineMeters_returnsAccurateShortDistance(L111), matchPlaceAlias_returnsNearestAliasWithin150Meters(L118)
- `app/src/test/java/com/malnote/app/TranscriptSegmentBuilderTest.kt` (62 L) - TranscriptSegmentBuilderTest(L8), buildSegments_joinsSentencePieceTokensAndAppliesChunkOffset(L11), buildSegments_splitsOnPunctuationAndLongSilenceGaps(L22), buildSegments_fallsBackCleanlyWhenTokensEmpty(L35), buildSegments_returnsEmptyWhenBothTokensAndFallbackEmpty(L50), deriveAutoTitle_usesFirstClauseAndTruncatesLongText(L55)
