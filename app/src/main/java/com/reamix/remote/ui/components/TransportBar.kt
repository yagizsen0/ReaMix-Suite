package com.reamix.remote.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.ConnectionStatus
import com.reamix.remote.data.model.GlobalAutomationOverride
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.TimeDisplayMode
import com.reamix.remote.data.model.TransportState
import com.reamix.remote.ui.mixer.AutomationColors
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.recessedGlassBezel
import com.reamix.remote.viewmodel.WorkspaceMode

/**
 * Brushed-Aluminum Console Meter Bridge & Tape-Machine Transport Bar:
 * - Brushed gunmetal faceplate with corner hex screws & metallic bottom recess bevel
 * - Smoked-glass recessed LED Timecode readout (warm amber / emerald / tally red) + BPM window
 * - Chunky hardware tape-machine transport buttons with individual LED status dots
 * - Rack-mount Mixer | Timeline switch, + Track, Markers, Undo/Redo, Search, Pin Master & Connection pill
 */
@Composable
fun TransportBar(
    workspaceMode: WorkspaceMode,
    connectionStatus: ConnectionStatus,
    endpointLabel: String,
    isUsbMode: Boolean = false,
    transport: TransportState,
    timeDisplayMode: TimeDisplayMode,
    bpmBadgeText: String,
    isBridgeOnline: Boolean,
    globalAutomationOverride: GlobalAutomationOverride = GlobalAutomationOverride.OFF,
    markerRegionCount: Int,
    isMasterPinned: Boolean,
    isSearchVisible: Boolean,
    searchQuery: String,
    hapticEnabled: Boolean,
    onWorkspaceModeChange: (WorkspaceMode) -> Unit,
    onOpenConnection: () -> Unit,
    onCycleTimeDisplay: () -> Unit,
    onPrevMarker: () -> Unit,
    onNextMarker: () -> Unit,
    onOpenMarkersSheet: () -> Unit,
    onOpenTempoSheet: () -> Unit,
    onOpenGlobalAutomation: () -> Unit = {},
    onAddTrackClick: () -> Unit,
    onGoToStart: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTogglePinMaster: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isCompactWidth = configuration.screenWidthDp < 720
    val view = LocalView.current

    fun hapticClick(action: () -> Unit) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to StudioColors.ChassisHighlight,
                        0.22f to StudioColors.ChassisFaceplate,
                        0.88f to Color(0xFF1A1D22),
                        1.00f to StudioColors.OuterShadow
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top metallic highlight lip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(StudioColors.SurfaceHighlight.copy(alpha = 0.85f))
            )

            if (isCompactWidth) {
                // Portrait / narrow screen: two-row meter bridge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ConnectionStatusBadge(
                        status = connectionStatus,
                        label = endpointLabel,
                        isBridgeOnline = isBridgeOnline,
                        isUsbMode = isUsbMode,
                        onClick = { hapticClick(onOpenConnection) },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    WorkspaceModeSwitcher(
                        currentMode = workspaceMode,
                        compact = true,
                        onSelectMode = { mode -> hapticClick { onWorkspaceModeChange(mode) } }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TimecodeAndMarkerCluster(
                        transport = transport,
                        mode = timeDisplayMode,
                        compact = true,
                        onCycleTimeDisplay = { hapticClick(onCycleTimeDisplay) },
                        onPrevMarker = { hapticClick(onPrevMarker) },
                        onNextMarker = { hapticClick(onNextMarker) }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.Background.copy(alpha = 0.55f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransportButtonsRow(
                        transport = transport,
                        bpmBadgeText = bpmBadgeText,
                        isBridgeOnline = isBridgeOnline,
                        compact = true,
                        onGoToStart = { hapticClick(onGoToStart) },
                        onPlay = { hapticClick(onPlay) },
                        onPause = { hapticClick(onPause) },
                        onStop = { hapticClick(onStop) },
                        onRecord = { hapticClick(onRecord) },
                        onToggleRepeat = { hapticClick(onToggleRepeat) },
                        onToggleMetronome = { hapticClick(onToggleMetronome) },
                        onOpenTempoSheet = { hapticClick(onOpenTempoSheet) }
                    )

                    MeterBridgeDivider()

                    UtilityButtonsRow(
                        globalAutomationOverride = globalAutomationOverride,
                        markerRegionCount = markerRegionCount,
                        isMasterPinned = isMasterPinned,
                        isSearchVisible = isSearchVisible,
                        compact = true,
                        onOpenGlobalAutomation = { hapticClick(onOpenGlobalAutomation) },
                        onOpenMarkersSheet = { hapticClick(onOpenMarkersSheet) },
                        onAddTrackClick = { hapticClick(onAddTrackClick) },
                        onUndo = { hapticClick(onUndo) },
                        onRedo = { hapticClick(onRedo) },
                        onToggleSearch = { hapticClick(onToggleSearch) },
                        onTogglePinMaster = { hapticClick(onTogglePinMaster) }
                    )
                }
            } else {
                // Landscape / tablet: single-row brushed-aluminum Meter Bridge with corner hex screws
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    RackHexScrew(size = 7.dp)

                    ConnectionStatusBadge(
                        status = connectionStatus,
                        label = endpointLabel,
                        isBridgeOnline = isBridgeOnline,
                        isUsbMode = isUsbMode,
                        onClick = { hapticClick(onOpenConnection) }
                    )

                    WorkspaceModeSwitcher(
                        currentMode = workspaceMode,
                        compact = false,
                        onSelectMode = { mode -> hapticClick { onWorkspaceModeChange(mode) } }
                    )

                    MeterBridgeDivider()

                    TimecodeAndMarkerCluster(
                        transport = transport,
                        mode = timeDisplayMode,
                        compact = false,
                        onCycleTimeDisplay = { hapticClick(onCycleTimeDisplay) },
                        onPrevMarker = { hapticClick(onPrevMarker) },
                        onNextMarker = { hapticClick(onNextMarker) }
                    )

                    TransportButtonsRow(
                        transport = transport,
                        bpmBadgeText = bpmBadgeText,
                        isBridgeOnline = isBridgeOnline,
                        compact = false,
                        onGoToStart = { hapticClick(onGoToStart) },
                        onPlay = { hapticClick(onPlay) },
                        onPause = { hapticClick(onPause) },
                        onStop = { hapticClick(onStop) },
                        onRecord = { hapticClick(onRecord) },
                        onToggleRepeat = { hapticClick(onToggleRepeat) },
                        onToggleMetronome = { hapticClick(onToggleMetronome) },
                        onOpenTempoSheet = { hapticClick(onOpenTempoSheet) }
                    )

                    MeterBridgeDivider()

                    UtilityButtonsRow(
                        globalAutomationOverride = globalAutomationOverride,
                        markerRegionCount = markerRegionCount,
                        isMasterPinned = isMasterPinned,
                        isSearchVisible = isSearchVisible,
                        compact = false,
                        onOpenGlobalAutomation = { hapticClick(onOpenGlobalAutomation) },
                        onOpenMarkersSheet = { hapticClick(onOpenMarkersSheet) },
                        onAddTrackClick = { hapticClick(onAddTrackClick) },
                        onUndo = { hapticClick(onUndo) },
                        onRedo = { hapticClick(onRedo) },
                        onToggleSearch = { hapticClick(onToggleSearch) },
                        onTogglePinMaster = { hapticClick(onTogglePinMaster) }
                    )

                    RackHexScrew(size = 7.dp)
                }
            }

            // Expandable inline Track Filter / Search bar (recessed hardware bay)
            AnimatedVisibility(visible = isSearchVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.RecessedSlot)
                        .border(1.dp, StudioColors.Border)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Filter tracks",
                        tint = StudioColors.LedAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Filter tracks by name or number...",
                                color = StudioColors.TextMuted,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = StudioColors.TextPrimary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            ),
                            cursorBrush = SolidColor(StudioColors.LedAmber),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear filter",
                            tint = StudioColors.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onSearchQueryChange("") }
                        )
                    }
                }
            }

            // Bottom engraved aluminum shadow lip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(StudioColors.OuterShadow)
            )
        }
    }
}

