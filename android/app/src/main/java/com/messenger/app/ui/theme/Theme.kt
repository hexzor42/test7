package com.messenger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Caducei — дизайн-система 1.0 по HTML-прототипу и ТЗ
 * Палитра из прототипа index (5).html:
 * --brand:#7561A8 --brand-light:#EEEAF5 --accent:#D59662 --ink:#2D2934
 * --bg:#F7F6F8 --surface:#fff --bubble:#F0EDF4 --success:#6D917D --danger:#B96467
 */

// Light
private val Brand = Color(0xFF7561A8)
private val BrandDark = Color(0xFF59477F)
private val BrandLight = Color(0xFFEEEAF5)
private val BrandPale = Color(0xFFF7F4FA)
private val Ink = Color(0xFF2D2934)
private val Muted = Color(0xFF898391)
private val Line = Color(0xFFECE9EF)
private val Bg = Color(0xFFF7F6F8)
private val Surface = Color(0xFFFFFFFF)
private val Bubble = Color(0xFFF0EDF4)
private val Accent = Color(0xFFD59662)
private val Success = Color(0xFF6D917D)
private val Danger = Color(0xFFB96467)

private val CaduceiLightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = BrandLight,
    onPrimaryContainer = Brand,
    secondary = BrandDark,
    onSecondary = Color.White,
    tertiary = Accent,
    onTertiary = Color.White,
    background = Bg,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = BrandPale,
    onSurfaceVariant = Muted,
    outline = Line,
    outlineVariant = Line,
    error = Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFFE9E9),
    secondaryContainer = Bubble
)

// Dark из прототипа body.dark
private val DarkBg = Color(0xFF211E26)
private val DarkSurface = Color(0xFF2A2630)
private val DarkBubble = Color(0xFF393340)
private val DarkLine = Color(0xFF403A47)
private val DarkMuted = Color(0xFFAAA4B1)
private val DarkBrandLight = Color(0xFF433950)

private val CaduceiDarkColors = darkColorScheme(
    primary = Color(0xFFB8A6D9),
    onPrimary = Color(0xFF2D2140),
    primaryContainer = DarkBrandLight,
    onPrimaryContainer = Color(0xFFF0EDF4),
    secondary = Color(0xFFC4B5E3),
    onSecondary = Color(0xFF211E26),
    tertiary = Accent,
    onTertiary = Color.White,
    background = DarkBg,
    onBackground = Color(0xFFF0EDF4),
    surface = DarkSurface,
    onSurface = Color(0xFFF0EDF4),
    surfaceVariant = DarkBubble,
    onSurfaceVariant = DarkMuted,
    outline = DarkLine,
    outlineVariant = DarkLine,
    error = Color(0xFFE88A8E),
    onError = Color(0xFF4A0E12),
    errorContainer = Color(0xFF5A2528),
    secondaryContainer = Color(0xFF393440)
)

// Увеличенная типографика: +1..2sp и жирнее — по просьбе пользователя
private val CaduceiTypography = Typography(
    displayLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp),
    displayMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp)
)

@Composable
fun CaduceiTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) CaduceiDarkColors else CaduceiLightColors, typography = CaduceiTypography, content = content)
}

@Composable
fun MessengerTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CaduceiTheme(dark, content)
}

// Public colors for manual use (совместимость со старым кодом + прототип)
object CaduceiColors {
    val Indigo: Color = Color(0xFF7561A8)
    val Primary: Color = Color(0xFF7561A8)
    val Brand: Color = Color(0xFF7561A8)
    val BrandDark: Color = Color(0xFF59477F)
    val BrandLight: Color = Color(0xFFEEEAF5)
    val Violet: Color = Color(0xFF7561A8)
    val Coral: Color = Color(0xFFD59662)
    val Mint: Color = Color(0xFF6D917D)
    val Accent: Color = Color(0xFFD59662)
    val Success: Color = Color(0xFF6D917D)
    val Danger: Color = Color(0xFFB96467)
    val Bg: Color = Color(0xFFF7F6F8)
    val Surface: Color = Color(0xFFFFFFFF)
    val Line: Color = Color(0xFFECE9EF)
    val Muted: Color = Color(0xFF898391)
    val Ink: Color = Color(0xFF2D2934)
    val Bubble: Color = Color(0xFFF0EDF4)
    val GradStart: Color = Color(0xFF7561A8)
    val GradEnd: Color = Color(0xFF8875AD)
    val GradAccent: Color = Color(0xFFD59662)
    // аватары как в прототипе
    val AvLilac: List<Color> = listOf(Color(0xFFB2A0CE), Color(0xFF7663A6))
    val AvCoral: List<Color> = listOf(Color(0xFFE5A68E), Color(0xFFBD786B))
    val AvOlive: List<Color> = listOf(Color(0xFF9CA988), Color(0xFF718063))
    val AvBlue: List<Color> = listOf(Color(0xFF91A6B6), Color(0xFF5F778B))
    val AvGold: List<Color> = listOf(Color(0xFFD8B880), Color(0xFFAF8550))
    val AvRose: List<Color> = listOf(Color(0xFFD7A5B4), Color(0xFFA76F82))
}
