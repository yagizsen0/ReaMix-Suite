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
 * Analog Studio Console 3D Multi-Touch Fader (SSL / Neve / API style):
 * - Preserves exact multi-touch per-pointer tracking & REAPER logarithmic taper via [AudioMath]
 * - Recessed dark dust-slot with engraved metallic bevel edges
 * - Silkscreened dB scale ticks (+12, +6, 0, -6, -12, -24, -48, -∞) with highlighted 0 dB Unity mark
 * - Sculpted 3D concave console fader cap (brushed graphite/silver on channels; iconic Anodized
 *   Crimson Red on Master bus) with horizontal grip ridges, white center index line, and cast shadow
 * - Double-tap anywhere to snap cleanly to 0.0 dB unity + haptic zero-crossing detent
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
            color = android.graphics.Color.argb(205, 168, 172, 180)
            textAlign = android.graphics.Paint.Align.RIGHT
            typeface = android.graphics.Typeface.MONOSPACE
        }
    }

    val unityLabelPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(255, 255, 183, 77) // Warm amber silkscreen 0 dB unity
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
                        val downEvent = awaitPointerEvent()
                        val downChange = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                            ?: continue

                        val activePointerId: PointerId = downChange.id
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val capHeightPx = 40.dp.toPx()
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

                        val grabbedCap = abs(downPos.y - currentCapCenterY) <= capHeightPx * 0.85f
                        val grabOffsetY = if (grabbedCap) downPos.y - currentCapCenterY else 0f

                        downChange.consume()

                        var lastPos = currentFaderPos
                        var latestLinear = latestVolume
                        var movedDistance = 0f
                        var dragStarted = false
                        val zeroPos = AudioMath.ZERO_DB_FADER_POS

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
        val capHeight = 40.dp.toPx().coerceAtMost(h * 0.25f)
        val capWidth = 29.dp.toPx().coerceAtMost(if (showDbScale) w * 0.56f else w * 0.80f)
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

        // 1. Engraved silkscreen dB scale ticks (left labels + subtle right mirror ticks)
        val unityHighlightColor = StudioColors.LedAmber
        if (showDbScale) {
            labelPaint.textSize = 8.2.dp.toPx()
            unityLabelPaint.textSize = 8.8.dp.toPx()
            val tickRightX = slotCenterX - capWidth / 2f - 1.5.dp.toPx()
            val mirrorLeftX = slotCenterX + capWidth / 2f + 1.5.dp.toPx()

            AudioMath.FADER_SCALE_MARKS_DB.forEach { (db, text) ->
                val markPos = if (db == Float.NEGATIVE_INFINITY) 0f else AudioMath.dbToFaderPos(db)
                val y = posToY(markPos)
                val isUnity = db == 0f
                val tickLen = if (isUnity) 6.5.dp.toPx() else 3.5.dp.toPx()
                val tickColor = if (isUnity) unityHighlightColor else StudioColors.TextSecondary.copy(alpha = 0.58f)
                val stroke = if (isUnity) 1.6.dp.toPx() else 0.9.dp.toPx()

                // Left scale tick
                drawLine(
                    color = tickColor,
                    start = Offset(tickRightX - tickLen, y),
                    end = Offset(tickRightX, y),
                    strokeWidth = stroke
                )
                // Right matching mirror tick if space permits
                if (mirrorLeftX + 3.dp.toPx() < w) {
                    drawLine(
                        color = tickColor.copy(alpha = if (isUnity) 0.9f else 0.42f),
                        start = Offset(mirrorLeftX, y),
                        end = Offset((mirrorLeftX + (if (isUnity) 4.dp.toPx() else 2.5.dp.toPx())).coerceAtMost(w - 1f), y),
                        strokeWidth = stroke
                    )
                }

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

        // 2. Unity 0 dB silkscreen reference bar across the fader bay
        val unityY = posToY(AudioMath.ZERO_DB_FADER_POS)
        drawLine(
            color = unityHighlightColor.copy(alpha = 0.55f),
            start = Offset(slotCenterX - capWidth * 0.56f, unityY),
            end = Offset(slotCenterX + capWidth * 0.56f, unityY),
            strokeWidth = 1.4.dp.toPx()
        )

        // 3. Recessed dark vertical dust-slot with engraved metallic bevel lip
        val slotWidth = 6.dp.toPx()
        val slotRectTop = topPad - 5.dp.toPx()
        val slotRectHeight = travel + 10.dp.toPx()
        val slotCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

        // Outer metallic bevel bezel around dust slot
        drawRoundRect(
            color = StudioColors.SurfaceHighlight.copy(alpha = 0.7f),
            topLeft = Offset(slotCenterX - slotWidth / 2f - 1.dp.toPx(), slotRectTop - 1.dp.toPx()),
            size = Size(slotWidth + 2.dp.toPx(), slotRectHeight + 2.dp.toPx()),
            cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
        )
        // Deep black felt/rubber dust slot interior
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFF040506), StudioColors.RecessedSlot, Color(0xFF121418)),
                startX = slotCenterX - slotWidth / 2f,
                endX = slotCenterX + slotWidth / 2f
            ),
            topLeft = Offset(slotCenterX - slotWidth / 2f, slotRectTop),
            size = Size(slotWidth, slotRectHeight),
            cornerRadius = slotCorner
        )
        // Center felt slit line
        drawLine(
            color = Color(0xFF020203),
            start = Offset(slotCenterX, slotRectTop + 3.dp.toPx()),
            end = Offset(slotCenterX, slotRectTop + slotRectHeight - 3.dp.toPx()),
            strokeWidth = 1.5.dp.toPx()
        )

        // Subtle warm track-guide glow below cap when actively dragging
        if (isDragging) {
            val fillTop = capCenterY.coerceIn(slotRectTop, slotRectTop + slotRectHeight)
            val fillHeight = (slotRectTop + slotRectHeight - fillTop).coerceAtLeast(0f)
            if (fillHeight > 1f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.55f),
                    topLeft = Offset(slotCenterX - 1.2.dp.toPx(), fillTop),
                    size = Size(2.4.dp.toPx(), fillHeight),
                    cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                )
            }
        }

        // 4. Sculpted 3D Concave Console Fader Cap (SSL/Neve graphite-silver or Master Anodized Crimson Red)
        val capLeft = slotCenterX - capWidth / 2f
        val capTop = capCenterY - capHeight / 2f
        val capCorner = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())

        // Soft downward cast shadow onto brushed faceplate
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.32f),
            topLeft = Offset(capLeft - 1.dp.toPx(), capTop + 5.dp.toPx()),
            size = Size(capWidth + 2.dp.toPx(), capHeight + 1.dp.toPx()),
            cornerRadius = CornerRadius(4.5.dp.toPx(), 4.5.dp.toPx())
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.62f),
            topLeft = Offset(capLeft, capTop + 2.8.dp.toPx()),
            size = Size(capWidth, capHeight),
            cornerRadius = capCorner
        )

        // Tapered concave body gradient (bright upper lip -> concave dark valley -> lower lip)
        val capBrush = if (isMaster) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to StudioColors.MasterCapTop,
                    0.12f to Color(0xFFE53935),
                    0.34f to StudioColors.MasterCapBody,
                    0.48f to StudioColors.MasterCapWaist,
                    0.52f to Color(0xFF4A0808),
                    0.66f to StudioColors.MasterCapBody,
                    0.88f to Color(0xFFE53935),
                    1.00f to StudioColors.MasterCapShadow
                ),
                startY = capTop,
                endY = capTop + capHeight
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to StudioColors.FaderCapTop,
                    0.12f to Color(0xFFB5B9C0),
                    0.35f to StudioColors.FaderCapBody,
                    0.48f to StudioColors.FaderCapShadow,
                    0.52f to StudioColors.FaderCapNotch,
                    0.65f to StudioColors.FaderCapShadow,
                    0.86f to Color(0xFFA9AEB7),
                    1.00f to Color(0xFF343840)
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

        // Subtle side metallic chamfer shading (gives physical 3D molded width)
        drawLine(
            color = Color.White.copy(alpha = 0.24f),
            start = Offset(capLeft + 1.dp.toPx(), capTop + 2.dp.toPx()),
            end = Offset(capLeft + 1.dp.toPx(), capTop + capHeight - 2.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = Color.Black.copy(alpha = 0.38f),
            start = Offset(capLeft + capWidth - 1.dp.toPx(), capTop + 2.dp.toPx()),
            end = Offset(capLeft + capWidth - 1.dp.toPx(), capTop + capHeight - 2.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )

        // Tactile horizontal grip ridges on upper and lower concave ramps
        val ridgeOffsets = floatArrayOf(0.18f, 0.27f, 0.73f, 0.82f)
        for (frac in ridgeOffsets) {
            val ry = capTop + capHeight * frac
            drawLine(
                color = Color.Black.copy(alpha = 0.28f),
                start = Offset(capLeft + 3.dp.toPx(), ry),
                end = Offset(capLeft + capWidth - 3.dp.toPx(), ry),
                strokeWidth = 0.9.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.14f),
                start = Offset(capLeft + 3.dp.toPx(), ry + 0.9.dp.toPx()),
                end = Offset(capLeft + capWidth - 3.dp.toPx(), ry + 0.9.dp.toPx()),
                strokeWidth = 0.7.dp.toPx()
            )
        }

        // Crisp cap outer bezel (highlights softly when actively dragged)
        drawRoundRect(
            color = if (isDragging) accentColor else Color.White.copy(alpha = 0.20f),
            topLeft = Offset(capLeft, capTop),
            size = Size(capWidth, capHeight),
            cornerRadius = capCorner,
            style = Stroke(width = if (isDragging) 1.5.dp.toPx() else 0.8.dp.toPx())
        )

        // Crisp off-white silkscreen center index line across the concave waist
        val indexLineColor = if (isDragging) accentColor else Color(0xFFF5F2EA)
        drawLine(
            color = Color.Black.copy(alpha = 0.55f),
            start = Offset(capLeft + 1.5.dp.toPx(), capCenterY + 1.dp.toPx()),
            end = Offset(capLeft + capWidth - 1.5.dp.toPx(), capCenterY + 1.dp.toPx()),
            strokeWidth = 2.dp.toPx()
        )
        drawLine(
            color = indexLineColor,
            start = Offset(capLeft + 1.5.dp.toPx(), capCenterY),
            end = Offset(capLeft + capWidth - 1.5.dp.toPx(), capCenterY),
            strokeWidth = 2.dp.toPx()
        )
    }
}
