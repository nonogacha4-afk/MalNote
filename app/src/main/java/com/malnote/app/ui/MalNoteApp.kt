package com.malnote.app.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.DownloadProgressTracker
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.components.MalNoteFloatingDock
import com.malnote.app.ui.screens.CalendarTabContent
import com.malnote.app.ui.screens.LiveRecordingSheet
import com.malnote.app.ui.screens.NoteDetailSheet
import com.malnote.app.ui.screens.NotesTabContent
import com.malnote.app.ui.screens.PlacesTabContent
import com.malnote.app.ui.theme.LocalMalNoteColors
import com.malnote.app.ui.theme.MalNoteSprings
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun MalNoteApp(vm: MalNoteViewModel = viewModel()) {
    val colors = LocalMalNoteColors.current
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

    var isRecordSheetOpen by remember { mutableStateOf(false) }
    var isSettingsSheetOpen by remember { mutableStateOf(false) }
    var pendingAliasName by remember { mutableStateOf<String?>(null) }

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
                        }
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

        // Live Recording Sheet
        AnimatedVisibility(
            visible = isRecordSheetOpen,
            enter = slideInVertically(MalNoteSprings.momentum()) { it },
            exit = slideOutVertically(MalNoteSprings.default()) { it },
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
            enter = slideInVertically(MalNoteSprings.momentum()) { it },
            exit = slideOutVertically(MalNoteSprings.default()) { it },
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
                    onCopy = { vm.copyNoteText(context, note) },
                    onShare = { vm.shareNoteText(context, note) },
                    onDelete = { vm.deleteNote(note.id) },
                    onClose = vm::closeNoteDetail
                )
            }
        }

        // Settings & In-App Update Sheet
        AnimatedVisibility(
            visible = isSettingsSheetOpen,
            enter = slideInVertically(MalNoteSprings.momentum()) { it },
            exit = slideOutVertically(MalNoteSprings.default()) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MalNoteSettingsSheet(
                bottomInset = navPadding.calculateBottomPadding(),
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
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .padding(bottom = bottomInset + 16.dp),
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
