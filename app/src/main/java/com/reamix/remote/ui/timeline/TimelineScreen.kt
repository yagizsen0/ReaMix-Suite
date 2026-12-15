package com.reamix.remote.ui.timeline

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.BipolarChannelPeaks
import com.reamix.remote.data.model.ReaperMarker
import com.reamix.remote.data.model.ReaperRegion
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.TimelineMediaItem
import com.reamix.remote.data.model.TimelineMediaType
import com.reamix.remote.ui.mixer.MarkerRegionEditDialog
import com.reamix.remote.ui.mixer.MarkerRegionEditTarget
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.viewmodel.MixerUiState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val MIN_PX_PER_SEC = 6f
private const val MAX_PX_PER_SEC = 240f
private const val DEFAULT_PX_PER_SEC = 26f
private val LANE_HEIGHT_DP = 56.dp
private val RULER_HEIGHT_DP = 56.dp
private val HEADER_WIDTH_DP = 122.dp

/**
 * Interactive Arrangement Timeline Workspace:
 * - Top timeline toolbar (Loop In, Loop Out, Clear Loop, Repeat, Zoom +/-, Fit Project, Follow Playhead, Refresh)
 * - Sticky left track header column (synced vertical scroll with lanes) with M / S toggles
 * - Interactive Top Ruler with wall-clock MM:SS ticks, subtle beat grid, Markers & Regions,
 *   draggable Loop Start/End handles, and tap/drag playhead scrubbing
 * - Pinch-to-zoom & horizontally scrollable arrangement canvas showing Track Media Items / Clips
 */
