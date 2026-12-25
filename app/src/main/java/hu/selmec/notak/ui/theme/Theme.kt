package hu.selmec.notak.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Selmeci "Pergamen / Daloskönyv" világos paletta
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E4D3B),          // Erdész / bányász mélyzöld
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EAD9),
    onPrimaryContainer = Color(0xFF0A261B),
    secondary = Color(0xFF9C6F1E),        // Bányalámpa sárgaréz / arany
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E3B7),
    onSecondaryContainer = Color(0xFF332100),
    tertiary = Color(0xFF7B3E2A),         // Vörösréz / tölgy
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFADBD0),
    onTertiaryContainer = Color(0xFF331107),
    background = Color(0xFFFAF6EE),       // Meleg pergamen
    onBackground = Color(0xFF1E1B16),
    surface = Color(0xFFFAF6EE),
    onSurface = Color(0xFF1E1B16),
    surfaceVariant = Color(0xFFEDE5D5),
    onSurfaceVariant = Color(0xFF524A3E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F0E4),
    surfaceContainer = Color(0xFFF0E9DA),
    surfaceContainerHigh = Color(0xFFE9E0CE),
    surfaceContainerHighest = Color(0xFFE2D8C4),
    outline = Color(0xFF837867),
    outlineVariant = Color(0xFFD5CBB8),
)

// Selmeci "Bányalámpa / Esti szakestély" sötét paletta
private val DarkColors = darkColorScheme(
    primary = Color(0xFF86D1AE),
    onPrimary = Color(0xFF063322),
    primaryContainer = Color(0xFF1A4B38),
    onPrimaryContainer = Color(0xFFCFF3DF),
    secondary = Color(0xFFE6BE67),
    onSecondary = Color(0xFF3B2800),
    secondaryContainer = Color(0xFF563E0B),
    onSecondaryContainer = Color(0xFFFFE5B0),
    tertiary = Color(0xFFE7A28B),
    onTertiary = Color(0xFF45190A),
    tertiaryContainer = Color(0xFF5F2B1A),
    onTertiaryContainer = Color(0xFFFFDBD0),
    background = Color(0xFF141310),
    onBackground = Color(0xFFEDE7DC),
    surface = Color(0xFF141310),
    onSurface = Color(0xFFEDE7DC),
    surfaceVariant = Color(0xFF2B2720),
    onSurfaceVariant = Color(0xFFC4B9A6),
    surfaceContainerLowest = Color(0xFF0F0E0B),
    surfaceContainerLow = Color(0xFF1C1A16),
    surfaceContainer = Color(0xFF221F1A),
    surfaceContainerHigh = Color(0xFF2C2821),
    surfaceContainerHighest = Color(0xFF37322A),
    outline = Color(0xFF8E8473),
    outlineVariant = Color(0xFF443E34),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 26.sp,
    ),
)

@Composable
fun SelmeciNotakTheme(
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = darkThemeOverride ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
