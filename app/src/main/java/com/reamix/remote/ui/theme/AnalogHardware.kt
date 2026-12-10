package com.reamix.remote.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Brushed gunmetal aluminum faceplate modifier with engraved top/left bevel highlight,
 * bottom/right recess shadow, and subtle horizontal brushed-metal texture lines.
 */
fun Modifier.brushedAluminumSurface(
    cornerRadius: Dp = 6.dp,
    topColor: Color = StudioColors.ChassisHighlight,
    midColor: Color = StudioColors.ChassisFaceplate,
    bottomColor: Color = StudioColors.ChannelStrip,
    highlightBorder: Color = StudioColors.SurfaceHighlight,
    accentBorder: Color? = null
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topColor,
                0.28f to midColor,
                1.0f to bottomColor
            )
        )
    )
    .drawWithContent {
        drawContent()
        val r = cornerRadius.toPx()
        // Subtle brushed horizontal sheen across upper faceplate
        val step = 4.dp.toPx()
        var y = 2.dp.toPx()
        var idx = 0
        while (y < size.height && idx < 48) {
            if (idx % 2 == 0) {
                drawLine(
                    color = Color.White.copy(alpha = 0.018f),
                    start = Offset(1f, y),
                    end = Offset(size.width - 1f, y),
                    strokeWidth = 1f
                )
            }
            y += step
            idx++
        }

        // Top & left metallic bevel highlight
        drawLine(
            color = (accentBorder ?: highlightBorder).copy(alpha = if (accentBorder != null) 0.85f else 0.72f),
            start = Offset(r, 0.7f),
            end = Offset(size.width - r, 0.7f),
            strokeWidth = 1.dp.toPx()
        )
        // Bottom & right outer drop shadow edge
        drawLine(
            color = StudioColors.OuterShadow.copy(alpha = 0.92f),
            start = Offset(r, size.height - 0.7f),
            end = Offset(size.width - r, size.height - 0.7f),
            strokeWidth = 1.2.dp.toPx()
        )
        // Crisp outer metallic seam
        drawRoundRect(
            color = accentBorder ?: StudioColors.Border.copy(alpha = 0.75f),
            topLeft = Offset(0.5f, 0.5f),
            size = Size(size.width - 1f, size.height - 1f),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = if (accentBorder != null) 1.4.dp.toPx() else 0.9.dp.toPx())
        )
    }

/**
 * Recessed dark smoked-glass LED readout window (used for Timecode, BPM, dB displays, scribble strips).
 */
fun Modifier.recessedGlassBezel(
    cornerRadius: Dp = 5.dp,
    borderColor: Color = StudioColors.Border
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF060709),
                StudioColors.RecessedSlot,
                Color(0xFF101318)
            )
        )
    )
    .drawWithContent {
        drawContent()
        val r = cornerRadius.toPx()
        // Subtle smoked-glass reflection line across top edge
        drawLine(
            color = Color.White.copy(alpha = 0.055f),
            start = Offset(r, 1.5.dp.toPx()),
            end = Offset(size.width - r, 1.5.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
        // Recessed shadow border
        drawRoundRect(
            color = borderColor.copy(alpha = 0.85f),
            topLeft = Offset(0.5f, 0.5f),
            size = Size(size.width - 1f, size.height - 1f),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = 1.dp.toPx())
        )
    }

/**
 * Thin authentic Walnut Wood Side-Cheek trim docked strictly at the far left and far right
 * edges of the analog mixer console (6dp–8dp wide so it never steals fader width).
 */
@Composable
fun WalnutWoodSideCheek(
    isLeft: Boolean,
    width: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
    ) {
        val w = size.width
        val h = size.height

        // Base warm walnut horizontal curvature gradient
        val woodBrush = if (isLeft) {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to StudioColors.WalnutEdge,
                    0.32f to StudioColors.WalnutHighlight,
                    0.72f to StudioColors.WalnutMid,
                    0.92f to StudioColors.WalnutDark,
                    1.00f to StudioColors.OuterShadow
                ),
                startX = 0f,
                endX = w
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to StudioColors.OuterShadow,
                    0.08f to StudioColors.WalnutDark,
                    0.28f to StudioColors.WalnutMid,
                    0.68f to StudioColors.WalnutHighlight,
                    1.00f to StudioColors.WalnutEdge
                ),
                startX = 0f,
                endX = w
            )
        }
        drawRect(brush = woodBrush, topLeft = Offset.Zero, size = size)

        // Subtle organic vertical woodgrain striations
        val grainOffsets = floatArrayOf(0.22f, 0.44f, 0.63f, 0.81f)
        for (i in grainOffsets.indices) {
            val gx = w * grainOffsets[i]
            drawLine(
                color = if (i % 2 == 0) StudioColors.WalnutEdge.copy(alpha = 0.42f)
                else StudioColors.BrassTrim.copy(alpha = 0.16f),
                start = Offset(gx, 0f),
                end = Offset(gx, h),
                strokeWidth = 0.9.dp.toPx()
            )
        }

        // Thin chamfered metallic inner edge where wood meets gunmetal chassis
        val seamX = if (isLeft) w - 0.8.dp.toPx() else 0.8.dp.toPx()
        drawLine(
            color = StudioColors.BrassTrim.copy(alpha = 0.35f),
            start = Offset(seamX, 0f),
            end = Offset(seamX, h),
            strokeWidth = 0.9.dp.toPx()
        )
    }
}

