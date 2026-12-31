package com.malnote.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.MalNoteTab
import com.malnote.app.ui.theme.LocalMalNoteColors
import com.malnote.app.ui.theme.MalNoteSprings

/**
 * Instant pointer-down response (scale 0.97f + same-frame haptic tick).
 * Commits action on pointer-up and cancels gracefully if released outside.
 */
@Composable
fun ApplePressSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.97f,
    enableHaptic: Boolean = true,
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = MalNoteSprings.pressScale,
        label = "apple_press_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(onClick, enableHaptic) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        if (enableHaptic) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val released = tryAwaitRelease()
                        isPressed = false
                        if (released) onClick()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun MalNoteFloatingDock(
    selectedTab: MalNoteTab,
    onSelectTab: (MalNoteTab) -> Unit,
    onRecordClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMalNoteColors.current
    val dockShape = RoundedCornerShape(34.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Translucent floating tab capsule with symmetric top/bottom padding
        Surface(
            shape = dockShape,
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.dockTopRim),
            modifier = Modifier
                .weight(1f)
                .height(68.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.10f)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockTabItem(
                    icon = Icons.Rounded.GraphicEq,
                    label = MalNoteTab.NOTES.label,
                    selected = selectedTab == MalNoteTab.NOTES,
                    onClick = { onSelectTab(MalNoteTab.NOTES) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Rounded.CalendarMonth,
                    label = MalNoteTab.CALENDAR.label,
                    selected = selectedTab == MalNoteTab.CALENDAR,
                    onClick = { onSelectTab(MalNoteTab.CALENDAR) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Rounded.LocationOn,
                    label = MalNoteTab.PLACES.label,
                    selected = selectedTab == MalNoteTab.PLACES,
                    onClick = { onSelectTab(MalNoteTab.PLACES) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Tactile 1-tap primary Record button with subtle inner specular rim
        ApplePressSurface(
            onClick = onRecordClick,
            pressedScale = 0.93f,
            modifier = Modifier
                .size(68.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = colors.accentRecord.copy(alpha = 0.35f),
                    spotColor = colors.accentRecord.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(colors.accentRecord)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "녹음 시작",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMalNoteColors.current
    val tint by animateColorAsState(
        targetValue = if (selected) colors.accentInteractive else colors.inkSecondary,
        animationSpec = MalNoteSprings.default(),
        label = "dock_tab_tint"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) colors.accentInteractiveSoft else Color.Transparent,
        animationSpec = MalNoteSprings.default(),
        label = "dock_tab_pill"
    )

    ApplePressSurface(
        onClick = onClick,
        pressedScale = 0.95f,
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(27.dp))
            .background(pillColor)
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                style = TextStyle(
                    color = tint,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.1.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            )
        }
    }
}
