package com.malnote.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.AudioSessionState
import com.malnote.app.domain.NoteSearchFilter
import com.malnote.app.domain.NoteSource
import com.malnote.app.domain.PlaceSummary
import com.malnote.app.domain.TimeOfDayBucket
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.domain.TranscriptSegment
import com.malnote.app.domain.VoiceNote
import com.malnote.app.ui.DateRangePreset
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.theme.LocalMalNoteColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Composable
fun NotesTabContent(
    notes: List<VoiceNote>,
    filter: NoteSearchFilter,
    datePreset: DateRangePreset,
    placeSummaries: List<PlaceSummary>,
    audioState: AudioSessionState,
    transcribingNoteIds: Set<Long> = emptySet(),
    bottomPadding: Dp,
    onQueryChange: (String) -> Unit,
    onSelectDatePreset: (DateRangePreset) -> Unit,
    onSelectPlace: (String?) -> Unit,
    onSelectTimeOfDay: (TimeOfDayBucket?) -> Unit,
    onResetFilters: () -> Unit,
    onTogglePlayNote: (VoiceNote) -> Unit,
    onOpenNote: (VoiceNote) -> Unit,
    onStartRecord: () -> Unit,
    onImportFile: () -> Unit = {}
) {
    val colors = LocalMalNoteColors.current
    var expandedPicker by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Apple rounded search bar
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
                    if (filter.query.isEmpty()) {
                        Text(
                            text = "대화 내용 · 날짜 · 장소 검색",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkTertiary
                        )
                    }
                    BasicTextField(
                        value = filter.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                        cursorBrush = SolidColor(colors.accentInteractive),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filter.query.isNotEmpty()) {
                    ApplePressSurface(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "검색어 지우기",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compound filter chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            item {
                FilterChipButton(
                    label = if (datePreset == DateRangePreset.ALL) "기간" else datePreset.label,
                    icon = Icons.Rounded.CalendarMonth,
                    selected = datePreset != DateRangePreset.ALL || expandedPicker == "date",
                    onClick = { expandedPicker = if (expandedPicker == "date") null else "date" }
                )
            }
            item {
                FilterChipButton(
                    label = filter.placeLabel ?: "장소",
                    icon = Icons.Rounded.LocationOn,
                    selected = !filter.placeLabel.isNullOrBlank() || expandedPicker == "place",
                    onClick = { expandedPicker = if (expandedPicker == "place") null else "place" }
                )
            }
            item {
                FilterChipButton(
                    label = filter.timeOfDay?.label ?: "시간대",
                    icon = Icons.Rounded.Schedule,
                    selected = filter.timeOfDay != null || expandedPicker == "time",
                    onClick = { expandedPicker = if (expandedPicker == "time") null else "time" }
                )
            }
            if (filter.hasActiveFilters) {
                item {
                    ApplePressSurface(onClick = {
                        expandedPicker = null
                        onResetFilters()
                    }) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.surfaceSecondary
                        ) {
                            Text(
                                text = "초기화",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Inline filter options tray
        if (expandedPicker != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (expandedPicker) {
                        "date" -> items(DateRangePreset.entries) { preset ->
                            SmallSelectPill(
                                label = preset.label,
                                selected = datePreset == preset,
                                onClick = {
                                    onSelectDatePreset(preset)
                                    expandedPicker = null
                                }
                            )
                        }
                        "place" -> {
                            item {
                                SmallSelectPill(
                                    label = "전체",
                                    selected = filter.placeLabel == null,
                                    onClick = {
                                        onSelectPlace(null)
                                        expandedPicker = null
                                    }
                                )
                            }
                            if (placeSummaries.isEmpty()) {
                                item {
                                    Text(
                                        text = "저장된 장소가 아직 없어요",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.inkTertiary,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            } else {
                                items(placeSummaries) { p ->
                                    SmallSelectPill(
                                        label = "${p.placeLabel} (${p.noteCount})",
                                        selected = filter.placeLabel == p.placeLabel,
                                        onClick = {
                                            onSelectPlace(p.placeLabel)
                                            expandedPicker = null
                                        }
                                    )
                                }
                            }
                        }
                        "time" -> {
                            item {
                                SmallSelectPill(
                                    label = "전체",
                                    selected = filter.timeOfDay == null,
                                    onClick = {
                                        onSelectTimeOfDay(null)
                                        expandedPicker = null
                                    }
                                )
                            }
                            items(TimeOfDayBucket.entries) { bucket ->
                                SmallSelectPill(
                                    label = bucket.label,
                                    selected = filter.timeOfDay == bucket,
                                    onClick = {
                                        onSelectTimeOfDay(bucket)
                                        expandedPicker = null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (notes.isEmpty()) {
            EmptyNotesCard(
                isFiltered = filter.hasActiveFilters,
                onResetFilters = onResetFilters,
                onStartRecord = onStartRecord,
                onImportFile = onImportFile
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = bottomPadding + 96.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    VoiceNoteCard(
                        note = note,
                        highlightQuery = filter.query,
                        isPlaying = audioState.activeNoteId == note.id && audioState.phase == AudioSessionPhase.PLAYING,
                        isTranscribing = transcribingNoteIds.contains(note.id),
                        onTogglePlay = { onTogglePlayNote(note) },
                        onClick = { onOpenNote(note) }
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceNoteCard(
    note: VoiceNote,
    highlightQuery: String = "",
    isPlaying: Boolean,
    isTranscribing: Boolean = false,
    onTogglePlay: () -> Unit,
    onClick: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    val dateText = remember(note.createdAtMillis) {
        Instant.ofEpochMilli(note.createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("M월 d일 (E) HH:mm", Locale.KOREA))
    }

    ApplePressSurface(
        onClick = onClick,
        pressedScale = 0.985f,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (isPlaying) colors.accentInteractive.copy(alpha = 0.45f) else colors.hairline.copy(alpha = 0.42f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color.Black.copy(alpha = 0.05f),
                    spotColor = Color.Black.copy(alpha = 0.04f)
                )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ApplePressSurface(
                        onClick = onTogglePlay,
                        pressedScale = 0.92f,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isPlaying) colors.accentInteractive else colors.accentInteractiveSoft)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "일시정지" else "재생",
                            tint = if (isPlaying) Color.White else colors.accentInteractive,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 16.sp,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$dateText · ${note.timeOfDay.label}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.inkSecondary,
                            maxLines = 1
                        )
                    }

                    Text(
                        text = TimestampFormatter.formatMs(note.durationMs),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (isPlaying) colors.accentInteractive else colors.inkSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Highlighted snippet preview
                if (note.transcriptText.isNotBlank()) {
                    val annotated = remember(note.transcriptText, highlightQuery, colors.accentInteractive) {
                        buildHighlightedText(note.transcriptText, highlightQuery, colors.accentInteractive)
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        color = colors.inkPrimary.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Footer place tag pill + decorative subtle wave rhythm
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.canvas
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = colors.accentInteractive,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = note.placeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontSize = 11.5.sp,
                                    color = colors.inkSecondary
                                )
                            }
                        }
                        if (note.source == NoteSource.IMPORTED) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = colors.accentInteractiveSoft
                            ) {
                                Text(
                                    text = "불러옴",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontSize = 10.5.sp,
                                    color = colors.accentInteractive,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (isTranscribing) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accentInteractive,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "받아쓰는 중",
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 11.sp,
                                color = colors.accentInteractive
                            )
                        }
                    } else {
                        MiniWaveAccent(
                            seed = abs(note.id.toInt()),
                            color = if (isPlaying) colors.accentInteractive else colors.hairline
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWaveAccent(seed: Int, color: Color) {
    val heights = remember(seed) {
        List(10) { i -> 4 + ((seed * 7 + i * 13) % 11) }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { h ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun EmptyNotesCard(
    isFiltered: Boolean,
    onResetFilters: () -> Unit,
    onStartRecord: () -> Unit,
    onImportFile: () -> Unit = {}
) {
    val colors = LocalMalNoteColors.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isFiltered) colors.surfaceSecondary else colors.accentRecord.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFiltered) Icons.Rounded.Search else Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (isFiltered) colors.inkSecondary else colors.accentRecord,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = if (isFiltered) "조건에 맞는 말노트가 없어요" else "첫 말노트를 남겨보세요",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
            Text(
                text = if (isFiltered) {
                    "검색어나 기간·장소·시간대 필터를 조금 넓혀서 다시 찾아보세요."
                } else {
                    "오른쪽 아래 빨간 마이크를 누르면 오프라인으로 바로 녹음되고, 날짜·장소·시간대로 0.01초 만에 찾을 수 있어요."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApplePressSurface(
                    onClick = if (isFiltered) onResetFilters else onStartRecord,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isFiltered) colors.surfaceSecondary else colors.accentRecord)
                        .padding(horizontal = 18.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = if (isFiltered) "필터 초기화" else "지금 녹음 시작하기",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFiltered) colors.inkPrimary else Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!isFiltered) {
                    ApplePressSurface(
                        onClick = onImportFile,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surfaceSecondary)
                            .padding(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        Text(
                            text = "파일 불러오기",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NoteDetailSheet(
    note: VoiceNote,
    segments: List<TranscriptSegment>,
    audioState: AudioSessionState,
    isTranscribing: Boolean = false,
    isDiarizing: Boolean = false,
    summaryText: String? = null,
    isSummarizing: Boolean = false,
    summaryProgressLabel: String? = null,
    isLlmInstalled: Boolean = false,
    playbackDurationMs: Long,
    bottomInset: Dp,
    onTogglePlay: () -> Unit,
    onPlayAt: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onRetranscribe: () -> Unit = {},
    onDiarize: () -> Unit = {},
    onSummarize: () -> Unit = {},
    onApplySuggestedTitle: (String) -> Unit = {},
    onCopySummary: (String) -> Unit = {},
    onSaveMeta: (String, String) -> Unit,
    onUpdateSegment: (Long, String) -> Unit,
    onAddMemoSegment: (Long, String) -> Unit,
    onCopy: () -> Unit,
    onShare: (asMarkdown: Boolean) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    val isThisNoteActive = audioState.activeNoteId == note.id
    val isPlaying = isThisNoteActive && audioState.phase == AudioSessionPhase.PLAYING
    val currentPosMs = if (isThisNoteActive) audioState.playbackPositionMs else 0L
    val totalDurMs = (if (isThisNoteActive && playbackDurationMs > 0L) playbackDurationMs else note.durationMs).coerceAtLeast(1L)

    var showMetaDialog by remember { mutableStateOf(false) }
    var editingSegment by remember { mutableStateOf<TranscriptSegment?>(null) }
    var showAddMemoDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var detailTabIndex by remember(note.id) { mutableStateOf(0) } // 0 = 전체 녹취, 1 = 회의록 요약

    val dateText = remember(note.createdAtMillis) {
        Instant.ofEpochMilli(note.createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E) HH:mm", Locale.KOREA))
    }

    Surface(
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 680.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 14.dp)
                .padding(bottom = bottomInset + 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.hairline)
            )

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 20.sp,
                        color = colors.inkPrimary
                    )
                    Text(
                        text = "$dateText · ${note.timeOfDay.label} · ${note.placeLabel}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.inkSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApplePressSurface(
                        onClick = { showMetaDialog = true },
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSecondary)
                    ) {
                        Icon(Icons.Rounded.Edit, "제목·장소 수정", tint = colors.inkSecondary, modifier = Modifier.size(17.dp))
                    }
                    ApplePressSurface(
                        onClick = onClose,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSecondary)
                    ) {
                        Icon(Icons.Rounded.Close, "닫기", tint = colors.inkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Playback Scrubber Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.canvas,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Slider(
                        value = (currentPosMs.toFloat() / totalDurMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac -> onSeekTo((frac * totalDurMs).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accentInteractive,
                            activeTrackColor = colors.accentInteractive,
                            inactiveTrackColor = colors.hairline
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = TimestampFormatter.formatMs(currentPosMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.inkSecondary
                        )
                        Text(
                            text = TimestampFormatter.formatMs(totalDurMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.inkSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ApplePressSurface(onClick = { onSkipBy(-5000L) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Rounded.Replay5, "5초 뒤로", tint = colors.inkPrimary, modifier = Modifier.size(26.dp))
                        }
                        ApplePressSurface(
                            onClick = onTogglePlay,
                            pressedScale = 0.92f,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(colors.accentInteractive)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "일시정지" else "재생",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        ApplePressSurface(onClick = { onSkipBy(5000L) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Rounded.Forward5, "5초 앞으로", tint = colors.inkPrimary, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }

            // 2-way segmented switch: 전체 녹취 | 회의록 요약
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceSecondary)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("전체 녹취", "회의록 요약").forEachIndexed { idx, label ->
                    val selected = detailTabIndex == idx
                    ApplePressSurface(
                        onClick = { detailTabIndex = idx },
                        pressedScale = 0.97f,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.surface else Color.Transparent)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) colors.inkPrimary else colors.inkSecondary,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            if (detailTabIndex == 1) {
                // Offline Kanana-nano 2.1B Map-Reduce Meeting Minutes tab
                val suggestedTitle = remember(summaryText) {
                    summaryText?.let { com.malnote.app.domain.MeetingSummaryEngine.extractSuggestedTitle(it) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        isSummarizing -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.canvas,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.2.dp,
                                        color = colors.accentInteractive,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = summaryProgressLabel ?: "AI가 회의록을 정리하고 있어요…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.inkPrimary
                                    )
                                }
                            }
                        }
                        !summaryText.isNullOrBlank() -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.canvas,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = summaryText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 14.sp,
                                        lineHeight = 21.sp,
                                        color = colors.inkPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (suggestedTitle != null) {
                                            ApplePressSurface(onClick = { onApplySuggestedTitle(suggestedTitle) }) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = colors.accentInteractiveSoft
                                                ) {
                                                    Text(
                                                        text = "추천 제목 적용",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.accentInteractive,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                        ApplePressSurface(onClick = { onCopySummary(summaryText) }) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = colors.surfaceSecondary
                                            ) {
                                                Text(
                                                    text = "요약 복사",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.inkPrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        ApplePressSurface(onClick = onSummarize) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = colors.surfaceSecondary
                                            ) {
                                                Text(
                                                    text = "다시 정리",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.inkSecondary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.canvas,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (isLlmInstalled) {
                                            "60분 장문 회의도 구간별 자동 분석으로 누락 없이 핵심 요약·결정사항·할 일을 정리합니다."
                                        } else {
                                            "먼저 우측 상단 [설정 → AI 회의록 정리 모델]에서 Kanana-nano 2.1B(약 1.30 GB)를 내려받아 주세요."
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 13.5.sp,
                                        color = colors.inkSecondary
                                    )
                                    ApplePressSurface(
                                        onClick = onSummarize,
                                        pressedScale = 0.96f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isLlmInstalled) colors.accentInteractive else colors.surfaceSecondary)
                                    ) {
                                        Text(
                                            text = "AI 회의록 정리",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isLlmInstalled) Color.White else colors.inkSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
            // Timestamped transcript header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isTranscribing -> "받아쓰는 중…"
                        isDiarizing -> "화자 분리 중…"
                        else -> "타임스탬프 (${segments.size})"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (isTranscribing || isDiarizing) colors.accentInteractive else colors.inkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApplePressSurface(onClick = { if (!isDiarizing && !isTranscribing) onDiarize() }) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surfaceSecondary)
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isDiarizing) {
                                CircularProgressIndicator(
                                    strokeWidth = 1.8.dp,
                                    color = colors.accentInteractive,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = if (isDiarizing) "분리 중" else "화자 분리",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary
                            )
                        }
                    }
                    ApplePressSurface(onClick = { if (!isTranscribing) onRetranscribe() }) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.surfaceSecondary)
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isTranscribing) {
                                CircularProgressIndicator(
                                    strokeWidth = 1.8.dp,
                                    color = colors.accentInteractive,
                                    modifier = Modifier.size(11.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.accentInteractive, modifier = Modifier.size(12.dp))
                            }
                            Text(
                                text = if (isTranscribing) "변환 중" else "재변환",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary
                            )
                        }
                    }
                    ApplePressSurface(onClick = { showAddMemoDialog = true }) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.accentInteractiveSoft)
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = colors.accentInteractive, modifier = Modifier.size(13.dp))
                            Text("메모", style = MaterialTheme.typography.labelMedium, color = colors.accentInteractive)
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                segments.forEach { seg ->
                    val isCurrent = isThisNoteActive && currentPosMs in seg.startMs..seg.endMs.coerceAtLeast(seg.startMs + 2000L)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) colors.accentInteractiveSoft else colors.canvas,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            ApplePressSurface(onClick = { onPlayAt(seg.startMs) }) {
                                Text(
                                    text = TimestampFormatter.formatMs(seg.startMs),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.accentInteractive,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            val (speakerNum, bodyText) = remember(seg.text) {
                                com.malnote.app.domain.SpeakerAttributionEngine.parseSpeakerPrefix(seg.text)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (speakerNum != null) {
                                    val pillColor = when ((speakerNum - 1) % 4) {
                                        0 -> Color(0xFF0A84FF)
                                        1 -> Color(0xFF30B0C7)
                                        2 -> Color(0xFFFF9F0A)
                                        else -> Color(0xFFBF5AF2)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = pillColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "화자 $speakerNum",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontSize = 11.sp,
                                            color = pillColor,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = bodyText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontSize = 14.5.sp,
                                    color = colors.inkPrimary
                                )
                            }
                            ApplePressSurface(onClick = { editingSegment = seg }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Edit, "수정", tint = colors.inkTertiary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            }

            // Bottom Copy / Share / Delete bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailBottomAction(Icons.Rounded.ContentCopy, "복사", onCopy, Modifier.weight(1f))
                DetailBottomAction(Icons.Rounded.Share, "공유", { showShareDialog = true }, Modifier.weight(1f))
                DetailBottomAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "삭제",
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(1f),
                    tint = colors.accentRecord
                )
            }
        }
    }

    if (showMetaDialog) {
        var titleDraft by remember { mutableStateOf(note.title) }
        var placeDraft by remember { mutableStateOf(note.placeLabel) }
        AlertDialog(
            onDismissRequest = { showMetaDialog = false },
            title = { Text("제목 · 장소 수정") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it }, label = { Text("제목") }, singleLine = true)
                    OutlinedTextField(value = placeDraft, onValueChange = { placeDraft = it }, label = { Text("장소") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveMeta(titleDraft, placeDraft)
                    showMetaDialog = false
                }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = { showMetaDialog = false }) { Text("취소") } }
        )
    }

    editingSegment?.let { seg ->
        var textDraft by remember(seg.id) { mutableStateOf(seg.text) }
        AlertDialog(
            onDismissRequest = { editingSegment = null },
            title = { Text("${TimestampFormatter.formatMs(seg.startMs)} 내용 수정") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateSegment(seg.id, textDraft)
                    editingSegment = null
                }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = { editingSegment = null }) { Text("취소") } }
        )
    }

    if (showAddMemoDialog) {
        var memoDraft by remember { mutableStateOf("") }
        val stampMs = currentPosMs
        AlertDialog(
            onDismissRequest = { showAddMemoDialog = false },
            title = { Text("${TimestampFormatter.formatMs(stampMs)} 구간 메모 추가") },
            text = {
                OutlinedTextField(
                    value = memoDraft,
                    onValueChange = { memoDraft = it },
                    placeholder = { Text("예: 의사 선생님이 다음 주 재방문 안내") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddMemoSegment(stampMs, memoDraft)
                    showAddMemoDialog = false
                }) { Text("추가") }
            },
            dismissButton = { TextButton(onClick = { showAddMemoDialog = false }) { Text("취소") } }
        )
    }

    if (showShareDialog) {
        AlertDialog(
            onDismissRequest = { showShareDialog = false },
            title = { Text("말노트 공유 형식") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApplePressSurface(
                        onClick = {
                            showShareDialog = false
                            onShare(false)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.canvas)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text("일반 텍스트로 공유", style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
                    }
                    ApplePressSurface(
                        onClick = {
                            showShareDialog = false
                            onShare(true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentInteractiveSoft)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text("마크다운(.md)으로 공유", style = MaterialTheme.typography.bodyLarge, color = colors.accentInteractive, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareDialog = false }) { Text("닫기") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("말노트 삭제") },
            text = { Text("녹음 파일과 텍스트가 함께 삭제됩니다. 계속할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("삭제", color = colors.accentRecord) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("취소") } }
        )
    }
}

@Composable
private fun DetailBottomAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalMalNoteColors.current.inkPrimary
) {
    val colors = LocalMalNoteColors.current
    ApplePressSurface(
        onClick = onClick,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.canvas)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(17.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    ApplePressSurface(onClick = onClick) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) colors.accentInteractiveSoft else colors.surface,
            border = BorderStroke(
                1.dp,
                if (selected) colors.accentInteractive.copy(alpha = 0.35f) else colors.hairline.copy(alpha = 0.6f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = if (selected) colors.accentInteractive else colors.inkPrimary, modifier = Modifier.size(15.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.accentInteractive else colors.inkPrimary,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SmallSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    ApplePressSurface(onClick = onClick) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) colors.accentInteractive else colors.canvas
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else colors.inkPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

private fun buildHighlightedText(
    source: String,
    query: String,
    highlightColor: Color
) = buildAnnotatedString {
    append(source)
    val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    for (token in tokens) {
        var startIdx = 0
        while (startIdx < source.length) {
            val found = source.indexOf(token, startIndex = startIdx, ignoreCase = true)
            if (found < 0) break
            addStyle(
                style = SpanStyle(color = highlightColor, fontWeight = FontWeight.SemiBold),
                start = found,
                end = found + token.length
            )
            startIdx = found + token.length
        }
    }
}
