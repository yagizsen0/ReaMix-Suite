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
import androidx.compose.ui.unit.dp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.ui.theme.StudioColors

/**
 * Real-time vertical studio VU meter with smooth ballistic decay, peak-hold bar,
 * Green (-inf..-12 dB) -> Yellow (-12..-3 dB) -> Red (-3..0 dB) segmented gradient,
 * and latching red clip LED (>= 0 dB, tap to clear).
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

    // Trigger instant attack whenever incoming meter sample jumps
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

    // Smooth 60fps decay loop that runs only while meter/peak/clip is active (0% idle CPU)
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

            // Fast attack, smooth studio ballistic falloff (~0.55 full-scale/sec ≈ 33 dB/sec)
            displayedLevel = if (target > displayedLevel) {
                target
            } else {
                (displayedLevel - dtSec * 0.55f).coerceAtLeast(target).coerceAtLeast(0f)
            }

            // Peak hold for 1.1s then smooth decay
            if (target >= peakHoldLevel) {
                peakHoldLevel = target
                peakHoldTimestampMs = now
            } else if (now - peakHoldTimestampMs > 1100L) {
                peakHoldLevel = (peakHoldLevel - dtSec * 0.35f).coerceAtLeast(displayedLevel).coerceAtLeast(0f)
            }

            // Clip LED latches for 2.5s after signal drops below 0 dB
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
        val clipLedHeight = 6.dp.toPx()
        val clipGap = 3.dp.toPx()
        val meterTop = clipLedHeight + clipGap
        val meterHeight = (h - meterTop).coerceAtLeast(1f)
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())

        // Clip indicator LED at top
        drawRoundRect(
            color = if (isClipping) StudioColors.MeterRed else Color(0xFF28171A),
            topLeft = Offset(0f, 0f),
            size = Size(w, clipLedHeight),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )

        // Meter recessed housing
        drawRoundRect(
            color = StudioColors.RecessedSlot,
            topLeft = Offset(0f, meterTop),
            size = Size(w, meterHeight),
            cornerRadius = corner
        )

        // Segmented LED bar (24 crisp LEDs from bottom to top)
        val segmentCount = 24
        val gap = 1.4.dp.toPx()
        val innerPad = 1.dp.toPx()
        val usableHeight = (meterHeight - innerPad * 2f).coerceAtLeast(1f)
        val segHeight = ((usableHeight - gap * (segmentCount - 1)) / segmentCount).coerceAtLeast(1f)
        val segWidth = (w - innerPad * 2f).coerceAtLeast(1f)

        // -12 dB = 0.80 normalized, -3 dB = 0.95 normalized
        for (i in 0 until segmentCount) {
            val segFraction = (i + 1).toFloat() / segmentCount.toFloat()
            val segColor = when {
                segFraction > 0.92f -> StudioColors.MeterRed
                segFraction > 0.78f -> StudioColors.MeterYellow
                else -> StudioColors.MeterGreen
            }
            val isLit = displayedLevel >= (i.toFloat() / segmentCount.toFloat()) && displayedLevel > 0.005f
            val y = meterTop + meterHeight - innerPad - (i + 1) * segHeight - i * gap

            drawRoundRect(
                color = if (isLit) segColor else segColor.copy(alpha = 0.11f),
                topLeft = Offset(innerPad, y),
                size = Size(segWidth, segHeight),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }

        // Peak hold hairline bar
        if (peakHoldLevel > 0.01f) {
            val peakY = meterTop + meterHeight - innerPad - peakHoldLevel.coerceIn(0f, 1f) * usableHeight
            val peakColor = when {
                peakHoldLevel > 0.92f -> StudioColors.MeterRed
                peakHoldLevel > 0.78f -> StudioColors.MeterYellow
                else -> StudioColors.MeterGreen
            }
            drawRect(
                color = peakColor,
                topLeft = Offset(innerPad, peakY.coerceIn(meterTop, meterTop + meterHeight - 2.dp.toPx())),
                size = Size(segWidth, 2.dp.toPx())
            )
        }
    }
}
