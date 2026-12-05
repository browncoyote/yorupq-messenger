package dev.tokyonight.pqmessenger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TokyoNightColors {
    val Background = Color(0xFF1A1B26)
    val Storm = Color(0xFF24283B)
    val SurfaceElevated = Color(0xFF292E42)
    val Border = Color(0xFF3B4261)
    val Foreground = Color(0xFFC0CAF5)
    val ForegroundMuted = Color(0xFFA9B1D6)
    val Comment = Color(0xFF565F89)
    val Blue = Color(0xFF7AA2F7)
    val Cyan = Color(0xFF7DCFFF)
    val Purple = Color(0xFFBB9AF7)
    val Green = Color(0xFF9ECE6A)
    val Yellow = Color(0xFFE0AF68)
    val Red = Color(0xFFF7768E)
    val OutgoingBubble = Color(0xFF283457)
}

private val TokyoNightColorScheme = darkColorScheme(
    primary = TokyoNightColors.Blue,
    onPrimary = TokyoNightColors.Background,
    secondary = TokyoNightColors.Purple,
    onSecondary = TokyoNightColors.Background,
    tertiary = TokyoNightColors.Cyan,
    onTertiary = TokyoNightColors.Background,
    background = TokyoNightColors.Background,
    onBackground = TokyoNightColors.Foreground,
    surface = TokyoNightColors.Storm,
    onSurface = TokyoNightColors.Foreground,
    surfaceVariant = TokyoNightColors.SurfaceElevated,
    onSurfaceVariant = TokyoNightColors.ForegroundMuted,
    outline = TokyoNightColors.Border,
    error = TokyoNightColors.Red,
    onError = TokyoNightColors.Background
)

private val TokyoNightTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        letterSpacing = (-0.3).sp,
        color = TokyoNightColors.Foreground
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = TokyoNightColors.Foreground
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = TokyoNightColors.Foreground
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = TokyoNightColors.ForegroundMuted
    )
)

@Composable
fun TokyoNightTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TokyoNightColorScheme,
        typography = TokyoNightTypography,
        content = content
    )
}
