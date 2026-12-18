package com.reamix.remote.ui.deck

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Input
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.CustomDeckPad
import com.reamix.remote.data.model.DeckPadColor
import com.reamix.remote.data.model.DeckPadIcon
import com.reamix.remote.data.model.DeckPage
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.PresetReaperAction
import com.reamix.remote.data.model.PresetReaperActions
import com.reamix.remote.data.model.ReaperRecordMode
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.ui.theme.BacklitConsoleButton
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.WalnutWoodSideCheek
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.recessedGlassBezel
import com.reamix.remote.viewmodel.MixerUiState
import kotlin.math.floor

/**
 * Analog Studio Stream Deck & Solo Recording Booth Workspace (v2.3.0).
 *
 * - Landscape (`screenWidthDp >= 720`): Split layout with ~33% left Booth Tally / Armed Track /
 *   Stereo LED VU / Quick Faders column and ~67% right 4-column Illuminated Pad Matrix.
 * - Portrait (`screenWidthDp < 720`): Compact top Tally & Armed Track VU strip above a
 *   scrollable thumb-friendly 3-column Pad Matrix.
 */
@Composable
fun DeckScreen(
    uiState: MixerUiState,
    onSelectPage: (DeckPage) -> Unit,
    onSelectFocusedTrack: (Int?) -> Unit,
    onToggleWakeLock: () -> Unit,
    onToggleTrackRecArm: (Int) -> Unit,
    onSetTrackRecMonitor: (Int, Int) -> Unit,
    onOpenTrackInputPicker: (Int) -> Unit,
    onOpenTrackInspector: (Int) -> Unit,
    onVolumeDragStart: (Int) -> Unit,
    onVolumeChange: (Int, Float) -> Unit,
    onVolumeDragEnd: (Int, Float) -> Unit,
    onVolumeResetUnity: (Int) -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onPlayStopToggle: () -> Unit,
    onSaveRecordingTake: () -> Unit,
    onSaveAndNewTake: () -> Unit,
    onRetakeRecording: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMetronome: () -> Unit,
    onTogglePreRoll: () -> Unit,
    onCycleRecordMode: () -> Unit,
    onPrevMarker: () -> Unit,
    onAddMarkerHere: () -> Unit,
    onNextMarker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onGoToStart: () -> Unit,
    onTapTempo: () -> Unit,
    onOpenTempoSheet: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onOpenMarkersSheet: () -> Unit,
    onOpenGlobalAutomation: () -> Unit,
    onCycleRecStopBehavior: () -> Unit,
    onRunReaperAction: (actionIdOrName: String, toastMessage: String?, showUndo: Boolean) -> Unit,
    onSaveCustomPad: (CustomDeckPad) -> Unit,
    onResetCustomPads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp >= 720
    val view = LocalView.current
    val hapticEnabled = uiState.settings.hapticFeedback

    fun hapticTap() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    var isEditCustomMode by remember { mutableStateOf(false) }
    var editingPad by remember { mutableStateOf<CustomDeckPad?>(null) }
    var pendingConfirmPad by remember { mutableStateOf<CustomDeckPad?>(null) }
    var showDeleteTakeConfirm by remember { mutableStateOf(false) }
    var showQuickArmDialog by remember { mutableStateOf(false) }
    var showResetCustomConfirm by remember { mutableStateOf(false) }

    // Exit edit mode cleanly if user switches away from CUSTOM page
    LaunchedEffect(uiState.deckPage) {
        if (uiState.deckPage != DeckPage.CUSTOM) {
            isEditCustomMode = false
        }
    }

    val armedTracks = uiState.armedTracks
    val activeArmedTrack = uiState.deckActiveArmedTrack
    val masterTrack = uiState.masterTrack
    val nonMasterTracks = remember(uiState.tracks) { uiState.tracks.filterNot { it.isMaster } }
    val isRecording = uiState.transport.playState == PlayState.RECORDING ||
        uiState.transport.playState == PlayState.RECORD_PAUSED

    // Gentle pulse for REC tally & RECORD hero pad
    val infiniteTransition = rememberInfiniteTransition(label = "booth_rec_pulse")
    val recPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_pulse_alpha"
    )

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.Background)
    ) {
        WalnutWoodSideCheek(isLeft = true, width = 7.dp)

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // LEFT ~33%: Booth Tally + Armed Track + Stereo LED VU + Quick Faders
                BoothStatusColumn(
                    uiState = uiState,
                    activeArmedTrack = activeArmedTrack,
                    armedTracks = armedTracks,
                    masterTrack = masterTrack,
                    recPulseAlpha = recPulseAlpha,
                    compact = false,
                    onToggleWakeLock = { hapticTap(); onToggleWakeLock() },
                    onSelectFocusedTrack = { idx -> hapticTap(); onSelectFocusedTrack(idx) },
                    onOpenQuickArmDialog = { hapticTap(); showQuickArmDialog = true },
                    onToggleRecArm = { idx -> hapticTap(); onToggleTrackRecArm(idx) },
                    onSetRecMonitor = { idx, mode -> hapticTap(); onSetTrackRecMonitor(idx, mode) },
                    onOpenInputPicker = { idx -> hapticTap(); onOpenTrackInputPicker(idx) },
                    onVolumeDragStart = onVolumeDragStart,
                    onVolumeChange = onVolumeChange,
                    onVolumeDragEnd = onVolumeDragEnd,
                    onVolumeResetUnity = { idx -> hapticTap(); onVolumeResetUnity(idx) },
                    modifier = Modifier
                        .weight(0.34f)
                        .fillMaxHeight()
                )

                // Engraved metallic divider between booth telemetry and pad bay
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .fillMaxHeight()
                        .background(StudioColors.Border.copy(alpha = 0.7f))
                )

                // RIGHT ~66%: Illuminated Hardware Pad Matrix
                DeckPadBay(
                    uiState = uiState,
                    activeArmedTrack = activeArmedTrack,
                    isRecording = isRecording,
                    recPulseAlpha = recPulseAlpha,
                    isLandscape = true,
                    isEditCustomMode = isEditCustomMode,
                    onToggleEditCustomMode = { hapticTap(); isEditCustomMode = !isEditCustomMode },
                    onRequestResetCustomPads = { hapticTap(); showResetCustomConfirm = true },
                    onSelectPage = { p -> hapticTap(); onSelectPage(p) },
                    onHapticTap = { hapticTap() },
                    onRecord = onRecord,
                    onStop = onStop,
                    onPlayStopToggle = onPlayStopToggle,
                    onSaveRecordingTake = onSaveRecordingTake,
                    onSaveAndNewTake = onSaveAndNewTake,
                    onRetakeRecording = onRetakeRecording,
                    onToggleRepeat = onToggleRepeat,
                    onToggleMetronome = onToggleMetronome,
                    onTogglePreRoll = onTogglePreRoll,
                    onCycleRecordMode = onCycleRecordMode,
                    onRequestDeleteActiveTake = { showDeleteTakeConfirm = true },
                    onPrevMarker = onPrevMarker,
                    onAddMarkerHere = onAddMarkerHere,
                    onNextMarker = onNextMarker,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onGoToStart = onGoToStart,
                    onTapTempo = onTapTempo,
                    onOpenTempoSheet = onOpenTempoSheet,
                    onOpenAddTrack = onOpenAddTrack,
                    onOpenMarkersSheet = onOpenMarkersSheet,
                    onOpenGlobalAutomation = onOpenGlobalAutomation,
                    onCycleRecStopBehavior = onCycleRecStopBehavior,
                    onOpenTrackInspector = onOpenTrackInspector,
                    onRunReaperAction = onRunReaperAction,
                    onCustomPadClick = { pad ->
                        if (isEditCustomMode || !pad.isAssigned) {
                            editingPad = pad
                        } else if (pad.confirmBeforeTrigger) {
                            pendingConfirmPad = pad
                        } else {
                            onRunReaperAction(pad.actionId, "Triggered: ${pad.label}", false)
                        }
                    },
                    onCustomPadLongClick = { pad ->
                        hapticTap()
                        editingPad = pad
                    },
                    modifier = Modifier
                        .weight(0.66f)
                        .fillMaxHeight()
                )
            }
        } else {
            // Portrait: Compact Top Tally & Armed Track VU + Scrollable 3-Column Pad Matrix
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BoothStatusColumn(
                    uiState = uiState,
                    activeArmedTrack = activeArmedTrack,
                    armedTracks = armedTracks,
                    masterTrack = masterTrack,
                    recPulseAlpha = recPulseAlpha,
                    compact = true,
                    onToggleWakeLock = { hapticTap(); onToggleWakeLock() },
                    onSelectFocusedTrack = { idx -> hapticTap(); onSelectFocusedTrack(idx) },
                    onOpenQuickArmDialog = { hapticTap(); showQuickArmDialog = true },
                    onToggleRecArm = { idx -> hapticTap(); onToggleTrackRecArm(idx) },
                    onSetRecMonitor = { idx, mode -> hapticTap(); onSetTrackRecMonitor(idx, mode) },
                    onOpenInputPicker = { idx -> hapticTap(); onOpenTrackInputPicker(idx) },
                    onVolumeDragStart = onVolumeDragStart,
                    onVolumeChange = onVolumeChange,
                    onVolumeDragEnd = onVolumeDragEnd,
                    onVolumeResetUnity = { idx -> hapticTap(); onVolumeResetUnity(idx) },
                    modifier = Modifier.fillMaxWidth()
                )

                DeckPadBay(
                    uiState = uiState,
                    activeArmedTrack = activeArmedTrack,
                    isRecording = isRecording,
                    recPulseAlpha = recPulseAlpha,
                    isLandscape = false,
                    isEditCustomMode = isEditCustomMode,
                    onToggleEditCustomMode = { hapticTap(); isEditCustomMode = !isEditCustomMode },
                    onRequestResetCustomPads = { hapticTap(); showResetCustomConfirm = true },
                    onSelectPage = { p -> hapticTap(); onSelectPage(p) },
                    onHapticTap = { hapticTap() },
                    onRecord = onRecord,
                    onStop = onStop,
                    onPlayStopToggle = onPlayStopToggle,
                    onSaveRecordingTake = onSaveRecordingTake,
                    onSaveAndNewTake = onSaveAndNewTake,
                    onRetakeRecording = onRetakeRecording,
                    onToggleRepeat = onToggleRepeat,
                    onToggleMetronome = onToggleMetronome,
                    onTogglePreRoll = onTogglePreRoll,
                    onCycleRecordMode = onCycleRecordMode,
                    onRequestDeleteActiveTake = { showDeleteTakeConfirm = true },
                    onPrevMarker = onPrevMarker,
                    onAddMarkerHere = onAddMarkerHere,
                    onNextMarker = onNextMarker,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onGoToStart = onGoToStart,
                    onTapTempo = onTapTempo,
                    onOpenTempoSheet = onOpenTempoSheet,
                    onOpenAddTrack = onOpenAddTrack,
                    onOpenMarkersSheet = onOpenMarkersSheet,
                    onOpenGlobalAutomation = onOpenGlobalAutomation,
                    onCycleRecStopBehavior = onCycleRecStopBehavior,
                    onOpenTrackInspector = onOpenTrackInspector,
                    onRunReaperAction = onRunReaperAction,
                    onCustomPadClick = { pad ->
                        if (isEditCustomMode || !pad.isAssigned) {
                            editingPad = pad
                        } else if (pad.confirmBeforeTrigger) {
                            pendingConfirmPad = pad
                        } else {
                            onRunReaperAction(pad.actionId, "Triggered: ${pad.label}", false)
                        }
                    },
                    onCustomPadLongClick = { pad ->
                        hapticTap()
                        editingPad = pad
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }

        WalnutWoodSideCheek(isLeft = false, width = 7.dp)
    }

    // --- Quick Arm Track Picker Dialog ---
    if (showQuickArmDialog) {
        QuickArmTrackDialog(
            tracks = nonMasterTracks,
            onToggleArm = { idx ->
                hapticTap()
                onToggleTrackRecArm(idx)
                onSelectFocusedTrack(idx)
            },
            onDismiss = { showQuickArmDialog = false }
        )
    }

    // --- Delete Active Take Confirmation Dialog (REAPER 40129) ---
    if (showDeleteTakeConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteTakeConfirm = false },
            containerColor = StudioColors.ChannelStrip,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextPrimary,
            title = { Text("Delete Active Take?", fontWeight = FontWeight.Bold) },
            text = {
                ImmersiveWindowEffect()
                Text(
                    text = "Delete the currently active take on selected media items (REAPER action 40129)? You can still undo immediately after.",
                    color = StudioColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTakeConfirm = false
                        hapticTap()
                        onRunReaperAction("40129", "Active take deleted", true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.MuteActive,
                        contentColor = Color.White
                    )
                ) {
                    Text("DELETE TAKE", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteTakeConfirm = false }) {
                    Text("Cancel", color = StudioColors.TextSecondary)
                }
            }
        )
    }

    // --- Custom Pad Safety Confirmation Dialog ---
    pendingConfirmPad?.let { pad ->
        AlertDialog(
            onDismissRequest = { pendingConfirmPad = null },
            containerColor = StudioColors.ChannelStrip,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextPrimary,
            title = { Text("Run \"${pad.label}\"?", fontWeight = FontWeight.Bold) },
            text = {
                ImmersiveWindowEffect()
                Text(
                    text = "Trigger REAPER action ${pad.actionId}?",
                    color = StudioColors.TextSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmPad = null
                        hapticTap()
                        onRunReaperAction(pad.actionId, "Triggered: ${pad.label}", true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = deckAccentColor(pad.color),
                        contentColor = Color(0xFF0A0B0E)
                    )
                ) {
                    Text("TRIGGER", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmPad = null }) {
                    Text("Cancel", color = StudioColors.TextSecondary)
                }
            }
        )
    }

    // --- Reset Custom Pads Confirmation ---
    if (showResetCustomConfirm) {
        AlertDialog(
            onDismissRequest = { showResetCustomConfirm = false },
            containerColor = StudioColors.ChannelStrip,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextPrimary,
            title = { Text("Reset Custom Deck Pads?", fontWeight = FontWeight.Bold) },
            text = {
                ImmersiveWindowEffect()
                Text(
                    text = "Restore all 12 Custom Deck slots to their factory studio defaults?",
                    color = StudioColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetCustomConfirm = false
                        hapticTap()
                        onResetCustomPads()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.LedAmber,
                        contentColor = Color(0xFF141000)
                    )
                ) {
                    Text("RESET DEFAULTS", fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetCustomConfirm = false }) {
                    Text("Cancel", color = StudioColors.TextSecondary)
                }
            }
        )
    }

    // --- Analog Custom Pad Editor Dialog ---
    editingPad?.let { pad ->
        CustomDeckPadEditorDialog(
            pad = pad,
            onDismiss = { editingPad = null },
            onSave = { updated ->
                editingPad = null
                hapticTap()
                onSaveCustomPad(updated)
            }
        )
    }
}

