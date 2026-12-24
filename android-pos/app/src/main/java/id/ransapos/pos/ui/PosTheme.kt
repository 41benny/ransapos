package id.ransapos.pos.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Warna merek Ganxie: biru dan kuning dari logo. */
object PosColors {
    val Navy = Color(0xFF0B2A3C)
    val NavyCard = Color(0xFF123A52)
    val NavyDark = Color(0xFF071C29)
    val Brand = Color(0xFF005C8F)
    val Gold = Color(0xFFFFC93C)
    val BrandSoft = Color(0xFFD6EAF5)
    val OnNavy = Color(0xFFF4F8FB)
    val Canvas = Color(0xFFEEF2F5)
    val SurfaceSoft = Color(0xFFF9FAFB)
    val PureWhite = Color(0xFFFFFFFF)
    val Track = Color(0xFFE2E8EE)
    val Line = Color(0xFFCBD5DE)
    val TextPrimary = Color(0xFF14212B)
    val TextMuted = Color(0xFF44525E)
    val TextSubtle = Color(0xFF6B7885)
    val JadeGreen = Color(0xFF15803D)
    val JadeSoft = Color(0xFFD1FAE5)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFFEF3C7)
    val Crimson = Color(0xFFB91C1C)
    val CrimsonSoft = Color(0xFFFEE2E2)
}

private val PosLightColorScheme = lightColorScheme(
    primary = PosColors.Navy,
    onPrimary = PosColors.OnNavy,
    primaryContainer = PosColors.NavyCard,
    onPrimaryContainer = PosColors.OnNavy,
    secondary = PosColors.Brand,
    onSecondary = Color.White,
    secondaryContainer = PosColors.BrandSoft,
    onSecondaryContainer = Color(0xFF003B5C),
    tertiary = PosColors.JadeGreen,
    onTertiary = Color.White,
    tertiaryContainer = PosColors.JadeSoft,
    onTertiaryContainer = Color(0xFF065F46),
    background = PosColors.Canvas,
    onBackground = PosColors.TextPrimary,
    surface = PosColors.SurfaceSoft,
    onSurface = PosColors.TextPrimary,
    surfaceVariant = PosColors.Track,
    onSurfaceVariant = PosColors.TextMuted,
    outline = PosColors.Line,
    error = PosColors.Crimson,
    onError = Color.White,
    errorContainer = PosColors.CrimsonSoft,
    onErrorContainer = Color(0xFF991B1B)
)

val PosTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)

val PosShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun RansaPosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PosLightColorScheme,
        typography = PosTypography,
        shapes = PosShapes,
        content = content
    )
}
