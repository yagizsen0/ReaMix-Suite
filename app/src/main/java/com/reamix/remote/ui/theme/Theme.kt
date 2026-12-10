package com.reamix.remote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object StudioColors {
    val Background = Color(0xFF111318)
    val ChannelStrip = Color(0xFF1B1F27)
    val ElevatedSurface = Color(0xFF262C36)
    val SurfaceHighlight = Color(0xFF303846)
    val Border = Color(0xFF2D3442)
    val RecessedSlot = Color(0xFF0A0C10)

    val TextPrimary = Color(0xFFECEFF4)
    val TextSecondary = Color(0xFF9AA5B4)
    val TextMuted = Color(0xFF667082)

    // Authentic hardware illuminated indicator colors
    val MuteActive = Color(0xFFE53935)
    val SoloActive = Color(0xFFFFB300)
    val RecArmActive = Color(0xFFFF1744)
    val SelectedAccent = Color(0xFF00E5FF)
    val PlayActive = Color(0xFF00E676)

    // Connection status indicators
    val Connected = Color(0xFF00E676)
    val Reconnecting = Color(0xFFFFB300)
    val Disconnected = Color(0xFFE53935)

    // VU Meter gradient stops
    val MeterGreen = Color(0xFF00E676)
    val MeterYellow = Color(0xFFFFD600)
    val MeterRed = Color(0xFFFF1744)
    val MeterTrackOff = Color(0xFF141820)

    // Metallic fader cap shading
    val FaderCapTop = Color(0xFFE2E7F0)
    val FaderCapBody = Color(0xFFA9B3C2)
    val FaderCapShadow = Color(0xFF566070)
    val FaderCapNotch = Color(0xFF12161D)
}

private val ReaMixDarkColorScheme = darkColorScheme(
    primary = StudioColors.SelectedAccent,
    onPrimary = Color(0xFF001F24),
    secondary = StudioColors.SoloActive,
    onSecondary = Color(0xFF1A1200),
    tertiary = StudioColors.PlayActive,
    onTertiary = Color(0xFF00210E),
    background = StudioColors.Background,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.ChannelStrip,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.ElevatedSurface,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.Border,
    error = StudioColors.MuteActive,
    onError = Color.White
)

val ReaMixTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp
    )
)

@Composable
fun ReaMixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReaMixDarkColorScheme,
        typography = ReaMixTypography,
        content = content
    )
}
