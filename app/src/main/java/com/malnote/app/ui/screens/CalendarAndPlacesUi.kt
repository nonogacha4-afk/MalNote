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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.AudioSessionState
import com.malnote.app.domain.PlaceAlias
import com.malnote.app.domain.PlaceSummary
import com.malnote.app.domain.VoiceNote
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.theme.LocalMalNoteColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun CalendarTabContent(
    yearMonth: YearMonth,
    selectedDay: Int,
    dayCounts: Map<Int, Int>,
    allNotes: List<VoiceNote>,
    audioState: AudioSessionState,
    bottomPadding: Dp,
    onStepMonth: (Long) -> Unit,
    onSelectDay: (Int) -> Unit,
    onTogglePlayNote: (VoiceNote) -> Unit,
    onOpenNote: (VoiceNote) -> Unit
) {
    val colors = LocalMalNoteColors.current
    val today = LocalDate.now()
    val firstDayOfWeekIndex = yearMonth.atDay(1).dayOfWeek.value % 7 // Sun = 0
    val daysInMonth = yearMonth.lengthOfMonth()
    val totalSlots = ((firstDayOfWeekIndex + daysInMonth + 6) / 7) * 7
    val selectedDateNotes = remember(allNotes, yearMonth, selectedDay) {
        val zone = ZoneId.systemDefault()
        allNotes.filter { note ->
            val d = Instant.ofEpochMilli(note.createdAtMillis).atZone(zone).toLocalDate()
            d.year == yearMonth.year && d.monthValue == yearMonth.monthValue && d.dayOfMonth == selectedDay
        }.sortedByDescending { it.createdAtMillis }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomPadding + 96.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ApplePressSurface(
                            onClick = { onStepMonth(-1L) },
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(colors.canvas)
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, "이전 달", tint = colors.inkPrimary)
                        }
                        Text(
                            text = "${yearMonth.year}년 ${yearMonth.monthValue}월",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = colors.inkPrimary
                        )
                        ApplePressSurface(
                            onClick = { onStepMonth(1L) },
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(colors.canvas)
                        ) {
                            Icon(Icons.Rounded.ChevronRight, "다음 달", tint = colors.inkPrimary)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { idx, label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = when (idx) {
                                    0 -> colors.accentRecord
                                    6 -> colors.accentInteractive
                                    else -> colors.inkTertiary
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    for (row in 0 until (totalSlots / 7)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val slot = row * 7 + col
                                val day = slot - firstDayOfWeekIndex + 1
                                if (day in 1..daysInMonth) {
                                    val isSelected = day == selectedDay
                                    val isToday = yearMonth.year == today.year &&
                                        yearMonth.monthValue == today.monthValue &&
                                        day == today.dayOfMonth
                                    val count = dayCounts[day] ?: 0
                                    ApplePressSurface(
                                        onClick = { onSelectDay(day) },
                                        pressedScale = 0.9f,
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            isSelected -> colors.accentInteractive
                                                            isToday -> colors.accentRecord.copy(alpha = 0.14f)
                                                            else -> Color.Transparent
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = day.toString(),
                                                    fontSize = 13.5.sp,
                                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                                                    color = when {
                                                        isSelected -> Color.White
                                                        isToday -> colors.accentRecord
                                                        col == 0 -> colors.accentRecord.copy(alpha = 0.85f)
                                                        col == 6 -> colors.accentInteractive.copy(alpha = 0.85f)
                                                        else -> colors.inkPrimary
                                                    }
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (count > 0) {
                                                            if (isSelected) colors.accentInteractive else colors.accentInteractive.copy(alpha = 0.8f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).height(46.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "${yearMonth.monthValue}월 ${selectedDay}일 기록 (${selectedDateNotes.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.inkPrimary,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }

        if (selectedDateNotes.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "이 날에 저장된 말노트가 없어요.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkTertiary,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(selectedDateNotes, key = { it.id }) { note ->
                VoiceNoteCard(
                    note = note,
                    isPlaying = audioState.activeNoteId == note.id && audioState.phase == AudioSessionPhase.PLAYING,
                    onTogglePlay = { onTogglePlayNote(note) },
                    onClick = { onOpenNote(note) }
                )
            }
        }
    }
}

@Composable
fun PlacesTabContent(
    placeSummaries: List<PlaceSummary>,
    placeAliases: List<PlaceAlias>,
    bottomPadding: Dp,
    onOpenPlaceInNotes: (String) -> Unit,
    onRequestLocationAndRegisterAlias: (String) -> Unit,
    onDeleteAlias: (Long) -> Unit
) {
    val colors = LocalMalNoteColors.current
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomPadding + 96.dp)
    ) {
        item {
            ApplePressSurface(
                onClick = { showAddDialog = true },
                pressedScale = 0.985f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.accentInteractiveSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.accentInteractive),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AddLocationAlt, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "현재 위치를 장소 별명으로 등록",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 16.sp,
                                color = colors.inkPrimary
                            )
                            Text(
                                text = "반경 150m 안에서 녹음하면 자동으로 이름이 붙어요",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkSecondary
                            )
                        }
                    }
                }
            }
        }

        if (placeAliases.isNotEmpty()) {
            item {
                Text(
                    text = "내 장소 별명 (150m 자동 인식)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }
            items(placeAliases, key = { it.id }) { alias ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.LocationOn, null, tint = colors.accentInteractive, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(alias.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                            Text(
                                text = "반경 ${alias.radiusMeters.toInt()}m",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.inkSecondary
                            )
                        }
                        ApplePressSurface(onClick = { onDeleteAlias(alias.id) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "별명 삭제", tint = colors.inkTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "장소별 기록 모음",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
            )
        }

        if (placeSummaries.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "녹음을 남기면 장소별로 자동 정리됩니다.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkTertiary,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(placeSummaries, key = { it.placeLabel }) { summary ->
                ApplePressSurface(
                    onClick = { onOpenPlaceInNotes(summary.placeLabel) },
                    pressedScale = 0.98f,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.canvas),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.LocationOn, null, tint = colors.accentInteractive, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = summary.placeLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${summary.noteCount}개",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colors.accentInteractive,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(Icons.Rounded.ChevronRight, null, tint = colors.inkTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var nameDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("현재 위치 별명 등록") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("집", "회사", "병원", "카페")) { preset ->
                            ApplePressSurface(onClick = { nameDraft = preset }) {
                                Surface(shape = RoundedCornerShape(999.dp), color = colors.surfaceSecondary) {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.inkPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("장소 이름") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRequestLocationAndRegisterAlias(nameDraft)
                    showAddDialog = false
                }) { Text("등록") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("취소") } }
        )
    }
}
