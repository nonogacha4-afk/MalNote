package com.malnote.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.malnote.app.domain.ThemePreference

data class MalNoteColors(
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSecondary: Color,
    val hairline: Color,
    val dockTopRim: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val accentRecord: Color,
    val accentInteractive: Color,
    val accentInteractiveSoft: Color
)

private val LightMalNoteColors = MalNoteColors(
    canvas = Color(0xFFF5F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xDBFFFFFF),
    surfaceSecondary = Color(0xFFECECF0),
    hairline = Color(0xFFD8D8DC),
    dockTopRim = Color(0x99FFFFFF),
    inkPrimary = Color(0xFF1D1D1F),
    inkSecondary = Color(0xFF6E6E73),
    inkTertiary = Color(0xFF8E8E93),
    accentRecord = Color(0xFFFF3B30),
    accentInteractive = Color(0xFF007AFF),
    accentInteractiveSoft = Color(0xFFE5F1FF)
)

private val DarkMalNoteColors = MalNoteColors(
    canvas = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xD12C2C2E),
    surfaceSecondary = Color(0xFF2C2C2E),
    hairline = Color(0xFF38383A),
    dockTopRim = Color(0x33FFFFFF),
    inkPrimary = Color(0xFFF5F5F7),
    inkSecondary = Color(0xFF98989D),
    inkTertiary = Color(0xFF636366),
    accentRecord = Color(0xFFFF453A),
    accentInteractive = Color(0xFF0A84FF),
    accentInteractiveSoft = Color(0xFF0A2948)
)

val LocalMalNoteColors = staticCompositionLocalOf { LightMalNoteColors }
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Apple-aligned spring defaults:
 * - Default: critically damped (no overshoot) for tabs, chips, and transitions.
 * - Momentum: slight bounce reserved for drag/flick-released sheets.
 */
object MalNoteSprings {
    fun <T> default(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 450f)
    fun <T> momentum(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 420f)
    val pressScale: SpringSpec<Float> = spring(dampingRatio = 1.0f, stiffness = 900f)
}

private val MalNoteTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun MalNoteTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
    val colors = if (darkTheme) DarkMalNoteColors else LightMalNoteColors
    val m3Colors = if (darkTheme) {
        darkColorScheme(
            primary = colors.accentInteractive,
            background = colors.canvas,
            surface = colors.surface,
            onBackground = colors.inkPrimary,
            onSurface = colors.inkPrimary
        )
    } else {
        lightColorScheme(
            primary = colors.accentInteractive,
            background = colors.canvas,
            surface = colors.surface,
            onBackground = colors.inkPrimary,
            onSurface = colors.inkPrimary
        )
    }

    CompositionLocalProvider(
        LocalMalNoteColors provides colors,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = m3Colors,
            typography = MalNoteTypography,
            content = content
        )
    }
}
