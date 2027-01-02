package com.malnote.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.malnote.app.BuildConfig
import com.malnote.app.data.ReleaseInfo
import com.malnote.app.domain.AsrModelMode
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.SpeakerCountHint
import com.malnote.app.domain.DownloadProgressTracker
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.domain.StorageStatsHelper
import com.malnote.app.domain.ThemePreference
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.components.MalNoteFloatingDock
import com.malnote.app.ui.screens.CalendarTabContent
import com.malnote.app.ui.screens.LiveRecordingSheet
import com.malnote.app.ui.screens.NoteDetailSheet
import com.malnote.app.ui.screens.NotesTabContent
import com.malnote.app.ui.screens.PlacesTabContent
import com.malnote.app.ui.theme.LocalMalNoteColors
import com.malnote.app.ui.theme.LocalReducedMotion
import com.malnote.app.ui.theme.MalNoteSprings
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun MalNoteApp(vm: MalNoteViewModel = viewModel()) {
    val colors = LocalMalNoteColors.current
    val reducedMotion = LocalReducedMotion.current
    val context = LocalContext.current

    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val datePreset by vm.datePreset.collectAsStateWithLifecycle()
    val placeSummaries by vm.placeSummaries.collectAsStateWithLifecycle()
    val placeAliases by vm.placeAliases.collectAsStateWithLifecycle()
    val calendarMonth by vm.calendarMonth.collectAsStateWithLifecycle()
    val selectedCalendarDay by vm.selectedCalendarDay.collectAsStateWithLifecycle()
    val calendarDayCounts by vm.calendarDayCounts.collectAsStateWithLifecycle()
    val activeDetailNoteId by vm.activeDetailNoteId.collectAsStateWithLifecycle()
    val activeNoteSegments by vm.activeNoteSegments.collectAsStateWithLifecycle()
    val audioState by vm.audioState.collectAsStateWithLifecycle()
    val waveform by vm.waveformHistory.collectAsStateWithLifecycle()
    val playbackDurationMs by vm.playbackDurationMs.collectAsStateWithLifecycle()
    val recordingPlace by vm.recordingPlace.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val transcribingNoteIds by vm.transcribingNoteIds.collectAsStateWithLifecycle()
    val themePreference by vm.themePreference.collectAsStateWithLifecycle()
    val audioStorageBytes by vm.audioStorageBytes.collectAsStateWithLifecycle()
    val asrMode by vm.asrMode.collectAsStateWithLifecycle()
    val coherePackState by vm.coherePackState.collectAsStateWithLifecycle()
    val qwen3PackState by vm.qwen3PackState.collectAsStateWithLifecycle()
    val diarizationEnabled by vm.diarizationEnabled.collectAsStateWithLifecycle()
    val speakerCountHint by vm.speakerCountHint.collectAsStateWithLifecycle()

    var isRecordSheetOpen by remember { mutableStateOf(false) }
    var isSettingsSheetOpen by remember { mutableStateOf(false) }
    var pendingAliasName by remember { mutableStateOf<String?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
        }
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission()
        if (micOk) {
            vm.startRecordingSession()
        }
    }

    val aliasLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        pendingAliasName?.let { name ->
            vm.registerCurrentPlaceAlias(name)
            pendingAliasName = null
        }
    }

    fun requestPermissionsAndRecord() {
        val needed = buildList {
            if (!hasMicPermission()) add(Manifest.permission.RECORD_AUDIO)
            if (!hasLocationPermission()) {
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (hasMicPermission()) {
            vm.startRecordingSession()
        } else {
            recordPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    val activeDetailNote = remember(allNotes, activeDetailNoteId) {
        allNotes.firstOrNull { it.id == activeDetailNoteId }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2400L)
            vm.clearToast()
        }
    }

    val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall
    val isAnyRecordingActive = audioState.phase == AudioSessionPhase.RECORDING ||
        (audioState.phase == AudioSessionPhase.PAUSED && audioState.activeAudioPath != null && audioState.activeNoteId == null)

    val statusPadding = WindowInsets.statusBars.asPaddingValues()
    val navPadding = WindowInsets.navigationBars.asPaddingValues()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusPadding.calculateTopPadding())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Apple Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = when (selectedTab) {
                            MalNoteTab.NOTES -> "말노트"
                            MalNoteTab.CALENDAR -> "달력"
                            MalNoteTab.PLACES -> "장소"
                        },
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.inkPrimary
                    )
                    Text(
                        text = when (selectedTab) {
                            MalNoteTab.NOTES -> "총 ${allNotes.size}개 · 온디바이스 보관"
                            MalNoteTab.CALENDAR -> "${calendarMonth.year}년 ${calendarMonth.monthValue}월 기록"
                            MalNoteTab.PLACES -> "등록된 별명 ${placeAliases.size}곳"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.inkSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.accentInteractive,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "오프라인",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary
                            )
                        }
                    }

                    ApplePressSurface(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        pressedScale = 0.92f,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.UploadFile,
                                    contentDescription = "음성 파일 불러오기",
                                    tint = colors.inkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    ApplePressSurface(
                        onClick = { isSettingsSheetOpen = true },
                        pressedScale = 0.92f,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.65f)),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "설정 및 업데이트",
                                        tint = colors.inkPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            if (hasUpdateBadge) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .align(Alignment.TopEnd)
                                        .offset(x = 1.dp, y = (-1).dp)
                                        .clip(CircleShape)
                                        .background(colors.accentRecord)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(MalNoteSprings.default()) togetherWith fadeOut(MalNoteSprings.default())
                },
                modifier = Modifier.weight(1f),
                label = "tab_content"
            ) { tab ->
                when (tab) {
                    MalNoteTab.NOTES -> NotesTabContent(
                        notes = notes,
                        filter = filter,
                        datePreset = datePreset,
                        placeSummaries = placeSummaries,
                        audioState = audioState,
                        transcribingNoteIds = transcribingNoteIds,
                        bottomPadding = navPadding.calculateBottomPadding(),
                        onQueryChange = vm::setSearchQuery,
                        onSelectDatePreset = vm::selectDatePreset,
                        onSelectPlace = vm::selectPlaceFilter,
                        onSelectTimeOfDay = vm::selectTimeOfDayFilter,
                        onResetFilters = vm::resetFilters,
                        onTogglePlayNote = vm::togglePlayNote,
                        onOpenNote = { vm.openNoteDetail(it.id) },
                        onStartRecord = {
                            isRecordSheetOpen = true
                            if (!isAnyRecordingActive) requestPermissionsAndRecord()
                        },
                        onImportFile = { audioPickerLauncher.launch(arrayOf("audio/*")) }
                    )
                    MalNoteTab.CALENDAR -> CalendarTabContent(
                        yearMonth = calendarMonth,
                        selectedDay = selectedCalendarDay,
                        dayCounts = calendarDayCounts,
                        allNotes = allNotes,
                        audioState = audioState,
                        bottomPadding = navPadding.calculateBottomPadding(),
                        onStepMonth = vm::stepCalendarMonth,
                        onSelectDay = vm::selectCalendarDay,
                        onTogglePlayNote = vm::togglePlayNote,
                        onOpenNote = { vm.openNoteDetail(it.id) }
                    )
                    MalNoteTab.PLACES -> PlacesTabContent(
                        placeSummaries = placeSummaries,
                        placeAliases = placeAliases,
                        bottomPadding = navPadding.calculateBottomPadding(),
                        onOpenPlaceInNotes = vm::jumpToPlaceInNotes,
                        onRequestLocationAndRegisterAlias = { label ->
                            if (hasLocationPermission()) {
                                vm.registerCurrentPlaceAlias(label)
                            } else {
                                pendingAliasName = label
                                aliasLocationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                )
                            }
                        },
                        onDeleteAlias = vm::deletePlaceAlias
                    )
                }
            }
        }

        // Soft bottom fade gradient behind floating dock so scrolling cards dissolve smoothly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(navPadding.calculateBottomPadding() + 112.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to colors.canvas.copy(alpha = 0.72f),
                        1.0f to colors.canvas
                    )
                )
        )

        // Translucent Floating Dock
        MalNoteFloatingDock(
            selectedTab = selectedTab,
            onSelectTab = vm::selectTab,
            onRecordClick = {
                isRecordSheetOpen = true
                if (!isAnyRecordingActive) requestPermissionsAndRecord()
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navPadding.calculateBottomPadding() + 16.dp)
        )

        // Subtle Apple capsule toast
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(MalNoteSprings.default()) + slideInVertically(MalNoteSprings.default()) { -it / 2 },
            exit = fadeOut(MalNoteSprings.default()),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusPadding.calculateTopPadding() + 70.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.inkPrimary.copy(alpha = 0.92f)
            ) {
                Text(
                    text = toastMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.surface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        // Modal scrim
        val anySheetOpen = isRecordSheetOpen || isSettingsSheetOpen || activeDetailNote != null
        AnimatedVisibility(
            visible = anySheetOpen,
            enter = fadeIn(MalNoteSprings.default()),
            exit = fadeOut(MalNoteSprings.default())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.30f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (!isAnyRecordingActive) isRecordSheetOpen = false
                            isSettingsSheetOpen = false
                            vm.closeNoteDetail()
                        }
                    )
            )
        }

        // Live Recording Sheet (respects OS reduced-motion)
        AnimatedVisibility(
            visible = isRecordSheetOpen,
            enter = if (reducedMotion) fadeIn(MalNoteSprings.default()) else slideInVertically(MalNoteSprings.momentum()) { it },
            exit = if (reducedMotion) fadeOut(MalNoteSprings.default()) else slideOutVertically(MalNoteSprings.default()) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            LiveRecordingSheet(
                bottomInset = navPadding.calculateBottomPadding(),
                audioState = audioState,
                waveform = waveform,
                placeLabel = recordingPlace.label,
                hasMicPermission = hasMicPermission(),
                onRequestPermissionsAndStart = { requestPermissionsAndRecord() },
                onPause = vm::pauseRecording,
                onResume = vm::resumeRecording,
                onDiscard = {
                    vm.discardRecording()
                    isRecordSheetOpen = false
                },
                onStopAndSave = {
                    vm.stopAndSaveRecording()
                    isRecordSheetOpen = false
                },
                onClose = {
                    if (!isAnyRecordingActive) isRecordSheetOpen = false
                }
            )
        }

        // Note Detail Sheet (playback scrubber + tappable timestamps + edit/share/delete)
        AnimatedVisibility(
            visible = activeDetailNote != null,
            enter = if (reducedMotion) fadeIn(MalNoteSprings.default()) else slideInVertically(MalNoteSprings.momentum()) { it },
            exit = if (reducedMotion) fadeOut(MalNoteSprings.default()) else slideOutVertically(MalNoteSprings.default()) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            activeDetailNote?.let { note ->
                NoteDetailSheet(
                    note = note,
                    segments = activeNoteSegments,
                    audioState = audioState,
                    isTranscribing = transcribingNoteIds.contains(note.id),
                    playbackDurationMs = playbackDurationMs,
                    bottomInset = navPadding.calculateBottomPadding(),
                    onTogglePlay = { vm.togglePlayNote(note) },
                    onPlayAt = { ms -> vm.playNoteAt(note, ms) },
                    onSeekTo = vm::seekPlayback,
                    onSkipBy = vm::skipPlaybackBy,
                    onRetranscribe = { vm.retranscribeNote(note) },
                    onSaveMeta = { title, place -> vm.updateNoteMeta(note.id, title, place) },
                    onUpdateSegment = vm::updateSegmentText,
                    onAddMemoSegment = { startMs, text -> vm.addMemoSegment(note.id, startMs, text) },
                    onCopy = { vm.copyNoteText(context, note, activeNoteSegments) },
                    onShare = { asMarkdown -> vm.shareNoteText(context, note, activeNoteSegments, asMarkdown) },
                    onDelete = { vm.deleteNote(note.id) },
                    onClose = vm::closeNoteDetail
                )
            }
        }

        // Import place-tag dialog for external call recordings / audio files
        pendingImportUri?.let { uri ->
            var placeDraft by remember(uri) { mutableStateOf("통화녹음") }
            val quickTags = remember(placeAliases) {
                (listOf("통화녹음", "장소 미지정") + placeAliases.map { it.label }).distinct()
            }
            AlertDialog(
                onDismissRequest = { pendingImportUri = null },
                title = { Text("불러온 파일 장소 태그") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "파일명의 날짜·시각을 자동으로 인식해 정리합니다.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickTags) { tag ->
                                ApplePressSurface(onClick = { placeDraft = tag }) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (placeDraft == tag) colors.accentInteractiveSoft else colors.surfaceSecondary
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (placeDraft == tag) colors.accentInteractive else colors.inkPrimary,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = placeDraft,
                            onValueChange = { placeDraft = it },
                            label = { Text("장소 이름") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.importAudioUri(uri, placeDraft)
                        pendingImportUri = null
                    }) { Text("불러오기 및 받아쓰기") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingImportUri = null }) { Text("취소") }
                }
            )
        }

        // Settings & In-App Update Sheet
        AnimatedVisibility(
            visible = isSettingsSheetOpen,
            enter = if (reducedMotion) fadeIn(MalNoteSprings.default()) else slideInVertically(MalNoteSprings.momentum()) { it },
            exit = if (reducedMotion) fadeOut(MalNoteSprings.default()) else slideOutVertically(MalNoteSprings.default()) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MalNoteSettingsSheet(
                bottomInset = navPadding.calculateBottomPadding(),
                noteCount = allNotes.size,
                audioStorageBytes = audioStorageBytes,
                themePreference = themePreference,
                onSelectTheme = vm::setThemePreference,
                asrMode = asrMode,
                coherePackState = coherePackState,
                qwen3PackState = qwen3PackState,
                onSelectAsrMode = vm::selectAsrMode,
                onStartPackDownload = vm::startPackDownload,
                onCancelPackDownload = vm::cancelPackDownload,
                onDeletePack = vm::deletePack,
                diarizationEnabled = diarizationEnabled,
                onToggleDiarization = vm::setDiarizationEnabled,
                speakerCountHint = speakerCountHint,
                onSelectSpeakerCountHint = vm::setSpeakerCountHint,
                onCleanupOldAudio = { vm.cleanupAudioOlderThanDays(30) },
                updateState = updateState,
                onCheckUpdate = { vm.checkForUpdate(manual = true) },
                onStartDownload = vm::startUpdateDownload,
                onCancelDownload = vm::cancelUpdateDownload,
                onInstallApk = vm::installApk,
                onClose = { isSettingsSheetOpen = false }
            )
        }
    }
}

