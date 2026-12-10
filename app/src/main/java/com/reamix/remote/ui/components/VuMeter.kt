package com.reamix.remote.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.ui.theme.StudioColors
import kotlin.math.floor

/**
 * Authentic Hardware Segmented LED Ladder VU Meter (20 discrete LEDs + latching CLIP LED):
 * - Preserves exact 60fps ballistic decay, 1.1s peak-hold, and 2.5s tap-to-clear clip logic
 * - Unlit LEDs appear as realistic dark glass sockets (#1A261E, #292416, #2B1618)
 * - Lit LEDs glow brightly: Classic Green (-inf..-12 dB), Amber (-12..-3 dB), Red (-3..0 dB)
 * - Discrete single-LED Peak Hold block snapped cleanly to the ladder + glowing red CLIP LED
 */
@Composable
fun VuMeter(
    meterPeakDb: Float,
    modifier: Modifier = Modifier
) {
    val targetLevel = AudioMath.meterDbToNormalized(meterPeakDb)
    val latestTarget by rememberUpdatedState(targetLevel)
    val latestPeakDb by rememberUpdatedState(meterPeakDb)

    var displayedLevel by remember { mutableFloatStateOf(0f) }
    var peakHoldLevel by remember { mutableFloatStateOf(0f) }
    var peakHoldTimestampMs by remember { mutableLongStateOf(0L) }
    var isClipping by remember { mutableStateOf(false) }
    var clipTimestampMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(meterPeakDb) {
        val now = System.currentTimeMillis()
        val normalized = AudioMath.meterDbToNormalized(meterPeakDb)
        if (normalized >= displayedLevel) {
            displayedLevel = normalized
        }
        if (normalized >= peakHoldLevel) {
            peakHoldLevel = normalized
            peakHoldTimestampMs = now
        }
        if (meterPeakDb >= 0f) {
            isClipping = true
            clipTimestampMs = now
        }
    }

    val needsAnimation = displayedLevel > 0.002f || peakHoldLevel > 0.002f || isClipping || targetLevel > 0.002f
    LaunchedEffect(needsAnimation) {
        if (!needsAnimation) return@LaunchedEffect
        var lastFrameNs = withFrameNanos { it }
        while (true) {
            val frameNs = withFrameNanos { it }
            val dtSec = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
            lastFrameNs = frameNs

            val now = System.currentTimeMillis()
            val target = latestTarget

            displayedLevel = if (target > displayedLevel) {
                target
            } else {
                (displayedLevel - dtSec * 0.55f).coerceAtLeast(target).coerceAtLeast(0f)
            }

            if (target >= peakHoldLevel) {
                peakHoldLevel = target
                peakHoldTimestampMs = now
            } else if (now - peakHoldTimestampMs > 1100L) {
                peakHoldLevel = (peakHoldLevel - dtSec * 0.35f).coerceAtLeast(displayedLevel).coerceAtLeast(0f)
            }

            if (latestPeakDb >= 0f) {
                isClipping = true
                clipTimestampMs = now
            } else if (isClipping && now - clipTimestampMs > 2500L) {
                isClipping = false
            }

            if (displayedLevel <= 0.001f && peakHoldLevel <= 0.001f && !isClipping && target <= 0.001f) {
                displayedLevel = 0f
                peakHoldLevel = 0f
                break
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    isClipping = false
                    peakHoldLevel = displayedLevel
                }
            )
    ) {
        val w = size.width
        val h = size.height
        val clipLedHeight = 6.5.dp.toPx()
        val clipGap = 2.5.dp.toPx()
        val meterTop = clipLedHeight + clipGap
        val meterHeight = (h - meterTop).coerceAtLeast(1f)
        val housingCorner = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())

        // 1. Latching Red CLIP LED at top (with soft bloom when active, dark red glass socket when off)
        val clipCorner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        if (isClipping) {
            drawRoundRect(
                color = StudioColors.MeterRed.copy(alpha = 0.38f),
                topLeft = Offset(-1.dp.toPx(), -1.dp.toPx()),
                size = Size(w + 2.dp.toPx(), clipLedHeight + 2.dp.toPx()),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
            )
        }
        drawRoundRect(
            color = if (isClipping) StudioColors.MeterRed else StudioColors.MeterRedOff,
            topLeft = Offset(0f, 0f),
            size = Size(w, clipLedHeight),
            cornerRadius = clipCorner
        )
        if (isClipping) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.42f),
                topLeft = Offset(1.dp.toPx(), 0.8.dp.toPx()),
                size = Size((w - 2.dp.toPx()).coerceAtLeast(1f), (clipLedHeight * 0.35f).coerceAtLeast(1f)),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
        drawRoundRect(
            color = if (isClipping) StudioColors.MeterRed else StudioColors.Border.copy(alpha = 0.65f),
            topLeft = Offset(0.5f, 0.5f),
            size = Size(w - 1f, clipLedHeight - 1f),
            cornerRadius = clipCorner,
            style = Stroke(width = 0.8.dp.toPx())
        )

        // 2. Recessed smoked-glass meter bay housing
        drawRoundRect(
            color = StudioColors.RecessedSlot,
            topLeft = Offset(0f, meterTop),
            size = Size(w, meterHeight),
            cornerRadius = housingCorner
        )
        drawRoundRect(
            color = StudioColors.Border.copy(alpha = 0.65f),
            topLeft = Offset(0.5f, meterTop + 0.5f),
            size = Size(w - 1f, meterHeight - 1f),
            cornerRadius = housingCorner,
            style = Stroke(width = 0.8.dp.toPx())
        )

        // 3. 20 Discrete Segmented Hardware LED Ladder Blocks (1.5dp crisp dark gaps)
        val segmentCount = 20
        val gap = 1.5.dp.toPx()
        val innerPad = 1.5.dp.toPx()
        val usableHeight = (meterHeight - innerPad * 2f).coerceAtLeast(1f)
        val segHeight = ((usableHeight - gap * (segmentCount - 1)) / segmentCount).coerceAtLeast(1.2f)
        val segWidth = (w - innerPad * 2f).coerceAtLeast(1f)
        val segCorner = CornerRadius(1.dp.toPx(), 1.dp.toPx())

        val peakIndex = if (peakHoldLevel > 0.01f) {
            floor(peakHoldLevel.coerceIn(0f, 0.999f) * segmentCount).toInt().coerceIn(0, segmentCount - 1)
        } else {
            -1
        }

        // -12 dB = ~0.75 normalized, -3 dB = ~0.90 normalized
        for (i in 0 until segmentCount) {
            val segFraction = (i + 1).toFloat() / segmentCount.toFloat()
            val litColor: Color
            val offColor: Color
            when {
                segFraction > 0.88f -> {
                    litColor = StudioColors.MeterRed
                    offColor = StudioColors.MeterRedOff
                }
                segFraction > 0.72f -> {
                    litColor = StudioColors.MeterYellow
                    offColor = StudioColors.MeterYellowOff
                }
                else -> {
                    litColor = StudioColors.MeterGreen
                    offColor = StudioColors.MeterGreenOff
                }
            }

            val isLevelLit = displayedLevel >= (i.toFloat() / segmentCount.toFloat()) && displayedLevel > 0.005f
            val isPeakSegment = i == peakIndex
            val isLit = isLevelLit || isPeakSegment
            val y = meterTop + meterHeight - innerPad - (i + 1) * segHeight - i * gap

            if (isLit) {
                // Soft hardware LED bloom inside housing
                drawRoundRect(
                    color = litColor.copy(alpha = if (isPeakSegment && !isLevelLit) 0.42f else 0.25f),
                    topLeft = Offset(innerPad - 0.6.dp.toPx(), y - 0.5.dp.toPx()),
                    size = Size(segWidth + 1.2.dp.toPx(), segHeight + 1.dp.toPx()),
                    cornerRadius = segCorner
                )
            }

            drawRoundRect(
                color = if (isLit) litColor else offColor,
                topLeft = Offset(innerPad, y),
                size = Size(segWidth, segHeight),
                cornerRadius = segCorner
            )

            // Crisp specular top glint on lit LED blocks (real rectangular acrylic LED look)
            if (isLit && segHeight >= 2.5f) {
                drawRect(
                    color = Color.White.copy(alpha = if (isPeakSegment && !isLevelLit) 0.45f else 0.26f),
                    topLeft = Offset(innerPad + 0.5.dp.toPx(), y + 0.4.dp.toPx()),
                    size = Size((segWidth - 1.dp.toPx()).coerceAtLeast(1f), (segHeight * 0.28f).coerceAtLeast(0.8f))
                )
            }
        }
    }
}