// =====================================================================
//  BOOTH TALLY, ARMED TRACK STRIP, STEREO VU METER & QUICK FADERS
// =====================================================================

@Composable
private fun BoothStatusColumn(
    uiState: MixerUiState,
    activeArmedTrack: ReaperTrack?,
    armedTracks: List<ReaperTrack>,
    masterTrack: ReaperTrack?,
    recPulseAlpha: Float,
    compact: Boolean,
    onToggleWakeLock: () -> Unit,
    onSelectFocusedTrack: (Int?) -> Unit,
    onOpenQuickArmDialog: () -> Unit,
    onToggleRecArm: (Int) -> Unit,
    onSetRecMonitor: (Int, Int) -> Unit,
    onOpenInputPicker: (Int) -> Unit,
    onVolumeDragStart: (Int) -> Unit,
    onVolumeChange: (Int, Float) -> Unit,
    onVolumeDragEnd: (Int, Float) -> Unit,
    onVolumeResetUnity: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val playState = uiState.transport.playState
    val isRec = playState == PlayState.RECORDING
    val isRecPaused = playState == PlayState.RECORD_PAUSED
    val isPlaying = playState == PlayState.PLAYING
    val takeNum = uiState.activeTakeNumber

    val tallyText = when {
        isRec -> "● REC • TAKE #$takeNum"
        isRecPaused -> "● PAUSED • TAKE #$takeNum"
        isPlaying -> "▶ PLAY"
        playState == PlayState.PAUSED -> "❚❚ PAUSED"
        else -> "READY"
    }
    val tallyColor = when {
        isRec -> StudioColors.RecArmActive.copy(alpha = recPulseAlpha)
        isRecPaused -> StudioColors.LedAmber
        isPlaying -> StudioColors.PlayActive
        else -> StudioColors.TextSecondary
    }

    val scrollModifier = if (!compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
    var showArmedDropdown by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .brushedAluminumSurface(cornerRadius = 7.dp)
            .then(scrollModifier)
            .padding(if (compact) 7.dp else 9.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        // 1. Smoked-Glass Booth Tally LED Window + Wake Lock Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .recessedGlassBezel(
                    cornerRadius = 6.dp,
                    borderColor = if (isRec) StudioColors.RecArmActive.copy(alpha = recPulseAlpha) else StudioColors.Border
                )
                .padding(horizontal = 9.dp, vertical = if (compact) 6.dp else 8.dp)
        ) {
            if (compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HardwareLedDot(
                                color = when {
                                    isRec -> StudioColors.RecArmActive
                                    isRecPaused -> StudioColors.LedAmber
                                    isPlaying -> StudioColors.PlayActive
                                    else -> StudioColors.TextMuted
                                },
                                isLit = isRec || isRecPaused || isPlaying,
                                size = 7.dp
                            )
                            Text(
                                text = tallyText,
                                color = tallyColor,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = uiState.transport.formattedTime,
                            color = if (isRec) StudioColors.RecArmActive else StudioColors.LedAmber,
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        WakeLockPill(
                            enabled = uiState.deckWakeLockEnabled,
                            onClick = onToggleWakeLock
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${uiState.transport.formattedBarsBeats} • ${uiState.formattedBpmBadge}",
                            color = StudioColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RackHexScrew(size = 6.dp)
                            HardwareLedDot(
                                color = when {
                                    isRec -> StudioColors.RecArmActive
                                    isRecPaused -> StudioColors.LedAmber
                                    isPlaying -> StudioColors.PlayActive
                                    else -> StudioColors.TextMuted
                                },
                                isLit = isRec || isRecPaused || isPlaying,
                                size = 8.dp
                            )
                            Text(
                                text = tallyText,
                                color = tallyColor,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        WakeLockPill(
                            enabled = uiState.deckWakeLockEnabled,
                            onClick = onToggleWakeLock
                        )
                    }

                    Text(
                        text = uiState.transport.formattedTime,
                        color = if (isRec) StudioColors.RecArmActive else StudioColors.LedAmber,
                        fontSize = 23.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "BAR ${uiState.transport.formattedBarsBeats}",
                            color = StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = uiState.formattedBpmBadge,
                            color = StudioColors.SelectedAccent,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. Active Record-Armed Track Strip (or "No Track Armed — Tap to Arm")
        if (activeArmedTrack == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioColors.LedAmber.copy(alpha = 0.14f))
                    .border(1.dp, StudioColors.LedAmber.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenQuickArmDialog)
                    .padding(horizontal = 10.dp, vertical = if (compact) 7.dp else 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Arm track",
                    tint = StudioColors.LedAmber,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "No Track Armed — Tap to Arm",
                        color = StudioColors.LedAmber,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compact) {
                        Text(
                            text = "Select a track to monitor input & record",
                            color = StudioColors.TextSecondary,
                            fontSize = 9.5.sp
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = StudioColors.LedAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            val trackColor = activeArmedTrack.colorArgb?.let { Color(it) } ?: StudioColors.RecArmActive
            val inputLabel = uiState.inputsSnapshot
                .getTrackInput(activeArmedTrack.index)
                ?.toCompactChipLabel()
                ?: if (uiState.bridgeState.isOnline) "INPUT" else "IN (BRIDGE)"
            val monMode = when {
                activeArmedTrack.flags.isRecMonitorAuto -> 2
                activeArmedTrack.flags.isRecMonitorOn -> 1
                else -> 0
            }
            val monLabel = when (monMode) {
                1 -> "MON: ON"
                2 -> "MON: AUTO"
                else -> "MON: OFF"
            }
            val monColor = when (monMode) {
                1 -> StudioColors.PlayActive
                2 -> StudioColors.LedAmber
                else -> StudioColors.TextSecondary
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .recessedGlassBezel(cornerRadius = 6.dp, borderColor = trackColor.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Header row: Color strip + Track Name + Multi-Armed Switcher + Arm LED toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(trackColor)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    if (armedTracks.size > 1) {
                                        showArmedDropdown = true
                                    } else {
                                        onOpenQuickArmDialog()
                                    }
                                }
                                .padding(horizontal = 2.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "#${activeArmedTrack.index} ${activeArmedTrack.name}",
                                color = StudioColors.TextPrimary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (armedTracks.size > 1) {
                                Text(
                                    text = "(${armedTracks.size})",
                                    color = StudioColors.RecArmActive,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Switch armed track",
                                tint = StudioColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showArmedDropdown,
                            onDismissRequest = { showArmedDropdown = false },
                            modifier = Modifier.background(StudioColors.ElevatedSurface)
                        ) {
                            armedTracks.forEach { t ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "#${t.index} ${t.name}",
                                            color = if (t.index == activeArmedTrack.index) StudioColors.LedAmber else StudioColors.TextPrimary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    onClick = {
                                        showArmedDropdown = false
                                        onSelectFocusedTrack(t.index)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "+ Arm / Disarm Tracks...",
                                        color = StudioColors.SelectedAccent,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp
                                    )
                                },
                                onClick = {
                                    showArmedDropdown = false
                                    onOpenQuickArmDialog()
                                }
                            )
                        }
                    }

                    // Input Chip
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioColors.SelectedAccent.copy(alpha = 0.16f))
                            .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .clickable { onOpenInputPicker(activeArmedTrack.index) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Input,
                            contentDescription = "Track Input",
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = inputLabel,
                            color = StudioColors.SelectedAccent,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // Monitor Cycle Button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (monMode > 0) monColor.copy(alpha = 0.18f) else StudioColors.ElevatedSurface
                            )
                            .border(
                                1.dp,
                                if (monMode > 0) monColor.copy(alpha = 0.85f) else StudioColors.Border,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable {
                                val nextMon = (monMode + 1) % 3
                                onSetRecMonitor(activeArmedTrack.index, nextMon)
                            }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HardwareLedDot(color = monColor, isLit = monMode > 0, size = 5.5.dp)
                        Text(
                            text = monLabel,
                            color = monColor,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    BacklitConsoleButton(
                        label = "R",
                        isActive = true,
                        activeColor = StudioColors.RecArmActive,
                        onClick = { onToggleRecArm(activeArmedTrack.index) },
                        height = 22.dp,
                        modifier = Modifier.width(24.dp)
                    )
                }

                // Live Horizontal Stereo LED Input/Track VU Meter + Latching CLIP
                HorizontalStereoLedVuMeter(
                    peakDb = activeArmedTrack.meterPeakDb,
                    posDb = activeArmedTrack.meterPosDb,
                    label = "IN VU",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 18.dp else 22.dp)
                )
            }
        }

        // If no track is armed, still show Master Stereo LED VU in landscape so meters stay alive
        if (activeArmedTrack == null && masterTrack != null && !compact) {
            HorizontalStereoLedVuMeter(
                peakDb = masterTrack.meterPeakDb,
                posDb = masterTrack.meterPosDb,
                label = "MST VU",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            )
        }

        // 3. Compact Horizontal Analog Quick Faders (Armed Track + Master Headphone Level)
        if (compact) {
            // Portrait: compact side-by-side quick faders so pad grid keeps maximum height
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (activeArmedTrack != null) {
                    HorizontalQuickAnalogFader(
                        label = "ARM #${activeArmedTrack.index}",
                        linearVolume = activeArmedTrack.volume,
                        isMaster = false,
                        onDragStart = { onVolumeDragStart(activeArmedTrack.index) },
                        onVolumeChange = { vol -> onVolumeChange(activeArmedTrack.index, vol) },
                        onDragEnd = { vol -> onVolumeDragEnd(activeArmedTrack.index, vol) },
                        onDoubleTapReset = { onVolumeResetUnity(activeArmedTrack.index) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (masterTrack != null) {
                    HorizontalQuickAnalogFader(
                        label = "MASTER",
                        linearVolume = masterTrack.volume,
                        isMaster = true,
                        onDragStart = { onVolumeDragStart(masterTrack.index) },
                        onVolumeChange = { vol -> onVolumeChange(masterTrack.index, vol) },
                        onDragEnd = { vol -> onVolumeDragEnd(masterTrack.index, vol) },
                        onDoubleTapReset = { onVolumeResetUnity(masterTrack.index) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            // Landscape: stacked quick faders with crisp dB readouts
            if (activeArmedTrack != null) {
                HorizontalQuickAnalogFader(
                    label = "TRACK #${activeArmedTrack.index} LEVEL",
                    linearVolume = activeArmedTrack.volume,
                    isMaster = false,
                    onDragStart = { onVolumeDragStart(activeArmedTrack.index) },
                    onVolumeChange = { vol -> onVolumeChange(activeArmedTrack.index, vol) },
                    onDragEnd = { vol -> onVolumeDragEnd(activeArmedTrack.index, vol) },
                    onDoubleTapReset = { onVolumeResetUnity(activeArmedTrack.index) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (masterTrack != null) {
                HorizontalQuickAnalogFader(
                    label = "MASTER MONITOR",
                    linearVolume = masterTrack.volume,
                    isMaster = true,
                    onDragStart = { onVolumeDragStart(masterTrack.index) },
                    onVolumeChange = { vol -> onVolumeChange(masterTrack.index, vol) },
                    onDragEnd = { vol -> onVolumeDragEnd(masterTrack.index, vol) },
                    onDoubleTapReset = { onVolumeResetUnity(masterTrack.index) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WakeLockPill(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val accent = if (enabled) StudioColors.PlayActive else StudioColors.TextMuted
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (enabled) accent.copy(alpha = 0.16f) else StudioColors.ElevatedSurface)
            .border(1.dp, accent.copy(alpha = if (enabled) 0.75f else 0.45f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = if (enabled) Icons.Default.LightMode else Icons.Default.Bedtime,
            contentDescription = "Wake Lock",
            tint = accent,
            modifier = Modifier.size(10.dp)
        )
        Text(
            text = if (enabled) "WAKE" else "SLEEP",
            color = accent,
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

/**
 * 60fps Horizontal Stereo Segmented LED Ladder VU Meter with Peak Hold and Tap-to-Clear Latching CLIP.
 */
@Composable
private fun HorizontalStereoLedVuMeter(
    peakDb: Float,
    posDb: Float,
    label: String,
    modifier: Modifier = Modifier
) {
    val leftTarget = AudioMath.meterDbToNormalized(peakDb)
    val rightTarget = AudioMath.meterDbToNormalized(if (posDb > -140f) posDb else peakDb)
    val latestLeft by rememberUpdatedState(leftTarget)
    val latestRight by rememberUpdatedState(rightTarget)
    val latestPeakDb by rememberUpdatedState(peakDb)

    var dispL by remember { mutableFloatStateOf(0f) }
    var dispR by remember { mutableFloatStateOf(0f) }
    var holdL by remember { mutableFloatStateOf(0f) }
    var holdR by remember { mutableFloatStateOf(0f) }
    var holdTs by remember { mutableLongStateOf(0L) }
    var isClipping by remember { mutableStateOf(false) }

    LaunchedEffect(peakDb, posDb) {
        val now = System.currentTimeMillis()
        if (leftTarget >= dispL) dispL = leftTarget
        if (rightTarget >= dispR) dispR = rightTarget
        if (leftTarget >= holdL) {
            holdL = leftTarget
            holdTs = now
        }
        if (rightTarget >= holdR) {
            holdR = rightTarget
            holdTs = now
        }
        if (peakDb >= 0f || posDb >= 0f) {
            isClipping = true
        }
    }

    val needsAnim = dispL > 0.002f || dispR > 0.002f || holdL > 0.002f || holdR > 0.002f ||
        leftTarget > 0.002f || rightTarget > 0.002f
    LaunchedEffect(needsAnim) {
        if (!needsAnim) return@LaunchedEffect
        var lastNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
            lastNs = nowNs
            val now = System.currentTimeMillis()

            dispL = if (latestLeft > dispL) latestLeft else (dispL - dt * 0.55f).coerceAtLeast(latestLeft).coerceAtLeast(0f)
            dispR = if (latestRight > dispR) latestRight else (dispR - dt * 0.55f).coerceAtLeast(latestRight).coerceAtLeast(0f)

            if (latestLeft >= holdL) {
                holdL = latestLeft
                holdTs = now
            } else if (now - holdTs > 1000L) {
                holdL = (holdL - dt * 0.35f).coerceAtLeast(dispL).coerceAtLeast(0f)
            }
            if (latestRight >= holdR) {
                holdR = latestRight
                holdTs = now
            } else if (now - holdTs > 1000L) {
                holdR = (holdR - dt * 0.35f).coerceAtLeast(dispR).coerceAtLeast(0f)
            }
            if (latestPeakDb >= 0f) isClipping = true

            if (dispL <= 0.001f && dispR <= 0.001f && holdL <= 0.001f && holdR <= 0.001f &&
                latestLeft <= 0.001f && latestRight <= 0.001f
            ) {
                dispL = 0f; dispR = 0f; holdL = 0f; holdR = 0f
                break
            }
        }
    }

    Row(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    isClipping = false
                    holdL = dispL
                    holdR = dispR
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = StudioColors.TextMuted,
            fontSize = 8.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val w = size.width
            val h = size.height
            val segCount = 24
            val gapX = 1.5.dp.toPx()
            val gapY = 2.dp.toPx()
            val pad = 1.5.dp.toPx()

            drawRoundRect(
                color = StudioColors.RecessedSlot,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            drawRoundRect(
                color = StudioColors.Border.copy(alpha = 0.6f),
                topLeft = Offset(0.5f, 0.5f),
                size = Size(w - 1f, h - 1f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(0.8.dp.toPx())
            )

            val usableW = (w - pad * 2f).coerceAtLeast(1f)
            val segW = ((usableW - gapX * (segCount - 1)) / segCount).coerceAtLeast(1.2f)
            val rowH = ((h - pad * 2f - gapY) / 2f).coerceAtLeast(2f)

            val peakIdxL = if (holdL > 0.01f) floor(holdL.coerceIn(0f, 0.999f) * segCount).toInt() else -1
            val peakIdxR = if (holdR > 0.01f) floor(holdR.coerceIn(0f, 0.999f) * segCount).toInt() else -1

            for (row in 0..1) {
                val lvl = if (row == 0) dispL else dispR
                val pIdx = if (row == 0) peakIdxL else peakIdxR
                val y = pad + row * (rowH + gapY)
                for (i in 0 until segCount) {
                    val frac = (i + 1).toFloat() / segCount
                    val litColor = when {
                        frac > 0.88f -> StudioColors.MeterRed
                        frac > 0.72f -> StudioColors.MeterYellow
                        else -> StudioColors.MeterGreen
                    }
                    val offColor = when {
                        frac > 0.88f -> StudioColors.MeterRedOff
                        frac > 0.72f -> StudioColors.MeterYellowOff
                        else -> StudioColors.MeterGreenOff
                    }
                    val isLit = (lvl >= i.toFloat() / segCount && lvl > 0.005f) || i == pIdx
                    val x = pad + i * (segW + gapX)
                    drawRoundRect(
                        color = if (isLit) litColor else offColor,
                        topLeft = Offset(x, y),
                        size = Size(segW, rowH),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
        }

        // Latching CLIP badge (tap anywhere on meter to clear)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(if (isClipping) StudioColors.MeterRed else StudioColors.MeterRedOff)
                .border(
                    1.dp,
                    if (isClipping) StudioColors.MeterRed else StudioColors.Border.copy(alpha = 0.6f),
                    RoundedCornerShape(3.dp)
                )
                .padding(horizontal = 4.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "CLIP",
                color = if (isClipping) Color.White else StudioColors.TextMuted,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

/**
 * Compact horizontal analog studio fader using existing logarithmic `AudioMath` curves
 * and anti-jitter `onDragStart` / `onVolumeChange` / `onDragEnd` callbacks + double-tap 0 dB Unity reset.
 */
@Composable
private fun HorizontalQuickAnalogFader(
    label: String,
    linearVolume: Float,
    isMaster: Boolean,
    onDragStart: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDoubleTapReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val norm = AudioMath.linearToFaderPos(linearVolume).coerceIn(0f, 1f)
    val latestNorm by rememberUpdatedState(norm)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTapReset)

    var localNorm by remember { mutableFloatStateOf(norm) }
    var isDragging by remember { mutableStateOf(false) }

    val displayedNorm = if (isDragging) localNorm else norm
    val displayedLinear = if (isDragging) AudioMath.faderPosToLinear(localNorm) else linearVolume

    Column(
        modifier = modifier
            .recessedGlassBezel(cornerRadius = 5.dp)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (isMaster) StudioColors.MasterCapTop else StudioColors.TextSecondary,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = AudioMath.formatDb(AudioMath.linearToDb(displayedLinear)),
                color = if (isMaster) StudioColors.LedAmber else StudioColors.TextPrimary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { latestOnDoubleTap() }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            localNorm = latestNorm
                            latestOnDragStart()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val usableW = (size.width - 28f).coerceAtLeast(1f)
                            val next = (localNorm + dragAmount / usableW).coerceIn(0f, 1f)
                            localNorm = next
                            latestOnVolumeChange(AudioMath.faderPosToLinear(next))
                        },
                        onDragEnd = {
                            val finalLin = AudioMath.faderPosToLinear(localNorm)
                            isDragging = false
                            latestOnDragEnd(finalLin)
                        },
                        onDragCancel = {
                            val finalLin = AudioMath.faderPosToLinear(localNorm)
                            isDragging = false
                            latestOnDragEnd(finalLin)
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val capW = 24.dp.toPx()
            val trackStart = capW / 2f
            val trackEnd = (w - capW / 2f).coerceAtLeast(trackStart + 1f)
            val trackW = trackEnd - trackStart
            val centerY = h / 2f
            val slotH = 4.dp.toPx()

            // Dust slot
            drawRoundRect(
                color = Color(0xFF040507),
                topLeft = Offset(trackStart, centerY - slotH / 2f),
                size = Size(trackW, slotH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            // 0 dB Unity tick mark (~0.716)
            val unityX = trackStart + AudioMath.linearToFaderPos(AudioMath.ZERO_DB_LINEAR) * trackW
            drawLine(
                color = StudioColors.LedAmber.copy(alpha = 0.75f),
                start = Offset(unityX, 1.dp.toPx()),
                end = Offset(unityX, h - 1.dp.toPx()),
                strokeWidth = 1.2.dp.toPx()
            )

            // Active level fill bar
            val capCenterX = trackStart + displayedNorm * trackW
            drawRoundRect(
                color = if (isMaster) StudioColors.MasterCapBody.copy(alpha = 0.7f)
                else StudioColors.SelectedAccent.copy(alpha = 0.65f),
                topLeft = Offset(trackStart, centerY - slotH / 2f),
                size = Size((capCenterX - trackStart).coerceAtLeast(0f), slotH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            // Sculpted 3D fader cap
            val capLeft = (capCenterX - capW / 2f).coerceIn(0f, (w - capW).coerceAtLeast(0f))
            val capH = (h - 2.dp.toPx()).coerceAtLeast(10f)
            val capTop = (h - capH) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = if (isMaster) {
                        listOf(StudioColors.MasterCapTop, StudioColors.MasterCapBody, StudioColors.MasterCapShadow)
                    } else {
                        listOf(StudioColors.FaderCapTop, StudioColors.FaderCapBody, StudioColors.FaderCapShadow)
                    }
                ),
                topLeft = Offset(capLeft, capTop),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            // Center index line
            drawLine(
                color = Color.White.copy(alpha = 0.92f),
                start = Offset(capLeft + capW / 2f, capTop + 2.dp.toPx()),
                end = Offset(capLeft + capW / 2f, capTop + capH - 2.dp.toPx()),
                strokeWidth = 1.5.dp.toPx()
            )
        }
    }
}

// =====================================================================
//  ILLUMINATED HARDWARE PAD MATRIX (REC BOOTH / SESSION / CUSTOM)
// =====================================================================

@Composable
private fun DeckPadBay(
    uiState: MixerUiState,
    activeArmedTrack: ReaperTrack?,
    isRecording: Boolean,
    recPulseAlpha: Float,
    isLandscape: Boolean,
    isEditCustomMode: Boolean,
    onToggleEditCustomMode: () -> Unit,
    onRequestResetCustomPads: () -> Unit,
    onSelectPage: (DeckPage) -> Unit,
    onHapticTap: () -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onPlayStopToggle: () -> Unit,
    onSaveRecordingTake: () -> Unit,
    onSaveAndNewTake: () -> Unit,
    onRetakeRecording: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMetronome: () -> Unit,
    onTogglePreRoll: () -> Unit,
    onCycleRecordMode: () -> Unit,
    onRequestDeleteActiveTake: () -> Unit,
    onPrevMarker: () -> Unit,
    onAddMarkerHere: () -> Unit,
    onNextMarker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onGoToStart: () -> Unit,
    onTapTempo: () -> Unit,
    onOpenTempoSheet: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onOpenMarkersSheet: () -> Unit,
    onOpenGlobalAutomation: () -> Unit,
    onCycleRecStopBehavior: () -> Unit,
    onOpenTrackInspector: (Int) -> Unit,
    onRunReaperAction: (String, String?, Boolean) -> Unit,
    onCustomPadClick: (CustomDeckPad) -> Unit,
    onCustomPadLongClick: (CustomDeckPad) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Page Tabs Header Bar (REC BOOTH | SESSION | CUSTOM + Edit/Reset for CUSTOM)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 6.dp)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DeckPage.entries.forEach { page ->
                val selected = uiState.deckPage == page
                val accent = when (page) {
                    DeckPage.REC_BOOTH -> StudioColors.RecArmActive
                    DeckPage.SESSION -> StudioColors.LedAmber
                    DeckPage.CUSTOM -> StudioColors.SelectedAccent
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (selected) accent.copy(alpha = 0.22f) else StudioColors.RecessedSlot
                        )
                        .border(
                            1.dp,
                            if (selected) accent else StudioColors.Border.copy(alpha = 0.7f),
                            RoundedCornerShape(4.dp)
                        )
                        .clickable { onSelectPage(page) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    HardwareLedDot(color = accent, isLit = selected, size = 5.5.dp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = page.label,
                        color = if (selected) accent else StudioColors.TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (uiState.deckPage == DeckPage.CUSTOM) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isEditCustomMode) StudioColors.LedAmber.copy(alpha = 0.28f)
                            else StudioColors.ElevatedSurface
                        )
                        .border(
                            1.dp,
                            if (isEditCustomMode) StudioColors.LedAmber else StudioColors.Border,
                            RoundedCornerShape(4.dp)
                        )
                        .clickable(onClick = onToggleEditCustomMode)
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (isEditCustomMode) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = "Edit Pads",
                        tint = if (isEditCustomMode) StudioColors.LedAmber else StudioColors.TextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (isEditCustomMode) "DONE" else "EDIT",
                        color = if (isEditCustomMode) StudioColors.LedAmber else StudioColors.TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.ElevatedSurface)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(4.dp))
                        .clickable(onClick = onRequestResetCustomPads)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset Custom Pads",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // Page Content
        when (uiState.deckPage) {
            DeckPage.REC_BOOTH -> {
                RecBoothPadMatrix(
                    uiState = uiState,
                    isRecording = isRecording,
                    recPulseAlpha = recPulseAlpha,
                    isLandscape = isLandscape,
                    onHapticTap = onHapticTap,
                    onRecord = onRecord,
                    onStop = onStop,
                    onPlayStopToggle = onPlayStopToggle,
                    onSaveRecordingTake = onSaveRecordingTake,
                    onSaveAndNewTake = onSaveAndNewTake,
                    onRetakeRecording = onRetakeRecording,
                    onToggleRepeat = onToggleRepeat,
                    onToggleMetronome = onToggleMetronome,
                    onTogglePreRoll = onTogglePreRoll,
                    onCycleRecordMode = onCycleRecordMode,
                    onRequestDeleteActiveTake = onRequestDeleteActiveTake,
                    onPrevMarker = onPrevMarker,
                    onAddMarkerHere = onAddMarkerHere,
                    onNextMarker = onNextMarker,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onRunReaperAction = onRunReaperAction,
                    modifier = Modifier.weight(1f)
                )
            }

            DeckPage.SESSION -> {
                SessionPadMatrix(
                    uiState = uiState,
                    activeArmedTrack = activeArmedTrack,
                    isLandscape = isLandscape,
                    onHapticTap = onHapticTap,
                    onGoToStart = onGoToStart,
                    onTapTempo = onTapTempo,
                    onOpenTempoSheet = onOpenTempoSheet,
                    onOpenAddTrack = onOpenAddTrack,
                    onOpenMarkersSheet = onOpenMarkersSheet,
                    onOpenGlobalAutomation = onOpenGlobalAutomation,
                    onCycleRecStopBehavior = onCycleRecStopBehavior,
                    onOpenTrackInspector = onOpenTrackInspector,
                    onRunReaperAction = onRunReaperAction,
                    modifier = Modifier.weight(1f)
                )
            }

            DeckPage.CUSTOM -> {
                CustomPadMatrix(
                    pads = uiState.customDeckPads,
                    isLandscape = isLandscape,
                    isEditMode = isEditCustomMode,
                    onHapticTap = onHapticTap,
                    onPadClick = onCustomPadClick,
                    onPadLongClick = onCustomPadLongClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private data class DeckPadSpec(
    val id: String,
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector,
    val accent: Color,
    val isActive: Boolean = false,
    val pulseAlpha: Float = 1f,
    val onClick: () -> Unit
)

@Composable
private fun RecBoothPadMatrix(
    uiState: MixerUiState,
    isRecording: Boolean,
    recPulseAlpha: Float,
    isLandscape: Boolean,
    onHapticTap: () -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onPlayStopToggle: () -> Unit,
    onSaveRecordingTake: () -> Unit,
    onSaveAndNewTake: () -> Unit,
    onRetakeRecording: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleMetronome: () -> Unit,
    onTogglePreRoll: () -> Unit,
    onCycleRecordMode: () -> Unit,
    onRequestDeleteActiveTake: () -> Unit,
    onPrevMarker: () -> Unit,
    onAddMarkerHere: () -> Unit,
    onNextMarker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRunReaperAction: (String, String?, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val takeNum = uiState.activeTakeNumber
    val isPlaying = uiState.transport.playState == PlayState.PLAYING
    val recMode = uiState.bridgeState.recordMode

    val heroPads = listOf(
        DeckPadSpec(
            id = "hero_record",
            label = "RECORD",
            subtitle = if (isRecording) "TAKE #$takeNum" else "ARM & ROLL",
            icon = Icons.Default.FiberManualRecord,
            accent = StudioColors.RecArmActive,
            isActive = isRecording,
            pulseAlpha = if (isRecording) recPulseAlpha else 1f,
            onClick = { onHapticTap(); onRecord() }
        ),
        DeckPadSpec(
            id = "hero_stop_save",
            label = "STOP & SAVE",
            subtitle = "NO PC POPUP",
            icon = Icons.Default.Check,
            accent = StudioColors.PlayActive,
            isActive = isRecording,
            onClick = {
                onHapticTap()
                if (isRecording) onSaveRecordingTake() else onStop()
            }
        ),
        DeckPadSpec(
            id = "hero_new_take",
            label = "SAVE & NEW TAKE",
            subtitle = if (isRecording) "ROLL #${takeNum + 1}" else "STACK TAKE",
            icon = Icons.Default.Layers,
            accent = StudioColors.SelectedAccent,
            isActive = isRecording,
            onClick = { onHapticTap(); onSaveAndNewTake() }
        ),
        DeckPadSpec(
            id = "hero_retake",
            label = "DELETE & RETAKE",
            subtitle = "RESTART #$takeNum",
            icon = Icons.Default.Replay,
            accent = StudioColors.SoloActive,
            isActive = false,
            onClick = { onHapticTap(); onRetakeRecording() }
        )
    )

    val controlPads = listOf(
        DeckPadSpec(
            id = "play_stop",
            label = if (isPlaying) "STOP" else "PLAY / STOP",
            subtitle = if (isPlaying) "PLAYING" else "SPACE",
            icon = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
            accent = StudioColors.PlayActive,
            isActive = isPlaying,
            onClick = { onHapticTap(); onPlayStopToggle() }
        ),
        DeckPadSpec(
            id = "loop",
            label = "LOOP",
            subtitle = if (uiState.transport.isRepeatEnabled) "ON" else "OFF",
            icon = Icons.Default.Repeat,
            accent = StudioColors.SelectedAccent,
            isActive = uiState.transport.isRepeatEnabled,
            onClick = { onHapticTap(); onToggleRepeat() }
        ),
        DeckPadSpec(
            id = "metronome",
            label = "METRONOME",
            subtitle = if (uiState.effectiveMetronomeEnabled) "CLICK ON" else "OFF",
            icon = Icons.Default.Speed,
            accent = StudioColors.LedAmber,
            isActive = uiState.effectiveMetronomeEnabled,
            onClick = { onHapticTap(); onToggleMetronome() }
        ),
        DeckPadSpec(
            id = "preroll",
            label = "PRE-ROLL",
            subtitle = if (uiState.bridgeState.isPreRollRecOn) "REC ON" else "OFF",
            icon = Icons.Default.Timer,
            accent = StudioColors.SelectedAccent,
            isActive = uiState.bridgeState.isPreRollRecOn,
            onClick = { onHapticTap(); onTogglePreRoll() }
        ),
        DeckPadSpec(
            id = "rec_mode",
            label = "REC MODE",
            subtitle = recMode.shortLabel,
            icon = Icons.Default.GraphicEq,
            accent = StudioColors.LedAmber,
            isActive = recMode != ReaperRecordMode.NORMAL,
            onClick = { onHapticTap(); onCycleRecordMode() }
        ),
        DeckPadSpec(
            id = "prev_take",
            label = "PREV TAKE",
            subtitle = "COMPING",
            icon = Icons.Default.SkipPrevious,
            accent = StudioColors.SelectedAccent,
            onClick = { onHapticTap(); onRunReaperAction("40126", "Previous take selected", false) }
        ),
        DeckPadSpec(
            id = "next_take",
            label = "NEXT TAKE",
            subtitle = "COMPING",
            icon = Icons.Default.SkipNext,
            accent = StudioColors.SelectedAccent,
            onClick = { onHapticTap(); onRunReaperAction("40125", "Next take selected", false) }
        ),
        DeckPadSpec(
            id = "del_take",
            label = "DEL TAKE",
            subtitle = "CONFIRM",
            icon = Icons.Default.Delete,
            accent = StudioColors.MuteActive,
            onClick = { onHapticTap(); onRequestDeleteActiveTake() }
        ),
        DeckPadSpec(
            id = "prev_marker",
            label = "◀ MARKER",
            icon = Icons.Default.SkipPrevious,
            accent = StudioColors.TextPrimary,
            onClick = { onHapticTap(); onPrevMarker() }
        ),
        DeckPadSpec(
            id = "add_marker",
            label = "+ MARKER",
            icon = Icons.Default.BookmarkAdd,
            accent = StudioColors.PlayActive,
            onClick = { onHapticTap(); onAddMarkerHere() }
        ),
        DeckPadSpec(
            id = "next_marker",
            label = "MARKER ▶",
            icon = Icons.Default.SkipNext,
            accent = StudioColors.TextPrimary,
            onClick = { onHapticTap(); onNextMarker() }
        ),
        DeckPadSpec(
            id = "undo",
            label = "UNDO",
            icon = Icons.AutoMirrored.Filled.Undo,
            accent = StudioColors.LedAmber,
            onClick = { onHapticTap(); onUndo() }
        ),
        DeckPadSpec(
            id = "redo",
            label = "REDO",
            icon = Icons.AutoMirrored.Filled.Redo,
            accent = StudioColors.TextPrimary,
            onClick = { onHapticTap(); onRedo() }
        )
    )

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Hero Recording Row: 4-across in landscape, 2x2 in portrait for massive booth touch targets
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                heroPads.forEach { pad ->
                    StudioDeckPad(
                        label = pad.label,
                        subtitle = pad.subtitle,
                        icon = pad.icon,
                        accentColor = pad.accent,
                        isActive = pad.isActive,
                        isHero = true,
                        pulseAlpha = pad.pulseAlpha,
                        onClick = pad.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    heroPads.take(2).forEach { pad ->
                        StudioDeckPad(
                            label = pad.label,
                            subtitle = pad.subtitle,
                            icon = pad.icon,
                            accentColor = pad.accent,
                            isActive = pad.isActive,
                            isHero = true,
                            pulseAlpha = pad.pulseAlpha,
                            onClick = pad.onClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(72.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    heroPads.drop(2).forEach { pad ->
                        StudioDeckPad(
                            label = pad.label,
                            subtitle = pad.subtitle,
                            icon = pad.icon,
                            accentColor = pad.accent,
                            isActive = pad.isActive,
                            isHero = true,
                            pulseAlpha = pad.pulseAlpha,
                            onClick = pad.onClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(72.dp)
                        )
                    }
                }
            }
        }

        // Scrollable Control Pad Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isLandscape) 4 else 3),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            items(controlPads, key = { it.id }) { pad ->
                StudioDeckPad(
                    label = pad.label,
                    subtitle = pad.subtitle,
                    icon = pad.icon,
                    accentColor = pad.accent,
                    isActive = pad.isActive,
                    isHero = false,
                    onClick = pad.onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isLandscape) 66.dp else 72.dp)
                )
            }
        }
    }
}

@Composable
private fun SessionPadMatrix(
    uiState: MixerUiState,
    activeArmedTrack: ReaperTrack?,
    isLandscape: Boolean,
    onHapticTap: () -> Unit,
    onGoToStart: () -> Unit,
    onTapTempo: () -> Unit,
    onOpenTempoSheet: () -> Unit,
    onOpenAddTrack: () -> Unit,
    onOpenMarkersSheet: () -> Unit,
    onOpenGlobalAutomation: () -> Unit,
    onCycleRecStopBehavior: () -> Unit,
    onOpenTrackInspector: (Int) -> Unit,
    onRunReaperAction: (String, String?, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val anySoloed = uiState.tracks.any { !it.isMaster && it.flags.isAnySoloed }
    val anyMuted = uiState.tracks.any { !it.isMaster && it.flags.isMuted }
    val inspectTargetTrack = activeArmedTrack
        ?: uiState.tracks.firstOrNull { !it.isMaster && it.flags.isSelected }
        ?: uiState.tracks.firstOrNull { !it.isMaster }
        ?: uiState.masterTrack

    val sessionPads = listOf(
        DeckPadSpec(
            id = "save_project",
            label = "SAVE PROJECT",
            subtitle = "CTRL+S",
            icon = Icons.Default.Save,
            accent = StudioColors.PlayActive,
            onClick = { onHapticTap(); onRunReaperAction("40026", "Project saved", false) }
        ),
        DeckPadSpec(
            id = "go_to_start",
            label = "GO TO START",
            subtitle = "00:00.000",
            icon = Icons.Default.SkipPrevious,
            accent = StudioColors.SelectedAccent,
            onClick = { onHapticTap(); onGoToStart() }
        ),
        DeckPadSpec(
            id = "unsolo_all",
            label = "UN-SOLO ALL",
            subtitle = if (anySoloed) "SOLO ACTIVE" else "CLEAR",
            icon = Icons.Default.Headphones,
            accent = StudioColors.SoloActive,
            isActive = anySoloed,
            onClick = { onHapticTap(); onRunReaperAction("40340", "Unsoloed all tracks", true) }
        ),
        DeckPadSpec(
            id = "unmute_all",
            label = "UN-MUTE ALL",
            subtitle = if (anyMuted) "MUTE ACTIVE" else "CLEAR",
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            accent = StudioColors.MuteActive,
            isActive = anyMuted,
            onClick = { onHapticTap(); onRunReaperAction("40339", "Unmuted all tracks", true) }
        ),
        DeckPadSpec(
            id = "add_track",
            label = "ADD TRACK",
            subtitle = "NEW STRIP",
            icon = Icons.Default.Add,
            accent = StudioColors.PlayActive,
            onClick = { onHapticTap(); onOpenAddTrack() }
        ),
        DeckPadSpec(
            id = "tap_tempo",
            label = "TAP TEMPO",
            subtitle = uiState.formattedBpmBadge,
            icon = Icons.Default.TouchApp,
            accent = StudioColors.LedAmber,
            isActive = uiState.estimatedTapBpm != null,
            onClick = { onHapticTap(); onTapTempo() }
        ),
        DeckPadSpec(
            id = "tempo_sheet",
            label = "TEMPO / BPM",
            subtitle = "EXACT SET",
            icon = Icons.Default.Speed,
            accent = StudioColors.SelectedAccent,
            onClick = { onHapticTap(); onOpenTempoSheet() }
        ),
        DeckPadSpec(
            id = "auto_override",
            label = "AUTO OVERRIDE",
            subtitle = uiState.bridgeState.globalAutomationOverride.shortLabel,
            icon = Icons.Default.AutoGraph,
            accent = StudioColors.LedAmber,
            isActive = uiState.bridgeState.globalAutomationOverride.isOverrideActive,
            onClick = { onHapticTap(); onOpenGlobalAutomation() }
        ),
        DeckPadSpec(
            id = "markers_sheet",
            label = "MARKERS",
            subtitle = "${uiState.markers.size + uiState.regions.size} ITEMS",
            icon = Icons.Default.Flag,
            accent = StudioColors.SelectedAccent,
            onClick = { onHapticTap(); onOpenMarkersSheet() }
        ),
        DeckPadSpec(
            id = "rec_stop_mode",
            label = "REC STOP MODE",
            subtitle = when (uiState.settings.recordingStopBehavior) {
                com.reamix.remote.data.model.RecordingStopBehavior.ASK_ON_PHONE -> "ASK PHONE"
                com.reamix.remote.data.model.RecordingStopBehavior.AUTO_SAVE -> "AUTO SAVE"
                com.reamix.remote.data.model.RecordingStopBehavior.REAPER_DEFAULT -> "PC PROMPT"
            },
            icon = Icons.Default.Settings,
            accent = StudioColors.LedAmber,
            onClick = { onHapticTap(); onCycleRecStopBehavior() }
        ),
        DeckPadSpec(
            id = "track_fx",
            label = "FX / INSPECT",
            subtitle = inspectTargetTrack?.let { if (it.isMaster) "MASTER" else "#${it.index} ${it.name}" } ?: "NONE",
            icon = Icons.Default.Tune,
            accent = StudioColors.SelectedAccent,
            onClick = {
                onHapticTap()
                inspectTargetTrack?.let { onOpenTrackInspector(it.index) }
            }
        ),
        DeckPadSpec(
            id = "split_cursor",
            label = "SPLIT CURSOR",
            subtitle = "ACTION 40757",
            icon = Icons.Default.ContentCut,
            accent = StudioColors.TextPrimary,
            onClick = { onHapticTap(); onRunReaperAction("40757", "Split items at cursor", true) }
        )
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 4 else 3),
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 4.dp)
    ) {
        items(sessionPads, key = { it.id }) { pad ->
            StudioDeckPad(
                label = pad.label,
                subtitle = pad.subtitle,
                icon = pad.icon,
                accentColor = pad.accent,
                isActive = pad.isActive,
                isHero = false,
                onClick = pad.onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 78.dp else 82.dp)
            )
        }
    }
}

@Composable
private fun CustomPadMatrix(
    pads: List<CustomDeckPad>,
    isLandscape: Boolean,
    isEditMode: Boolean,
    onHapticTap: () -> Unit,
    onPadClick: (CustomDeckPad) -> Unit,
    onPadLongClick: (CustomDeckPad) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = if (isEditMode) {
                "EDIT MODE — Tap any pad to edit Action ID, Icon, Label, or LED Color"
            } else {
                "Tap pad to run REAPER / SWS action  •  Long-press any pad to customize"
            },
            color = if (isEditMode) StudioColors.LedAmber else StudioColors.TextMuted,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isLandscape) 4 else 3),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            items(pads, key = { it.slotIndex }) { pad ->
                if (!pad.isAssigned) {
                    EmptyCustomDeckSlot(
                        slotIndex = pad.slotIndex,
                        isEditMode = isEditMode,
                        onClick = { onHapticTap(); onPadClick(pad) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isLandscape) 76.dp else 80.dp)
                    )
                } else {
                    StudioDeckPad(
                        label = pad.label,
                        subtitle = if (isEditMode) "EDIT • ${pad.actionId}" else pad.actionId,
                        icon = deckIconVector(pad.icon),
                        accentColor = deckAccentColor(pad.color),
                        isActive = isEditMode,
                        isHero = false,
                        showConfirmShield = pad.confirmBeforeTrigger,
                        showEditBadge = isEditMode,
                        onClick = { onHapticTap(); onPadClick(pad) },
                        onLongClick = { onPadLongClick(pad) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isLandscape) 76.dp else 80.dp)
                    )
                }
            }
        }
    }
}

/**
 * Tactile Beveled Stream Deck / Analog Console Illuminated Hardware Keycap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioDeckPad(
    label: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color,
    isActive: Boolean = false,
    isHero: Boolean = false,
    pulseAlpha: Float = 1f,
    showConfirmShield: Boolean = false,
    showEditBadge: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.955f else 1.0f,
        animationSpec = tween(durationMillis = 70),
        label = "pad_press_scale"
    )

    val effectiveAccent = accentColor.copy(alpha = pulseAlpha.coerceIn(0.35f, 1f))
    val shape = RoundedCornerShape(8.dp)
    val innerShape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .scale(pressScale)
            .drawBehind {
                if (isActive || isPressed) {
                    drawRoundRect(
                        color = effectiveAccent.copy(alpha = if (isHero) 0.34f else 0.24f),
                        topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF2B2F37),
                        Color(0xFF191C21),
                        Color(0xFF0E1014)
                    )
                )
            )
            .border(
                width = if (isActive || isHero) 1.3.dp else 1.dp,
                color = when {
                    isActive -> effectiveAccent
                    isHero -> effectiveAccent.copy(alpha = 0.65f)
                    else -> StudioColors.SurfaceHighlight.copy(alpha = 0.85f)
                },
                shape = shape
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(3.dp)
    ) {
        // Recessed illuminated keycap screen face
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(
                    Brush.verticalGradient(
                        colors = when {
                            isActive -> listOf(
                                effectiveAccent.copy(alpha = 0.36f),
                                effectiveAccent.copy(alpha = 0.18f),
                                Color(0xFF101318)
                            )
                            isHero -> listOf(
                                effectiveAccent.copy(alpha = 0.20f),
                                Color(0xFF16191F),
                                Color(0xFF0E1014)
                            )
                            else -> listOf(
                                Color(0xFF22262E),
                                Color(0xFF16191E),
                                Color(0xFF0F1115)
                            )
                        }
                    )
                )
                .border(
                    width = 0.8.dp,
                    color = if (isActive) effectiveAccent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.06f),
                    shape = innerShape
                )
                .padding(horizontal = 5.dp, vertical = 4.dp)
        ) {
            // Top-right Hardware LED jewel
            HardwareLedDot(
                color = effectiveAccent,
                isLit = isActive || isHero,
                size = if (isHero) 6.5.dp else 5.5.dp,
                modifier = Modifier.align(Alignment.TopEnd)
            )

            // Optional Top-left Confirm Shield or Edit indicator
            if (showEditBadge) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit",
                    tint = StudioColors.LedAmber,
                    modifier = Modifier
                        .size(11.dp)
                        .align(Alignment.TopStart)
                )
            } else if (showConfirmShield) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Confirmation required",
                    tint = StudioColors.LedAmber.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(10.dp)
                        .align(Alignment.TopStart)
                )
            }

            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive || isHero) effectiveAccent else accentColor.copy(alpha = 0.90f),
                    modifier = Modifier.size(if (isHero) 22.dp else 18.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (isActive) Color.White else StudioColors.TextPrimary,
                    fontSize = if (isHero) 10.sp else 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = if (isActive) effectiveAccent else StudioColors.TextSecondary,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCustomDeckSlot(
    slotIndex: Int,
    isEditMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isEditMode) StudioColors.LedAmber.copy(alpha = 0.7f) else StudioColors.Border.copy(alpha = 0.55f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.RecessedSlot.copy(alpha = 0.85f))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Assign pad",
                tint = if (isEditMode) StudioColors.LedAmber else StudioColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "+ ASSIGN",
                color = if (isEditMode) StudioColors.LedAmber else StudioColors.TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "SLOT ${slotIndex + 1}",
                color = StudioColors.TextMuted.copy(alpha = 0.7f),
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// =====================================================================
//  DIALOGS: QUICK ARM TRACK PICKER & CUSTOM PAD EDITOR
// =====================================================================

@Composable
private fun QuickArmTrackDialog(
    tracks: List<ReaperTrack>,
    onToggleArm: (Int) -> Unit,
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
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = StudioColors.RecArmActive,
                    modifier = Modifier.size(18.dp)
                )
                Text("Arm Track for Recording", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            ImmersiveWindowEffect()
            if (tracks.isEmpty()) {
                Text(
                    text = "No project tracks available yet.",
                    color = StudioColors.TextSecondary,
                    fontSize = 13.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(tracks, key = { it.index }) { track ->
                        val armed = track.flags.isRecArmed
                        val color = track.colorArgb?.let { Color(it) } ?: StudioColors.TextMuted
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (armed) StudioColors.RecArmActive.copy(alpha = 0.16f)
                                    else StudioColors.ElevatedSurface
                                )
                                .border(
                                    1.dp,
                                    if (armed) StudioColors.RecArmActive else StudioColors.Border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onToggleArm(track.index) }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(color)
                            )
                            Text(
                                text = "#${track.index} ${track.name}",
                                color = StudioColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            BacklitConsoleButton(
                                label = if (armed) "ARMED" else "ARM",
                                isActive = armed,
                                activeColor = StudioColors.RecArmActive,
                                onClick = { onToggleArm(track.index) },
                                height = 24.dp,
                                modifier = Modifier.width(56.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", color = StudioColors.SelectedAccent, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    )
}

@Composable
private fun CustomDeckPadEditorDialog(
    pad: CustomDeckPad,
    onDismiss: () -> Unit,
    onSave: (CustomDeckPad) -> Unit
) {
    var label by remember(pad) { mutableStateOf(pad.label) }
    var actionId by remember(pad) { mutableStateOf(pad.actionId) }
    var selectedIcon by remember(pad) { mutableStateOf(pad.icon) }
    var selectedColor by remember(pad) { mutableStateOf(pad.color) }
    var confirmBeforeTrigger by remember(pad) { mutableStateOf(pad.confirmBeforeTrigger) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var presetSearch by remember { mutableStateOf("") }

    val filteredPresets = remember(presetSearch) {
        val q = presetSearch.trim()
        if (q.isEmpty()) PresetReaperActions.ALL
        else PresetReaperActions.ALL.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true) ||
                it.actionId.contains(q, ignoreCase = true)
        }
    }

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
                HardwareLedDot(color = deckAccentColor(selectedColor), isLit = true, size = 9.dp)
                Text(
                    text = "Customize Pad #${pad.slotIndex + 1}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            ImmersiveWindowEffect()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Quick Preset Picker Toggle
                OutlinedButton(
                    onClick = { showPresetPicker = !showPresetPicker },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = StudioColors.SelectedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showPresetPicker) "HIDE PRESET ACTIONS" else "CHOOSE FROM ${PresetReaperActions.ALL.size} PRESET ACTIONS",
                        color = StudioColors.SelectedAccent,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showPresetPicker) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .recessedGlassBezel(cornerRadius = 6.dp)
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        OutlinedTextField(
                            value = presetSearch,
                            onValueChange = { presetSearch = it },
                            placeholder = { Text("Search action, category, or ID...", fontSize = 11.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StudioColors.SelectedAccent,
                                unfocusedBorderColor = StudioColors.Border,
                                focusedTextColor = StudioColors.TextPrimary,
                                unfocusedTextColor = StudioColors.TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredPresets.forEach { preset: PresetReaperAction ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(StudioColors.ElevatedSurface)
                                        .clickable {
                                            label = preset.shortLabel
                                            actionId = preset.actionId
                                            selectedIcon = preset.icon
                                            selectedColor = preset.color
                                            confirmBeforeTrigger = preset.destructive
                                            showPresetPicker = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = deckIconVector(preset.icon),
                                        contentDescription = null,
                                        tint = deckAccentColor(preset.color),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preset.title,
                                            color = StudioColors.TextPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${preset.category} • ID ${preset.actionId}",
                                            color = StudioColors.TextMuted,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Pad Label
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 22) label = it },
                    label = { Text("Pad Label", fontSize = 11.sp) },
                    placeholder = { Text("e.g. SAVE PROJECT", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // REAPER Action ID or Named SWS / Script ID
                OutlinedTextField(
                    value = actionId,
                    onValueChange = { if (it.length <= 80) actionId = it },
                    label = { Text("REAPER Action ID or _SWS_ / _RS Command", fontSize = 11.sp) },
                    placeholder = { Text("40026 or _SWS_UNSOLOALL", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // LED Accent Color Picker
                Text(
                    text = "LED ACCENT COLOR",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeckPadColor.entries.forEach { c ->
                        val col = deckAccentColor(c)
                        val active = c == selectedColor
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(col.copy(alpha = if (active) 1f else 0.45f))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) Color.White else StudioColors.Border,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = c },
                            contentAlignment = Alignment.Center
                        ) {
                            if (active) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = c.label,
                                    tint = Color(0xFF0A0B0E),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Studio Vector Icon Picker (6 per row x 3 rows = 18 icons)
                Text(
                    text = "KEYCAP ICON",
                    color = StudioColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                val iconRows = remember { DeckPadIcon.entries.chunked(6) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    iconRows.forEach { rowIcons ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowIcons.forEach { ic ->
                                val active = ic == selectedIcon
                                val accent = deckAccentColor(selectedColor)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            if (active) accent.copy(alpha = 0.25f) else StudioColors.ElevatedSurface
                                        )
                                        .border(
                                            1.dp,
                                            if (active) accent else StudioColors.Border,
                                            RoundedCornerShape(5.dp)
                                        )
                                        .clickable { selectedIcon = ic },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = deckIconVector(ic),
                                        contentDescription = ic.name,
                                        tint = if (active) accent else StudioColors.TextSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Confirm Before Trigger Safety Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .clickable { confirmBeforeTrigger = !confirmBeforeTrigger }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = confirmBeforeTrigger,
                        onCheckedChange = { confirmBeforeTrigger = it },
                        colors = CheckboxDefaults.colors(checkedColor = StudioColors.LedAmber)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Confirm before trigger (recommended for destructive actions)",
                        color = StudioColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        onSave(
                            CustomDeckPad(
                                slotIndex = pad.slotIndex,
                                label = "",
                                actionId = "",
                                icon = DeckPadIcon.BOLT,
                                color = DeckPadColor.CYAN,
                                confirmBeforeTrigger = false
                            )
                        )
                    }
                ) {
                    Text("CLEAR", color = StudioColors.MuteActive, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Button(
                    enabled = label.trim().isNotEmpty() && actionId.trim().isNotEmpty(),
                    onClick = {
                        onSave(
                            CustomDeckPad(
                                slotIndex = pad.slotIndex,
                                label = label.trim().uppercase(),
                                actionId = actionId.trim(),
                                icon = selectedIcon,
                                color = selectedColor,
                                confirmBeforeTrigger = confirmBeforeTrigger
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.SelectedAccent,
                        contentColor = Color(0xFF04151D)
                    )
                ) {
                    Text("SAVE PAD", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioColors.TextSecondary)
            }
        }
    )
}

private fun deckAccentColor(color: DeckPadColor): Color = when (color) {
    DeckPadColor.CRIMSON -> StudioColors.RecArmActive
    DeckPadColor.EMERALD -> StudioColors.PlayActive
    DeckPadColor.CYAN -> StudioColors.SelectedAccent
    DeckPadColor.AMBER -> StudioColors.LedAmber
    DeckPadColor.SILVER -> StudioColors.TextPrimary
    DeckPadColor.PURPLE -> Color(0xFFAB47BC)
}

private fun deckIconVector(icon: DeckPadIcon): ImageVector = when (icon) {
    DeckPadIcon.MIC -> Icons.Default.Mic
    DeckPadIcon.PLAY -> Icons.Default.PlayArrow
    DeckPadIcon.STOP -> Icons.Default.Stop
    DeckPadIcon.SCISSORS -> Icons.Default.ContentCut
    DeckPadIcon.SAVE -> Icons.Default.Save
    DeckPadIcon.STAR -> Icons.Default.Star
    DeckPadIcon.BOLT -> Icons.Default.Bolt
    DeckPadIcon.LOOP -> Icons.Default.Loop
    DeckPadIcon.LAYERS -> Icons.Default.Layers
    DeckPadIcon.FLAG -> Icons.Default.Flag
    DeckPadIcon.SLIDERS -> Icons.AutoMirrored.Filled.QueueMusic
    DeckPadIcon.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
    DeckPadIcon.TUNE -> Icons.Default.Tune
    DeckPadIcon.UNDO -> Icons.AutoMirrored.Filled.Undo
    DeckPadIcon.GRID -> Icons.Default.GridOn
    DeckPadIcon.ZOOM -> Icons.Default.ZoomOutMap
    DeckPadIcon.METRONOME -> Icons.Default.Speed
    DeckPadIcon.RENDER -> Icons.Default.Movie
}
