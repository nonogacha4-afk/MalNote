package com.malnote.app.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.AudioSessionPhase
import com.malnote.app.domain.AudioSessionState
import com.malnote.app.domain.TimestampFormatter
import com.malnote.app.ui.components.ApplePressSurface
import com.malnote.app.ui.theme.LocalMalNoteColors

@Composable
fun LiveRecordingSheet(
    bottomInset: Dp,
    audioState: AudioSessionState,
    waveform: List<Float>,
    placeLabel: String,
    hasMicPermission: Boolean,
    liveCaptionText: String = "",
    liveCommittedCount: Int = 0,
    onRequestPermissionsAndStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
    onStopAndSave: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalMalNoteColors.current
    val isRecording = audioState.phase == AudioSessionPhase.RECORDING
    val isPaused = audioState.phase == AudioSessionPhase.PAUSED && audioState.activeAudioPath != null && audioState.activeNoteId == null
    val active = isRecording || isPaused

    val pulseInf = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by pulseInf.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "rec_pulse_alpha"
    )

    Surface(
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .padding(bottom = bottomInset + 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.hairline)
            )

            // Status & GPS place pill row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isRecording) colors.accentRecord.copy(alpha = 0.12f) else colors.surfaceSecondary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isRecording -> colors.accentRecord.copy(alpha = pulseAlpha)
                                        isPaused -> colors.inkSecondary
                                        else -> colors.inkTertiary
                                    }
                                )
                        )
                        Text(
                            text = when {
                                isRecording -> "녹음 중"
                                isPaused -> "일시정지"
                                !hasMicPermission -> "마이크 권한 필요"
                                else -> "녹음 대기"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRecording) colors.accentRecord else colors.inkSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.canvas,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = colors.accentInteractive,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = placeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
            }

            // Large Apple tabular timer
            Text(
                text = TimestampFormatter.formatMs(if (active) audioState.elapsedMs else 0L),
                fontSize = 48.sp,
                lineHeight = 54.sp,
                letterSpacing = (-1.0).sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum")
            )

            // Real-time 36-bar microphone amplitude waveform
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.canvas,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            ) {
                LiveWaveformCanvas(
                    bars = waveform,
                    activeColor = if (isRecording) colors.accentRecord else colors.inkTertiary.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }

            // Real-time live caption preview card during active recording
            if (active) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.canvas,
                    border = BorderStroke(1.dp, colors.hairline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "실시간 자막",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accentInteractive,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (liveCommittedCount > 0) {
                                Text(
                                    text = "${liveCommittedCount}구간 기록됨",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.inkTertiary
                                )
                            }
                        }
                        Text(
                            text = liveCaptionText.ifBlank { "말씀하시면 3~4초 간격으로 실시간 미리보기가 표시됩니다…" },
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 13.5.sp,
                            maxLines = 3,
                            color = if (liveCaptionText.isBlank()) colors.inkTertiary else colors.inkPrimary
                        )
                    }
                }
            }

            Text(
                text = if (active) "크래시 안전 WAV 저장 · 종료 즉시 1~3초 완성" else "버튼을 누르면 즉시 오프라인 녹음이 시작됩니다",
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary
            )

            Spacer(modifier = Modifier.height(2.dp))

            if (!active) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ApplePressSurface(
                        onClick = onRequestPermissionsAndStart,
                        pressedScale = 0.93f,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.accentRecord)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "녹음 시작",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                ApplePressSurface(onClick = onClose) {
                    Text(
                        text = "닫기",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkTertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Discard
                    ApplePressSurface(
                        onClick = onDiscard,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceSecondary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "녹음 취소",
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Stop & Save (Primary)
                    ApplePressSurface(
                        onClick = onStopAndSave,
                        pressedScale = 0.93f,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.accentRecord)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "저장하고 종료",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    // Pause / Resume
                    ApplePressSurface(
                        onClick = if (isRecording) onPause else onResume,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(colors.accentInteractiveSoft)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isRecording) "일시정지" else "계속 녹음",
                            tint = colors.accentInteractive,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveWaveformCanvas(
    bars: List<Float>,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = bars.size.coerceAtLeast(1)
        val totalGap = size.width * 0.38f
        val barWidth = (size.width - totalGap) / count
        val gap = if (count > 1) totalGap / (count - 1) else 0f
        val midY = size.height / 2f

        for (i in bars.indices) {
            val amp = bars[i].coerceIn(0.06f, 1f)
            val barH = (size.height * amp).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(x, midY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