@Composable
private fun MeterBridgeDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(24.dp)
                .background(StudioColors.OuterShadow)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(24.dp)
                .background(StudioColors.SurfaceHighlight.copy(alpha = 0.65f))
        )
    }
}

@Composable
private fun WorkspaceModeSwitcher(
    currentMode: WorkspaceMode,
    compact: Boolean,
    onSelectMode: (WorkspaceMode) -> Unit
) {
    Row(
        modifier = Modifier
            .recessedGlassBezel(cornerRadius = 6.dp, borderColor = StudioColors.Border)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WorkspaceModeTab(
            label = "MIXER",
            icon = Icons.Default.Tune,
            selected = currentMode == WorkspaceMode.MIXER,
            compact = compact,
            onClick = { onSelectMode(WorkspaceMode.MIXER) }
        )
        WorkspaceModeTab(
            label = "TIMELINE",
            icon = Icons.Default.ViewTimeline,
            selected = currentMode == WorkspaceMode.TIMELINE,
            compact = compact,
            onClick = { onSelectMode(WorkspaceMode.TIMELINE) }
        )
        WorkspaceModeTab(
            label = "DECK",
            icon = Icons.Default.GridView,
            selected = currentMode == WorkspaceMode.DECK,
            compact = compact,
            onClick = { onSelectMode(WorkspaceMode.DECK) }
        )
    }
}