/**
 * Tiny brushed-steel rack hex screw accent for the Meter Bridge, Rack EQ faceplate, and modal headers.
 */
@Composable
fun RackHexScrew(
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        // Recessed screw countersink
        drawCircle(color = StudioColors.OuterShadow, radius = radius, center = c)
        // Metallic screw head
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF6B717D), Color(0xFF2D3138)),
                start = Offset(0f, 0f),
                end = Offset(this.size.width, this.size.height)
            ),
            radius = radius * 0.86f,
            center = c
        )
        // Inner dark hex/slot recess
        drawCircle(color = Color(0xFF14161A), radius = radius * 0.36f, center = c)
        drawLine(
            color = Color(0xFF090A0C),
            start = Offset(c.x - radius * 0.42f, c.y - radius * 0.42f),
            end = Offset(c.x + radius * 0.42f, c.y + radius * 0.42f),
            strokeWidth = 0.9.dp.toPx()
        )
    }
}

/**
 * Physical panel-mounted hardware LED jewel with soft radial outer glow when lit.
 */
@Composable
fun HardwareLedDot(
    color: Color,
    isLit: Boolean,
    size: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        if (isLit) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.55f), Color.Transparent),
                    center = c,
                    radius = r * 2.1f
                ),
                radius = r * 2.1f,
                center = c
            )
            // Dark chrome bezel
            drawCircle(color = StudioColors.OuterShadow, radius = r, center = c)
            // Bright LED core
            drawCircle(color = color, radius = r * 0.78f, center = c)
            // Specular jewel highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.70f),
                radius = r * 0.28f,
                center = Offset(c.x - r * 0.24f, c.y - r * 0.24f)
            )
        } else {
            drawCircle(color = StudioColors.OuterShadow, radius = r, center = c)
            drawCircle(color = color.copy(alpha = 0.18f), radius = r * 0.76f, center = c)
        }
    }
}

/**
 * SSL / Midas-style illuminated physical beveled console pushbutton cap (M, S, R, FX, MON, etc.).
 * - Unlit: Matte charcoal sculpted cap with top bevel and engraved label.
 * - Active: Internally backlit translucent cap with soft radial LED halo and high-contrast label.
 */
@Composable
fun BacklitConsoleButton(
    label: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 26.dp,
    fontSize: TextUnit = if (label.length > 1) 8.5.sp else 11.sp
) {
    val shape = RoundedCornerShape(4.dp)

    Box(
        modifier = modifier
            .drawBehind {
                if (isActive) {
                    // Subtle soft radial LED halo behind backlit cap
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.28f),
                        topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                        size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                        cornerRadius = CornerRadius(5.5.dp.toPx(), 5.5.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(
                if (isActive) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.34f),
                            0.22f to activeColor,
                            0.85f to activeColor.copy(alpha = 0.84f),
                            1.0f to activeColor.copy(alpha = 0.65f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF2D3138),
                            Color(0xFF21242A),
                            Color(0xFF17191D)
                        )
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (isActive) activeColor else StudioColors.SurfaceHighlight.copy(alpha = 0.85f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .height(height),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) Color(0xFF0A0B0E) else StudioColors.TextSecondary,
            fontSize = fontSize,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/**
 * Brushed metal rack faceplate container with subtle corner hex screws for secondary sheets/modals.
 */
@Composable
fun AnalogRackHeaderBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.brushedAluminumSurface(
            cornerRadius = 8.dp,
            topColor = StudioColors.ChassisHighlight,
            midColor = StudioColors.ChassisFaceplate,
            bottomColor = StudioColors.ChannelStrip
        )
    ) {
        content()
        RackHexScrew(
            size = 6.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
        )
        RackHexScrew(
            size = 6.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        )
    }
}
