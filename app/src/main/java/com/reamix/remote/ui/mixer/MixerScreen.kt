package com.reamix.remote.ui.mixer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.ConnectionStatus
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.ui.components.TransportBar
import com.reamix.remote.ui.deck.DeckScreen
import com.reamix.remote.ui.fx.PluginEditorSheet
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.WalnutWoodSideCheek
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.consoleEdgePadding
import com.reamix.remote.ui.timeline.TimelineScreen
import com.reamix.remote.viewmodel.MixerUiState
import com.reamix.remote.viewmodel.MixerViewModel
import com.reamix.remote.viewmodel.WorkspaceMode

@Composable
fun MixerScreen(
    uiState: MixerUiState,
    viewModel: MixerViewModel,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val masterTrack = uiState.masterTrack
    var showQuickDiscardConfirm by remember { mutableStateOf(false) }
    val armedTrackCount = uiState.tracks.count { !it.isMaster && it.flags.isRecArmed }
    val isRecordingActive = uiState.transport.playState == PlayState.RECORDING ||
        uiState.transport.playState == PlayState.RECORD_PAUSED
    val scrollableTracks: List<ReaperTrack> = if (settings.pinMasterFader) {
        uiState.channelTracks
    } else {
        buildList {
            addAll(uiState.channelTracks)
            if (masterTrack != null && uiState.searchQuery.isBlank()) {
                add(masterTrack)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
            .consoleEdgePadding(includeIme = true)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TransportBar(
                workspaceMode = uiState.workspaceMode,
                connectionStatus = uiState.connectionStatus,
                endpointLabel = uiState.connectionModeBadgeLabel,
                isUsbMode = uiState.effectiveConnectionMode.isUsb,
                transport = uiState.transport,
                timeDisplayMode = settings.timeDisplayMode,
                bpmBadgeText = uiState.formattedBpmBadge,
                isBridgeOnline = uiState.bridgeState.isOnline,
                globalAutomationOverride = uiState.bridgeState.globalAutomationOverride,
                markerRegionCount = uiState.markers.size + uiState.regions.size,
                isMasterPinned = settings.pinMasterFader,
                isSearchVisible = uiState.isSearchVisible,
                searchQuery = uiState.searchQuery,
                hapticEnabled = settings.hapticFeedback,
                onWorkspaceModeChange = viewModel::setWorkspaceMode,
                onOpenConnection = viewModel::openConnectionScreen,
                onCycleTimeDisplay = viewModel::cycleTimeDisplayMode,
                onPrevMarker = viewModel::previousMarker,
                onNextMarker = viewModel::nextMarker,
                onOpenMarkersSheet = viewModel::openMarkersSheet,
                onOpenTempoSheet = viewModel::openTempoSheet,
                onOpenGlobalAutomation = viewModel::openGlobalAutomationSheet,
                onAddTrackClick = viewModel::openAddTrackDialog,
                onGoToStart = viewModel::goToStart,
                onPlay = viewModel::play,
                onPause = viewModel::pause,
                onStop = viewModel::stop,
                onRecord = viewModel::record,
                onToggleRepeat = viewModel::toggleRepeat,
                onToggleMetronome = viewModel::toggleMetronome,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onToggleSearch = viewModel::toggleSearchVisible,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onTogglePinMaster = viewModel::togglePinMasterFader
            )

            // Live Recording Floating Quick-Bar (Always visible while recording — zero PC popup!)
            AnimatedVisibility(visible = isRecordingActive) {
                LiveRecordingQuickBar(
                    isPaused = uiState.transport.playState == PlayState.RECORD_PAUSED,
                    elapsedSeconds = uiState.recordingElapsedSeconds,
                    takeNumber = uiState.activeTakeNumber,
                    armedTrackCount = armedTrackCount,
                    onSave = { viewModel.saveRecordingTake(showUndoSnackbar = false) },
                    onSaveAndNewTake = viewModel::saveAndNewTake,
                    onRequestDiscard = { showQuickDiscardConfirm = true },
                    onRetake = viewModel::retakeRecording
                )
            }

            // Subtle reconnection / error ribbon if offline while showing cached tracks
            if (uiState.connectionStatus != ConnectionStatus.CONNECTED && uiState.tracks.isNotEmpty()) {
                val bannerColor = if (uiState.connectionStatus == ConnectionStatus.RECONNECTING) {
                    StudioColors.Reconnecting
                } else {
                    StudioColors.Disconnected
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerColor.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = uiState.connectionMessage ?: "Connection interrupted — attempting to reconnect...",
                        color = bannerColor,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Main Workspace: Mixer Console, Interactive Timeline, OR Studio Deck
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (uiState.tracks.isEmpty()) {
                    EmptyConsoleState(
                        connectionStatus = uiState.connectionStatus,
                        endpoint = uiState.activeProfile.displayEndpoint,
                        statusMessage = uiState.connectionMessage,
                        onConfigureConnection = viewModel::openConnectionScreen
                    )
                } else if (uiState.workspaceMode == WorkspaceMode.DECK) {
                    DeckScreen(
                        uiState = uiState,
                        onSelectPage = viewModel::setDeckPage,
                        onSelectFocusedTrack = viewModel::setDeckFocusedTrack,
                        onToggleWakeLock = viewModel::toggleDeckWakeLock,
                        onToggleTrackRecArm = viewModel::toggleTrackRecArm,
                        onSetTrackRecMonitor = viewModel::setTrackRecMonitor,
                        onOpenTrackInputPicker = viewModel::openTrackInputPicker,
                        onOpenTrackInspector = viewModel::openChannelDetail,
                        onVolumeDragStart = viewModel::onVolumeDragStart,
                        onVolumeChange = viewModel::onVolumeChange,
                        onVolumeDragEnd = viewModel::onVolumeDragEnd,
                        onVolumeResetUnity = { idx ->
                            viewModel.setTrackVolumeImmediate(idx, AudioMath.ZERO_DB_LINEAR)
                        },
                        onRecord = viewModel::record,
                        onStop = viewModel::stop,
                        onPlayStopToggle = viewModel::playStopToggle,
                        onSaveRecordingTake = { viewModel.saveRecordingTake(showUndoSnackbar = true) },
                        onSaveAndNewTake = viewModel::saveAndNewTake,
                        onRetakeRecording = viewModel::retakeRecording,
                        onToggleRepeat = viewModel::toggleRepeat,
                        onToggleMetronome = viewModel::toggleMetronome,
                        onTogglePreRoll = viewModel::togglePreRollRecording,
                        onCycleRecordMode = viewModel::cycleRecordMode,
                        onPrevMarker = viewModel::previousMarker,
                        onAddMarkerHere = viewModel::addMarkerAtPlayhead,
                        onNextMarker = viewModel::nextMarker,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onGoToStart = viewModel::goToStart,
                        onTapTempo = viewModel::tapTempo,
                        onOpenTempoSheet = viewModel::openTempoSheet,
                        onOpenAddTrack = viewModel::openAddTrackDialog,
                        onOpenMarkersSheet = viewModel::openMarkersSheet,
                        onOpenGlobalAutomation = viewModel::openGlobalAutomationSheet,
                        onCycleRecStopBehavior = viewModel::cycleRecordingStopBehavior,
                        onRunReaperAction = viewModel::runReaperAction,
                        onSaveCustomPad = viewModel::saveCustomDeckPad,
                        onResetCustomPads = viewModel::resetCustomDeckPads
                    )
                } else if (uiState.workspaceMode == WorkspaceMode.TIMELINE) {
                    TimelineScreen(
                        uiState = uiState,
                        onScrubStart = viewModel::onTimelineScrubStart,
                        onScrubMove = viewModel::onTimelineScrubMove,
                        onScrubEnd = viewModel::onTimelineScrubEnd,
                        onLoopDragStart = viewModel::onLoopRangeDragStart,
                        onLoopDragMove = viewModel::onLoopRangeDragMove,
                        onLoopDragEnd = viewModel::onLoopRangeDragEnd,
                        onSetLoopIn = viewModel::setLoopInAtPlayhead,
                        onSetLoopOut = viewModel::setLoopOutAtPlayhead,
                        onClearLoop = viewModel::clearLoopRange,
                        onToggleRepeat = viewModel::toggleRepeat,
                        onRefreshTimeline = viewModel::refreshTimeline,
                        onViewportSettled = viewModel::requestTimelinePeaks,
                        onOpenBridgeSetup = viewModel::openBridgeSetupDialog,
                        onTrackHeaderClick = viewModel::openChannelDetail,
                        onMuteToggle = viewModel::toggleTrackMute,
                        onSoloToggle = viewModel::toggleTrackSolo,
                        onJumpToPosition = viewModel::jumpToPosition,
                        onEditMarkerOrRegion = viewModel::editMarkerOrRegion,
                        onDeleteMarkerOrRegion = viewModel::deleteMarkerOrRegion
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StudioColors.Background)
                    ) {
                        // Far-left thin Walnut Wood Console Side-Cheek (never steals fader width)
                        WalnutWoodSideCheek(isLeft = true, width = 7.dp)

                        // Horizontally scrollable channel bank
                        if (scrollableTracks.isEmpty() && uiState.searchQuery.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No tracks match \"${uiState.searchQuery}\"",
                                    color = StudioColors.TextSecondary,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        } else {
                            LazyRow(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(vertical = 5.dp),
                                contentPadding = PaddingValues(horizontal = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = scrollableTracks,
                                    key = { it.index }
                                ) { track ->
                                    val trackInputLabel = if (track.isMaster) {
                                        null
                                    } else {
                                        uiState.inputsSnapshot.getTrackInput(track.index)?.toCompactChipLabel()
                                    }
                                    ChannelStrip(
                                        track = track,
                                        showDbScale = settings.showDbScale,
                                        hapticEnabled = settings.hapticFeedback,
                                        inputChipLabel = trackInputLabel,
                                        onInputChipClick = { viewModel.openTrackInputPicker(track.index) },
                                        onAutomationClick = { viewModel.openTrackAutomationPicker(track.index) },
                                        onHeaderClick = { viewModel.openChannelDetail(track.index) },
                                        onFxBadgeClick = { viewModel.openTrackFxQuick(track.index) },
                                        onQuickRename = { viewModel.openQuickRename(track) },
                                        onQuickChangeColor = { viewModel.openQuickColor(track) },
                                        onQuickAddPlugin = { viewModel.openAddPluginDialog(track.index) },
                                        onDuplicateTrack = { viewModel.duplicateTrack(track.index) },
                                        onDeleteTrack = { viewModel.requestDeleteTrack(track) },
                                        onSelectToggle = { viewModel.toggleTrackSelect(track.index) },
                                        onMuteToggle = { viewModel.toggleTrackMute(track.index) },
                                        onSoloToggle = { viewModel.toggleTrackSolo(track.index) },
                                        onRecArmToggle = { viewModel.toggleTrackRecArm(track.index) },
                                        onVolumeDragStart = { viewModel.onVolumeDragStart(track.index) },
                                        onVolumeChange = { vol -> viewModel.onVolumeChange(track.index, vol) },
                                        onVolumeDragEnd = { vol -> viewModel.onVolumeDragEnd(track.index, vol) },
                                        onVolumeResetUnity = {
                                            viewModel.setTrackVolumeImmediate(track.index, AudioMath.ZERO_DB_LINEAR)
                                        },
                                        onPanDragStart = { viewModel.onPanDragStart(track.index) },
                                        onPanChange = { pan -> viewModel.onPanChange(track.index, pan) },
                                        onPanDragEnd = { pan -> viewModel.onPanDragEnd(track.index, pan) },
                                        onPanResetCenter = { viewModel.resetPanToCenter(track.index) }
                                    )
                                }

                                // "+ New Track" card at the far right end of the scrollable mixer strips
                                item(key = "add_new_track_card") {
                                    AddNewTrackStripCard(
                                        onClick = viewModel::openAddTrackDialog
                                    )
                                }
                            }
                        }

                        // Optional pinned Master Fader (Track 0) docked on the right side
                        if (settings.pinMasterFader && masterTrack != null) {
                            // Engraved anodized Master Bus separator rail
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(StudioColors.OuterShadow)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(2.dp)
                                        .background(StudioColors.BrassTrim.copy(alpha = 0.65f))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .background(StudioColors.Background)
                                    .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 5.dp)
                            ) {
                                ChannelStrip(
                                    track = masterTrack,
                                    showDbScale = settings.showDbScale,
                                    hapticEnabled = settings.hapticFeedback,
                                    onAutomationClick = { viewModel.openTrackAutomationPicker(masterTrack.index) },
                                    onHeaderClick = { viewModel.openChannelDetail(masterTrack.index) },
                                    onFxBadgeClick = { viewModel.openTrackFxQuick(masterTrack.index) },
                                    onQuickRename = { viewModel.openQuickRename(masterTrack) },
                                    onQuickChangeColor = { viewModel.openQuickColor(masterTrack) },
                                    onQuickAddPlugin = { viewModel.openAddPluginDialog(masterTrack.index) },
                                    onDuplicateTrack = { },
                                    onDeleteTrack = { },
                                    onSelectToggle = { viewModel.toggleTrackSelect(masterTrack.index) },
                                    onMuteToggle = { viewModel.toggleTrackMute(masterTrack.index) },
                                    onSoloToggle = { viewModel.toggleTrackSolo(masterTrack.index) },
                                    onRecArmToggle = { },
                                    onVolumeDragStart = { viewModel.onVolumeDragStart(masterTrack.index) },
                                    onVolumeChange = { vol -> viewModel.onVolumeChange(masterTrack.index, vol) },
                                    onVolumeDragEnd = { vol -> viewModel.onVolumeDragEnd(masterTrack.index, vol) },
                                    onVolumeResetUnity = {
                                        viewModel.setTrackVolumeImmediate(masterTrack.index, AudioMath.ZERO_DB_LINEAR)
                                    },
                                    onPanDragStart = { viewModel.onPanDragStart(masterTrack.index) },
                                    onPanChange = { pan -> viewModel.onPanChange(masterTrack.index, pan) },
                                    onPanDragEnd = { pan -> viewModel.onPanDragEnd(masterTrack.index, pan) },
                                    onPanResetCenter = { viewModel.resetPanToCenter(masterTrack.index) }
                                )
                            }
                        }

                        // Far-right thin Walnut Wood Console Side-Cheek
                        WalnutWoodSideCheek(isLeft = false, width = 7.dp)
                    }
                }
            }
        }

        // Actionable "Added <Plugin>" Snackbar banner with one-tap "Open" button
        val addedBanner = uiState.addedFxBanner
        AnimatedVisibility(
            visible = addedBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
        ) {
            if (addedBanner != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.ElevatedSurface)
                        .border(1.dp, StudioColors.PlayActive.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                        .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Added ${addedBanner.pluginName}",
                        color = StudioColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (addedBanner.fxIndex != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.SelectedAccent.copy(alpha = 0.22f))
                                .border(1.dp, StudioColors.SelectedAccent, RoundedCornerShape(5.dp))
                                .clickable {
                                    viewModel.consumeAddedFxBanner()
                                    viewModel.openPluginEditor(addedBanner.trackIndex, addedBanner.fxIndex)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Open",
                                color = StudioColors.SelectedAccent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Transient status toast overlay (with optional actionable UNDO button)
        AnimatedVisibility(
            visible = uiState.statusToastMessage != null && uiState.addedFxBanner == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.ElevatedSurface)
                    .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = uiState.statusToastMessage.orEmpty(),
                    color = StudioColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                if (uiState.statusToastUndoAction) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(StudioColors.PhosphorAmber.copy(alpha = 0.2f))
                            .border(1.dp, StudioColors.PhosphorAmber, RoundedCornerShape(5.dp))
                            .clickable {
                                viewModel.undo()
                                viewModel.dismissToast()
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "UNDO",
                            color = StudioColors.PhosphorAmber,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // --- Upgraded Track Inspector Bottom Sheet ---
    val detailTrack = uiState.detailTrack
    if (detailTrack != null) {
        val recInputName = if (detailTrack.isMaster) {
            null
        } else {
            uiState.inputsSnapshot.getTrackInput(detailTrack.index)
                ?.toFullDisplayName(uiState.inputsSnapshot)
        }
        ChannelDetailSheet(
            track = detailTrack,
            isBridgeOnline = uiState.bridgeState.isOnline,
            recordingInputDisplayName = recInputName,
            fxList = uiState.detailFxList,
            isLoadingFx = uiState.isLoadingFx,
            fxError = uiState.fxError,
            sends = uiState.detailSends,
            isLoadingSends = uiState.isLoadingSends,
            sendsError = uiState.sendsError,
            onDismiss = viewModel::closeChannelDetail,
            onOpenBridgeSetup = viewModel::openBridgeSetupDialog,
            onOpenInputPicker = { viewModel.openTrackInputPicker(detailTrack.index) },
            onSetRecMonitor = { mode -> viewModel.setTrackRecMonitor(detailTrack.index, mode) },
            onSelectAutomationMode = { mode -> viewModel.setTrackAutomationMode(detailTrack.index, mode) },
            onToggleSelect = { viewModel.toggleTrackSelect(detailTrack.index) },
            onRenameTrack = { newName -> viewModel.renameTrack(detailTrack.index, newName) },
            onSelectHexColor = { hex -> viewModel.setTrackColorHex(detailTrack.index, hex) },
            onRandomColor = { viewModel.setTrackRandomColor(detailTrack.index) },
            onResetDefaultColor = { viewModel.resetTrackDefaultColor(detailTrack.index) },
            onToggleFxChainBypass = { viewModel.toggleTrackFxChainBypass(detailTrack.index) },
            onRefreshFxList = { viewModel.refreshTrackFxList(detailTrack.index) },
            onOpenAddPlugin = { viewModel.openAddPluginDialog(detailTrack.index) },
            onOpenPluginEditor = { fxIdx -> viewModel.openPluginEditor(detailTrack.index, fxIdx) },
            onTogglePluginEnabled = { fxIdx -> viewModel.togglePluginEnabled(detailTrack.index, fxIdx) },
            onRemovePlugin = { fxIdx -> viewModel.removePluginFromTrack(detailTrack.index, fxIdx) },
            onVolumeChange = { vol -> viewModel.onVolumeChange(detailTrack.index, vol) },
            onVolumeDragEnd = { vol -> viewModel.onVolumeDragEnd(detailTrack.index, vol) },
            onSetVolumeImmediate = { vol -> viewModel.setTrackVolumeImmediate(detailTrack.index, vol) },
            onPanChange = { pan -> viewModel.onPanChange(detailTrack.index, pan) },
            onPanDragEnd = { pan -> viewModel.onPanDragEnd(detailTrack.index, pan) },
            onRefreshSends = { viewModel.refreshSelectedTrackSends(detailTrack.index) },
            onSendVolumeChange = { sendIdx, vol ->
                viewModel.onSendVolumeChange(detailTrack.index, sendIdx, vol)
            },
            onSendVolumeDragEnd = { sendIdx, vol ->
                viewModel.onSendVolumeDragEnd(detailTrack.index, sendIdx, vol)
            },
            onToggleSendMute = { sendIdx ->
                viewModel.toggleSendMute(detailTrack.index, sendIdx)
            },
            onInsertTrackAfter = { viewModel.insertTrackAfter(detailTrack.index) },
            onDuplicateTrack = { viewModel.duplicateTrack(detailTrack.index) },
            onRequestDeleteTrack = { viewModel.requestDeleteTrack(detailTrack) }
        )
    }

    // --- Markers & Regions Sheet (Complete CRUD) ---
    if (uiState.isMarkersSheetOpen) {
        MarkersRegionsSheet(
            markers = uiState.markers,
            regions = uiState.regions,
            currentPositionSeconds = uiState.transport.positionSeconds,
            hasLoopRange = uiState.effectiveLoopRange != null,
            isBridgeOnline = uiState.bridgeState.isOnline,
            onDismiss = viewModel::closeMarkersSheet,
            onRefresh = viewModel::refreshMarkersAndRegions,
            onAddMarkerHere = viewModel::addMarkerAtPlayhead,
            onAddMarkerDetails = viewModel::addMarkerWithDetails,
            onAddRegionFromLoop = viewModel::addRegionFromLoop,
            onEditMarkerOrRegion = viewModel::editMarkerOrRegion,
            onDeleteMarkerOrRegion = viewModel::deleteMarkerOrRegion,
            onJumpToPosition = viewModel::jumpToPosition
        )
    }

    // --- Mobile Recording Review Dialog (Bypasses PC Save/Delete Popup) ---
    if (uiState.showRecordingReviewDialog) {
        RecordingReviewDialog(
            elapsedSeconds = uiState.recordingElapsedSeconds,
            takeNumber = uiState.activeTakeNumber,
            armedTrackCount = armedTrackCount,
            onSaveTake = { viewModel.saveRecordingTake(showUndoSnackbar = false) },
            onSaveAndNewTake = viewModel::saveAndNewTake,
            onDeleteTake = viewModel::discardRecordingTake,
            onRetake = viewModel::retakeRecording,
            onResumeRecording = viewModel::resumeRecording,
            onDismiss = viewModel::dismissRecordingReviewDialog
        )
    }

    if (showQuickDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showQuickDiscardConfirm = false },
            containerColor = StudioColors.ChannelStrip,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextPrimary,
            title = { Text("Discard Recorded Take?", fontWeight = FontWeight.Bold) },
            text = {
                ImmersiveWindowEffect()
                Text(
                    text = "Stop recording and permanently delete all media recorded in this take? (Bypasses PC dialog.)",
                    color = StudioColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showQuickDiscardConfirm = false
                        viewModel.discardRecordingTake()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.MuteActive,
                        contentColor = Color.White
                    )
                ) {
                    Text("DELETE TAKE", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickDiscardConfirm = false }) {
                    Text("Cancel", color = StudioColors.TextSecondary)
                }
            }
        )
    }

    // --- Tempo Control Sheet ---
    if (uiState.isTempoSheetOpen) {
        TempoControlSheet(
            displayBpm = uiState.displayBpm,
            bridgeState = uiState.bridgeState,
            isMetronomeEnabled = uiState.transport.isMetronomeEnabled,
            hapticEnabled = settings.hapticFeedback,
            onDismiss = viewModel::closeTempoSheet,
            onTapTempo = viewModel::tapTempo,
            onNudgeTempo = viewModel::nudgeTempo,
            onApplyExactBpm = viewModel::setExactBpm,
            onToggleMetronome = viewModel::toggleMetronome,
            onOpenBridgeSetup = viewModel::openBridgeSetupDialog
        )
    }

    // --- Add New Track Dialog ---
    if (uiState.isAddTrackDialogOpen) {
        AddTrackDialog(
            isBridgeOnline = uiState.bridgeState.isOnline,
            onDismiss = viewModel::closeAddTrackDialog,
            onCreate = viewModel::createNewTrack
        )
    }

    // --- Delete Track Confirmation Dialog ---
    uiState.pendingDeleteTrack?.let { target ->
        DeleteTrackConfirmDialog(
            track = target,
            onDismiss = viewModel::dismissDeleteTrack,
            onConfirmDelete = viewModel::confirmDeleteTrack
        )
    }

    // --- Quick Rename Dialog (from long-press context menu) ---
    uiState.quickRenameTrack?.let { target ->
        QuickRenameTrackDialog(
            track = target,
            onDismiss = viewModel::closeQuickRename,
            onSave = { newName ->
                viewModel.closeQuickRename()
                viewModel.renameTrack(target.index, newName)
            }
        )
    }

    // --- Quick Color Dialog (from long-press context menu) ---
    uiState.quickColorTrack?.let { target ->
        QuickColorDialog(
            track = target,
            isBridgeOnline = uiState.bridgeState.isOnline,
            onDismiss = viewModel::closeQuickColor,
            onSelectHexColor = { hex -> viewModel.setTrackColorHex(target.index, hex) },
            onRandomColor = { viewModel.setTrackRandomColor(target.index) },
            onResetDefaultColor = { viewModel.resetTrackDefaultColor(target.index) }
        )
    }

    // --- Automatic Installed Plugin Browser (v2.7) ---
    uiState.quickAddFxTrackIndex?.let { trackIdx ->
        val trackLabel = uiState.tracks.firstOrNull { it.index == trackIdx }?.let {
            if (it.isMaster) "MASTER" else "#${it.index} ${it.name}"
        } ?: "Track #$trackIdx"

        InstalledPluginBrowserSheet(
            trackName = trackLabel,
            bridgeState = uiState.bridgeState,
            installedFxPage = uiState.installedFxPage,
            installedFxItems = uiState.installedFxItems,
            searchQuery = uiState.installedFxSearchQuery,
            selectedFormatFilter = uiState.installedFxFormatFilter,
            isLoading = uiState.isLoadingInstalledFx,
            errorMessage = uiState.installedFxError,
            favoritePlugins = uiState.favoritePlugins,
            recentPlugins = uiState.recentPlugins,
            hapticEnabled = settings.hapticFeedback,
            onDismiss = viewModel::closeAddPluginDialog,
            onSearchQueryChange = viewModel::updateInstalledFxSearch,
            onSelectFormatFilter = viewModel::selectInstalledFxFormat,
            onRefreshCatalog = { viewModel.refreshInstalledFxCatalog(forceRefresh = true) },
            onLoadMore = viewModel::loadMoreInstalledFx,
            onSelectPlugin = { ident, displayName, format, vendor ->
                viewModel.addPluginToTrack(
                    trackIndex = trackIdx,
                    pluginName = ident,
                    displayName = displayName,
                    format = format,
                    vendor = vendor
                )
            },
            onToggleFavorite = viewModel::toggleFavoritePlugin,
            onOpenBridgeGuide = {
                viewModel.closeAddPluginDialog()
                viewModel.openBridgeSetupDialog()
            }
        )
    }

    // --- Track Automation Mode Picker Dialog ---
    uiState.automationPickerTrackIndex?.let { autoTrackIdx ->
        val targetTrack = uiState.tracks.firstOrNull { it.index == autoTrackIdx }
        if (targetTrack != null) {
            TrackAutomationPickerDialog(
                track = targetTrack,
                hapticEnabled = settings.hapticFeedback,
                onDismiss = viewModel::closeTrackAutomationPicker,
                onSelectMode = { mode -> viewModel.setTrackAutomationMode(autoTrackIdx, mode) }
            )
        }
    }

    // --- Global Automation Override Picker Dialog ---
    if (uiState.isGlobalAutomationSheetOpen) {
        GlobalAutomationOverrideDialog(
            currentOverride = uiState.bridgeState.globalAutomationOverride,
            isBridgeOnline = uiState.bridgeState.isOnline,
            hapticEnabled = settings.hapticFeedback,
            onDismiss = viewModel::closeGlobalAutomationSheet,
            onSelectOverride = viewModel::setGlobalAutomationOverride
        )
    }

    // --- Interactive Plugin (FX) Parameter Editor & Parametric EQ Sheet ---
    uiState.activeFxEditor?.let { fxInfo ->
        val editorTrack = uiState.tracks.firstOrNull { it.index == fxInfo.trackIndex }
        val pinnedSet = uiState.pinnedFxParams[fxInfo.name].orEmpty()
        PluginEditorSheet(
            track = editorTrack,
            fxInfo = fxInfo,
            bridgeState = uiState.bridgeState,
            isLoading = uiState.isLoadingFxEditor,
            errorMessage = uiState.fxEditorError,
            snackbarEvent = uiState.fxEditorSnackbar,
            pinnedParamIndices = pinnedSet,
            hapticEnabled = settings.hapticFeedback,
            rtaData = uiState.rtaData,
            rtaEnabled = uiState.rtaEnabled,
            rtaTapPosition = uiState.rtaTapPosition,
            rtaTiltEnabled = uiState.rtaTiltEnabled,
            onToggleRta = viewModel::toggleRtaEnabled,
            onToggleRtaPosition = viewModel::toggleRtaTapPosition,
            onToggleRtaTilt = viewModel::toggleRtaTilt,
            onDynamicsParamDragStart = viewModel::onDynamicsParamDragStart,
            onDynamicsParamChange = viewModel::onDynamicsParamChange,
            onDynamicsParamDragEnd = viewModel::onDynamicsParamDragEnd,
            onDismiss = viewModel::closePluginEditor,
            onSnackbarConsumed = viewModel::consumeFxEditorSnackbar,
            onOpenBridgeSetup = {
                viewModel.closePluginEditor()
                viewModel.openBridgeSetupDialog()
            },
            onRefresh = viewModel::refreshActiveFxEditor,
            onToggleEnabled = viewModel::toggleActiveFxEnabled,
            onNavigatePreset = viewModel::navigateFxPreset,
            onParamDragStart = viewModel::onFxParamDragStart,
            onParamChange = viewModel::onFxParamChange,
            onParamDragEnd = viewModel::onFxParamDragEnd,
            onReaEqBandDragStart = viewModel::onReaEqBandDragStart,
            onReaEqBandChange = viewModel::onReaEqBandChange,
            onReaEqBandDragEnd = viewModel::onReaEqBandDragEnd,
            onSetReaEqBandType = viewModel::setReaEqBandType,
            onAddReaEqBand = viewModel::addReaEqBand,
            onDeleteReaEqBand = viewModel::deleteReaEqBand,
            onResetReaEqBand = viewModel::resetReaEqBand,
            onUniversalEqBandDragStart = viewModel::onUniversalEqBandDragStart,
            onUniversalEqBandChange = viewModel::onUniversalEqBandChange,
            onUniversalEqBandDragEnd = viewModel::onUniversalEqBandDragEnd,
            onToggleUniversalEqBandEnabled = viewModel::toggleUniversalEqBandEnabled,
            onSetUniversalEqBandShape = viewModel::setUniversalEqBandShape,
            onAddUniversalEqBand = { freqHz, filterType -> viewModel.addUniversalEqBand(freqHz, filterType) },
            onDeleteUniversalEqBand = viewModel::deleteUniversalEqBand,
            onResetUniversalEqBand = viewModel::resetUniversalEqBand,
            onSetNamedConfigParm = viewModel::setFxNamedConfigParm,
            onLoadMoreParams = viewModel::loadMoreFxParameters,
            onTogglePinParam = { paramIdx -> viewModel.togglePinnedFxParam(fxInfo.name, paramIdx) }
        )
    }

    // --- Track Recording Input Picker Sheet ---
    uiState.inputPickerTrackIndex?.let { pickerTrackIdx ->
        val pickerTrack = uiState.tracks.firstOrNull { it.index == pickerTrackIdx }
        if (pickerTrack != null) {
            TrackInputPickerSheet(
                track = pickerTrack,
                inputsSnapshot = uiState.inputsSnapshot,
                bridgeState = uiState.bridgeState,
                isLoading = uiState.isLoadingInputs,
                snackbarEvent = uiState.inputPickerSnackbar,
                hapticEnabled = settings.hapticFeedback,
                onDismiss = viewModel::closeTrackInputPicker,
                onRefresh = viewModel::refreshTrackInputs,
                onSelectInput = { input -> viewModel.setTrackInput(pickerTrackIdx, input) },
                onSnackbarConsumed = viewModel::consumeInputPickerSnackbar,
                onOpenBridgeSetup = {
                    viewModel.closeTrackInputPicker()
                    viewModel.openBridgeSetupDialog()
                }
            )
        }
    }

    // --- ReaMix_Bridge.lua Setup Dialog ---
    if (uiState.isBridgeSetupDialogOpen) {
        BridgeSetupDialog(
            isBridgeOnline = uiState.bridgeState.isOnline,
            onDismiss = viewModel::closeBridgeSetupDialog,
            onCopiedMessage = viewModel::showToast
        )
    }
}

@Composable
private fun AddNewTrackStripCard(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(74.dp)
            .fillMaxHeight()
            .brushedAluminumSurface(
                cornerRadius = 6.dp,
                topColor = Color(0xFF23272D),
                midColor = Color(0xFF1B1E23),
                bottomColor = StudioColors.ChannelStrip,
                accentBorder = StudioColors.SelectedAccent.copy(alpha = 0.42f)
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.RecessedSlot)
                .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.65f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "New Track",
                tint = StudioColors.SelectedAccent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "NEW\nTRACK",
            color = StudioColors.SelectedAccent,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun EmptyConsoleState(
    connectionStatus: ConnectionStatus,
    endpoint: String,
    statusMessage: String?,
    onConfigureConnection: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .brushedAluminumSurface(cornerRadius = 10.dp)
        ) {
            RackHexScrew(size = 7.dp, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
            RackHexScrew(size = 7.dp, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
            RackHexScrew(size = 7.dp, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
            RackHexScrew(size = 7.dp, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))

            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (connectionStatus == ConnectionStatus.CONNECTED) Icons.Default.Tune else Icons.Default.SettingsEthernet,
                    contentDescription = null,
                    tint = StudioColors.LedAmber,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = when (connectionStatus) {
                        ConnectionStatus.CONNECTED -> "No Tracks in REAPER Project"
                        ConnectionStatus.RECONNECTING -> "Connecting to REAPER..."
                        ConnectionStatus.DISCONNECTED -> "Not Connected to REAPER"
                    },
                    color = StudioColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = statusMessage ?: "Target endpoint: $endpoint\nEnable REAPER's Web Control Interface on your studio computer and ensure both devices share the same Wi-Fi LAN.",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onConfigureConnection,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.LedAmber,
                        contentColor = Color(0xFF1A1100)
                    ),
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Text(
                        text = "Connection & Setup Guide",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveRecordingQuickBar(
    isPaused: Boolean,
    elapsedSeconds: Double,
    takeNumber: Int,
    armedTrackCount: Int,
    onSave: () -> Unit,
    onSaveAndNewTake: () -> Unit,
    onRequestDiscard: () -> Unit,
    onRetake: () -> Unit
) {
    val tallyColor = if (isPaused) StudioColors.PhosphorAmber else StudioColors.RecArmActive
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1F0E12))
            .border(1.dp, tallyColor.copy(alpha = 0.85f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = Icons.Default.FiberManualRecord,
            contentDescription = "Recording",
            tint = tallyColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = if (isPaused) {
                "REC PAUSED ${AudioMath.formatTransportTime(elapsedSeconds)}"
            } else {
                "REC ${AudioMath.formatTransportTime(elapsedSeconds)}"
            },
            color = tallyColor,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "• TAKE #$takeNumber",
            color = StudioColors.SelectedAccent,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
        if (armedTrackCount > 0) {
            Text(
                text = "• $armedTrackCount ARM",
                color = StudioColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(6.dp))

        RecActionChip(
            label = "SAVE",
            accent = StudioColors.PlayActive,
            icon = Icons.Default.Check,
            onClick = onSave
        )
        RecActionChip(
            label = "NEW TAKE",
            accent = StudioColors.SelectedAccent,
            icon = Icons.Default.Layers,
            onClick = onSaveAndNewTake
        )
        RecActionChip(
            label = "RETAKE",
            accent = StudioColors.PhosphorAmber,
            icon = Icons.Default.Replay,
            onClick = onRetake
        )
        RecActionChip(
            label = "DISCARD",
            accent = StudioColors.MuteActive,
            icon = Icons.Default.Delete,
            onClick = onRequestDiscard
        )
    }
}

@Composable
private fun RecActionChip(
    label: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accent.copy(alpha = 0.22f))
            .border(1.dp, accent, RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = accent,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun RecordingReviewDialog(
    elapsedSeconds: Double,
    takeNumber: Int,
    armedTrackCount: Int,
    onSaveTake: () -> Unit,
    onSaveAndNewTake: () -> Unit,
    onDeleteTake: () -> Unit,
    onRetake: () -> Unit,
    onResumeRecording: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.ChannelStrip,
        titleContentColor = StudioColors.TextPrimary,
        textContentColor = StudioColors.TextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FiberManualRecord,
                    contentDescription = null,
                    tint = StudioColors.RecArmActive,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Recording Review",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            ImmersiveWindowEffect()
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = "Take #$takeNumber  •  ${AudioMath.formatTransportTime(elapsedSeconds)}  •  Armed: $armedTrackCount",
                    color = StudioColors.PhosphorAmber,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "REAPER is paused silently. Choose an action below without touching your computer:",
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp
                )

                Button(
                    onClick = onSaveTake,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.PlayActive,
                        contentColor = Color(0xFF001F12)
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SAVE TAKE", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }

                Button(
                    onClick = onSaveAndNewTake,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.SelectedAccent,
                        contentColor = Color(0xFF041822)
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SAVE & NEW TAKE (#${takeNumber + 1})", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }

                Button(
                    onClick = onRetake,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.PhosphorAmber,
                        contentColor = Color(0xFF1A1100)
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("DELETE & RETAKE", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }

                Button(
                    onClick = onDeleteTake,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.MuteActive,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("DELETE TAKE", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }

                OutlinedButton(
                    onClick = onResumeRecording,
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = StudioColors.TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("RESUME RECORDING", color = StudioColors.TextPrimary, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = {},
        dismissButton = {}
    )
}
