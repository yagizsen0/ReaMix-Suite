package com.reamix.remote.ui.fx

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.DynamicsInfo
import com.reamix.remote.data.model.DynamicsKind
import com.reamix.remote.data.model.DynamicsMath
import com.reamix.remote.data.model.DynamicsParam
import com.reamix.remote.data.model.RtaData
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.recessedGlassBezel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val SCOPE_HISTORY_SAMPLES = 180 // ~6 seconds at 30 Hz

/**
 * Analog Studio Rack Graphical Visualizer for Core Dynamics Plugins (Compressor, Gate, Limiter):
 * - Live scrolling ~6s Waveform + Gain Reduction Oscilloscope with draggable horizontal Threshold line
 * - Interactive Transfer Function Graph (Input dB vs Output dB, -60..0 dB) + live input dot
 * - Hardware LED Gain Reduction Meter (-0 to -24 dB)
 * - Tactile analog rotary knobs for all detected dynamics parameters with double-tap reset & anti-jump locking
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicsVisualizerContent(
    fxKey: String,
    dynamics: DynamicsInfo,
    rtaData: RtaData?,
    fallbackPeakDb: Float,
    isLandscape: Boolean,
    hapticEnabled: Boolean,
    onParamDragStart: (DynamicsParam) -> Unit,
    onParamChange: (DynamicsParam, Double, String) -> Unit,
    onParamDragEnd: (DynamicsParam, Double, String) -> Unit
) {
    // Rolling ring buffer for live ~6s oscilloscope history
    val levelHistory = remember(fxKey) { FloatArray(SCOPE_HISTORY_SAMPLES) { -60f } }
    val grHistory = remember(fxKey) { FloatArray(SCOPE_HISTORY_SAMPLES) { 0f } }
    var historyHead by remember(fxKey) { mutableIntStateOf(0) }
    var scopeTick by remember(fxKey) { mutableIntStateOf(0) }

    val latestRta by rememberUpdatedState(rtaData)
    val latestFallbackPeak by rememberUpdatedState(fallbackPeakDb)
    val latestDyn by rememberUpdatedState(dynamics)

    LaunchedEffect(fxKey) {
        while (isActive) {
            val rta = latestRta
            val curInDb = (rta?.peakDb ?: latestFallbackPeak).coerceIn(-60f, 0f)
            val curGrDb = when {
                rta != null && rta.gainReductionDb < -0.05f -> rta.gainReductionDb.coerceIn(-36f, 0f)
                latestDyn.gainReductionDb < -0.05 -> latestDyn.gainReductionDb.toFloat().coerceIn(-36f, 0f)
                else -> estimateGrDb(curInDb.toDouble(), latestDyn).toFloat()
            }
            val nextHead = (historyHead + 1) % SCOPE_HISTORY_SAMPLES
            levelHistory[nextHead] = curInDb
            grHistory[nextHead] = curGrDb
            historyHead = nextHead
            scopeTick++
            delay(33L)
        }
    }

    val liveInputDb = (rtaData?.peakDb ?: fallbackPeakDb).coerceIn(-60f, 0f)
    val liveGrDb = when {
        rtaData != null && rtaData.gainReductionDb < -0.05f -> rtaData.gainReductionDb
        dynamics.gainReductionDb < -0.05 -> dynamics.gainReductionDb.toFloat()
        else -> estimateGrDb(liveInputDb.toDouble(), dynamics).toFloat()
    }

    val primaryParams = remember(dynamics) { orderedDynamicsParams(dynamics) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Row: Scrolling Waveform + GR Oscilloscope | Transfer Curve + GR Ladder
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DynamicsOscilloscopeCanvas(
                    fxKey = fxKey,
                    dynamics = dynamics,
                    levelHistory = levelHistory,
                    grHistory = grHistory,
                    historyHead = historyHead,
                    scopeTick = scopeTick,
                    hapticEnabled = hapticEnabled,
                    onThresholdDragStart = { dynamics.threshold?.let(onParamDragStart) },
                    onThresholdDrag = { newDb ->
                        dynamics.threshold?.let { p ->
                            onParamChange(p, newDb, formatDynamicsValue(newDb, p.unit))
                        }
                    },
                    onThresholdDragEnd = { finalDb ->
                        dynamics.threshold?.let { p ->
                            onParamDragEnd(p, finalDb, formatDynamicsValue(finalDb, p.unit))
                        }
                    },
                    modifier = Modifier
                        .weight(1.75f)
                        .fillMaxHeight()
                )
                DynamicsTransferCurveCard(
                    dynamics = dynamics,
                    liveInputDb = liveInputDb,
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                )
                GainReductionLedMeter(
                    grDb = liveGrDb,
                    modifier = Modifier
                        .width(54.dp)
                        .fillMaxHeight()
                )
            }
        } else {
            DynamicsOscilloscopeCanvas(
                fxKey = fxKey,
                dynamics = dynamics,
                levelHistory = levelHistory,
                grHistory = grHistory,
                historyHead = historyHead,
                scopeTick = scopeTick,
                hapticEnabled = hapticEnabled,
                onThresholdDragStart = { dynamics.threshold?.let(onParamDragStart) },
                onThresholdDrag = { newDb ->
                    dynamics.threshold?.let { p ->
                        onParamChange(p, newDb, formatDynamicsValue(newDb, p.unit))
                    }
                },
                onThresholdDragEnd = { finalDb ->
                    dynamics.threshold?.let { p ->
                        onParamDragEnd(p, finalDb, formatDynamicsValue(finalDb, p.unit))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DynamicsTransferCurveCard(
                    dynamics = dynamics,
                    liveInputDb = liveInputDb,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                GainReductionLedMeter(
                    grDb = liveGrDb,
                    modifier = Modifier
                        .width(62.dp)
                        .fillMaxHeight()
                )
            }
        }

        // Tactile Analog Rotary Knobs Rack Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 8.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${dynamics.kind.displayName.uppercase(Locale.US)} CONTROLS • DRAG KNOBS OR THRESHOLD LINE",
                    color = StudioColors.TextSecondary,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = String.format(Locale.US, "GR %.1f dB", liveGrDb),
                    color = if (liveGrDb < -0.5f) StudioColors.MuteActive else StudioColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                primaryParams.forEach { param ->
                    DynamicsRotaryKnobCard(
                        fxKey = fxKey,
                        param = param,
                        hapticEnabled = hapticEnabled,
                        onDragStart = { onParamDragStart(param) },
                        onValueChange = { targetVal ->
                            onParamChange(param, targetVal, formatDynamicsValue(targetVal, param.unit))
                        },
                        onDragEnd = { finalVal ->
                            onParamDragEnd(param, finalVal, formatDynamicsValue(finalVal, param.unit))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsOscilloscopeCanvas(
    fxKey: String,
    dynamics: DynamicsInfo,
    levelHistory: FloatArray,
    grHistory: FloatArray,
    historyHead: Int,
    scopeTick: Int,
    hapticEnabled: Boolean,
    onThresholdDragStart: () -> Unit,
    onThresholdDrag: (Double) -> Unit,
    onThresholdDragEnd: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestDyn by rememberUpdatedState(dynamics)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnStart by rememberUpdatedState(onThresholdDragStart)
    val latestOnDrag by rememberUpdatedState(onThresholdDrag)
    val latestOnEnd by rememberUpdatedState(onThresholdDragEnd)

    var draggingThreshDb by remember(fxKey) { mutableStateOf<Double?>(null) }

    val wavePath = remember { Path() }
    val waveFillPath = remember { Path() }
    val grPath = remember { Path() }
    val grFillPath = remember { Path() }
    val axisPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(180, 185, 190, 200)
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.MONOSPACE
        }
    }

    Box(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 8.dp, borderColor = StudioColors.SurfaceHighlight)
            .background(Color(0xFF07090C))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(fxKey) {
                    awaitPointerEventScope {
                        while (true) {
                            val downEv = awaitPointerEvent()
                            val down = downEv.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: continue
                            val threshParam = latestDyn.threshold ?: continue
                            val pointerId = down.id
                            val topPad = 12.dp.toPx()
                            val bottomPad = 14.dp.toPx()
                            val scopeH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                            fun yToDb(y: Float): Double {
                                val norm = ((y - topPad) / scopeH).coerceIn(0f, 1f)
                                val db = -(norm * 60.0)
                                return db.coerceIn(threshParam.minValue.coerceAtLeast(-60.0), threshParam.maxValue.coerceAtMost(0.0))
                            }

                            down.consume()
                            latestOnStart()
                            var curDb = yToDb(down.position.y)
                            draggingThreshDb = curDb
                            latestOnDrag(curDb)
                            if (latestHaptic) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }

                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                                    ch.consume()
                                    break
                                }
                                ch.consume()
                                curDb = yToDb(ch.position.y)
                                draggingThreshDb = curDb
                                latestOnDrag(curDb)
                            }
                            draggingThreshDb = null
                            latestOnEnd(curDb)
                        }
                    }
                }
        ) {
            // Read scopeTick to subscribe to 30fps ring-buffer redraws
            val unusedTick = scopeTick
            if (unusedTick < 0) return@Canvas

            val leftPad = 28.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 14.dp.toPx()
            val w = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val h = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val bottomY = topPad + h

            fun dbToY(db: Float): Float {
                val norm = ((-db).coerceIn(0f, 60f) / 60f)
                return topPad + norm * h
            }

            axisPaint.textSize = 8.5.dp.toPx()
            listOf(0f, -12f, -24f, -36f, -48f, -60f).forEach { db ->
                val y = dbToY(db)
                drawLine(
                    color = if (db == 0f) StudioColors.Border else StudioColors.Border.copy(alpha = 0.35f),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + w, y),
                    strokeWidth = if (db == 0f) 1.1.dp.toPx() else 0.7.dp.toPx()
                )
                if (db == 0f || db == -12f || db == -24f || db == -48f) {
                    drawContext.canvas.nativeCanvas.drawText(
                        "${db.toInt()}",
                        leftPad - 4.dp.toPx(),
                        y + axisPaint.textSize * 0.35f,
                        axisPaint
                    )
                }
            }

            // 1. Live Scrolling Audio Level Envelope
            wavePath.reset()
            waveFillPath.reset()
            grPath.reset()
            grFillPath.reset()

            val stepX = w / (SCOPE_HISTORY_SAMPLES - 1).toFloat()
            for (i in 0 until SCOPE_HISTORY_SAMPLES) {
                val ringIdx = (historyHead + 1 + i) % SCOPE_HISTORY_SAMPLES
                val x = leftPad + i * stepX
                val lvlY = dbToY(levelHistory[ringIdx])
                val grVal = grHistory[ringIdx] // negative dB (0..-36)
                val grY = topPad + ((-grVal).coerceIn(0f, 36f) / 36f) * (h * 0.75f)

                if (i == 0) {
                    wavePath.moveTo(x, lvlY)
                    waveFillPath.moveTo(x, bottomY)
                    waveFillPath.lineTo(x, lvlY)
                    grPath.moveTo(x, grY)
                    grFillPath.moveTo(x, topPad)
                    grFillPath.lineTo(x, grY)
                } else {
                    wavePath.lineTo(x, lvlY)
                    waveFillPath.lineTo(x, lvlY)
                    grPath.lineTo(x, grY)
                    grFillPath.lineTo(x, grY)
                }
            }
            waveFillPath.lineTo(leftPad + w, bottomY)
            waveFillPath.close()
            grFillPath.lineTo(leftPad + w, topPad)
            grFillPath.close()

            drawPath(
                path = waveFillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        StudioColors.SelectedAccent.copy(alpha = 0.30f),
                        StudioColors.SelectedAccent.copy(alpha = 0.04f)
                    ),
                    startY = topPad,
                    endY = bottomY
                )
            )
            drawPath(
                path = wavePath,
                color = StudioColors.SelectedAccent.copy(alpha = 0.85f),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 2. Glowing Gain Reduction Trace descending from top 0 dB line
            drawPath(
                path = grFillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        StudioColors.MuteActive.copy(alpha = 0.36f),
                        StudioColors.PhosphorAmber.copy(alpha = 0.14f)
                    ),
                    startY = topPad,
                    endY = topPad + h * 0.75f
                )
            )
            drawPath(
                path = grPath,
                color = Color(0xFFFF5252),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 3. Draggable Horizontal Threshold Line
            val threshVal = draggingThreshDb ?: dynamics.threshold?.physicalValue
            if (threshVal != null) {
                val ty = dbToY(threshVal.toFloat())
                drawLine(
                    color = StudioColors.PhosphorAmber,
                    start = Offset(leftPad, ty),
                    end = Offset(leftPad + w, ty),
                    strokeWidth = 1.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                )
                drawCircle(
                    color = StudioColors.PhosphorAmber,
                    radius = 5.dp.toPx(),
                    center = Offset(leftPad + w - 10.dp.toPx(), ty)
                )
            }
        }

        // Top-left Scope Header Label
        Text(
            text = "LEVEL / GR SCOPE",
            color = StudioColors.TextSecondary.copy(alpha = 0.85f),
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 34.dp, top = 4.dp)
        )

        // Threshold Live Pill
        val displayThresh = draggingThreshDb ?: dynamics.threshold?.physicalValue
        if (displayThresh != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (draggingThreshDb != null) StudioColors.PhosphorAmber.copy(alpha = 0.24f)
                        else StudioColors.ElevatedSurface.copy(alpha = 0.88f)
                    )
                    .border(1.dp, StudioColors.PhosphorAmber.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "THR %.1f dB", displayThresh),
                    color = StudioColors.PhosphorAmber,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DynamicsTransferCurveCard(
    dynamics: DynamicsInfo,
    liveInputDb: Float,
    modifier: Modifier = Modifier
) {
    val curvePath = remember { Path() }
    Box(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 8.dp, borderColor = StudioColors.SurfaceHighlight)
            .background(Color(0xFF07090C))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = 14.dp.toPx()
            val w = (size.width - pad * 2f).coerceAtLeast(1f)
            val h = (size.height - pad * 2f).coerceAtLeast(1f)

            fun inToX(db: Double): Float = pad + (((db + 60.0) / 60.0).coerceIn(0.0, 1.0)).toFloat() * w
            fun outToY(db: Double): Float = pad + (1.0 - ((db + 60.0) / 60.0).coerceIn(0.0, 1.0)).toFloat() * h

            // Grid lines (-40, -20, 0)
            listOf(-40.0, -20.0).forEach { db ->
                val x = inToX(db)
                val y = outToY(db)
                drawLine(StudioColors.Border.copy(alpha = 0.35f), Offset(x, pad), Offset(x, pad + h), 0.7.dp.toPx())
                drawLine(StudioColors.Border.copy(alpha = 0.35f), Offset(pad, y), Offset(pad + w, y), 0.7.dp.toPx())
            }

            // Unity 1:1 diagonal
            drawLine(
                color = StudioColors.TextMuted.copy(alpha = 0.45f),
                start = Offset(pad, pad + h),
                end = Offset(pad + w, pad),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )

            // Transfer curve (-60..0 dB)
            curvePath.reset()
            val steps = 60
            for (i in 0..steps) {
                val inDb = -60.0 + i.toDouble()
                val outDb = evaluateTransferOutputDb(inDb, dynamics).coerceIn(-60.0, 0.0)
                val px = inToX(inDb)
                val py = outToY(outDb)
                if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
            }
            drawPath(
                path = curvePath,
                color = StudioColors.PhosphorCurve,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Threshold marker dot
            val thr = dynamics.threshold?.physicalValue
            if (thr != null) {
                val tx = inToX(thr)
                val ty = outToY(evaluateTransferOutputDb(thr, dynamics).coerceIn(-60.0, 0.0))
                drawCircle(StudioColors.PhosphorAmber, 3.8.dp.toPx(), Offset(tx, ty))
            }

            // Live animated input dot riding the curve
            val clampedIn = liveInputDb.toDouble().coerceIn(-60.0, 0.0)
            val liveOut = evaluateTransferOutputDb(clampedIn, dynamics).coerceIn(-60.0, 0.0)
            val lx = inToX(clampedIn)
            val ly = outToY(liveOut)
            drawCircle(StudioColors.SelectedAccent.copy(alpha = 0.32f), 8.dp.toPx(), Offset(lx, ly))
            drawCircle(Color.White, 4.dp.toPx(), Offset(lx, ly))
        }

        Text(
            text = "TRANSFER",
            color = StudioColors.TextSecondary.copy(alpha = 0.85f),
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 4.dp)
        )
    }
}

@Composable
private fun GainReductionLedMeter(
    grDb: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 8.dp, borderColor = StudioColors.SurfaceHighlight)
            .background(Color(0xFF07090C))
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "GR",
            color = StudioColors.PhosphorAmber,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val segments = 16
            val gap = 2.dp.toPx()
            val segH = ((size.height - gap * (segments - 1)) / segments).coerceAtLeast(2f)
            val absGr = (-grDb).coerceIn(0f, 24f)
            val litCount = ((absGr / 24f) * segments).toInt().coerceIn(0, segments)

            for (i in 0 until segments) {
                val y = i * (segH + gap)
                val isLit = i < litCount
                val segColor = when {
                    i < 6 -> if (isLit) StudioColors.PhosphorAmber else Color(0xFF282214)
                    i < 11 -> if (isLit) Color(0xFFFF7043) else Color(0xFF2B1B14)
                    else -> if (isLit) Color(0xFFFF1744) else Color(0xFF2C1318)
                }
                drawRoundRect(
                    color = segColor,
                    topLeft = Offset(2.dp.toPx(), y),
                    size = Size(size.width - 4.dp.toPx(), segH),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }
        }
        Text(
            text = String.format(Locale.US, "%.1f", grDb),
            color = if (grDb < -0.5f) Color(0xFFFF5252) else StudioColors.TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun DynamicsRotaryKnobCard(
    fxKey: String,
    param: DynamicsParam,
    hapticEnabled: Boolean,
    onDragStart: () -> Unit,
    onValueChange: (Double) -> Unit,
    onDragEnd: (Double) -> Unit
) {
    val view = LocalView.current
    val latestParam by rememberUpdatedState(param)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnEnd by rememberUpdatedState(onDragEnd)

    val span = (param.maxValue - param.minValue).takeIf { abs(it) > 1e-6 } ?: 1.0
    val normPos = ((param.physicalValue - param.minValue) / span).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .width(82.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(StudioColors.RecessedSlot)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = shortDynamicsLabel(param.key, param.name),
            color = StudioColors.TextSecondary,
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Canvas(
            modifier = Modifier
                .size(46.dp)
                .pointerInput("${fxKey}_${param.key}") {
                    var lastTapMs = 0L
                    awaitPointerEventScope {
                        while (true) {
                            val downEv = awaitPointerEvent()
                            val down = downEv.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: continue
                            val pointerId = down.id
                            down.consume()

                            val pStart = latestParam
                            val pSpan = (pStart.maxValue - pStart.minValue).takeIf { abs(it) > 1e-6 } ?: 1.0
                            var curNorm = ((pStart.physicalValue - pStart.minValue) / pSpan).toFloat().coerceIn(0f, 1f)
                            var moved = 0f
                            var dragging = false
                            val downTime = System.currentTimeMillis()

                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                                    ch.consume()
                                    break
                                }
                                val delta = ch.position - ch.previousPosition
                                moved += abs(delta.x) + abs(delta.y)
                                if (!dragging && moved > 3f) {
                                    dragging = true
                                    latestOnStart()
                                }
                                if (dragging) {
                                    ch.consume()
                                    val deltaNorm = (-delta.y + delta.x * 0.6f) / 160.dp.toPx()
                                    curNorm = (curNorm + deltaNorm).coerceIn(0f, 1f)
                                    val targetVal = pStart.minValue + curNorm * pSpan
                                    latestOnChange(targetVal)
                                }
                            }

                            if (dragging) {
                                val finalVal = pStart.minValue + curNorm * pSpan
                                latestOnEnd(finalVal)
                            } else {
                                val now = System.currentTimeMillis()
                                if (now - lastTapMs <= 320L) {
                                    lastTapMs = 0L
                                    if (latestHaptic) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    val defVal = defaultResetValueFor(pStart)
                                    latestOnEnd(defVal)
                                } else {
                                    lastTapMs = downTime
                                }
                            }
                        }
                    }
                }
        ) {
            val radius = size.minDimension * 0.42f
            val center = Offset(size.width / 2f, size.height / 2f)
            val arcRadius = radius + 4.dp.toPx()
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

            // Track arc (-225 deg to +45 deg = 270 deg sweep)
            drawArc(
                color = StudioColors.Border,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
            // Illuminated active arc
            val accent = when (param.key) {
                "threshold", "ceiling" -> StudioColors.PhosphorAmber
                "ratio", "peakReduction" -> Color(0xFFFF7043)
                else -> StudioColors.SelectedAccent
            }
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * normPos,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Hardware metallic knob cap
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3A404B), Color(0xFF1A1E25)),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.4f
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color(0xFF525A68),
                radius = radius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Crisp pointer line
            val angleDeg = 135.0 + normPos * 270.0
            val rad = angleDeg * PI / 180.0
            val pInner = Offset(
                center.x + (radius * 0.25f * cos(rad)).toFloat(),
                center.y + (radius * 0.25f * sin(rad)).toFloat()
            )
            val pOuter = Offset(
                center.x + (radius * 0.85f * cos(rad)).toFloat(),
                center.y + (radius * 0.85f * sin(rad)).toFloat()
            )
            drawLine(
                color = Color.White,
                start = pInner,
                end = pOuter,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        Text(
            text = param.formattedValue.ifBlank { formatDynamicsValue(param.physicalValue, param.unit) },
            color = StudioColors.PhosphorAmber,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun evaluateTransferOutputDb(inputDb: Double, dynamics: DynamicsInfo): Double {
    val thr = dynamics.threshold?.physicalValue ?: -18.0
    return when (dynamics.kind) {
        DynamicsKind.COMPRESSOR -> {
            val ratio = dynamics.ratio?.physicalValue ?: 4.0
            val knee = dynamics.knee?.physicalValue ?: 0.0
            val makeup = dynamics.makeup?.physicalValue ?: 0.0
            DynamicsMath.compressorOutputDb(inputDb, thr, ratio, knee, makeup)
        }
        DynamicsKind.GATE -> {
            DynamicsMath.gateOutputDb(inputDb, thr, ratio = 8.0)
        }
        DynamicsKind.LIMITER -> {
            val ceiling = dynamics.ceiling?.physicalValue ?: -0.3
            DynamicsMath.limiterOutputDb(inputDb, thr, ceiling)
        }
    }
}

private fun estimateGrDb(inputDb: Double, dynamics: DynamicsInfo): Double {
    val thr = dynamics.threshold?.physicalValue ?: -18.0
    return when (dynamics.kind) {
        DynamicsKind.COMPRESSOR -> {
            val ratio = dynamics.ratio?.physicalValue ?: 4.0
            val knee = dynamics.knee?.physicalValue ?: 0.0
            val outNoMakeup = DynamicsMath.compressorOutputDb(inputDb, thr, ratio, knee, 0.0)
            (outNoMakeup - inputDb).coerceAtMost(0.0)
        }
        DynamicsKind.GATE -> {
            val out = DynamicsMath.gateOutputDb(inputDb, thr, ratio = 8.0)
            (out - inputDb).coerceAtMost(0.0)
        }
        DynamicsKind.LIMITER -> {
            val ceiling = dynamics.ceiling?.physicalValue ?: -0.3
            val out = DynamicsMath.limiterOutputDb(inputDb, thr, ceiling)
            val drive = (ceiling - thr).coerceAtLeast(0.0)
            (out - (inputDb + drive)).coerceAtMost(0.0)
        }
    }
}

private fun orderedDynamicsParams(dynamics: DynamicsInfo): List<DynamicsParam> {
    val keys = when (dynamics.kind) {
        DynamicsKind.COMPRESSOR -> listOf("threshold", "peakReduction", "ratio", "attack", "release", "knee", "makeup", "wet", "rms")
        DynamicsKind.GATE -> listOf("threshold", "hysteresis", "attack", "hold", "release", "highPass", "lowPass", "wet")
        DynamicsKind.LIMITER -> listOf("threshold", "ceiling", "release", "lookahead", "wet")
    }
    return keys.mapNotNull { dynamics.params[it] }
}

private fun shortDynamicsLabel(key: String, fallbackName: String): String = when (key) {
    "threshold" -> "THRESH"
    "ratio" -> "RATIO"
    "attack" -> "ATTACK"
    "release" -> "RELEASE"
    "knee" -> "KNEE"
    "makeup" -> "MAKEUP"
    "wet" -> "WET"
    "rms" -> "RMS"
    "peakReduction" -> "PEAK RED"
    "hysteresis" -> "HYST"
    "hold" -> "HOLD"
    "ceiling" -> "CEILING"
    "lookahead" -> "LOOKAHEAD"
    "highPass" -> "HPF"
    "lowPass" -> "LPF"
    else -> fallbackName.uppercase(Locale.US).take(9)
}

private fun defaultResetValueFor(param: DynamicsParam): Double = when (param.key) {
    "threshold" -> (-18.0).coerceIn(param.minValue, param.maxValue)
    "ratio" -> (2.0).coerceIn(param.minValue, param.maxValue)
    "attack" -> (10.0).coerceIn(param.minValue, param.maxValue)
    "release" -> (100.0).coerceIn(param.minValue, param.maxValue)
    "knee", "makeup", "hysteresis" -> (0.0).coerceIn(param.minValue, param.maxValue)
    "ceiling" -> (-0.3).coerceIn(param.minValue, param.maxValue)
    else -> ((param.minValue + param.maxValue) * 0.5).coerceIn(param.minValue, param.maxValue)
}

private fun formatDynamicsValue(value: Double, unit: String): String = when (unit) {
    "db" -> String.format(Locale.US, "%+.1f dB", value)
    "ratio" -> String.format(Locale.US, "%.1f:1", value)
    "ms" -> if (value >= 1000.0) String.format(Locale.US, "%.2f s", value / 1000.0)
    else String.format(Locale.US, "%.1f ms", value)
    "hz" -> if (value >= 1000.0) String.format(Locale.US, "%.2f kHz", value / 1000.0)
    else String.format(Locale.US, "%.0f Hz", value)
    "pct" -> String.format(Locale.US, "%.0f%%", value)
    else -> String.format(Locale.US, "%.2f", value)
}
