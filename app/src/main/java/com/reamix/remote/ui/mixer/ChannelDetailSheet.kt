package com.reamix.remote.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.TrackAutomationMode
import com.reamix.remote.data.model.TrackFxItem
import com.reamix.remote.data.model.TrackSend
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface

/**
 * Upgraded Track Inspector Bottom Sheet:
 * - Bridge Status Pill (Bridge Active / Basic WebRC Mode)
 * - Rename Track field + Save
 * - Track Color picker (16 studio presets + Custom RGB/HSV + Random + Default)
 * - Track Plugins (FX) section (chain bypass toggle, live FX list with bypass/remove, + Add Plugin)
 * - Fine-Control Fader mode + Fine Pan + Track Sends
 * - Track Actions Footer: Insert After, Duplicate, Delete Track
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelDetailSheet(
    track: ReaperTrack,
    isBridgeOnline: Boolean,
    recordingInputDisplayName: String?,
    fxList: List<TrackFxItem>,
    isLoadingFx: Boolean,
    fxError: String?,
    sends: List<TrackSend>,
    isLoadingSends: Boolean,
    sendsError: String?,
    onDismiss: () -> Unit,
    onOpenBridgeSetup: () -> Unit,
    onOpenInputPicker: () -> Unit,
    onSetRecMonitor: (mode: Int) -> Unit,
    onSelectAutomationMode: (TrackAutomationMode) -> Unit = {},
    onToggleSelect: () -> Unit,
    onRenameTrack: (String) -> Unit,
    onSelectHexColor: (String) -> Unit,
    onRandomColor: () -> Unit,
    onResetDefaultColor: () -> Unit,
    onToggleFxChainBypass: () -> Unit,
    onRefreshFxList: () -> Unit,
    onOpenAddPlugin: () -> Unit,
    onOpenPluginEditor: (fxIndex: Int) -> Unit,
    onTogglePluginEnabled: (fxIndex: Int) -> Unit,
    onRemovePlugin: (fxIndex: Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeDragEnd: (Float) -> Unit,
    onSetVolumeImmediate: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onPanDragEnd: (Float) -> Unit,
    onRefreshSends: () -> Unit,
    onSendVolumeChange: (sendIndex: Int, linearVol: Float) -> Unit,
    onSendVolumeDragEnd: (sendIndex: Int, linearVol: Float) -> Unit,
    onToggleSendMute: (sendIndex: Int) -> Unit,
    onInsertTrackAfter: () -> Unit,
    onDuplicateTrack: () -> Unit,
    onRequestDeleteTrack: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val trackColor = track.colorArgb?.let { Color(it) }
        ?: if (track.isMaster) StudioColors.SoloActive else StudioColors.SelectedAccent

    var renameInput by remember(track.index, track.name) { mutableStateOf(track.name) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioColors.ChannelStrip,
        contentColor = StudioColors.TextPrimary,
        dragHandle = null
    ) {
        ImmersiveWindowEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Brushed Rack Modal Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .brushedAluminumSurface(cornerRadius = 7.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RackHexScrew(size = 6.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(trackColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (track.isMaster) "MASTER BUS INSPECTOR" else "TRACK ${track.index} INSPECTOR",
                        color = StudioColors.LedAmber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = track.name,
                        color = StudioColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Select Track Toggle Chip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (track.flags.isSelected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                            else StudioColors.ElevatedSurface
                        )
                        .border(
                            1.dp,
                            if (track.flags.isSelected) StudioColors.SelectedAccent else StudioColors.Border,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable(onClick = onToggleSelect)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (track.flags.isSelected) "SELECTED" else "SELECT",
                        color = if (track.flags.isSelected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = StudioColors.TextSecondary
                    )
                }
            }

            // Bridge Status Indicator Pill + Track Flags Summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val bridgeColor = if (isBridgeOnline) StudioColors.Connected else StudioColors.SoloActive
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(bridgeColor.copy(alpha = 0.16f))
                        .border(1.dp, bridgeColor.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenBridgeSetup)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(bridgeColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isBridgeOnline) "Bridge Active" else "Basic WebRC Mode • Setup",
                        color = bridgeColor,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (track.flags.isFolder) StatusPill("FOLDER", StudioColors.SoloActive)
                if (track.flags.hasFx) StatusPill("FX", StudioColors.PlayActive)
                if (track.flags.isRecMonitorOn) StatusPill("MON ON", StudioColors.SelectedAccent)
                if (track.flags.isRecMonitorAuto) StatusPill("MON AUTO", StudioColors.SelectedAccent)
            }

            HorizontalDivider(color = StudioColors.Border)

            // Recording Input & Record Monitor Section (Non-Master tracks)
            if (!track.isMaster) {
                InspectorSection(title = "RECORDING INPUT & MONITOR") {
                    // Tappable Recording Input Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.ChannelStrip)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
                            .clickable(onClick = onOpenInputPicker)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Recording Input",
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recording Input",
                                color = StudioColors.TextSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = recordingInputDisplayName ?: if (isBridgeOnline) "Tap to select input" else "Requires ReaMix_Bridge.lua",
                                color = StudioColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Change Input",
                            tint = StudioColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Record Monitor (Off / On / Auto) Selector
                    val currentMonMode = when {
                        track.flags.isRecMonitorAuto -> 2
                        track.flags.isRecMonitorOn -> 1
                        else -> 0
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Monitor",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(58.dp)
                        )
                        listOf(0 to "Off", 1 to "On", 2 to "Auto").forEach { (mode, label) ->
                            val selected = currentMonMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                        else StudioColors.ChannelStrip
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) StudioColors.SelectedAccent else StudioColors.Border,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSetRecMonitor(mode) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Automation Mode Section (synchronized with channel strip button, available for Master & Tracks)
            InspectorSection(
                title = "AUTOMATION MODE",
                trailing = {
                    val activeColor = AutomationColors.forTrackMode(track.automationMode)
                    Text(
                        text = track.automationMode.displayName.uppercase(),
                        color = activeColor,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            ) {
                val modes = TrackAutomationMode.entries
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    modes.chunked(3).forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowModes.forEach { mode ->
                                val selected = track.automationMode == mode
                                val color = AutomationColors.forTrackMode(mode)
                                val isWrite = mode == TrackAutomationMode.WRITE
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (selected) color.copy(alpha = 0.24f) else StudioColors.ChannelStrip
                                        )
                                        .border(
                                            width = if (selected) 1.4.dp else 1.dp,
                                            color = when {
                                                selected -> color
                                                isWrite -> AutomationColors.WriteRed.copy(alpha = 0.55f)
                                                else -> StudioColors.Border
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onSelectAutomationMode(mode) }
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    HardwareLedDot(color = color, isLit = selected, size = 6.dp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = mode.shortLabel,
                                        color = if (selected) Color.White else color,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = track.automationMode.consoleHint,
                        color = StudioColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // Rename Track Section
            InspectorSection(title = "RENAME TRACK") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        singleLine = true,
                        placeholder = { Text("Track name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.SelectedAccent,
                            unfocusedBorderColor = StudioColors.Border,
                            focusedTextColor = StudioColors.TextPrimary,
                            unfocusedTextColor = StudioColors.TextPrimary,
                            cursorColor = StudioColors.SelectedAccent
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onRenameTrack(renameInput) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioColors.SelectedAccent,
                            contentColor = Color(0xFF001F24)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }
            }

            // Change Track Color Section
            InspectorSection(title = "TRACK COLOR") {
                TrackColorPickerSection(
                    currentColorArgb = track.colorArgb,
                    isBridgeOnline = isBridgeOnline,
                    onSelectHexColor = onSelectHexColor,
                    onRandomColor = onRandomColor,
                    onResetDefaultColor = onResetDefaultColor
                )
            }

            // Track Plugins (FX) Section
            InspectorSection(
                title = "TRACK PLUGINS (FX)",
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Native WebRC Master FX Chain Bypass Toggle
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (track.flags.hasFx) StudioColors.PlayActive.copy(alpha = 0.16f)
                                    else StudioColors.ChannelStrip
                                )
                                .border(
                                    1.dp,
                                    if (track.flags.hasFx) StudioColors.PlayActive.copy(alpha = 0.55f) else StudioColors.Border,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable(onClick = onToggleFxChainBypass)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = "Toggle FX Chain Bypass",
                                tint = if (track.flags.hasFx) StudioColors.PlayActive else StudioColors.TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Bypass",
                                color = if (track.flags.hasFx) StudioColors.PlayActive else StudioColors.TextSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isBridgeOnline) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh FX Chain",
                                tint = StudioColors.SelectedAccent,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(onClick = onRefreshFxList)
                            )
                        }
                    }
                }
            ) {
                when {
                    !isBridgeOnline -> {
                        Text(
                            text = "Load ReaMix_Bridge.lua in REAPER to inspect, add, toggle, and remove individual track plugins. Master FX chain bypass works natively above.",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    isLoadingFx -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = StudioColors.SelectedAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Loading FX chain...", color = StudioColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                    fxError != null -> {
                        Text(text = fxError, color = StudioColors.SoloActive, fontSize = 12.sp)
                    }
                    fxList.isEmpty() -> {
                        Text(
                            text = "No plugins loaded on this track.",
                            color = StudioColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            fxList.forEach { fx ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(StudioColors.ChannelStrip)
                                        .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                                        .clickable { onOpenPluginEditor(fx.index) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${fx.index + 1}.",
                                        color = StudioColors.TextMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.width(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fx.name,
                                            color = if (fx.isEnabled) StudioColors.TextPrimary else StudioColors.TextMuted,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Tap to edit parameters",
                                            color = StudioColors.SelectedAccent.copy(alpha = 0.8f),
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "Edit Plugin Parameters",
                                        tint = StudioColors.SelectedAccent,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .size(16.dp)
                                    )
                                    Switch(
                                        checked = fx.isEnabled,
                                        onCheckedChange = { onTogglePluginEnabled(fx.index) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFF00210E),
                                            checkedTrackColor = StudioColors.PlayActive,
                                            uncheckedThumbColor = StudioColors.TextSecondary,
                                            uncheckedTrackColor = StudioColors.ElevatedSurface
                                        )
                                    )
                                    IconButton(
                                        onClick = { onRemovePlugin(fx.index) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove plugin",
                                            tint = StudioColors.MuteActive.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onOpenAddPlugin,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.PlayActive.copy(alpha = 0.18f),
                        contentColor = StudioColors.PlayActive
                    ),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Plugin (FX)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }

            // Fine-Control Volume Section
            InspectorSection(
                title = "FINE-CONTROL FADER",
                trailing = {
                    Text(
                        text = AudioMath.formatDb(track.volume, includeUnit = true),
                        color = StudioColors.SelectedAccent,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            ) {
                val faderPos = AudioMath.linearToFaderPos(track.volume)
                Slider(
                    value = faderPos,
                    onValueChange = { pos -> onVolumeChange(AudioMath.faderPosToLinear(pos)) },
                    onValueChangeFinished = { onVolumeDragEnd(track.volume) },
                    colors = SliderDefaults.colors(
                        thumbColor = StudioColors.SelectedAccent,
                        activeTrackColor = StudioColors.SelectedAccent,
                        inactiveTrackColor = StudioColors.RecessedSlot
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionButton(
                        label = "-0.5 dB",
                        onClick = {
                            val currentDb = AudioMath.linearToDb(track.volume)
                            val nextDb = if (currentDb == Float.NEGATIVE_INFINITY) -60f else (currentDb - 0.5f)
                            onSetVolumeImmediate(AudioMath.dbToLinear(nextDb))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionButton(
                        label = "0.0 dB (Unity)",
                        highlighted = true,
                        onClick = { onSetVolumeImmediate(AudioMath.ZERO_DB_LINEAR) },
                        modifier = Modifier.weight(1.4f)
                    )
                    QuickActionButton(
                        label = "+0.5 dB",
                        onClick = {
                            val currentDb = AudioMath.linearToDb(track.volume)
                            val nextDb = if (currentDb == Float.NEGATIVE_INFINITY) -48f else (currentDb + 0.5f).coerceAtMost(12.04f)
                            onSetVolumeImmediate(AudioMath.dbToLinear(nextDb))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Fine Pan Control Section
            InspectorSection(
                title = "STEREO PAN",
                trailing = {
                    Text(
                        text = AudioMath.formatPanLabel(track.pan),
                        color = StudioColors.TextPrimary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            ) {
                Slider(
                    value = track.pan,
                    onValueChange = { onPanChange(it) },
                    onValueChangeFinished = { onPanDragEnd(track.pan) },
                    valueRange = -1f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioColors.TextPrimary,
                        activeTrackColor = StudioColors.SelectedAccent,
                        inactiveTrackColor = StudioColors.RecessedSlot
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionButton("L100", onClick = { onPanDragEnd(-1f) }, modifier = Modifier.weight(1f))
                    QuickActionButton("Center", highlighted = true, onClick = { onPanDragEnd(0f) }, modifier = Modifier.weight(1f))
                    QuickActionButton("R100", onClick = { onPanDragEnd(1f) }, modifier = Modifier.weight(1f))
                }
            }

            // Track Sends Inspector Section
            InspectorSection(
                title = "TRACK SENDS (${track.sendCount})",
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onRefreshSends)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Sends",
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Refresh",
                            color = StudioColors.SelectedAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            ) {
                when {
                    isLoadingSends -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = StudioColors.SelectedAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Fetching sends from REAPER...",
                                color = StudioColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    sendsError != null -> {
                        Text(text = sendsError, color = StudioColors.MuteActive, fontSize = 12.sp)
                    }
                    sends.isEmpty() -> {
                        Text(
                            text = "No routing sends configured on this track.",
                            color = StudioColors.TextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    else -> {
                        sends.forEach { send ->
                            SendRowItem(
                                send = send,
                                onVolumeChange = { vol -> onSendVolumeChange(send.sendIndex, vol) },
                                onVolumeDragEnd = { vol -> onSendVolumeDragEnd(send.sendIndex, vol) },
                                onToggleMute = { onToggleSendMute(send.sendIndex) }
                            )
                        }
                    }
                }
            }

            // Track Actions Footer (Non-master tracks)
            if (!track.isMaster) {
                HorizontalDivider(color = StudioColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onInsertTrackAfter,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = StudioColors.SelectedAccent, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Insert After", color = StudioColors.TextPrimary, fontSize = 11.5.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDuplicateTrack,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = StudioColors.TextSecondary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Duplicate", color = StudioColors.TextPrimary, fontSize = 11.5.sp, maxLines = 1)
                    }
                }

                Button(
                    onClick = onRequestDeleteTrack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.MuteActive,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Track #${track.index}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun InspectorSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.ElevatedSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = StudioColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun SendRowItem(
    send: TrackSend,
    onVolumeChange: (Float) -> Unit,
    onVolumeDragEnd: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(StudioColors.ChannelStrip)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Send ${send.sendIndex + 1}  \u2192  ${send.destTrackName}",
                color = StudioColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = AudioMath.formatDb(send.volume, includeUnit = true),
                color = if (send.isMuted) StudioColors.TextMuted else StudioColors.SelectedAccent,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (send.isMuted) StudioColors.MuteActive else StudioColors.ElevatedSurface)
                    .border(
                        1.dp,
                        if (send.isMuted) StudioColors.MuteActive else StudioColors.Border,
                        RoundedCornerShape(4.dp)
                    )
                    .clickable(onClick = onToggleMute)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (send.isMuted) "MUTED" else "M",
                    color = if (send.isMuted) Color.White else StudioColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Slider(
            value = AudioMath.linearToFaderPos(send.volume),
            onValueChange = { pos -> onVolumeChange(AudioMath.faderPosToLinear(pos)) },
            onValueChangeFinished = { onVolumeDragEnd(send.volume) },
            colors = SliderDefaults.colors(
                thumbColor = if (send.isMuted) StudioColors.TextMuted else StudioColors.SelectedAccent,
                activeTrackColor = if (send.isMuted) StudioColors.TextMuted else StudioColors.SelectedAccent,
                inactiveTrackColor = StudioColors.RecessedSlot
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (highlighted) StudioColors.SelectedAccent.copy(alpha = 0.16f)
                else StudioColors.ChannelStrip
            )
            .border(
                1.dp,
                if (highlighted) StudioColors.SelectedAccent.copy(alpha = 0.6f) else StudioColors.Border,
                RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (highlighted) StudioColors.SelectedAccent else StudioColors.TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
    }
}
