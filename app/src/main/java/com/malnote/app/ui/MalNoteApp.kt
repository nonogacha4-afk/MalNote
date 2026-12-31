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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.components.MalNoteFloatingDock
import com.malnote.app.ui.theme.LocalMalNoteColors
import com.malnote.app.ui.theme.MalNoteSprings

@Composable
fun MalNoteApp() {
    val colors = LocalMalNoteColors.current
    var selectedTab by remember { mutableStateOf(MalNoteTab.NOTES) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuickFilter by remember { mutableStateOf<String?>(null) }
    var isRecordSheetOpen by remember { mutableStateOf(false) }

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

        // Dim scrim when recording sheet is open
        AnimatedVisibility(
            visible = isRecordSheetOpen,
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
                        onClick = { isRecordSheetOpen = false }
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
private fun RecordingPreviewSheet(
    bottomInset: androidx.compose.ui.unit.Dp,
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
