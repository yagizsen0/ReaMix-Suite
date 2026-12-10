package com.reamix.remote.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.ui.theme.StudioColors
import kotlin.math.abs

/**
 * Horizontal studio pan slider with center mark, live readout (L45 / C / R20),
 * zero-crossing haptic detent, and double-tap to reset to Center (0.0).
 */
@Composable
fun PanControl(
    pan: Float,
    hapticEnabled: Boolean,
    onDragStart: () -> Unit,
    onPanChange: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onResetCenter: () -> Unit,
    modifier: Modifier = Modifier,
    barHeightDp: Int = 22
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }

    val latestPan by rememberUpdatedState(pan)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnPanChange by rememberUpdatedState(onPanChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnReset by rememberUpdatedState(onResetCenter)

    val label = AudioMath.formatPanLabel(pan)
    val isCentered = label == "C"

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeightDp.dp)
                .pointerInput(Unit) {
                    var lastTapTimeMs = 0L
                    var lastTapPos = Offset.Zero

                    awaitPointerEventScope {
                        while (true) {
                            val downEvent = awaitPointerEvent()
                            val downChange = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: continue
                            val pointerId = downChange.id
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val pad = 6.dp.toPx()
                            val trackWidth = (widthPx - pad * 2f).coerceAtLeast(1f)

                            fun xToPan(x: Float): Float =
                                (((x - pad) / trackWidth).coerceIn(0f, 1f) * 2f - 1f).coerceIn(-1f, 1f)

                            downChange.consume()

                            val downPos = downChange.position
                            val downTimeMs = System.currentTimeMillis()
                            var lastVal = latestPan
                            var currentVal = latestPan
                            var moved = 0f
                            var dragging = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    change.consume()
                                    break
                                }
                                val delta = change.position - change.previousPosition
                                moved += abs(delta.x) + abs(delta.y)
                                if (!dragging && moved > 3f) {
                                    dragging = true
                                    isDragging = true
                                    latestOnDragStart()
                                }
                                if (dragging) {
                                    change.consume()
                                    val raw = xToPan(change.position.x)
                                    // Gentle magnetic center snap when very close to 0.0
                                    val snapped = if (abs(raw) < 0.035f) 0f else raw
                                    if (latestHaptic) {
                                        val crossedCenter = (lastVal < 0f && snapped >= 0f) ||
                                            (lastVal > 0f && snapped <= 0f)
                                        if (crossedCenter) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    }
                                    lastVal = snapped
                                    currentVal = snapped
                                    latestOnPanChange(snapped)
                                }
                            }

                            if (dragging) {
                                isDragging = false
                                latestOnDragEnd(currentVal)
                            } else {
                                val now = System.currentTimeMillis()
                                val isDoubleTap = (now - lastTapTimeMs) <= 300L &&
                                    (downPos - lastTapPos).getDistance() <= 32.dp.toPx()
                                if (isDoubleTap) {
                                    lastTapTimeMs = 0L
                                    if (latestHaptic) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    latestOnReset()
                                } else {
                                    lastTapTimeMs = downTimeMs
                                    lastTapPos = downPos
                                }
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val pad = 5.dp.toPx()
            val trackLeft = pad
            val trackWidth = (w - pad * 2f).coerceAtLeast(1f)
            val trackHeight = 6.dp.toPx()
            val centerY = h / 2f
            val centerX = trackLeft + trackWidth / 2f
            val thumbX = trackLeft + ((pan.coerceIn(-1f, 1f) + 1f) / 2f) * trackWidth

            // Track background
            drawRoundRect(
                color = StudioColors.RecessedSlot,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )

            // Center detent mark
            drawLine(
                color = StudioColors.TextMuted,
                start = Offset(centerX, centerY - 6.dp.toPx()),
                end = Offset(centerX, centerY + 6.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )

            // Active fill from center to pan position
            if (abs(thumbX - centerX) > 1f) {
                val fillLeft = minOf(centerX, thumbX)
                val fillWidth = abs(thumbX - centerX)
                drawRoundRect(
                    color = if (isDragging) StudioColors.SelectedAccent else StudioColors.SelectedAccent.copy(alpha = 0.72f),
                    topLeft = Offset(fillLeft, centerY - trackHeight / 2f + 1.dp.toPx()),
                    size = Size(fillWidth, (trackHeight - 2.dp.toPx()).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }

            // Indicator thumb
            val thumbW = 6.dp.toPx()
            val thumbH = 14.dp.toPx()
            drawRoundRect(
                color = if (isDragging) StudioColors.SelectedAccent else Color(0xFFD6DCE5),
                topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }

        Text(
            text = label,
            color = if (isCentered) StudioColors.TextSecondary else StudioColors.SelectedAccent,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 1.dp)
        )
    }
}
