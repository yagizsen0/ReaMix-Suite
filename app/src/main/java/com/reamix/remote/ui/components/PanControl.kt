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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.ui.theme.StudioColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Analog Studio Console Rotary Pan Potentiometer Knob (Drop-in replacement for flat pan bars):
 * - Dark knurled outer skirt + brushed metallic center cap + crisp white rotating pointer (-135°..+135°)
 * - Silkscreened radial arc ticks (L / C / R) + live center-out active indicator arc
 * - Smooth horizontal OR vertical finger drag with magnetic center snap & zero-crossing haptic tick
 * - Double-tap anywhere on the knob to snap cleanly to Center (0.0)
 * - Preserves exact existing PanControl signature, throttle callbacks, and anti-jitter lock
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
    barHeightDp: Int = 38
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
    val knobHeight = barHeightDp.coerceAtLeast(36).dp

    val lrPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(185, 168, 172, 180)
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(knobHeight)
                .pointerInput(Unit) {
                    var lastTapTimeMs = 0L
                    var lastTapPos = Offset.Zero

                    awaitPointerEventScope {
                        while (true) {
                            val downEvent = awaitPointerEvent()
                            val downChange = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: continue
                            val pointerId = downChange.id
                            downChange.consume()

                            val downPos = downChange.position
                            val downTimeMs = System.currentTimeMillis()
                            var lastVal = latestPan
                            var currentVal = latestPan
                            var moved = 0f
                            var dragging = false
                            val dragSpanPx = 105.dp.toPx().coerceAtLeast(1f)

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
                                    // Supports both horizontal (right=CW) and vertical (up=CW) rotary turn
                                    val step = (delta.x - delta.y * 0.72f) / dragSpanPx
                                    val raw = (currentVal + step * 2f).coerceIn(-1f, 1f)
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
            val cx = w / 2f
            val cy = h * 0.54f
            val maxRadius = (minOf(w * 0.44f, h * 0.46f)).coerceAtLeast(10.dp.toPx())
            val skirtRadius = maxRadius * 0.74f
            val capRadius = skirtRadius * 0.74f
            val tickInner = skirtRadius + 2.2.dp.toPx()
            val tickOuter = skirtRadius + 4.8.dp.toPx()

            // 1. Silkscreen radial scale ticks (-135° to +135°, 11 hardware detents; top = -90° canvas angle)
            val clampedPan = pan.coerceIn(-1f, 1f)
            val tickCount = 11
            for (i in 0 until tickCount) {
                val frac = i.toFloat() / (tickCount - 1) // 0..1
                val degFromTop = -135f + frac * 270f
                val canvasRad = ((degFromTop - 90f) * PI / 180.0)
                val isCenterTick = i == tickCount / 2
                val isEndTick = i == 0 || i == tickCount - 1
                val outerR = if (isCenterTick) tickOuter + 1.5.dp.toPx() else tickOuter
                val tickCol = when {
                    isCenterTick -> StudioColors.LedAmber
                    isEndTick -> StudioColors.TextPrimary.copy(alpha = 0.75f)
                    else -> StudioColors.TextMuted.copy(alpha = 0.75f)
                }
                drawLine(
                    color = tickCol,
                    start = Offset(cx + (cos(canvasRad) * tickInner).toFloat(), cy + (sin(canvasRad) * tickInner).toFloat()),
                    end = Offset(cx + (cos(canvasRad) * outerR).toFloat(), cy + (sin(canvasRad) * outerR).toFloat()),
                    strokeWidth = if (isCenterTick) 1.6.dp.toPx() else 0.9.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Tiny silkscreen "L" and "R" legends near bottom corners
            if (w >= 46.dp.toPx()) {
                lrPaint.textSize = 6.8.dp.toPx()
                drawContext.canvas.nativeCanvas.drawText("L", cx - tickOuter - 3.dp.toPx(), cy + skirtRadius * 0.92f, lrPaint)
                drawContext.canvas.nativeCanvas.drawText("R", cx + tickOuter + 3.dp.toPx(), cy + skirtRadius * 0.92f, lrPaint)
            }

            // 2. Active bipolar LED arc from 12 o'clock (-90°) to current pan angle
            if (abs(clampedPan) > 0.02f) {
                val arcR = skirtRadius + 1.5.dp.toPx()
                drawArc(
                    color = if (isDragging) StudioColors.SelectedAccent else StudioColors.SelectedAccent.copy(alpha = 0.8f),
                    startAngle = -90f,
                    sweepAngle = clampedPan * 135f,
                    useCenter = false,
                    topLeft = Offset(cx - arcR, cy - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 3. Soft hardware cast shadow under potentiometer skirt
            drawCircle(
                color = Color.Black.copy(alpha = 0.58f),
                radius = skirtRadius + 1.dp.toPx(),
                center = Offset(cx, cy + 2.dp.toPx())
            )

            // 4. Knurled dark charcoal outer skirt
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(StudioColors.KnobSkirtLight, StudioColors.KnobSkirtDark, Color(0xFF0A0B0D)),
                    center = Offset(cx - skirtRadius * 0.25f, cy - skirtRadius * 0.25f),
                    radius = skirtRadius * 1.35f
                ),
                radius = skirtRadius,
                center = Offset(cx, cy)
            )
            // Knurl serrations around outer edge
            val knurlCount = 20
            for (k in 0 until knurlCount) {
                val kRad = (k * (360.0 / knurlCount)) * PI / 180.0
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(cx + (cos(kRad) * (capRadius + 0.8.dp.toPx())).toFloat(), cy + (sin(kRad) * (capRadius + 0.8.dp.toPx())).toFloat()),
                    end = Offset(cx + (cos(kRad) * (skirtRadius - 0.5.dp.toPx())).toFloat(), cy + (sin(kRad) * (skirtRadius - 0.5.dp.toPx())).toFloat()),
                    strokeWidth = 0.8.dp.toPx()
                )
            }
            drawCircle(
                color = if (isDragging) StudioColors.SelectedAccent else StudioColors.OuterShadow,
                radius = skirtRadius,
                center = Offset(cx, cy),
                style = Stroke(width = if (isDragging) 1.2.dp.toPx() else 0.9.dp.toPx())
            )

            // 5. Brushed metallic console center cap (classic SSL cool gunmetal-blue tint)
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF566270), Color(0xFF343B45), Color(0xFF21262D)),
                    startY = cy - capRadius,
                    endY = cy + capRadius
                ),
                radius = capRadius,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = capRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 0.7.dp.toPx())
            )

            // 6. Crisp white pointer line rotating from -135° (L) through 0° (C) to +135° (R)
            val pointerDeg = clampedPan * 135f - 90f
            val pointerRad = pointerDeg * PI / 180.0
            val pStart = Offset(
                cx + (cos(pointerRad) * capRadius * 0.16f).toFloat(),
                cy + (sin(pointerRad) * capRadius * 0.16f).toFloat()
            )
            val pEnd = Offset(
                cx + (cos(pointerRad) * (skirtRadius - 1.2.dp.toPx())).toFloat(),
                cy + (sin(pointerRad) * (skirtRadius - 1.2.dp.toPx())).toFloat()
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.5f),
                start = pStart + Offset(0f, 0.8.dp.toPx()),
                end = pEnd + Offset(0f, 0.8.dp.toPx()),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = if (isDragging) StudioColors.SelectedAccent else Color(0xFFF5F2EA),
                start = pStart,
                end = pEnd,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Text(
            text = label,
            color = if (isCentered) StudioColors.TextSecondary else StudioColors.LedAmber,
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(top = 0.dp)
        )
    }
}
