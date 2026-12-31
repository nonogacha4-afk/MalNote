package com.malnote.app.ui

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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.malnote.app.BuildConfig
import com.malnote.app.data.AppUpdater
import com.malnote.app.data.ReleaseInfo
import com.malnote.app.domain.DownloadProgressSnapshot
import com.malnote.app.domain.DownloadProgressTracker
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.components.MalNoteFloatingDock
import com.malnote.app.ui.theme.LocalMalNoteColors
import com.malnote.app.ui.theme.MalNoteSprings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val snapshot: DownloadProgressSnapshot) : UpdateUiState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String, val retryRelease: ReleaseInfo? = null) : UpdateUiState
}

@Composable
fun MalNoteApp() {
    val colors = LocalMalNoteColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(MalNoteTab.NOTES) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuickFilter by remember { mutableStateOf<String?>(null) }
    var isRecordSheetOpen by remember { mutableStateOf(false) }
    var isSettingsSheetOpen by remember { mutableStateOf(false) }

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun checkForUpdate(manual: Boolean) {
        if (updateState is UpdateUiState.Checking || updateState is UpdateUiState.Downloading) return
        if (manual) updateState = UpdateUiState.Checking
        scope.launch {
            val result = AppUpdater.checkLatestRelease(BuildConfig.VERSION_NAME)
            result.onSuccess { release ->
                updateState = when {
                    release != null -> UpdateUiState.Available(release)
                    manual -> UpdateUiState.UpToDate
                    else -> UpdateUiState.Idle
                }
            }.onFailure { err ->
                updateState = if (manual) {
                    UpdateUiState.Error(err.message ?: "업데이트 확인에 실패했어요.")
                } else {
                    UpdateUiState.Idle
                }
            }
        }
    }

    fun startDownload(release: ReleaseInfo) {
        if (updateState is UpdateUiState.Downloading) return
        updateState = UpdateUiState.Downloading(release, DownloadProgressSnapshot(totalBytes = release.sizeBytes))
        val job = scope.launch {
            try {
                val res = AppUpdater.downloadApk(context, release.apkDownloadUrl) { snapshot ->
                    updateState = UpdateUiState.Downloading(release, snapshot)
                }
                res.onSuccess { apkFile ->
                    updateState = UpdateUiState.ReadyToInstall(release, apkFile)
                    AppUpdater.launchApkInstaller(context, apkFile)
                }.onFailure { err ->
                    updateState = UpdateUiState.Error(
                        message = err.message ?: "다운로드에 실패했어요.",
                        retryRelease = release
                    )
                }
            } catch (ce: CancellationException) {
                updateState = UpdateUiState.Available(release)
                throw ce
            } finally {
                downloadJob = null
            }
        }
        downloadJob = job
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    LaunchedEffect(Unit) {
        checkForUpdate(manual = false)
    }

    val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall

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
            Spacer(modifier = Modifier.height(14.dp))

            // Header with optical tracking and offline privacy pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (selectedTab) {
                        MalNoteTab.NOTES -> "말노트"
                        MalNoteTab.CALENDAR -> "달력"
                        MalNoteTab.PLACES -> "장소"
                    },
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.inkPrimary
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f))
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
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = colors.surface,
                                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.7f)),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "설정 및 업데이트",
                                        tint = colors.inkPrimary,
                                        modifier = Modifier.size(18.dp)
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

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(MalNoteSprings.default()) togetherWith fadeOut(MalNoteSprings.default())
                },
                modifier = Modifier.weight(1f),
                label = "tab_content"
            ) { tab ->
                when (tab) {
                    MalNoteTab.NOTES -> NotesTabShell(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        selectedFilter = selectedQuickFilter,
                        onToggleFilter = { chip ->
                            selectedQuickFilter = if (selectedQuickFilter == chip) null else chip
                        },
                        onStartRecord = { isRecordSheetOpen = true }
                    )
                    MalNoteTab.CALENDAR -> CalendarTabShell()
                    MalNoteTab.PLACES -> PlacesTabShell()
                }
            }
        }

        // Floating translucent Apple dock hovering over content
        MalNoteFloatingDock(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            onRecordClick = { isRecordSheetOpen = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navPadding.calculateBottomPadding() + 14.dp)
        )

        // Dim scrim when any modal sheet is open
        AnimatedVisibility(
            visible = isRecordSheetOpen || isSettingsSheetOpen,
            enter = fadeIn(MalNoteSprings.default()),
            exit = fadeOut(MalNoteSprings.default())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            isRecordSheetOpen = false
                            isSettingsSheetOpen = false
                        }
                    )
            )
        }

        // Interruptible spring recording sheet entering/exiting along the bottom dock axis
        AnimatedVisibility(
            visible = isRecordSheetOpen,
            enter = slideInVertically(
                animationSpec = MalNoteSprings.momentum(),
                initialOffsetY = { it }
            ),
            exit = slideOutVertically(
                animationSpec = MalNoteSprings.default(),
                targetOffsetY = { it }
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            RecordingPreviewSheet(
                bottomInset = navPadding.calculateBottomPadding(),
                onClose = { isRecordSheetOpen = false }
            )
        }

        // Interruptible spring settings & in-app GitHub release updater sheet
        AnimatedVisibility(
            visible = isSettingsSheetOpen,
            enter = slideInVertically(
                animationSpec = MalNoteSprings.momentum(),
                initialOffsetY = { it }
            ),
            exit = slideOutVertically(
                animationSpec = MalNoteSprings.default(),
                targetOffsetY = { it }
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MalNoteSettingsSheet(
                bottomInset = navPadding.calculateBottomPadding(),
                updateState = updateState,
                onCheckUpdate = { checkForUpdate(manual = true) },
                onStartDownload = { release -> startDownload(release) },
                onCancelDownload = { cancelDownload() },
                onInstallApk = { apkFile -> AppUpdater.launchApkInstaller(context, apkFile) },
                onClose = { isSettingsSheetOpen = false }
            )
        }
    }
}