@Composable
private fun WorkspaceModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val activeColor = StudioColors.LedAmber
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(
                        colors = listOf(activeColor.copy(alpha = 0.28f), activeColor.copy(alpha = 0.14f))
                    )
                } else {
                    Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) activeColor.copy(alpha = 0.85f) else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) activeColor else StudioColors.TextSecondary,
            modifier = Modifier.size(13.dp)
        )
        if (!compact || selected) {
            Text(
                text = label,
                color = if (selected) activeColor else StudioColors.TextSecondary,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ConnectionStatusBadge(
    status: ConnectionStatus,
    label: String,
    isBridgeOnline: Boolean,
    isUsbMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (dotColor, statusText) = when (status) {
        ConnectionStatus.CONNECTED -> {
            val col = if (isUsbMode) StudioColors.SelectedAccent else StudioColors.Connected
            col to if (isBridgeOnline) "ONLINE • BRIDGE" else "ONLINE"
        }
        ConnectionStatus.RECONNECTING -> StudioColors.Reconnecting to "SYNCING"
        ConnectionStatus.DISCONNECTED -> StudioColors.Disconnected to "OFFLINE"
    }

    Row(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 6.dp, borderColor = dotColor.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HardwareLedDot(
            color = dotColor,
            isLit = status != ConnectionStatus.DISCONNECTED,
            size = 8.dp
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = statusText,
                color = dotColor,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                lineHeight = 9.sp
            )
            Text(
                text = label,
                color = if (isUsbMode && status == ConnectionStatus.CONNECTED) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 11.sp
            )
        }
    }
}

@Composable
private fun TimecodeAndMarkerCluster(
    transport: TransportState,
    mode: TimeDisplayMode,
    compact: Boolean,
    onCycleTimeDisplay: () -> Unit,
    onPrevMarker: () -> Unit,
    onNextMarker: () -> Unit
) {
    // Classic analog meter-bridge LED colors: Warm Amber idle/pause, Emerald playing, Tally Red recording
    val ledColor = when (transport.playState) {
        PlayState.RECORDING, PlayState.RECORD_PAUSED -> StudioColors.RecArmActive
        PlayState.PLAYING -> StudioColors.PlayActive
        PlayState.PAUSED -> StudioColors.LedAmber
        else -> StudioColors.LedAmber
    }
    val navBtnSize = if (compact) 26.dp else 30.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ConsoleTransportKey(
            icon = Icons.Default.ChevronLeft,
            contentDescription = "Previous Marker",
            isActive = false,
            activeColor = StudioColors.LedAmber,
            sizeDp = navBtnSize,
            showLedDot = false,
            onClick = onPrevMarker
        )

        // Recessed Smoked-Glass Digital Timecode LED Bezel
        Column(
            modifier = Modifier
                .recessedGlassBezel(cornerRadius = 6.dp, borderColor = StudioColors.Border)
                .clickable(onClick = onCycleTimeDisplay)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.End
        ) {
            when (mode) {
                TimeDisplayMode.BOTH -> {
                    Text(
                        text = transport.formattedTime,
                        color = ledColor,
                        fontSize = if (compact) 13.sp else 14.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "BAR ${transport.formattedBarsBeats}",
                        color = StudioColors.TextSecondary,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 10.sp
                    )
                }
                TimeDisplayMode.TIMECODE -> {
                    Text(
                        text = "TIMECODE",
                        color = StudioColors.TextMuted,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 8.sp
                    )
                    Text(
                        text = transport.formattedTime,
                        color = ledColor,
                        fontSize = if (compact) 13.5.sp else 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        lineHeight = 16.sp
                    )
                }
                TimeDisplayMode.BARS_BEATS -> {
                    Text(
                        text = "BARS.BEATS",
                        color = StudioColors.TextMuted,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 8.sp
                    )
                    Text(
                        text = transport.formattedBarsBeats,
                        color = ledColor,
                        fontSize = if (compact) 13.5.sp else 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        ConsoleTransportKey(
            icon = Icons.Default.ChevronRight,
            contentDescription = "Next Marker",
            isActive = false,
            activeColor = StudioColors.LedAmber,
            sizeDp = navBtnSize,
            showLedDot = false,
            onClick = onNextMarker
        )
    }
}

@Composable
private fun TransportButtonsRow(
    transport: TransportState,
    bpmBadgeText: String,
    isBridgeOnline: Boolean,
    compact: Boolean,
    onGoToStart: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRecord: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMetronome: () -> Unit,
    onOpenTempoSheet: () -> Unit
) {
    val spacing = if (compact) 3.dp else 5.dp
    val btnSize = if (compact) 32.dp else 36.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        ConsoleTransportKey(
            icon = Icons.Default.SkipPrevious,
            contentDescription = "Go to Start",
            isActive = false,
            activeColor = StudioColors.LedAmber,
            sizeDp = btnSize,
            showLedDot = false,
            onClick = onGoToStart
        )
        ConsoleTransportKey(
            icon = Icons.Default.PlayArrow,
            contentDescription = "Play",
            isActive = transport.playState == PlayState.PLAYING,
            activeColor = StudioColors.PlayActive,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onPlay
        )
        ConsoleTransportKey(
            icon = Icons.Default.Pause,
            contentDescription = "Pause",
            isActive = transport.playState.isPaused,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onPause
        )
        ConsoleTransportKey(
            icon = Icons.Default.Stop,
            contentDescription = "Stop",
            isActive = false,
            activeColor = StudioColors.TextPrimary,
            sizeDp = btnSize,
            showLedDot = false,
            onClick = onStop
        )
        ConsoleTransportKey(
            icon = Icons.Default.FiberManualRecord,
            contentDescription = "Record",
            isActive = transport.playState.isRecording,
            activeColor = StudioColors.RecArmActive,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onRecord
        )
        ConsoleTransportKey(
            icon = Icons.Default.Repeat,
            contentDescription = "Repeat / Loop",
            isActive = transport.isRepeatEnabled,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onToggleRepeat
        )
        ConsoleTransportKey(
            icon = Icons.Default.Timer,
            contentDescription = "Metronome",
            isActive = transport.isMetronomeEnabled,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onToggleMetronome
        )

        // Recessed Smoked-Glass Digital BPM Window next to Metronome
        Box(
            modifier = Modifier
                .height(btnSize)
                .recessedGlassBezel(
                    cornerRadius = 5.dp,
                    borderColor = if (isBridgeOnline) StudioColors.LedAmber.copy(alpha = 0.65f) else StudioColors.Border
                )
                .clickable(onClick = onOpenTempoSheet)
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bpmBadgeText,
                color = if (isBridgeOnline) StudioColors.LedAmber else StudioColors.TextPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UtilityButtonsRow(
    globalAutomationOverride: GlobalAutomationOverride,
    markerRegionCount: Int,
    isMasterPinned: Boolean,
    isSearchVisible: Boolean,
    compact: Boolean,
    onOpenGlobalAutomation: () -> Unit,
    onOpenMarkersSheet: () -> Unit,
    onAddTrackClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSearch: () -> Unit,
    onTogglePinMaster: () -> Unit
) {
    val spacing = if (compact) 3.dp else 5.dp
    val btnSize = if (compact) 32.dp else 36.dp
    val isGlobalAutoActive = globalAutomationOverride.isOverrideActive
    val globalAutoColor = AutomationColors.forGlobalOverride(globalAutomationOverride)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        // Global Automation Override status hardware key
        Box(
            modifier = Modifier
                .height(btnSize)
                .drawBehind {
                    if (isGlobalAutoActive) {
                        drawRoundRect(
                            color = globalAutoColor.copy(alpha = 0.24f),
                            topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                            size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                            cornerRadius = CornerRadius(6.5.dp.toPx(), 6.5.dp.toPx())
                        )
                    }
                }
                .clip(RoundedCornerShape(5.dp))
                .background(
                    if (isGlobalAutoActive) {
                        Brush.verticalGradient(
                            colors = listOf(
                                globalAutoColor.copy(alpha = 0.30f),
                                globalAutoColor.copy(alpha = 0.16f),
                                Color(0xFF171A1F)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF2D3138), Color(0xFF202329), Color(0xFF17191E))
                        )
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isGlobalAutoActive) globalAutoColor else StudioColors.SurfaceHighlight,
                    shape = RoundedCornerShape(5.dp)
                )
                .clickable(onClick = onOpenGlobalAutomation)
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HardwareLedDot(
                    color = globalAutoColor,
                    isLit = isGlobalAutoActive,
                    size = 6.dp
                )
                Text(
                    text = if (isGlobalAutoActive) "AUTO:${globalAutomationOverride.shortLabel}" else "AUTO",
                    color = if (isGlobalAutoActive) globalAutoColor else StudioColors.TextPrimary,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        // Markers & Regions rack key
        Box(
            modifier = Modifier
                .height(btnSize)
                .clip(RoundedCornerShape(5.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF2D3138), Color(0xFF202329), Color(0xFF17191E))
                    )
                )
                .border(1.dp, StudioColors.SurfaceHighlight, RoundedCornerShape(5.dp))
                .clickable(onClick = onOpenMarkersSheet)
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmarks,
                    contentDescription = "Markers and Regions",
                    tint = StudioColors.SoloActive,
                    modifier = Modifier.size(14.dp)
                )
                if (!compact || markerRegionCount > 0) {
                    Text(
                        text = if (markerRegionCount > 0) "$markerRegionCount" else "MRK",
                        color = StudioColors.TextPrimary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // + Add Track rack key
        Box(
            modifier = Modifier
                .height(btnSize)
                .clip(RoundedCornerShape(5.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            StudioColors.SelectedAccent.copy(alpha = 0.24f),
                            StudioColors.SelectedAccent.copy(alpha = 0.12f)
                        )
                    )
                )
                .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
                .clickable(onClick = onAddTrackClick)
                .padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add Track",
                    tint = StudioColors.SelectedAccent,
                    modifier = Modifier.size(14.dp)
                )
                if (!compact) {
                    Text(
                        text = "TRACK",
                        color = StudioColors.SelectedAccent,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        ConsoleTransportKey(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Undo",
            isActive = false,
            activeColor = StudioColors.TextPrimary,
            sizeDp = btnSize,
            showLedDot = false,
            onClick = onUndo
        )
        ConsoleTransportKey(
            icon = Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo",
            isActive = false,
            activeColor = StudioColors.TextPrimary,
            sizeDp = btnSize,
            showLedDot = false,
            onClick = onRedo
        )
        ConsoleTransportKey(
            icon = Icons.Default.Search,
            contentDescription = "Search Tracks",
            isActive = isSearchVisible,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onToggleSearch
        )
        ConsoleTransportKey(
            icon = Icons.Default.PushPin,
            contentDescription = "Pin Master Fader",
            isActive = isMasterPinned,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            showLedDot = true,
            onClick = onTogglePinMaster
        )
    }
}

/**
 * Chunky hardware tape-machine keycap with metallic bevel and optional round LED status dot on face.
 */
@Composable
private fun ConsoleTransportKey(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    sizeDp: Dp,
    showLedDot: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(5.dp)

    Box(
        modifier = Modifier
            .size(sizeDp)
            .drawBehind {
                if (isActive) {
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.25f),
                        topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                        size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                        cornerRadius = CornerRadius(6.5.dp.toPx(), 6.5.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(
                if (isActive) {
                    Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.34f),
                            activeColor.copy(alpha = 0.18f),
                            Color(0xFF171A1F)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF30353D),
                            Color(0xFF22262D),
                            Color(0xFF171A1F)
                        )
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (isActive) activeColor else StudioColors.SurfaceHighlight.copy(alpha = 0.9f),
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        if (showLedDot) {
            HardwareLedDot(
                color = activeColor,
                isLit = isActive,
                size = 5.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp)
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) activeColor else StudioColors.TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.Center)
                .size(18.dp)
        )
    }
}