@Composable
fun TimelineScreen(
    uiState: MixerUiState,
    onScrubStart: () -> Unit,
    onScrubMove: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    onLoopDragStart: () -> Unit,
    onLoopDragMove: (Double, Double) -> Unit,
    onLoopDragEnd: (Double, Double) -> Unit,
    onSetLoopIn: () -> Unit,
    onSetLoopOut: () -> Unit,
    onClearLoop: () -> Unit,
    onToggleRepeat: () -> Unit,
    onRefreshTimeline: () -> Unit,
    onViewportSettled: (viewStartSec: Double, viewEndSec: Double, targetCols: Int) -> Unit = { _, _, _ -> },
    onOpenBridgeSetup: () -> Unit,
    onTrackHeaderClick: (Int) -> Unit,
    onMuteToggle: (Int) -> Unit,
    onSoloToggle: (Int) -> Unit,
    onJumpToPosition: (Double) -> Unit,
    onEditMarkerOrRegion: (Int, Boolean, Int, Double, Double, String, String) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteMarkerOrRegion: (Int, Boolean, Int, Double, String) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val verticalScroll = rememberScrollState()

    var pixelsPerSecond by remember { mutableFloatStateOf(DEFAULT_PX_PER_SEC) }
    var scrollOffsetSec by remember { mutableFloatStateOf(0f) }
    var followPlayhead by remember { mutableStateOf(true) }
    var viewportWidthPx by remember { mutableFloatStateOf(800f) }
    var editingRulerMarker by remember { mutableStateOf<MarkerRegionEditTarget?>(null) }

    val channelTracks = uiState.channelTracks
    val timelineData = uiState.timelineData
    val itemsByTrackIndex = remember(timelineData) {
        timelineData?.tracks?.associate { it.trackIndex to it.items }.orEmpty()
    }

    val playheadSec = uiState.effectivePlayheadSeconds
    val loopRange = uiState.effectiveLoopRange

    // Compute total scrollable project span (at least 60s or max of project length / items / markers / playhead)
    val maxMarkerOrRegionSec = max(
        uiState.markers.maxOfOrNull { it.positionSeconds } ?: 0.0,
        uiState.regions.maxOfOrNull { it.endSeconds } ?: 0.0
    )
    val projectDurationSec = max(
        max(timelineData?.projectLengthSeconds ?: 0.0, maxMarkerOrRegionSec),
        max(playheadSec + 10.0, 60.0)
    ) + 12.0

    val latestOnViewportSettled by rememberUpdatedState(onViewportSettled)
    val lastPeaksReqState = remember { DoubleArray(3) { -1.0 } } // [start, end, cols]

    // Auto-follow playhead during playback
    LaunchedEffect(playheadSec, followPlayhead, pixelsPerSecond, viewportWidthPx) {
        if (!followPlayhead || viewportWidthPx <= 0f) return@LaunchedEffect
        val visibleSpanSec = viewportWidthPx / pixelsPerSecond
        val playheadF = playheadSec.toFloat()
        if (playheadF < scrollOffsetSec || playheadF > scrollOffsetSec + visibleSpanSec * 0.85f) {
            val target = (playheadF - visibleSpanSec * 0.25f).coerceAtLeast(0f)
            scrollOffsetSec = target
        }
    }

    // Zoom-adaptive high-resolution peak refresh 150ms after pinch-zoom or scroll settles
    LaunchedEffect(
        scrollOffsetSec,
        pixelsPerSecond,
        viewportWidthPx,
        uiState.bridgeState.isOnline,
        timelineData?.timestampMs
    ) {
        if (!uiState.bridgeState.isOnline || viewportWidthPx <= 0f || timelineData == null) {
            return@LaunchedEffect
        }
        delay(150L)
        val viewStart = scrollOffsetSec.toDouble().coerceAtLeast(0.0)
        val visibleSpan = (viewportWidthPx / pixelsPerSecond).toDouble().coerceAtLeast(0.5)
        val viewEnd = viewStart + visibleSpan
        val targetCols = (viewportWidthPx / 2.2f).toInt().coerceIn(320, 480)
        val changed = lastPeaksReqState[0] < 0.0 ||
            abs(viewStart - lastPeaksReqState[0]) > visibleSpan * 0.04 ||
            abs(viewEnd - lastPeaksReqState[1]) > visibleSpan * 0.04 ||
            abs(targetCols - lastPeaksReqState[2]) > 24.0
        if (changed) {
            lastPeaksReqState[0] = viewStart
            lastPeaksReqState[1] = viewEnd
            lastPeaksReqState[2] = targetCols.toDouble()
            latestOnViewportSettled(viewStart, viewEnd, targetCols)
        }
    }

    fun hapticTap(action: () -> Unit) {
        if (uiState.settings.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
    ) {
        // 1. Brushed-Aluminum Tape-Deck Utility Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(StudioColors.ChassisFaceplate, StudioColors.ChannelStrip)
                    )
                )
                .border(1.dp, StudioColors.Border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimelineToolChip(
                label = "Loop In",
                onClick = { hapticTap(onSetLoopIn) }
            )
            TimelineToolChip(
                label = "Loop Out",
                onClick = { hapticTap(onSetLoopOut) }
            )
            TimelineToolChip(
                label = "Clear Loop",
                icon = Icons.Default.Clear,
                enabled = loopRange != null || !uiState.bridgeState.isOnline,
                onClick = { hapticTap(onClearLoop) }
            )
            TimelineToolChip(
                label = "Repeat",
                icon = Icons.Default.Repeat,
                isActive = uiState.transport.isRepeatEnabled,
                activeColor = StudioColors.SelectedAccent,
                onClick = { hapticTap(onToggleRepeat) }
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(StudioColors.Border)
            )

            TimelineToolChip(
                label = "",
                icon = Icons.Default.ZoomOut,
                contentDesc = "Zoom Out",
                onClick = {
                    pixelsPerSecond = (pixelsPerSecond * 0.72f).coerceIn(MIN_PX_PER_SEC, MAX_PX_PER_SEC)
                }
            )
            TimelineToolChip(
                label = "",
                icon = Icons.Default.ZoomIn,
                contentDesc = "Zoom In",
                onClick = {
                    pixelsPerSecond = (pixelsPerSecond * 1.38f).coerceIn(MIN_PX_PER_SEC, MAX_PX_PER_SEC)
                }
            )
            TimelineToolChip(
                label = "Fit Project",
                icon = Icons.Default.FitScreen,
                onClick = {
                    val contentEnd = max(
                        timelineData?.projectLengthSeconds ?: 60.0,
                        maxMarkerOrRegionSec
                    ).coerceAtLeast(10.0)
                    val targetPps = ((viewportWidthPx * 0.92f) / contentEnd.toFloat())
                        .coerceIn(MIN_PX_PER_SEC, MAX_PX_PER_SEC)
                    pixelsPerSecond = targetPps
                    scrollOffsetSec = 0f
                }
            )
            TimelineToolChip(
                label = "Follow",
                icon = Icons.Default.CenterFocusStrong,
                isActive = followPlayhead,
                activeColor = StudioColors.PlayActive,
                onClick = { followPlayhead = !followPlayhead }
            )

            // Refresh Timeline
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(StudioColors.ElevatedSurface)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                    .clickable(onClick = onRefreshTimeline)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (uiState.isLoadingTimeline) {
                    CircularProgressIndicator(
                        color = StudioColors.SelectedAccent,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Timeline",
                        tint = StudioColors.SelectedAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "Refresh",
                    color = StudioColors.TextPrimary,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!uiState.bridgeState.isOnline) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(StudioColors.SoloActive.copy(alpha = 0.16f))
                        .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenBridgeSetup)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Enable Bridge v2 for Clips",
                        color = StudioColors.SoloActive,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. Main Split Workspace: Left Sticky Headers + Right Ruler & Arrangement Canvas
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Left Sticky Track Column
            Column(
                modifier = Modifier
                    .width(HEADER_WIDTH_DP)
                    .fillMaxHeight()
                    .background(StudioColors.ChannelStrip)
                    .border(1.dp, StudioColors.Border)
            ) {
                // Top-left corner header matching ruler height
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(RULER_HEIGHT_DP)
                        .background(StudioColors.RecessedSlot)
                        .border(1.dp, StudioColors.Border)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column {
                        Text(
                            text = "TRACKS (${channelTracks.size})",
                            color = StudioColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (loopRange != null) {
                                "LOOP ${formatCompactMmSs(loopRange.first)}–${formatCompactMmSs(loopRange.second)}"
                            } else {
                                "NO LOOP"
                            },
                            color = if (loopRange != null) StudioColors.SelectedAccent else StudioColors.TextMuted,
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Vertically scrolling track headers synced with lanes
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(verticalScroll)
                ) {
                    channelTracks.forEach { track ->
                        TimelineTrackHeaderRow(
                            track = track,
                            onHeaderClick = { hapticTap { onTrackHeaderClick(track.index) } },
                            onMuteToggle = { hapticTap { onMuteToggle(track.index) } },
                            onSoloToggle = { hapticTap { onSoloToggle(track.index) } }
                        )
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }

            // Right Timeline Area (Interactive Ruler + Zoomable/Scrollable Clip Lanes)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
            ) {
                val widthPx = with(density) { maxWidth.toPx() }
                if (abs(widthPx - viewportWidthPx) > 1f) {
                    viewportWidthPx = widthPx.coerceAtLeast(100f)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Interactive Top Ruler (Markers, Regions, Time Ticks, Loop Handles, Scrub)
                    TimelineRuler(
                        scrollOffsetSec = scrollOffsetSec,
                        pixelsPerSecond = pixelsPerSecond,
                        playheadSec = playheadSec,
                        loopRange = loopRange,
                        markers = uiState.markers,
                        regions = uiState.regions,
                        bpm = uiState.displayBpm,
                        onScrubStart = {
                            followPlayhead = false
                            onScrubStart()
                        },
                        onScrubMove = onScrubMove,
                        onScrubEnd = onScrubEnd,
                        onLoopDragStart = onLoopDragStart,
                        onLoopDragMove = onLoopDragMove,
                        onLoopDragEnd = onLoopDragEnd,
                        onJumpToPosition = { pos ->
                            hapticTap { onJumpToPosition(pos) }
                        },
                        onLongPressMarker = { marker ->
                            hapticTap {
                                editingRulerMarker = MarkerRegionEditTarget(
                                    enumIndex = marker.enumIndex,
                                    isRegion = false,
                                    id = marker.id,
                                    startSeconds = marker.positionSeconds,
                                    endSeconds = marker.positionSeconds,
                                    name = marker.name,
                                    colorArgb = marker.colorArgb
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(RULER_HEIGHT_DP)
                    )

                    // Arrangement Track Lanes Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(verticalScroll)
                    ) {
                        val totalLanesHeight = LANE_HEIGHT_DP * max(channelTracks.size, 1) + 32.dp
                        TimelineLanesCanvas(
                            tracks = channelTracks,
                            itemsByTrackIndex = itemsByTrackIndex,
                            scrollOffsetSec = scrollOffsetSec,
                            pixelsPerSecond = pixelsPerSecond,
                            playheadSec = playheadSec,
                            loopRange = loopRange,
                            markers = uiState.markers,
                            bpm = uiState.displayBpm,
                            onPanAndZoom = { panDeltaPx, zoomFactor, centroidX ->
                                val oldPps = pixelsPerSecond
                                val newPps = (oldPps * zoomFactor).coerceIn(MIN_PX_PER_SEC, MAX_PX_PER_SEC)
                                val secAtCentroid = scrollOffsetSec + (centroidX / oldPps)
                                var nextOffset = secAtCentroid - (centroidX / newPps) - (panDeltaPx / newPps)
                                val maxScroll = max(0.0, projectDurationSec - (viewportWidthPx / newPps)).toFloat()
                                nextOffset = nextOffset.coerceIn(0f, maxScroll)
                                if (abs(panDeltaPx) > 2f || abs(zoomFactor - 1f) > 0.01f) {
                                    followPlayhead = false
                                }
                                pixelsPerSecond = newPps
                                scrollOffsetSec = nextOffset
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(totalLanesHeight)
                        )
                    }
                }
            }
        }
    }

    editingRulerMarker?.let { target ->
        MarkerRegionEditDialog(
            target = target,
            onDismiss = { editingRulerMarker = null },
            onSave = { newName, hexColor ->
                editingRulerMarker = null
                onEditMarkerOrRegion(
                    target.enumIndex,
                    target.isRegion,
                    target.id,
                    target.startSeconds,
                    target.endSeconds,
                    newName,
                    hexColor
                )
            },
            onDelete = {
                editingRulerMarker = null
                onDeleteMarkerOrRegion(
                    target.enumIndex,
                    target.isRegion,
                    target.id,
                    target.startSeconds,
                    target.name
                )
            }
        )
    }
}

@Composable
private fun TimelineTrackHeaderRow(
    track: ReaperTrack,
    onHeaderClick: () -> Unit,
    onMuteToggle: () -> Unit,
    onSoloToggle: () -> Unit
) {
    val trackColor = track.colorArgb?.let { Color(it) } ?: Color(0xFF4C5B73)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LANE_HEIGHT_DP)
            .background(
                if (track.flags.isSelected) StudioColors.SelectedAccent.copy(alpha = 0.12f)
                else StudioColors.ChannelStrip
            )
            .border(0.5.dp, StudioColors.Border)
            .clickable(onClick = onHeaderClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(trackColor)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "#${track.index}",
                    color = StudioColors.TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = track.name,
                    color = if (track.flags.isSelected) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactLaneToggle(
                    label = "M",
                    active = track.flags.isMuted,
                    activeColor = StudioColors.MuteActive,
                    onClick = onMuteToggle
                )
                CompactLaneToggle(
                    label = "S",
                    active = track.flags.isAnySoloed,
                    activeColor = StudioColors.SoloActive,
                    onClick = onSoloToggle
                )
            }
        }
    }
}

@Composable
private fun CompactLaneToggle(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 18.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) activeColor else StudioColors.ElevatedSurface)
            .border(1.dp, if (active) activeColor else StudioColors.Border, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF0E1117) else StudioColors.TextSecondary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