@Composable
private fun MalNoteSettingsSheet(
    bottomInset: Dp,
    noteCount: Int,
    audioStorageBytes: Long,
    themePreference: ThemePreference,
    onSelectTheme: (ThemePreference) -> Unit,
    asrMode: AsrModelMode,
    coherePackState: ModelPackUiState,
    qwen3PackState: ModelPackUiState,
    onSelectAsrMode: (AsrModelMode) -> Unit,
    onStartPackDownload: (AsrModelMode) -> Unit,
    onCancelPackDownload: (AsrModelMode) -> Unit,
    onDeletePack: (AsrModelMode) -> Unit,
    diarizationEnabled: Boolean,
    onToggleDiarization: (Boolean) -> Unit,
    speakerCountHint: SpeakerCountHint,
    onSelectSpeakerCountHint: (SpeakerCountHint) -> Unit,
    onCleanupOldAudio: () -> Unit,
    updateState: UpdateUiState,
    onCheckUpdate: () -> Unit,
    onStartDownload: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: (File) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .padding(bottom = bottomInset + 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.hairline)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "설정 및 업데이트",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary
                    )
                    Text(
                        text = "말노트 v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.inkSecondary
                    )
                }
                ApplePressSurface(
                    onClick = onClose,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceSecondary)
                ) {
                    Icon(Icons.Rounded.Close, "닫기", tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
                }
            }

            // Core engine status badge (Blood native core indicator)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "코어 엔진",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary
                    )
                    Text(
                        text = com.malnote.app.bridge.BloodNativeBridge.engineDescription,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (com.malnote.app.bridge.BloodNativeBridge.isNativeActive) {
                            colors.accentInteractive
                        } else {
                            colors.inkPrimary
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Screen theme selector (Apple segmented capsule)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "화면 테마",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSecondary)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        ThemePreference.entries.forEach { pref ->
                            val selected = themePreference == pref
                            ApplePressSurface(
                                onClick = { onSelectTheme(pref) },
                                pressedScale = 0.96f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.surface else Color.Transparent)
                            ) {
                                Text(
                                    text = pref.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.inkPrimary else colors.inkSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Triple ASR engine selector (bundled SenseVoice + optional Cohere 2.0 Nano & Qwen3-ASR 0.6B packs)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "음성인식 엔진",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSecondary)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AsrModelMode.entries.forEach { mode ->
                            val selected = asrMode == mode
                            ApplePressSurface(
                                onClick = { onSelectAsrMode(mode) },
                                pressedScale = 0.96f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.surface else Color.Transparent)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.inkPrimary else colors.inkSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    ModelPackCompactRow(
                        title = "Cohere 2.0 Nano",
                        hint = "약 530 MB · 숫자/구두점 최강",
                        state = coherePackState,
                        onDownload = { onStartPackDownload(AsrModelMode.COHERE_NANO) },
                        onCancel = { onCancelPackDownload(AsrModelMode.COHERE_NANO) },
                        onDelete = { onDeletePack(AsrModelMode.COHERE_NANO) }
                    )
                    ModelPackCompactRow(
                        title = "Qwen3-ASR 0.6B",
                        hint = "약 941 MB · LLM 문맥/숫자",
                        state = qwen3PackState,
                        onDownload = { onStartPackDownload(AsrModelMode.QWEN3_ASR) },
                        onCancel = { onCancelPackDownload(AsrModelMode.QWEN3_ASR) },
                        onDelete = { onDeletePack(AsrModelMode.QWEN3_ASR) }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "화자 구분 (CAM++)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.inkPrimary
                            )
                            Text(
                                text = "오프라인으로 대화 상대(화자 1, 2…) 자동 분리",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = diarizationEnabled,
                            onCheckedChange = onToggleDiarization
                        )
                    }
                    if (diarizationEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "화자 수",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceSecondary)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                SpeakerCountHint.entries.forEach { hint ->
                                    val selected = speakerCountHint == hint
                                    ApplePressSurface(
                                        onClick = { onSelectSpeakerCountHint(hint) },
                                        pressedScale = 0.96f,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) colors.surface else Color.Transparent)
                                    ) {
                                        Text(
                                            text = hint.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.inkPrimary else colors.inkSecondary,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // On-device storage summary & 30-day audio cleanup
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "내 폰 보관 용량",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary
                        )
                        Text(
                            text = "총 ${noteCount}개 노트 · 오디오 ${StorageStatsHelper.formatStorageMb(audioStorageBytes)}",
                            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                            color = colors.inkPrimary
                        )
                    }
                    ApplePressSurface(onClick = onCleanupOldAudio) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.surfaceSecondary
                        ) {
                            Text(
                                text = "30일 정리",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (updateState) {
                        UpdateUiState.Idle -> {
                            Text(
                                text = "새 버전이 올라오면 앱 안에서 바로 내려받아 설치할 수 있어요.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.inkSecondary
                            )
                            SheetActionButton("업데이트 확인", colors.accentInteractive, Color.White, onCheckUpdate)
                        }
                        UpdateUiState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = colors.accentInteractive,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("최신 버전을 확인하는 중…", style = MaterialTheme.typography.bodyLarge, color = colors.inkSecondary)
                            }
                        }
                        UpdateUiState.UpToDate -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentInteractive, modifier = Modifier.size(20.dp))
                                Text("최신 버전을 사용 중이에요", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.inkPrimary)
                            }
                            SheetActionButton("다시 확인", colors.surfaceSecondary, colors.inkPrimary, onCheckUpdate)
                        }
                        is UpdateUiState.Available -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = colors.accentInteractive, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "새 버전 v${updateState.release.latestVersion} 준비됨",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.inkPrimary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 120.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(updateState.release.releaseNotes, style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                            }
                            SheetActionButton("지금 업데이트", colors.accentInteractive, Color.White) { onStartDownload(updateState.release) }
                        }
                        is UpdateUiState.Downloading -> {
                            Text(
                                text = "v${updateState.release.latestVersion} 내려받는 중",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.inkPrimary
                            )
                            LinearProgressIndicator(
                                progress = { updateState.snapshot.fraction },
                                color = colors.accentInteractive,
                                trackColor = colors.surfaceSecondary,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                            Text(
                                text = DownloadProgressTracker.formatProgressLabel(updateState.snapshot),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.inkSecondary
                            )
                            SheetActionButton("다운로드 취소", colors.surfaceSecondary, colors.inkPrimary, onCancelDownload)
                        }
                        is UpdateUiState.ReadyToInstall -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentInteractive, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "v${updateState.release.latestVersion} 다운로드 완료",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.inkPrimary
                                )
                            }
                            SheetActionButton("설치 열기", colors.accentInteractive, Color.White) { onInstallApk(updateState.apkFile) }
                        }
                        is UpdateUiState.Error -> {
                            Text(updateState.message, style = MaterialTheme.typography.bodyLarge, color = colors.accentRecord)
                            SheetActionButton("다시 시도", colors.accentInteractive, Color.White) {
                                val retry = updateState.retryRelease
                                if (retry != null) onStartDownload(retry) else onCheckUpdate()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelPackCompactRow(
    title: String,
    hint: String,
    state: ModelPackUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (state) {
                            ModelPackUiState.NotInstalled -> hint
                            is ModelPackUiState.Installed -> "설치됨 (${StorageStatsHelper.formatStorageMb(state.sizeBytes)})"
                            is ModelPackUiState.Downloading -> DownloadProgressTracker.formatProgressLabel(state.snapshot)
                            is ModelPackUiState.Error -> state.message
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (state is ModelPackUiState.Error) colors.accentRecord else colors.inkSecondary
                    )
                }

                when (state) {
                    ModelPackUiState.NotInstalled -> {
                        ApplePressSurface(onClick = onDownload, pressedScale = 0.95f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.accentInteractive
                            ) {
                                Text(
                                    text = "받기",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    is ModelPackUiState.Downloading -> {
                        ApplePressSurface(onClick = onCancel, pressedScale = 0.95f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.surfaceSecondary
                            ) {
                                Text(
                                    text = "취소",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkPrimary,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    is ModelPackUiState.Installed -> {
                        ApplePressSurface(onClick = onDelete, pressedScale = 0.95f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.surfaceSecondary
                            ) {
                                Text(
                                    text = "삭제",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accentRecord,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    is ModelPackUiState.Error -> {
                        ApplePressSurface(onClick = onDownload, pressedScale = 0.95f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.accentInteractive
                            ) {
                                Text(
                                    text = "재시도",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (state is ModelPackUiState.Downloading) {
                LinearProgressIndicator(
                    progress = { state.snapshot.fraction },
                    color = colors.accentInteractive,
                    trackColor = colors.surfaceSecondary,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(5.dp)
                )
            }
        }
    }
}

@Composable
private fun SheetActionButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    ApplePressSurface(
        onClick = onClick,
        pressedScale = 0.96f,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}