@Composable
private fun NotesTabShell(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedFilter: String?,
    onToggleFilter: (String) -> Unit,
    onStartRecord: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    val chips = listOf(
        "기간" to Icons.Rounded.CalendarMonth,
        "장소" to Icons.Rounded.LocationOn,
        "시간대" to Icons.Rounded.Schedule
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Apple-style subtle rounded search field
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "검색",
                    tint = colors.inkTertiary,
                    modifier = Modifier.size(19.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "대화 내용 · 날짜 · 장소 검색",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkTertiary
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                        cursorBrush = SolidColor(colors.accentInteractive),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    ApplePressSurface(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "지우기",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 12.dp)
        ) {
            items(chips) { (label, icon) ->
                val selected = selectedFilter == label
                FilterChipPill(
                    label = label,
                    icon = icon,
                    selected = selected,
                    onClick = { onToggleFilter(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Clean empty state card guiding the 1-tap core flow
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.accentInteractiveSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = colors.accentInteractive,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = "첫 말노트를 남겨보세요",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                Text(
                    text = "오른쪽 아래 빨간 마이크를 누르면 오프라인으로 바로 기록되고, 날짜·장소·시간대로 0.01초 만에 찾을 수 있어요.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.inkSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                ApplePressSurface(
                    onClick = onStartRecord,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accentRecord)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "녹음 시트 미리보기",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    val bg = if (selected) colors.accentInteractiveSoft else colors.surface
    val fg = if (selected) colors.accentInteractive else colors.inkPrimary
    val borderColor = if (selected) colors.accentInteractive.copy(alpha = 0.25f) else colors.hairline.copy(alpha = 0.6f)

    ApplePressSurface(onClick = onClick) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = bg,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CalendarTabShell() {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "날짜별 기록 모아보기",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
            Text(
                text = "다음 단계(T2)에서 월간 달력 그리드와 날짜별 녹음 개수 점 표시가 연결됩니다.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkSecondary
            )
        }
    }
}

@Composable
private fun PlacesTabShell() {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "자주 가는 장소 별명 관리",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
            Text(
                text = "반경 150m 안의 '집', '회사', '병원' 자동 매칭과 구/동 주소 묶음이 T2·T3에서 연결됩니다.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkSecondary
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
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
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
                    .size(width = 36.dp, height = 4.dp)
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
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "닫기",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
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
                            SheetActionButton(
                                label = "업데이트 확인",
                                containerColor = colors.accentInteractive,
                                contentColor = Color.White,
                                onClick = onCheckUpdate
                            )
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
                                Text(
                                    text = "최신 버전을 확인하는 중…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.inkSecondary
                                )
                            }
                        }
                        UpdateUiState.UpToDate -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.accentInteractive,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "최신 버전을 사용 중이에요",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.inkPrimary
                                )
                            }
                            SheetActionButton(
                                label = "다시 확인",
                                containerColor = colors.surfaceSecondary,
                                contentColor = colors.inkPrimary,
                                onClick = onCheckUpdate
                            )
                        }
                        is UpdateUiState.Available -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = colors.accentInteractive,
                                    modifier = Modifier.size(20.dp)
                                )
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
                                Text(
                                    text = updateState.release.releaseNotes,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkSecondary
                                )
                            }
                            SheetActionButton(
                                label = "지금 업데이트",
                                containerColor = colors.accentInteractive,
                                contentColor = Color.White,
                                onClick = { onStartDownload(updateState.release) }
                            )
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                            Text(
                                text = DownloadProgressTracker.formatProgressLabel(updateState.snapshot),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.inkSecondary
                            )
                            SheetActionButton(
                                label = "다운로드 취소",
                                containerColor = colors.surfaceSecondary,
                                contentColor = colors.inkPrimary,
                                onClick = onCancelDownload
                            )
                        }
                        is UpdateUiState.ReadyToInstall -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.accentInteractive,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "v${updateState.release.latestVersion} 다운로드 완료",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.inkPrimary
                                )
                            }
                            SheetActionButton(
                                label = "설치 열기",
                                containerColor = colors.accentInteractive,
                                contentColor = Color.White,
                                onClick = { onInstallApk(updateState.apkFile) }
                            )
                        }
                        is UpdateUiState.Error -> {
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.accentRecord
                            )
                            SheetActionButton(
                                label = "다시 시도",
                                containerColor = colors.accentInteractive,
                                contentColor = Color.White,
                                onClick = {
                                    val retry = updateState.retryRelease
                                    if (retry != null) onStartDownload(retry) else onCheckUpdate()
                                }
                            )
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

@Composable
private fun RecordingPreviewSheet(
    bottomInset: Dp,
    onClose: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .padding(bottom = bottomInset + 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.hairline)
            )
            Text(
                text = TimestampFormatter.formatMs(0L),
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.inkPrimary
            )
            Text(
                text = "화면 ON 실시간 자막 · 화면 OFF 연속 녹음 대기 (T3·T4 연결 예정)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            ApplePressSurface(
                onClick = onClose,
                pressedScale = 0.94f,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.accentRecord)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "닫기",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = "탭하여 닫기",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkTertiary
            )
        }
    }
}