private enum class RulerDragMode {
    SCRUB,
    LOOP_START,
    LOOP_END
}

@Composable
private fun TimelineRuler(
    scrollOffsetSec: Float,
    pixelsPerSecond: Float,
    playheadSec: Double,
    loopRange: Pair<Double, Double>?,
    markers: List<ReaperMarker>,
    regions: List<ReaperRegion>,
    bpm: Double?,
    onScrubStart: () -> Unit,
    onScrubMove: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,
    onLoopDragStart: () -> Unit,
    onLoopDragMove: (Double, Double) -> Unit,
    onLoopDragEnd: (Double, Double) -> Unit,
    onJumpToPosition: (Double) -> Unit,
    onLongPressMarker: (ReaperMarker) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestOffset by rememberUpdatedState(scrollOffsetSec)
    val latestPps by rememberUpdatedState(pixelsPerSecond)
    val latestLoop by rememberUpdatedState(loopRange)
    val latestMarkers by rememberUpdatedState(markers)
    val latestRegions by rememberUpdatedState(regions)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubMove by rememberUpdatedState(onScrubMove)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val latestOnLoopStart by rememberUpdatedState(onLoopDragStart)
    val latestOnLoopMove by rememberUpdatedState(onLoopDragMove)
    val latestOnLoopEnd by rememberUpdatedState(onLoopDragEnd)
    val latestOnJump by rememberUpdatedState(onJumpToPosition)
    val latestOnLongPressMarker by rememberUpdatedState(onLongPressMarker)

    val timeLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(210, 175, 188, 204)
            typeface = Typeface.MONOSPACE
        }
    }
    val tagPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(245, 14, 17, 23)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    Canvas(
        modifier = modifier
            .background(StudioColors.RecessedSlot)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent()
                        val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                            ?: continue
                        val pointerId = down.id
                        val downPos = down.position
                        down.consume()

                        fun xToSec(x: Float): Double =
                            (latestOffset + (x / latestPps)).toDouble().coerceAtLeast(0.0)

                        fun secToX(sec: Double): Float =
                            ((sec - latestOffset) * latestPps).toFloat()

                        // Check if user grabbed a Loop Start or Loop End handle
                        val handleHitPx = 22.dp.toPx()
                        val curLoop = latestLoop
                        val dragMode = when {
                            curLoop != null && abs(downPos.x - secToX(curLoop.first)) <= handleHitPx ->
                                RulerDragMode.LOOP_START
                            curLoop != null && abs(downPos.x - secToX(curLoop.second)) <= handleHitPx ->
                                RulerDragMode.LOOP_END
                            else -> RulerDragMode.SCRUB
                        }

                        var moved = 0f
                        var startedDrag = false
                        var currentSec = xToSec(downPos.x)
                        var loopS = curLoop?.first ?: 0.0
                        var loopE = curLoop?.second ?: 0.0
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
                            if (!startedDrag && moved > 6f) {
                                startedDrag = true
                                if (dragMode == RulerDragMode.SCRUB) latestOnScrubStart() else latestOnLoopStart()
                            }
                            if (startedDrag) {
                                change.consume()
                                currentSec = xToSec(change.position.x)
                                when (dragMode) {
                                    RulerDragMode.SCRUB -> latestOnScrubMove(currentSec)
                                    RulerDragMode.LOOP_START -> {
                                        loopS = min(currentSec, loopE - 0.1).coerceAtLeast(0.0)
                                        latestOnLoopMove(loopS, loopE)
                                    }
                                    RulerDragMode.LOOP_END -> {
                                        loopE = max(currentSec, loopS + 0.1)
                                        latestOnLoopMove(loopS, loopE)
                                    }
                                }
                            }
                        }

                        if (startedDrag) {
                            when (dragMode) {
                                RulerDragMode.SCRUB -> latestOnScrubEnd(currentSec)
                                RulerDragMode.LOOP_START, RulerDragMode.LOOP_END -> latestOnLoopEnd(loopS, loopE)
                            }
                        } else {
                            // Single tap or long-press on ruler: check Region band (top) or Marker flag, otherwise seek!
                            val holdDurationMs = System.currentTimeMillis() - downTimeMs
                            val regionRowBottom = size.height * 0.36f
                            val tappedSec = xToSec(downPos.x)
                            val hitRegion = if (downPos.y <= regionRowBottom) {
                                latestRegions.firstOrNull { tappedSec >= it.startSeconds && tappedSec <= it.endSeconds }
                            } else null

                            val hitMarker = latestMarkers.minByOrNull { abs(secToX(it.positionSeconds) - downPos.x) }
                                ?.takeIf { abs(secToX(it.positionSeconds) - downPos.x) <= 22.dp.toPx() }

                            when {
                                hitMarker != null && holdDurationMs >= 420L -> latestOnLongPressMarker(hitMarker)
                                hitRegion != null -> latestOnJump(hitRegion.startSeconds)
                                hitMarker != null -> latestOnJump(hitMarker.positionSeconds)
                                else -> latestOnScrubEnd(tappedSec)
                            }
                        }
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val regionBandH = h * 0.34f
        val timeBandTop = regionBandH

        fun secToX(sec: Double): Float = ((sec - scrollOffsetSec) * pixelsPerSecond).toFloat()

        // 1. Regions bar along top band
        tagPaint.textSize = 9.dp.toPx()
        regions.forEach { region ->
            val x1 = secToX(region.startSeconds)
            val x2 = secToX(region.endSeconds)
            if (x2 < 0f || x1 > w) return@forEach
            val left = x1.coerceAtLeast(0f)
            val right = x2.coerceAtMost(w)
            val barW = (right - left).coerceAtLeast(2f)
            val regColor = region.colorArgb?.let { Color(it) } ?: StudioColors.PlayActive

            drawRoundRect(
                color = regColor.copy(alpha = 0.85f),
                topLeft = Offset(left, 2.dp.toPx()),
                size = Size(barW, regionBandH - 4.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            if (barW > 24.dp.toPx()) {
                clipRect(left = left + 3.dp.toPx(), top = 0f, right = right - 2.dp.toPx(), bottom = regionBandH) {
                    drawContext.canvas.nativeCanvas.drawText(
                        region.name,
                        left + 4.dp.toPx(),
                        regionBandH - 5.dp.toPx(),
                        tagPaint
                    )
                }
            }
        }

        // Divider between region band and time ruler
        drawLine(
            color = StudioColors.Border,
            start = Offset(0f, timeBandTop),
            end = Offset(w, timeBandTop),
            strokeWidth = 1.dp.toPx()
        )

        // 2. Wall-clock Time Ticks (MM:SS) + subtle beat ticks
        val stepSec = chooseTickIntervalSec(pixelsPerSecond)
        val startTick = floor(scrollOffsetSec / stepSec).toInt() * stepSec
        val endSec = scrollOffsetSec + (w / pixelsPerSecond)
        timeLabelPaint.textSize = 9.5.dp.toPx()

        var t = startTick.toDouble()
        while (t <= endSec + stepSec) {
            val x = secToX(t)
            if (x in -40f..(w + 40f)) {
                drawLine(
                    color = StudioColors.TextMuted.copy(alpha = 0.7f),
                    start = Offset(x, timeBandTop + 4.dp.toPx()),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx()
                )
                drawContext.canvas.nativeCanvas.drawText(
                    formatCompactMmSs(t),
                    x + 3.dp.toPx(),
                    timeBandTop + 14.dp.toPx(),
                    timeLabelPaint
                )
            }
            t += stepSec
        }

        // Subtle beat ticks when zoomed in and BPM known
        if (bpm != null && bpm > 0.0) {
            val secPerBeat = 60.0 / bpm
            if (secPerBeat * pixelsPerSecond >= 12.0) {
                val firstBeat = ceil(scrollOffsetSec / secPerBeat).toLong()
                val lastBeat = floor(endSec / secPerBeat).toLong()
                for (b in firstBeat..lastBeat) {
                    val bx = secToX(b * secPerBeat)
                    drawLine(
                        color = StudioColors.Border.copy(alpha = 0.7f),
                        start = Offset(bx, h - 6.dp.toPx()),
                        end = Offset(bx, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
        }

        // 3. Loop range bar & draggable Start / End handles on ruler
        if (loopRange != null) {
            val lx1 = secToX(loopRange.first)
            val lx2 = secToX(loopRange.second)
            if (lx2 >= 0f && lx1 <= w) {
                drawRect(
                    color = StudioColors.SelectedAccent.copy(alpha = 0.25f),
                    topLeft = Offset(lx1.coerceAtLeast(0f), timeBandTop),
                    size = Size((lx2.coerceAtMost(w) - lx1.coerceAtLeast(0f)).coerceAtLeast(1f), h - timeBandTop)
                )
                // Left (Start) handle triangle
                if (lx1 in -12f..(w + 12f)) {
                    val handlePath = Path().apply {
                        moveTo(lx1, h)
                        lineTo(lx1, h - 14.dp.toPx())
                        lineTo(lx1 + 10.dp.toPx(), h - 14.dp.toPx())
                        close()
                    }
                    drawPath(handlePath, color = StudioColors.SelectedAccent)
                }
                // Right (End) handle triangle
                if (lx2 in -12f..(w + 12f)) {
                    val handlePath = Path().apply {
                        moveTo(lx2, h)
                        lineTo(lx2, h - 14.dp.toPx())
                        lineTo(lx2 - 10.dp.toPx(), h - 14.dp.toPx())
                        close()
                    }
                    drawPath(handlePath, color = StudioColors.SelectedAccent)
                }
            }
        }

        // 4. Markers as colored vertical flags with labels
        markers.forEach { marker ->
            val mx = secToX(marker.positionSeconds)
            if (mx !in -60f..(w + 20f)) return@forEach
            val mColor = marker.colorArgb?.let { Color(it) } ?: StudioColors.SoloActive
            drawLine(
                color = mColor,
                start = Offset(mx, timeBandTop),
                end = Offset(mx, h),
                strokeWidth = 1.8.dp.toPx()
            )
            val flagText = "M${marker.id} ${marker.name}".take(12)
            val flagW = (tagPaint.measureText(flagText) + 8.dp.toPx()).coerceAtMost(78.dp.toPx())
            val flagH = 14.dp.toPx()
            val flagTop = h - flagH - 2.dp.toPx()
            drawRoundRect(
                color = mColor,
                topLeft = Offset(mx, flagTop),
                size = Size(flagW, flagH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            clipRect(left = mx + 2.dp.toPx(), top = flagTop, right = mx + flagW - 2.dp.toPx(), bottom = flagTop + flagH) {
                drawContext.canvas.nativeCanvas.drawText(
                    flagText,
                    mx + 3.dp.toPx(),
                    flagTop + flagH - 3.dp.toPx(),
                    tagPaint
                )
            }
        }

        // 5. Glowing Studio Tape-Deck Crimson/Amber Playhead Needle on ruler
        val px = secToX(playheadSec)
        if (px in -10f..(w + 10f)) {
            val phPath = Path().apply {
                moveTo(px - 7.dp.toPx(), timeBandTop)
                lineTo(px + 7.dp.toPx(), timeBandTop)
                lineTo(px, timeBandTop + 10.dp.toPx())
                close()
            }
            drawPath(phPath, color = StudioColors.RecArmActive)
            drawLine(
                color = StudioColors.RecArmActive.copy(alpha = 0.45f),
                start = Offset(px, timeBandTop),
                end = Offset(px, h),
                strokeWidth = 4.dp.toPx()
            )
            drawLine(
                color = StudioColors.LedAmber,
                start = Offset(px, timeBandTop),
                end = Offset(px, h),
                strokeWidth = 1.8.dp.toPx()
            )
        }

        // Bottom border
        drawLine(
            color = StudioColors.Border,
            start = Offset(0f, h),
            end = Offset(w, h),
            strokeWidth = 1.dp.toPx()
        )
    }
}

@Composable
private fun TimelineLanesCanvas(
    tracks: List<ReaperTrack>,
    itemsByTrackIndex: Map<Int, List<TimelineMediaItem>>,
    scrollOffsetSec: Float,
    pixelsPerSecond: Float,
    playheadSec: Double,
    loopRange: Pair<Double, Double>?,
    markers: List<ReaperMarker>,
    bpm: Double?,
    onPanAndZoom: (panDeltaPx: Float, zoomFactor: Float, centroidX: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnPanAndZoom by rememberUpdatedState(onPanAndZoom)

    val clipLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(245, 240, 244, 248)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val clipBadgePaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(200, 210, 222, 236)
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    // Pre-allocated waveform paths reused across clips for locked 60fps zoom & scroll
    val waveformFillPath = remember { Path() }
    val waveformTopPath = remember { Path() }

    Canvas(
        modifier = modifier
            .background(StudioColors.Background)
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (abs(pan.x) > 0.2f || abs(zoom - 1f) > 0.002f) {
                        latestOnPanAndZoom(pan.x, zoom, centroid.x)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val laneH = LANE_HEIGHT_DP.toPx()

        fun secToX(sec: Double): Float = ((sec - scrollOffsetSec) * pixelsPerSecond).toFloat()

        // 1. Alternating track lane rows
        tracks.forEachIndexed { rowIdx, track ->
            val topY = rowIdx * laneH
            val rowBg = if (rowIdx % 2 == 0) StudioColors.Background else Color(0xFF151820)
            drawRect(
                color = rowBg,
                topLeft = Offset(0f, topY),
                size = Size(w, laneH)
            )
            drawLine(
                color = StudioColors.Border.copy(alpha = 0.55f),
                start = Offset(0f, topY + laneH),
                end = Offset(w, topY + laneH),
                strokeWidth = 0.8.dp.toPx()
            )
        }

        // 2. Vertical time grid lines
        val stepSec = chooseTickIntervalSec(pixelsPerSecond)
        val startTick = floor(scrollOffsetSec / stepSec).toInt() * stepSec
        val endSec = scrollOffsetSec + (w / pixelsPerSecond)
        var t = startTick.toDouble()
        while (t <= endSec + stepSec) {
            val gx = secToX(t)
            if (gx in 0f..w) {
                drawLine(
                    color = StudioColors.Border.copy(alpha = 0.35f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
            t += stepSec
        }

        // Subtle beat grid lines when zoomed in
        if (bpm != null && bpm > 0.0) {
            val secPerBeat = 60.0 / bpm
            if (secPerBeat * pixelsPerSecond >= 16.0) {
                val firstBeat = ceil(scrollOffsetSec / secPerBeat).toLong()
                val lastBeat = floor(endSec / secPerBeat).toLong()
                for (b in firstBeat..lastBeat) {
                    val bx = secToX(b * secPerBeat)
                    drawLine(
                        color = StudioColors.Border.copy(alpha = 0.16f),
                        start = Offset(bx, 0f),
                        end = Offset(bx, h),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
        }

        // 3. Media Items / Clips on each track lane (with Audio Waveforms & MIDI Note Previews)
        clipLabelPaint.textSize = 9.5.dp.toPx()
        clipBadgePaint.textSize = 7.5.dp.toPx()
        val clipPadV = 4.dp.toPx()
        val headerH = 15.dp.toPx()
        val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

        tracks.forEachIndexed { rowIdx, track ->
            val topY = rowIdx * laneH + clipPadV
            val clipH = (laneH - clipPadV * 2f).coerceAtLeast(12f)
            val bodyTop = topY + headerH
            val bodyH = (clipH - headerH - 2.dp.toPx()).coerceAtLeast(4f)
            val trackDefaultColor = track.colorArgb?.let { Color(it) } ?: Color(0xFF3E6B89)
            val items = itemsByTrackIndex[track.index].orEmpty()

            items.forEach { item ->
                val x1 = secToX(item.positionSeconds)
                val x2 = secToX(item.endSeconds)
                if (x2 < 0f || x1 > w) return@forEach

                val fullItemW = (x2 - x1).coerceAtLeast(1f)
                val drawLeft = x1.coerceAtLeast(-2f)
                val drawRight = x2.coerceAtMost(w + 2f)
                val drawW = (drawRight - drawLeft).coerceAtLeast(2.dp.toPx())

                val baseColor = item.colorArgb?.let { Color(it) } ?: trackDefaultColor
                val isDimmed = item.isMuted || track.flags.isMuted

                // Compute clip luminance to auto-choose high-contrast REAPER-style waveform color
                val bodyAlpha = if (isDimmed) 0.14f else 0.30f
                val bgR = 0.067f * (1f - bodyAlpha) + baseColor.red * bodyAlpha
                val bgG = 0.075f * (1f - bodyAlpha) + baseColor.green * bodyAlpha
                val bgB = 0.094f * (1f - bodyAlpha) + baseColor.blue * bodyAlpha
                val clipLuma = 0.299f * bgR + 0.587f * bgG + 0.114f * bgB
                val baseLuma = 0.299f * baseColor.red + 0.587f * baseColor.green + 0.114f * baseColor.blue
                val useDarkWaveform = !isDimmed && (clipLuma > 0.42f || (baseLuma > 0.72f && bodyAlpha >= 0.28f))
                val waveStrokeColor = when {
                    isDimmed -> Color(0xFF9AA3B2).copy(alpha = 0.42f)
                    useDarkWaveform -> Color(0xFF101319).copy(alpha = 0.92f)
                    else -> Color(
                        red = (0.86f * 0.78f + baseColor.red * 0.22f).coerceIn(0f, 1f),
                        green = (0.90f * 0.78f + baseColor.green * 0.22f).coerceIn(0f, 1f),
                        blue = (0.95f * 0.78f + baseColor.blue * 0.22f).coerceIn(0f, 1f),
                        alpha = 0.94f
                    )
                }
                val zeroLineColor = if (useDarkWaveform) {
                    Color.Black.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = if (isDimmed) 0.08f else 0.20f)
                }

                // Recessed clip body so crisp REAPER-style waveforms & MIDI notes pop clearly
                drawRoundRect(
                    color = baseColor.copy(alpha = bodyAlpha),
                    topLeft = Offset(drawLeft, topY),
                    size = Size(drawW, clipH),
                    cornerRadius = corner
                )

                // Top readable dark-tinted clip header strip
                drawRoundRect(
                    color = Color(0xFF0C0F14).copy(alpha = if (isDimmed) 0.55f else 0.76f),
                    topLeft = Offset(drawLeft, topY),
                    size = Size(drawW, headerH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = baseColor.copy(alpha = if (isDimmed) 0.35f else 0.95f),
                    topLeft = Offset(drawLeft, topY),
                    size = Size(drawW, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // Render Audio Waveform (Bipolar Mono / Stereo L+R or legacy fallback) OR MIDI Note Bars
                clipRect(
                    left = drawLeft + 1f,
                    top = bodyTop,
                    right = (drawLeft + drawW - 1f).coerceAtLeast(drawLeft + 1f),
                    bottom = topY + clipH - 1f
                ) {
                    if (item.mediaType == TimelineMediaType.AUDIO && item.hasBipolarPeaks && drawW >= 4f) {
                        val peaksL = item.peaksLeft!!
                        val peaksR = item.peaksRight
                        val isStereo = item.channelCount >= 2 && peaksR != null && peaksR.isNotEmpty
                        val wsX = secToX(item.peakWindowStartSeconds)
                        val weX = secToX(item.peakWindowEndSeconds)
                        val sliceW = (weX - wsX).coerceAtLeast(1f)

                        fun drawBipolarLane(
                            peaks: BipolarChannelPeaks,
                            laneTop: Float,
                            laneHeight: Float
                        ) {
                            val cols = peaks.columnCount
                            if (cols <= 0) return
                            val midY = laneTop + laneHeight * 0.5f
                            val halfH = (laneHeight * 0.46f).coerceAtLeast(1f)
                            val colStepPx = sliceW / cols.toFloat()
                            val strokeW = max(1f, colStepPx * 1.05f)

                            // Faint zero-crossing center hairline
                            drawLine(
                                color = zeroLineColor,
                                start = Offset(drawLeft, midY),
                                end = Offset(drawLeft + drawW, midY),
                                strokeWidth = 0.65.dp.toPx()
                            )

                            val visStartCol = floor(((drawLeft - 2f - wsX) / colStepPx).toDouble())
                                .toInt()
                                .coerceIn(0, cols - 1)
                            val visEndCol = ceil(((drawRight + 2f - wsX) / colStepPx).toDouble())
                                .toInt()
                                .coerceIn(visStartCol, cols - 1)

                            val maxArr = peaks.maxPeaks
                            val minArr = peaks.minPeaks
                            for (c in visStartCol..visEndCol) {
                                val cx = wsX + (c + 0.5f) * colStepPx
                                val yMax = midY - maxArr[c] * halfH
                                val yMin = midY - minArr[c] * halfH
                                val span = abs(yMin - yMax)
                                if (span < 1.1f) {
                                    drawLine(
                                        color = waveStrokeColor.copy(alpha = waveStrokeColor.alpha * 0.55f),
                                        start = Offset(cx, midY - 0.55f),
                                        end = Offset(cx, midY + 0.55f),
                                        strokeWidth = strokeW
                                    )
                                } else {
                                    drawLine(
                                        color = waveStrokeColor,
                                        start = Offset(cx, yMax),
                                        end = Offset(cx, yMin),
                                        strokeWidth = strokeW
                                    )
                                }
                            }
                        }

                        if (isStereo) {
                            val halfBody = bodyH * 0.5f
                            val dividerY = bodyTop + halfBody
                            drawBipolarLane(peaksL, bodyTop, halfBody - 0.5f)
                            drawBipolarLane(peaksR!!, dividerY + 0.5f, halfBody - 0.5f)
                            // Subtle L/R stereo lane divider
                            drawLine(
                                color = Color.Black.copy(alpha = if (useDarkWaveform) 0.25f else 0.42f),
                                start = Offset(drawLeft, dividerY),
                                end = Offset(drawLeft + drawW, dividerY),
                                strokeWidth = 0.75.dp.toPx()
                            )
                        } else {
                            drawBipolarLane(peaksL, bodyTop, bodyH)
                        }
                    } else if (item.mediaType == TimelineMediaType.AUDIO && item.waveformAmplitudes.isNotEmpty() && drawW >= 6f) {
                        val amps = item.waveformAmplitudes
                        val binCount = amps.size
                        val midY = bodyTop + bodyH * 0.5f
                        val maxHalfH = bodyH * 0.46f

                        waveformFillPath.reset()
                        waveformTopPath.reset()

                        for (i in 0 until binCount) {
                            val tFrac = if (binCount > 1) i.toFloat() / (binCount - 1) else 0.5f
                            val px = x1 + tFrac * fullItemW
                            val halfAmp = (amps[i] * maxHalfH).coerceAtLeast(0.8f)
                            if (i == 0) {
                                waveformFillPath.moveTo(px, midY - halfAmp)
                                waveformTopPath.moveTo(px, midY - halfAmp)
                            } else {
                                waveformFillPath.lineTo(px, midY - halfAmp)
                                waveformTopPath.lineTo(px, midY - halfAmp)
                            }
                        }
                        for (i in binCount - 1 downTo 0) {
                            val tFrac = if (binCount > 1) i.toFloat() / (binCount - 1) else 0.5f
                            val px = x1 + tFrac * fullItemW
                            val halfAmp = (amps[i] * maxHalfH).coerceAtLeast(0.8f)
                            waveformFillPath.lineTo(px, midY + halfAmp)
                        }
                        waveformFillPath.close()

                        drawPath(
                            path = waveformFillPath,
                            color = baseColor.copy(alpha = if (isDimmed) 0.22f else 0.62f)
                        )
                        drawPath(
                            path = waveformTopPath,
                            color = baseColor.copy(alpha = if (isDimmed) 0.35f else 0.96f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawLine(
                            color = Color.White.copy(alpha = if (isDimmed) 0.08f else 0.22f),
                            start = Offset(drawLeft, midY),
                            end = Offset(drawLeft + drawW, midY),
                            strokeWidth = 0.7.dp.toPx()
                        )
                    } else if (item.mediaType == TimelineMediaType.MIDI && item.midiNotes.isNotEmpty() && drawW >= 6f) {
                        val lowP = min(item.midiPitchMin, item.midiPitchMax - 12).coerceAtLeast(0)
                        val highP = max(item.midiPitchMax, item.midiPitchMin + 12).coerceAtMost(127)
                        val spanP = (highP - lowP).coerceAtLeast(12).toFloat()
                        val noteH = (bodyH / (spanP + 2f)).coerceIn(2.dp.toPx(), 5.5.dp.toPx())
                        val noteColor = if (isDimmed) baseColor.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.88f)
                        val noteBorder = baseColor.copy(alpha = if (isDimmed) 0.3f else 0.95f)

                        item.midiNotes.forEach { note ->
                            val nx1 = x1 + note.startNorm * fullItemW
                            val nx2 = x1 + note.endNorm * fullItemW
                            if (nx2 < drawLeft || nx1 > drawRight) return@forEach
                            val nw = (nx2 - nx1).coerceAtLeast(2.dp.toPx())
                            val pitchFrac = ((note.pitch - lowP) / spanP).coerceIn(0f, 1f)
                            val ny = bodyTop + (1f - pitchFrac) * (bodyH - noteH)
                            drawRoundRect(
                                color = noteColor,
                                topLeft = Offset(nx1, ny),
                                size = Size(nw, noteH),
                                cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                            )
                            drawRoundRect(
                                color = noteBorder,
                                topLeft = Offset(nx1, ny),
                                size = Size(nw, noteH),
                                cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                                style = Stroke(width = 0.6.dp.toPx())
                            )
                        }
                    }

                    // Diagonal hatch stripes for muted clips
                    if (item.isMuted) {
                        val stripeGap = 10.dp.toPx()
                        var sx = drawLeft - clipH
                        while (sx < drawLeft + drawW + clipH) {
                            drawLine(
                                color = Color.Black.copy(alpha = 0.35f),
                                start = Offset(sx, topY + clipH),
                                end = Offset(sx + clipH, topY),
                                strokeWidth = 2.dp.toPx()
                            )
                            sx += stripeGap
                        }
                    }
                }

                // Clip border
                drawRoundRect(
                    color = baseColor.copy(alpha = if (isDimmed) 0.42f else 0.92f),
                    topLeft = Offset(drawLeft, topY),
                    size = Size(drawW, clipH),
                    cornerRadius = corner,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Clip / Take name text, optional item gain tag (e.g., [+3.5 dB]), & WAV/MIDI badge inside top header strip
                if (drawW > 22.dp.toPx()) {
                    val showBadge = drawW > 68.dp.toPx() && item.mediaType != TimelineMediaType.UNKNOWN
                    val rightLimit = if (showBadge) drawLeft + drawW - 28.dp.toPx() else drawLeft + drawW - 4.dp.toPx()
                    val gainTag = item.gainDb?.takeIf { abs(it) > 0.1 }?.let { g ->
                        if (g > 0.0) String.format(Locale.US, " [+%.1f dB]", g)
                        else String.format(Locale.US, " [%.1f dB]", g)
                    }.orEmpty()
                    val headerText = buildString {
                        if (item.isMuted) append("[M] ")
                        append(item.name)
                        if (gainTag.isNotEmpty()) append(gainTag)
                    }
                    if (headerText.isNotBlank() && rightLimit > drawLeft + 8.dp.toPx()) {
                        clipRect(
                            left = drawLeft + 4.dp.toPx(),
                            top = topY,
                            right = rightLimit,
                            bottom = topY + headerH
                        ) {
                            drawContext.canvas.nativeCanvas.drawText(
                                headerText,
                                drawLeft + 5.dp.toPx(),
                                topY + headerH - 3.dp.toPx(),
                                clipLabelPaint
                            )
                        }
                    }
                    if (showBadge) {
                        val tag = if (item.mediaType == TimelineMediaType.MIDI) "MIDI" else "WAV"
                        drawContext.canvas.nativeCanvas.drawText(
                            tag,
                            drawLeft + drawW - 4.dp.toPx(),
                            topY + headerH - 3.5.dp.toPx(),
                            clipBadgePaint
                        )
                    }
                }
            }
        }

        // 4. Translucent Cyan Loop Range Overlay spanning all lanes
        if (loopRange != null) {
            val lx1 = secToX(loopRange.first)
            val lx2 = secToX(loopRange.second)
            if (lx2 >= 0f && lx1 <= w) {
                val left = lx1.coerceAtLeast(0f)
                val right = lx2.coerceAtMost(w)
                drawRect(
                    color = StudioColors.SelectedAccent.copy(alpha = 0.13f),
                    topLeft = Offset(left, 0f),
                    size = Size((right - left).coerceAtLeast(1f), h)
                )
                if (lx1 in 0f..w) {
                    drawLine(
                        color = StudioColors.SelectedAccent.copy(alpha = 0.75f),
                        start = Offset(lx1, 0f),
                        end = Offset(lx1, h),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
                if (lx2 in 0f..w) {
                    drawLine(
                        color = StudioColors.SelectedAccent.copy(alpha = 0.75f),
                        start = Offset(lx2, 0f),
                        end = Offset(lx2, h),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
            }
        }

        // 5. Subtle Marker guide hairlines across lanes
        markers.forEach { marker ->
            val mx = secToX(marker.positionSeconds)
            if (mx in 0f..w) {
                val mColor = marker.colorArgb?.let { Color(it) } ?: StudioColors.SoloActive
                drawLine(
                    color = mColor.copy(alpha = 0.28f),
                    start = Offset(mx, 0f),
                    end = Offset(mx, h),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }

        // 6. Glowing Real-Time Tape-Deck Playhead Needle across lanes
        val px = secToX(playheadSec)
        if (px in 0f..w) {
            drawLine(
                color = StudioColors.RecArmActive.copy(alpha = 0.35f),
                start = Offset(px, 0f),
                end = Offset(px, h),
                strokeWidth = 5.dp.toPx()
            )
            drawLine(
                color = StudioColors.RecArmActive,
                start = Offset(px, 0f),
                end = Offset(px, h),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
private fun TimelineToolChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    contentDesc: String? = null,
    isActive: Boolean = false,
    enabled: Boolean = true,
    activeColor: Color = StudioColors.SelectedAccent,
    onClick: () -> Unit
) {
    val bgBrush = if (isActive) {
        Brush.verticalGradient(
            colors = listOf(activeColor.copy(alpha = 0.28f), activeColor.copy(alpha = 0.14f))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF2D3138), Color(0xFF202329), Color(0xFF17191E))
        )
    }
    val border = if (isActive) activeColor else StudioColors.SurfaceHighlight
    val fg = when {
        !enabled -> StudioColors.TextMuted
        isActive -> activeColor
        else -> StudioColors.TextPrimary
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bgBrush)
            .border(1.dp, border, RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc ?: label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
        }
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = fg,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun chooseTickIntervalSec(pixelsPerSecond: Float): Int {
    val targetPxPerTick = 78f
    val rawSec = targetPxPerTick / pixelsPerSecond.coerceAtLeast(1f)
    return when {
        rawSec <= 1f -> 1
        rawSec <= 2f -> 2
        rawSec <= 5f -> 5
        rawSec <= 10f -> 10
        rawSec <= 15f -> 15
        rawSec <= 30f -> 30
        else -> 60
    }
}

private fun formatCompactMmSs(seconds: Double): String {
    val safe = seconds.coerceAtLeast(0.0).toLong()
    val mins = safe / 60L
    val secs = safe % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
