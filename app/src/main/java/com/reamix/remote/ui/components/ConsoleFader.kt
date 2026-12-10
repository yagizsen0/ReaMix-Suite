package com.reamix.remote.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.ui.theme.StudioColors
import kotlin.math.abs

/**
 * Multi-touch capable vertical studio console fader built with Compose Canvas + custom
 * per-pointer event tracking so multiple fingers can adjust multiple faders simultaneously
 * without conflicting with horizontal LazyRow scrolling.
 *
 * Features:
 * - Logarithmic/quartic REAPER-style taper curve via [AudioMath]
 * - Metallic 3D console fader cap with center grip notch
 * - Optional console dB scale markings (+12, +6, 0, -6, -12, -24, -48, -∞)
 * - Double-tap anywhere on the fader to snap cleanly to 0.0 dB unity
 * - Zero-crossing haptic detent feedback
 */
@Composable
fun ConsoleFader(
    linearVolume: Float,
    showDbScale: Boolean,
    hapticEnabled: Boolean,
    isMaster: Boolean = false,
    accentColor: Color = StudioColors.SelectedAccent,
    onDragStart: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onResetToUnity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }

    val latestVolume by rememberUpdatedState(linearVolume)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnReset by rememberUpdatedState(onResetToUnity)

    val labelPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(190, 154, 165, 180)
            textAlign = android.graphics.Paint.Align.RIGHT
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }

    val unityLabelPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(245, 0, 229, 255)
            textAlign = android.graphics.Paint.Align.RIGHT
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var lastTapTimeMs = 0L
                var lastTapPos = Offset.Zero

                awaitPointerEventScope {
                    while (true) {
                        // Wait for a fresh pointer down inside this fader's bounds
                        val downEvent = awaitPointerEvent()
                        val downChange = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                            ?: continue

                        val activePointerId: PointerId = downChange.id
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val capHeightPx = 38.dp.toPx()
                        val topPad = capHeightPx / 2f + 4.dp.toPx()
                        val bottomPad = capHeightPx / 2f + 4.dp.toPx()
                        val travelPx = (heightPx - topPad - bottomPad).coerceAtLeast(1f)

                        fun posToY(pos: Float): Float =
                            topPad + (1f - pos.coerceIn(0f, 1f)) * travelPx

                        fun yToPos(y: Float): Float =
                            (1f - ((y - topPad) / travelPx)).coerceIn(0f, 1f)

                        val downPos = downChange.position
                        val downTimeMs = System.currentTimeMillis()
                        val currentFaderPos = AudioMath.linearToFaderPos(latestVolume)
                        val currentCapCenterY = posToY(currentFaderPos)

                        // Preserve grab offset if touching near the cap to prevent sudden jumps
                        val grabbedCap = abs(downPos.y - currentCapCenterY) <= capHeightPx * 0.85f
                        val grabOffsetY = if (grabbedCap) downPos.y - currentCapCenterY else 0f

                        // Consume down so parent LazyRow does not intercept multi-touch fader drags
                        downChange.consume()

                        var lastPos = currentFaderPos
                        var latestLinear = latestVolume
                        var movedDistance = 0f
                        var dragStarted = false
                        val zeroPos = AudioMath.ZERO_DB_FADER_POS

                        // Track this specific pointer ID until lifted
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == activePointerId } ?: break

                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                change.consume()
                                break
                            }

                            val delta = change.position - change.previousPosition
                            movedDistance += abs(delta.x) + abs(delta.y)

                            if (!dragStarted && movedDistance > 3f) {
                                dragStarted = true
                                isDragging = true
                                latestOnDragStart()
                            }

                            if (dragStarted) {
                                change.consume()
                                val targetY = change.position.y - grabOffsetY
                                val newPos = yToPos(targetY)

                                // Subtle haptic tick when crossing 0.0 dB unity
                                if (latestHaptic) {
                                    val crossedZero = (lastPos < zeroPos && newPos >= zeroPos) ||
                                        (lastPos > zeroPos && newPos <= zeroPos)
                                    if (crossedZero) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }

                                lastPos = newPos
                                latestLinear = AudioMath.faderPosToLinear(newPos)
                                latestOnVolumeChange(latestLinear)
                            }
                        }

                        if (dragStarted) {
                            isDragging = false
                            latestOnDragEnd(latestLinear)
                        } else {
                            // Tap or double-tap detection
                            val now = System.currentTimeMillis()
                            val isDoubleTap = (now - lastTapTimeMs) <= 300L &&
                                (downPos - lastTapPos).getDistance() <= 36.dp.toPx()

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
        val capHeight = 38.dp.toPx().coerceAtMost(h * 0.24f)
        val capWidth = 28.dp.toPx().coerceAtMost(if (showDbScale) w * 0.56f else w * 0.80f)
        val topPad = capHeight / 2f + 4.dp.toPx()
        val bottomPad = capHeight / 2f + 4.dp.toPx()
        val travel = (h - topPad - bottomPad).coerceAtLeast(1f)

        val slotCenterX = if (showDbScale) {
            (w * 0.66f).coerceIn(capWidth / 2f + 18.dp.toPx(), w - capWidth / 2f - 2.dp.toPx())
        } else {
            w / 2f
        }

        fun posToY(pos: Float): Float = topPad + (1f - pos.coerceIn(0f, 1f)) * travel

        val faderPos = AudioMath.linearToFaderPos(linearVolume)
        val capCenterY = posToY(faderPos)

        // 1. Scale ticks and dB labels
        if (showDbScale) {
            labelPaint.textSize = 8.5.dp.toPx()
            unityLabelPaint.textSize = 9.dp.toPx()
            val tickRightX = slotCenterX - capWidth / 2f - 2.dp.toPx()

            AudioMath.FADER_SCALE_MARKS_DB.forEach { (db, text) ->
                val markPos = if (db == Float.NEGATIVE_INFINITY) 0f else AudioMath.dbToFaderPos(db)
                val y = posToY(markPos)
                val isUnity = db == 0f
                val tickLen = if (isUnity) 6.dp.toPx() else 3.5.dp.toPx()

                drawLine(
                    color = if (isUnity) accentColor else StudioColors.TextMuted.copy(alpha = 0.65f),
                    start = Offset(tickRightX - tickLen, y),
                    end = Offset(tickRightX, y),
                    strokeWidth = if (isUnity) 1.5.dp.toPx() else 1.dp.toPx()
                )

                val paint = if (isUnity) unityLabelPaint else labelPaint
                val textY = y + paint.textSize * 0.34f
                drawContext.canvas.nativeCanvas.drawText(
                    text,
                    tickRightX - tickLen - 2.dp.toPx(),
                    textY,
                    paint
                )
            }
        }

        // 2. Unity 0 dB hairline across slot
        val unityY = posToY(AudioMath.ZERO_DB_FADER_POS)
        drawLine(
            color = accentColor.copy(alpha = 0.45f),
            start = Offset(slotCenterX - capWidth * 0.56f, unityY),
            end = Offset(slotCenterX + capWidth * 0.56f, unityY),
            strokeWidth = 1.2.dp.toPx()
        )

        // 3. Recessed fader slot track
        val slotWidth = 5.dp.toPx()
        val slotRectTop = topPad - 4.dp.toPx()
        val slotRectHeight = travel + 8.dp.toPx()

        drawRoundRect(
            color = StudioColors.RecessedSlot,
            topLeft = Offset(slotCenterX - slotWidth / 2f, slotRectTop),
            size = Size(slotWidth, slotRectHeight),
            cornerRadius = CornerRadius(slotWidth / 2f, slotWidth / 2f)
        )

        // Subtle illuminated fill below fader cap
        val fillTop = capCenterY.coerceIn(slotRectTop, slotRectTop + slotRectHeight)
        val fillHeight = (slotRectTop + slotRectHeight - fillTop).coerceAtLeast(0f)
        if (fillHeight > 1f) {
            drawRoundRect(
                color = if (isDragging) accentColor.copy(alpha = 0.75f) else accentColor.copy(alpha = 0.35f),
                topLeft = Offset(slotCenterX - slotWidth / 2f + 1.dp.toPx(), fillTop),
                size = Size((slotWidth - 2.dp.toPx()).coerceAtLeast(1f), fillHeight),
                cornerRadius = CornerRadius(slotWidth / 2f, slotWidth / 2f)
            )
        }

        // 4. Realistic 3D beveled metallic console fader cap
        val capLeft = slotCenterX - capWidth / 2f
        val capTop = capCenterY - capHeight / 2f
        val capCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

        // Drop shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f),
            topLeft = Offset(capLeft, capTop + 2.5.dp.toPx()),
            size = Size(capWidth, capHeight),
            cornerRadius = capCorner
        )

        val capBrush = if (isMaster) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to Color(0xFFFFE082),
                    0.18f to Color(0xFFD4AF37),
                    0.46f to Color(0xFF9C7D22),
                    0.50f to Color(0xFF3E3210),
                    0.54f to Color(0xFFAF8E2A),
                    0.85f to Color(0xFFE5C453),
                    1.00f to Color(0xFF705814)
                ),
                startY = capTop,
                endY = capTop + capHeight
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to StudioColors.FaderCapTop,
                    0.16f to StudioColors.FaderCapBody,
                    0.46f to StudioColors.FaderCapShadow,
                    0.50f to StudioColors.FaderCapNotch,
                    0.54f to StudioColors.FaderCapShadow,
                    0.86f to StudioColors.FaderCapBody,
                    1.00f to Color(0xFF3E4552)
                ),
                startY = capTop,
                endY = capTop + capHeight
            )
        }

        drawRoundRect(
            brush = capBrush,
            topLeft = Offset(capLeft, capTop),
            size = Size(capWidth, capHeight),
            cornerRadius = capCorner
        )

        // Cap outer border (glows cyan when actively dragged)
        drawRoundRect(
            color = if (isDragging) accentColor else Color.White.copy(alpha = 0.22f),
            topLeft = Offset(capLeft, capTop),
            size = Size(capWidth, capHeight),
            cornerRadius = capCorner,
            style = Stroke(width = if (isDragging) 1.5.dp.toPx() else 0.8.dp.toPx())
        )

        // Center indicator notch line on fader cap
        val notchColor = if (isDragging) accentColor else Color(0xFF0E1117)
        drawLine(
            color = notchColor,
            start = Offset(capLeft + 2.dp.toPx(), capCenterY),
            end = Offset(capLeft + capWidth - 2.dp.toPx(), capCenterY),
            strokeWidth = 2.dp.toPx()
        )
    }
}
