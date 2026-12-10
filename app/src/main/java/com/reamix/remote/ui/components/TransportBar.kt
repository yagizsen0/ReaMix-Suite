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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.TimeDisplayMode
import com.reamix.remote.data.model.TransportState
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.viewmodel.WorkspaceMode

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

    Surface(
        color = StudioColors.ChannelStrip,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = StudioColors.Border)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isCompactWidth) {
                // Portrait / narrow screen: clean two-row studio transport bar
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
                        .background(StudioColors.Background.copy(alpha = 0.45f))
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

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(StudioColors.Border)
                    )

                    UtilityButtonsRow(
                        markerRegionCount = markerRegionCount,
                        isMasterPinned = isMasterPinned,
                        isSearchVisible = isSearchVisible,
                        compact = true,
                        onOpenMarkersSheet = { hapticClick(onOpenMarkersSheet) },
                        onAddTrackClick = { hapticClick(onAddTrackClick) },
                        onUndo = { hapticClick(onUndo) },
                        onRedo = { hapticClick(onRedo) },
                        onToggleSearch = { hapticClick(onToggleSearch) },
                        onTogglePinMaster = { hapticClick(onTogglePinMaster) }
                    )
                }
            } else {
                // Landscape / tablet: single-row pro studio console header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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

                    UtilityButtonsRow(
                        markerRegionCount = markerRegionCount,
                        isMasterPinned = isMasterPinned,
                        isSearchVisible = isSearchVisible,
                        compact = false,
                        onOpenMarkersSheet = { hapticClick(onOpenMarkersSheet) },
                        onAddTrackClick = { hapticClick(onAddTrackClick) },
                        onUndo = { hapticClick(onUndo) },
                        onRedo = { hapticClick(onRedo) },
                        onToggleSearch = { hapticClick(onToggleSearch) },
                        onTogglePinMaster = { hapticClick(onTogglePinMaster) }
                    )
                }
            }

            // Expandable inline Track Filter / Search bar
            AnimatedVisibility(visible = isSearchVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.RecessedSlot)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Filter tracks",
                        tint = StudioColors.SelectedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Filter tracks by name or number...",
                                color = StudioColors.TextMuted,
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = StudioColors.TextPrimary,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(StudioColors.SelectedAccent),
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
        }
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
            .clip(RoundedCornerShape(7.dp))
            .background(StudioColors.RecessedSlot)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WorkspaceModeTab(
            label = "Mixer",
            icon = Icons.Default.Tune,
            selected = currentMode == WorkspaceMode.MIXER,
            compact = compact,
            onClick = { onSelectMode(WorkspaceMode.MIXER) }
        )
        WorkspaceModeTab(
            label = "Timeline",
            icon = Icons.Default.ViewTimeline,
            selected = currentMode == WorkspaceMode.TIMELINE,
            compact = compact,
            onClick = { onSelectMode(WorkspaceMode.TIMELINE) }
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
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f) else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) StudioColors.SelectedAccent else Color.Transparent,
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 6.dp else 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            modifier = Modifier.size(14.dp)
        )
        if (!compact || selected) {
            Text(
                text = label,
                color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                fontSize = 10.5.sp,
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
            .clip(RoundedCornerShape(6.dp))
            .background(StudioColors.ElevatedSurface)
            .border(1.dp, dotColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = statusText,
                color = dotColor,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                lineHeight = 10.sp
            )
            Text(
                text = label,
                color = if (isUsbMode && status == ConnectionStatus.CONNECTED) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isUsbMode) FontWeight.Bold else FontWeight.Normal,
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
    val accentColor = when (transport.playState) {
        PlayState.RECORDING, PlayState.RECORD_PAUSED -> StudioColors.RecArmActive
        PlayState.PLAYING -> StudioColors.PlayActive
        PlayState.PAUSED -> StudioColors.SoloActive
        else -> StudioColors.SelectedAccent
    }
    val navBtnSize = if (compact) 26.dp else 30.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Quick Prev Marker button
        ConsoleTransportKey(
            icon = Icons.Default.ChevronLeft,
            contentDescription = "Previous Marker",
            isActive = false,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = navBtnSize,
            onClick = onPrevMarker
        )

        // Primary MM:SS.mmm / HH:MM:SS.mmm LCD + Secondary Bars.Beats subtitle
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.RecessedSlot)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                .clickable(onClick = onCycleTimeDisplay)
                .padding(horizontal = 9.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.End
        ) {
            when (mode) {
                TimeDisplayMode.BOTH -> {
                    Text(
                        text = transport.formattedTime,
                        color = accentColor,
                        fontSize = if (compact) 13.sp else 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 15.sp
                    )
                    Text(
                        text = "BAR ${transport.formattedBarsBeats}",
                        color = StudioColors.TextSecondary,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 10.sp
                    )
                }
                TimeDisplayMode.TIMECODE -> {
                    Text(
                        text = "TIME",
                        color = StudioColors.TextMuted,
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 8.sp
                    )
                    Text(
                        text = transport.formattedTime,
                        color = accentColor,
                        fontSize = if (compact) 13.5.sp else 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp
                    )
                }
                TimeDisplayMode.BARS_BEATS -> {
                    Text(
                        text = "BARS.BEATS",
                        color = StudioColors.TextMuted,
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 8.sp
                    )
                    Text(
                        text = transport.formattedBarsBeats,
                        color = accentColor,
                        fontSize = if (compact) 13.5.sp else 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Quick Next Marker button
        ConsoleTransportKey(
            icon = Icons.Default.ChevronRight,
            contentDescription = "Next Marker",
            isActive = false,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = navBtnSize,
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
    val btnSize = if (compact) 30.dp else 34.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        ConsoleTransportKey(
            icon = Icons.Default.SkipPrevious,
            contentDescription = "Go to Start",
            isActive = false,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = btnSize,
            onClick = onGoToStart
        )
        ConsoleTransportKey(
            icon = Icons.Default.PlayArrow,
            contentDescription = "Play",
            isActive = transport.playState == PlayState.PLAYING,
            activeColor = StudioColors.PlayActive,
            sizeDp = btnSize,
            onClick = onPlay
        )
        ConsoleTransportKey(
            icon = Icons.Default.Pause,
            contentDescription = "Pause",
            isActive = transport.playState.isPaused,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            onClick = onPause
        )
        ConsoleTransportKey(
            icon = Icons.Default.Stop,
            contentDescription = "Stop",
            isActive = false,
            activeColor = StudioColors.TextPrimary,
            sizeDp = btnSize,
            onClick = onStop
        )
        ConsoleTransportKey(
            icon = Icons.Default.FiberManualRecord,
            contentDescription = "Record",
            isActive = transport.playState.isRecording,
            activeColor = StudioColors.RecArmActive,
            sizeDp = btnSize,
            onClick = onRecord
        )
        ConsoleTransportKey(
            icon = Icons.Default.Repeat,
            contentDescription = "Repeat / Loop",
            isActive = transport.isRepeatEnabled,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = btnSize,
            onClick = onToggleRepeat
        )
        ConsoleTransportKey(
            icon = Icons.Default.Timer,
            contentDescription = "Metronome",
            isActive = transport.isMetronomeEnabled,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            onClick = onToggleMetronome
        )

        // Compact BPM Badge next to Metronome
        Box(
            modifier = Modifier
                .height(btnSize)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.RecessedSlot)
                .border(
                    width = 1.dp,
                    color = if (isBridgeOnline) StudioColors.SelectedAccent.copy(alpha = 0.6f) else StudioColors.Border,
                    shape = RoundedCornerShape(6.dp)
                )
                .clickable(onClick = onOpenTempoSheet)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = bpmBadgeText,
                color = if (isBridgeOnline) StudioColors.SelectedAccent else StudioColors.TextPrimary,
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
    markerRegionCount: Int,
    isMasterPinned: Boolean,
    isSearchVisible: Boolean,
    compact: Boolean,
    onOpenMarkersSheet: () -> Unit,
    onAddTrackClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSearch: () -> Unit,
    onTogglePinMaster: () -> Unit
) {
    val spacing = if (compact) 3.dp else 5.dp
    val btnSize = if (compact) 30.dp else 34.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        // Markers & Regions drawer button
        Box(
            modifier = Modifier
                .height(btnSize)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.ElevatedSurface)
                .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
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
                    modifier = Modifier.size(15.dp)
                )
                if (!compact || markerRegionCount > 0) {
                    Text(
                        text = if (markerRegionCount > 0) "$markerRegionCount" else "MRK",
                        color = StudioColors.TextPrimary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // + Add Track button
        Box(
            modifier = Modifier
                .height(btnSize)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.SelectedAccent.copy(alpha = 0.16f))
                .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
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
                    modifier = Modifier.size(15.dp)
                )
                if (!compact) {
                    Text(
                        text = "TRACK",
                        color = StudioColors.SelectedAccent,
                        fontSize = 10.sp,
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
            onClick = onUndo
        )
        ConsoleTransportKey(
            icon = Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo",
            isActive = false,
            activeColor = StudioColors.TextPrimary,
            sizeDp = btnSize,
            onClick = onRedo
        )
        ConsoleTransportKey(
            icon = Icons.Default.Search,
            contentDescription = "Search Tracks",
            isActive = isSearchVisible,
            activeColor = StudioColors.SelectedAccent,
            sizeDp = btnSize,
            onClick = onToggleSearch
        )
        ConsoleTransportKey(
            icon = Icons.Default.PushPin,
            contentDescription = "Pin Master Fader",
            isActive = isMasterPinned,
            activeColor = StudioColors.SoloActive,
            sizeDp = btnSize,
            onClick = onTogglePinMaster
        )
    }
}

@Composable
private fun ConsoleTransportKey(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    sizeDp: Dp,
    onClick: () -> Unit
) {
    val bgColor = if (isActive) activeColor.copy(alpha = 0.24f) else StudioColors.ElevatedSurface
    val borderColor = if (isActive) activeColor else StudioColors.Border
    val iconColor = if (isActive) activeColor else StudioColors.TextSecondary

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(sizeDp * 0.56f)
        )
    }
}
