package com.reamix.remote.ui.fx

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.EqMath
import com.reamix.remote.data.model.EqQMode
import com.reamix.remote.data.model.MappedEqBand
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.recessedGlassBezel
import kotlin.math.abs

/**
 * Calibrated, Anti-Jump Studio Parametric EQ Analyzer & Direct-Touch Band Graph:
 * - Logarithmic 20 Hz .. 24,000 Hz X-axis matching desktop ReaEQ
 * - Default ±12 dB Y-axis with one-tap ±12 dB / ±24 dB scale toggle
 * - Exact RBJ biquad magnitude response curve (skipping disabled bands)
 * - Stable `pointerInput(fxKey)` gesture scope locking `activeBandIdx` from down to up
 *   so recompositions or polls NEVER cancel drags or teleport nodes
 * - Floating live readout pill while dragging so the user's finger never covers values
 */
@Composable
fun EqGraphCanvas(
    fxKey: String,
    bands: List<MappedEqBand>,
    selectedBandIndex: Int,
    maxGainDb: Double,
    hapticEnabled: Boolean,
    onToggleGainScale: () -> Unit,
    onSelectBand: (Int) -> Unit,
    onBandDragStart: (MappedEqBand) -> Unit,
    onBandDrag: (band: MappedEqBand, newFreqHz: Double, newGainDb: Double?) -> Unit,
    onBandDragEnd: (band: MappedEqBand, finalFreqHz: Double, finalGainDb: Double?) -> Unit,
    onBandDoubleTapResetGain: (MappedEqBand) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestBands by rememberUpdatedState(bands)
    val latestMaxGain by rememberUpdatedState(maxGainDb)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnSelect by rememberUpdatedState(onSelectBand)
    val latestOnDragStart by rememberUpdatedState(onBandDragStart)
    val latestOnDrag by rememberUpdatedState(onBandDrag)
    val latestOnDragEnd by rememberUpdatedState(onBandDragEnd)
    val latestOnDoubleTap by rememberUpdatedState(onBandDoubleTapResetGain)

    var draggingReadout by remember(fxKey) { mutableStateOf<String?>(null) }

    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(195, 198, 194, 182)
            typeface = Typeface.MONOSPACE
        }
    }
    val nodeTextPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Box(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 8.dp, borderColor = StudioColors.SurfaceHighlight)
            .background(Color(0xFF07090B))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Key ONLY on fxKey (never on bands!) so recompositions never cancel active touch gestures
                .pointerInput(fxKey) {
                    var lastTapTimeMs = 0L
                    var lastTapBandIndex = -1

                    awaitPointerEventScope {
                        while (true) {
                            val downEv = awaitPointerEvent()
                            val down = downEv.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: continue
                            val pointerId = down.id
                            val downPos = down.position

                            val leftPad = 30.dp.toPx()
                            val rightPad = 12.dp.toPx()
                            val topPad = 12.dp.toPx()
                            val bottomPad = 20.dp.toPx()
                            val graphW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val graphH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                            fun bandToOffset(band: MappedEqBand, scaleDb: Double): Offset {
                                val nx = EqMath.freqToNormalizedX(band.freqHz)
                                val displayGain = if (band.supportsGain) band.gainDb else 0.0
                                val ny = EqMath.gainDbToNormalizedY(displayGain, scaleDb)
                                return Offset(leftPad + nx * graphW, topPad + ny * graphH)
                            }

                            fun offsetToFreqGain(pos: Offset, scaleDb: Double): Pair<Double, Double> {
                                val nx = ((pos.x - leftPad) / graphW).coerceIn(0f, 1f)
                                val ny = ((pos.y - topPad) / graphH).coerceIn(0f, 1f)
                                return EqMath.normalizedXToFreq(nx) to EqMath.normalizedYToGainDb(ny, scaleDb)
                            }

                            // Generous 32.dp hit radius; lock activeBandIdx for the entire gesture
                            val hitRadiusPx = 32.dp.toPx()
                            val scaleAtDown = latestMaxGain
                            val hitBand = latestBands
                                .minByOrNull { (bandToOffset(it, scaleAtDown) - downPos).getDistance() }
                                ?.takeIf { (bandToOffset(it, scaleAtDown) - downPos).getDistance() <= hitRadiusPx }
                                ?: continue

                            val lockedBandIndex = hitBand.bandIndex
                            val supportsGain = hitBand.supportsGain
                            val lockedBwOct = hitBand.bandwidthOctaves

                            down.consume()
                            latestOnSelect(lockedBandIndex)

                            var moved = 0f
                            var dragging = false
                            var curFreq = hitBand.freqHz
                            var curGain = if (supportsGain) hitBand.gainDb else 0.0
                            val downTimeMs = System.currentTimeMillis()

                            while (true) {
                                val ev = awaitPointerEvent()
                                val change = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    change.consume()
                                    break
                                }
                                val delta = change.position - change.previousPosition
                                moved += abs(delta.x) + abs(delta.y)
                                if (!dragging && moved > 4f) {
                                    dragging = true
                                    val freshBand = latestBands.firstOrNull { it.bandIndex == lockedBandIndex } ?: hitBand
                                    latestOnDragStart(freshBand)
                                }
                                if (dragging) {
                                    change.consume()
                                    val (rawF, rawG) = offsetToFreqGain(change.position, latestMaxGain)
                                    val nextFreq = rawF.coerceIn(EqMath.MIN_FREQ_HZ, EqMath.MAX_FREQ_HZ)
                                    val nextGain = if (supportsGain) {
                                        val minGainLimit = hitBand.gainMinDb.coerceAtLeast(-latestMaxGain)
                                        val maxGainLimit = if (hitBand.isReaEq) {
                                            hitBand.gainMaxDb.coerceAtLeast(12.0).coerceAtMost(latestMaxGain)
                                        } else {
                                            hitBand.gainMaxDb.coerceAtMost(latestMaxGain)
                                        }
                                        val clampedG = rawG.coerceIn(minGainLimit, maxGainLimit)
                                        if (latestHaptic) {
                                            val crossedZero = (curGain < 0.0 && clampedG >= 0.0) || (curGain > 0.0 && clampedG <= 0.0)
                                            if (crossedZero) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                        }
                                        clampedG
                                    } else {
                                        0.0
                                    }

                                    curFreq = nextFreq
                                    curGain = nextGain

                                    val freshBand = latestBands.firstOrNull { it.bandIndex == lockedBandIndex } ?: hitBand
                                    val bwDisplay = if (freshBand.qMode == EqQMode.Q) {
                                        EqMath.formatQFactor(freshBand.qOrBw)
                                    } else {
                                        EqMath.formatBandwidthOct(freshBand.bandwidthOctaves)
                                    }
                                    draggingReadout = if (supportsGain) {
                                        "Band ${freshBand.slot} • ${EqMath.formatFreqHz(curFreq)} • ${EqMath.formatGainDb(curGain)} • $bwDisplay"
                                    } else {
                                        "Band ${freshBand.slot} (${freshBand.filterType.shortLabel}) • ${EqMath.formatFreqHz(curFreq)} • $bwDisplay"
                                    }

                                    latestOnDrag(freshBand, curFreq, if (supportsGain) curGain else null)
                                }
                            }

                            draggingReadout = null
                            val finalBand = latestBands.firstOrNull { it.bandIndex == lockedBandIndex } ?: hitBand
                            if (dragging) {
                                latestOnDragEnd(finalBand, curFreq, if (supportsGain) curGain else null)
                            } else {
                                val now = System.currentTimeMillis()
                                if (lastTapBandIndex == lockedBandIndex && (now - lastTapTimeMs) <= 320L) {
                                    lastTapTimeMs = 0L
                                    lastTapBandIndex = -1
                                    if (latestHaptic) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    if (supportsGain) {
                                        latestOnDoubleTap(finalBand)
                                    }
                                } else {
                                    lastTapTimeMs = downTimeMs
                                    lastTapBandIndex = lockedBandIndex
                                }
                            }
                            // Keep lockedBwOct referenced cleanly
                            if (lockedBwOct < 0.0) break
                        }
                    }
                }
        ) {
            val leftPad = 30.dp.toPx()
            val rightPad = 12.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 20.dp.toPx()
            val graphW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val graphH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val zeroY = topPad + EqMath.gainDbToNormalizedY(0.0, maxGainDb) * graphH

            axisPaint.textSize = 8.5.dp.toPx()

            // 1. Gain horizontal grid lines (±12 dB, ±18 dB, ±24 dB, or ±30 dB)
            axisPaint.textAlign = Paint.Align.RIGHT
            val gridGains = EqMath.gridGainsForScale(maxGainDb)
            val labelStep = when {
                maxGainDb <= 20.0 -> 6
                maxGainDb <= 26.0 -> 12
                else -> 10
            }
            gridGains.forEach { db ->
                val y = topPad + EqMath.gainDbToNormalizedY(db, maxGainDb) * graphH
                val isZero = db == 0.0
                drawLine(
                    color = if (isZero) StudioColors.PhosphorAmber.copy(alpha = 0.58f) else StudioColors.Border.copy(alpha = 0.36f),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + graphW, y),
                    strokeWidth = if (isZero) 1.3.dp.toPx() else 0.7.dp.toPx()
                )
                if (db.toInt() % labelStep == 0 || isZero) {
                    val label = when {
                        db > 0 -> "+${db.toInt()}"
                        else -> "${db.toInt()}"
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        leftPad - 4.dp.toPx(),
                        y + axisPaint.textSize * 0.35f,
                        axisPaint
                    )
                }
            }

            // 2. Logarithmic Frequency vertical grid lines (20 Hz .. 24 kHz)
            axisPaint.textAlign = Paint.Align.CENTER
            EqMath.GRID_FREQUENCIES_HZ.forEach { (freqHz, label) ->
                val x = leftPad + EqMath.freqToNormalizedX(freqHz) * graphW
                val isDecade = freqHz == 100.0 || freqHz == 1000.0 || freqHz == 10000.0
                drawLine(
                    color = if (isDecade) StudioColors.Border.copy(alpha = 0.78f) else StudioColors.Border.copy(alpha = 0.34f),
                    start = Offset(x, topPad),
                    end = Offset(x, topPad + graphH),
                    strokeWidth = if (isDecade) 1.dp.toPx() else 0.7.dp.toPx()
                )
                // Avoid crowding "300" and "3k" labels on very narrow screens while still showing their grid lines
                val showLabel = size.width >= 320.dp.toPx() || (freqHz != 300.0 && freqHz != 3000.0)
                if (showLabel) {
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        x,
                        topPad + graphH + 13.dp.toPx(),
                        axisPaint
                    )
                }
            }

            // 3. Selected band individual highlight curve (only when enabled)
            val selectedBand = bands.firstOrNull { it.bandIndex == selectedBandIndex }
            if (selectedBand != null && selectedBand.isEnabled) {
                val bandColor = Color(selectedBand.colorArgb)
                val selSamples = EqMath.sampleCombinedCurve(listOf(selectedBand), pointCount = 136)
                if (selSamples.size >= 2) {
                    val selPath = Path()
                    val fillPath = Path()
                    selSamples.forEachIndexed { idx, (nx, db) ->
                        val px = leftPad + nx * graphW
                        val py = topPad + EqMath.gainDbToNormalizedY(db, maxGainDb) * graphH
                        if (idx == 0) {
                            selPath.moveTo(px, py)
                            fillPath.moveTo(px, zeroY)
                            fillPath.lineTo(px, py)
                        } else {
                            selPath.lineTo(px, py)
                            fillPath.lineTo(px, py)
                        }
                    }
                    fillPath.lineTo(leftPad + graphW, zeroY)
                    fillPath.close()
                    drawPath(fillPath, color = bandColor.copy(alpha = 0.14f))
                    drawPath(
                        path = selPath,
                        color = bandColor.copy(alpha = 0.58f),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
            }

            // 4. Combined Frequency Response Curve + Translucent Fill (skips disabled bands)
            val combinedSamples = EqMath.sampleCombinedCurve(bands, pointCount = 164)
            if (combinedSamples.size >= 2) {
                val curvePath = Path()
                val areaPath = Path()
                combinedSamples.forEachIndexed { idx, (nx, db) ->
                    val px = leftPad + nx * graphW
                    val py = topPad + EqMath.gainDbToNormalizedY(db, maxGainDb) * graphH
                    if (idx == 0) {
                        curvePath.moveTo(px, py)
                        areaPath.moveTo(px, zeroY)
                        areaPath.lineTo(px, py)
                    } else {
                        curvePath.lineTo(px, py)
                        areaPath.lineTo(px, py)
                    }
                }
                areaPath.lineTo(leftPad + graphW, zeroY)
                areaPath.close()

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            StudioColors.PhosphorCurve.copy(alpha = 0.26f),
                            StudioColors.PhosphorCurve.copy(alpha = 0.05f),
                            StudioColors.PhosphorAmber.copy(alpha = 0.18f)
                        ),
                        startY = topPad,
                        endY = topPad + graphH
                    )
                )
                // Soft CRT phosphor outer bloom trace
                drawPath(
                    path = curvePath,
                    color = StudioColors.PhosphorCurve.copy(alpha = 0.28f),
                    style = Stroke(
                        width = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = curvePath,
                    color = StudioColors.PhosphorCurve,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // 5. Numbered, color-coded EQ Band Nodes (disabled bands rendered as dimmed hollow circles)
            nodeTextPaint.textSize = 10.dp.toPx()
            bands.forEach { band ->
                val cx = leftPad + EqMath.freqToNormalizedX(band.freqHz) * graphW
                val displayGain = if (band.supportsGain) band.gainDb else 0.0
                val cy = topPad + EqMath.gainDbToNormalizedY(displayGain, maxGainDb) * graphH
                val isSelected = band.bandIndex == selectedBandIndex
                val nodeColor = Color(band.colorArgb)
                val radius = if (isSelected) 12.dp.toPx() else 9.5.dp.toPx()

                if (isSelected && band.isEnabled) {
                    drawCircle(
                        color = nodeColor.copy(alpha = 0.28f),
                        radius = radius + 5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }

                if (band.isEnabled) {
                    drawCircle(
                        color = nodeColor,
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (isSelected) Color.White else nodeColor,
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isSelected) 2.dp.toPx() else 1.2.dp.toPx())
                    )
                    nodeTextPaint.color = android.graphics.Color.argb(255, 12, 15, 20)
                } else {
                    // Dimmed hollow outline for disabled bands
                    drawCircle(
                        color = StudioColors.RecessedSlot.copy(alpha = 0.85f),
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (isSelected) Color.White.copy(alpha = 0.7f) else nodeColor.copy(alpha = 0.45f),
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    nodeTextPaint.color = android.graphics.Color.argb(150, 180, 190, 205)
                }

                drawContext.canvas.nativeCanvas.drawText(
                    "${band.slot}",
                    cx,
                    cy + nodeTextPaint.textSize * 0.36f,
                    nodeTextPaint
                )
            }
        }

        if (bands.isEmpty()) {
            Text(
                text = "No active EQ bands — tap + Add below",
                color = StudioColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top-right ±12 dB / ±18 dB / ±30 dB Scale Toggle Pill
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.ElevatedSurface.copy(alpha = 0.92f))
                .border(1.dp, StudioColors.SurfaceHighlight, RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleGainScale)
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = "\u00B1${maxGainDb.toInt()} dB",
                color = StudioColors.PhosphorAmber,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        // Floating Live Readout Pill at Top-Center while dragging
        val activeReadout = draggingReadout
        if (activeReadout != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .recessedGlassBezel(cornerRadius = 5.dp, borderColor = StudioColors.PhosphorAmber)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = activeReadout,
                    color = StudioColors.PhosphorAmber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
