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

/**
 * Analog Studio Mixing Console Color System (SSL / Neve / API hardware palette).
 * Preserves all existing token names for 100% zero-regression compatibility across screens
 * while introducing brushed gunmetal aluminum, walnut wood side-cheeks, silkscreen inks,
 * smoked-glass LED windows, and discrete hardware LED colors.
 */
object StudioColors {
    // Hardware Chassis & Brushed Gunmetal Aluminum Surfaces
    val Background = Color(0xFF14161A)           // Deep console bay shadow
    val ChassisFaceplate = Color(0xFF22252A)     // Brushed gunmetal aluminum top plate
    val ChassisHighlight = Color(0xFF2D3138)     // Brushed metal upper highlight
    val ChassisShadow = Color(0xFF14161A)        // Brushed metal lower shadow
    val ChannelStrip = Color(0xFF1A1D21)         // Recessed channel strip well
    val MasterStrip = Color(0xFF1F2228)          // Master bus gunmetal faceplate
    val ElevatedSurface = Color(0xFF262A31)      // Raised metallic panel / keycap
    val SurfaceHighlight = Color(0xFF343942)     // Engraved metallic top/left bevel
    val Border = Color(0xFF343942)               // Brushed panel seam border
    val OuterShadow = Color(0xFF0B0C0E)          // Deep outer recess drop shadow
    val RecessedSlot = Color(0xFF090A0C)         // Smoked dark glass / fader dust slot

    // Walnut Wood Side-Cheeks (far left & far right console edge trim)
    val WalnutHighlight = Color(0xFF5D3824)
    val WalnutMid = Color(0xFF4A2C1D)
    val WalnutDark = Color(0xFF2E1910)
    val WalnutEdge = Color(0xFF1C0E08)
    val BrassTrim = Color(0xFF8B6B3F)

    // Hardware Silkscreen Typography Inks (off-white / warm silver on brushed gunmetal)
    val TextPrimary = Color(0xFFE6E2D8)          // Crisp off-white silkscreen ink
    val TextSecondary = Color(0xFFA8ACB4)        // Warm silver silkscreen markings
    val TextMuted = Color(0xFF6E737D)            // Subtle engraved aluminum ticks

    // Authentic Hardware LED & Backlit Keycap Colors
    val MuteActive = Color(0xFFE53935)           // Warm illuminated crimson red
    val SoloActive = Color(0xFFFFB300)           // Warm console amber / gold
    val RecArmActive = Color(0xFFFF1744)         // Bright studio tally red
    val SelectedAccent = Color(0xFF29B6F6)       // Warm cyan / ice blue console LED
    val PlayActive = Color(0xFF00E676)           // Classic emerald console green
    val LedAmber = Color(0xFFFFB74D)             // Retro warm amber meter-bridge LED
    val PhosphorCurve = Color(0xFF26E5C8)        // CRT phosphor teal EQ response trace
    val PhosphorAmber = Color(0xFFFFB74D)        // CRT phosphor warm amber accent

    // Connection Status Hardware LEDs
    val Connected = Color(0xFF00E676)
    val Reconnecting = Color(0xFFFFB300)
    val Disconnected = Color(0xFFE53935)

    // Discrete Segmented LED Ladder VU Meter (Lit + Unlit Dark Glass Sockets)
    val MeterGreen = Color(0xFF00E676)
    val MeterGreenOff = Color(0xFF1A261E)
    val MeterYellow = Color(0xFFFFC400)
    val MeterYellowOff = Color(0xFF292416)
    val MeterRed = Color(0xFFFF1744)
    val MeterRedOff = Color(0xFF2B1618)
    val MeterTrackOff = Color(0xFF090A0C)

    // 3D Sculpted Graphite / Brushed-Silver Console Fader Cap
    val FaderCapTop = Color(0xFFDDDAD1)
    val FaderCapBody = Color(0xFF9399A3)
    val FaderCapShadow = Color(0xFF474C55)
    val FaderCapNotch = Color(0xFF17191E)

    // Iconic Anodized Crimson Red Master Fader Cap
    val MasterCapTop = Color(0xFFFF6659)
    val MasterCapBody = Color(0xFFD32F2F)
    val MasterCapWaist = Color(0xFF8E1616)
    val MasterCapShadow = Color(0xFF5D0C0C)

    // Rotary Potentiometer Hardware Shading
    val KnobSkirtDark = Color(0xFF15181C)
    val KnobSkirtLight = Color(0xFF2E333B)
    val KnobCapTop = Color(0xFF4D5460)
    val KnobCapBottom = Color(0xFF23272F)
}

private val ReaMixAnalogColorScheme = darkColorScheme(
    primary = StudioColors.SelectedAccent,
    onPrimary = Color(0xFF051822),
    secondary = StudioColors.SoloActive,
    onSecondary = Color(0xFF1C1300),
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
        letterSpacing = 0.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.25.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp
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
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 0.35.sp
    )
)

@Composable
fun ReaMixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ReaMixAnalogColorScheme,
        typography = ReaMixTypography,
        content = content
    )
}
