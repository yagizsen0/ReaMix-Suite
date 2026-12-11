package com.reamix.remote.ui.mixer

import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reamix.remote.data.model.AudioInputChannel
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.InputsSnapshot
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.TrackInput
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.consoleEdgePadding

private enum class InputPickerTab(val label: String) {
    MONO("Mono"),
    STEREO("Stereo"),
    MIDI("MIDI"),
    NONE("None")
}

/**
 * Studio-dark Track Input Picker Dialog supporting Audio Mono, Audio Stereo (adjacent + optional overlapping pairs),
 * MIDI Device & Channel (All MIDI Inputs, Virtual MIDI Keyboard, hardware devices, All Ch + Ch 1..16), and None.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackInputPickerSheet(
    track: ReaperTrack,
    inputsSnapshot: InputsSnapshot,
    bridgeState: BridgeState,
    isLoading: Boolean,
    snackbarEvent: Pair<Long, String>?,
    hapticEnabled: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelectInput: (TrackInput) -> Unit,
    onSnackbarConsumed: () -> Unit,
    onOpenBridgeSetup: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp >= 640
    val view = LocalView.current

    val currentInput = inputsSnapshot.getTrackInput(track.index)
    val initialTab = remember(track.index) {
        when (currentInput) {
            is TrackInput.AudioMono -> InputPickerTab.MONO
            is TrackInput.AudioStereo -> InputPickerTab.STEREO
            is TrackInput.Midi -> InputPickerTab.MIDI
            TrackInput.None -> InputPickerTab.NONE
            null -> InputPickerTab.MONO
        }
    }

    var activeTab by remember(track.index) { mutableStateOf(initialTab) }
    var showOverlappingStereo by remember { mutableStateOf(false) }

    var selectedMidiDeviceId by remember(track.index, currentInput) {
        mutableIntStateOf((currentInput as? TrackInput.Midi)?.deviceId ?: TrackInput.MIDI_ALL_DEVICES)
    }
    var selectedMidiChannel by remember(track.index, currentInput) {
        mutableIntStateOf((currentInput as? TrackInput.Midi)?.channel ?: 0)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarEvent?.first) {
        val msg = snackbarEvent?.second
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            onSnackbarConsumed()
        }
    }

    fun triggerHaptic(action: () -> Unit) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    val trackColor = track.colorArgb?.let { Color(it) } ?: StudioColors.SelectedAccent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        ImmersiveWindowEffect()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consoleEdgePadding(includeIme = true)
                .padding(horizontal = if (isLandscape) 40.dp else 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = StudioColors.ChannelStrip,
                contentColor = StudioColors.TextPrimary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .fillMaxHeight(if (isLandscape) 0.94f else 0.88f)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Brushed Rack Patchbay Header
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
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(trackColor)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "TRACK #${track.index} RECORDING INPUT",
                                    color = StudioColors.LedAmber,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = track.name,
                                    color = StudioColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Active: ${currentInput?.toFullDisplayName(inputsSnapshot) ?: "Not loaded"}",
                                    color = StudioColors.SelectedAccent,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { triggerHaptic(onRefresh) }) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = StudioColors.SelectedAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Refresh Hardware Inputs",
                                        tint = StudioColors.SelectedAccent
                                    )
                                }
                            }

                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Input Picker",
                                    tint = StudioColors.TextSecondary
                                )
                            }
                        }

                        // Bridge Offline / Outdated Warning
                        if (!bridgeState.isOnline || bridgeState.isOutdated) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(StudioColors.SoloActive.copy(alpha = 0.16f))
                                    .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.72f), RoundedCornerShape(7.dp))
                                    .clickable(onClick = onOpenBridgeSetup)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Bridge Required",
                                    tint = StudioColors.SoloActive,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (!bridgeState.isOnline) {
                                        "ReaMix_Bridge.lua is offline. Tap to open Setup Guide."
                                    } else {
                                        "Outdated ReaMix_Bridge.lua detected in REAPER. Replace with v2.8 and restart REAPER."
                                    },
                                    color = StudioColors.SoloActive,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 2. Category Tabs (Segmented Control)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioColors.RecessedSlot)
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            InputPickerTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                            else Color.Transparent
                                        )
                                        .border(
                                            width = if (selected) 1.dp else 0.dp,
                                            color = if (selected) StudioColors.SelectedAccent else Color.Transparent,
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { triggerHaptic { activeTab = tab } }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = StudioColors.Border)

                        // 3. Scrollable Tab Content
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            when (activeTab) {
                                InputPickerTab.MONO -> {
                                    MonoAudioInputsTab(
                                        audioInputs = inputsSnapshot.audioInputs,
                                        currentInput = currentInput,
                                        onSelect = { chIdx ->
                                            triggerHaptic { onSelectInput(TrackInput.AudioMono(chIdx)) }
                                        }
                                    )
                                }

                                InputPickerTab.STEREO -> {
                                    StereoAudioInputsTab(
                                        audioInputs = inputsSnapshot.audioInputs,
                                        showOverlappingPairs = showOverlappingStereo,
                                        onToggleOverlapping = { showOverlappingStereo = it },
                                        currentInput = currentInput,
                                        onSelect = { firstCh ->
                                            triggerHaptic { onSelectInput(TrackInput.AudioStereo(firstCh)) }
                                        }
                                    )
                                }

                                InputPickerTab.MIDI -> {
                                    MidiInputsTab(
                                        inputsSnapshot = inputsSnapshot,
                                        selectedDeviceId = selectedMidiDeviceId,
                                        selectedChannel = selectedMidiChannel,
                                        currentInput = currentInput,
                                        onSelectDevice = { devId ->
                                            selectedMidiDeviceId = devId
                                            triggerHaptic {
                                                onSelectInput(TrackInput.Midi(devId, selectedMidiChannel))
                                            }
                                        },
                                        onSelectChannel = { ch ->
                                            selectedMidiChannel = ch
                                            triggerHaptic {
                                                onSelectInput(TrackInput.Midi(selectedMidiDeviceId, ch))
                                            }
                                        }
                                    )
                                }

                                InputPickerTab.NONE -> {
                                    NoneInputTab(
                                        isCurrentlyNone = currentInput == TrackInput.None,
                                        onDisableInput = {
                                            triggerHaptic { onSelectInput(TrackInput.None) }
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = StudioColors.ElevatedSurface,
                            contentColor = StudioColors.TextPrimary,
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonoAudioInputsTab(
    audioInputs: List<AudioInputChannel>,
    currentInput: TrackInput?,
    onSelect: (Int) -> Unit
) {
    if (audioInputs.isEmpty()) {
        EmptyInputsPlaceholder(
            text = "No hardware audio inputs detected. Check your REAPER audio device settings and tap Refresh."
        )
        return
    }

    audioInputs.forEach { channel ->
        val isActive = currentInput is TrackInput.AudioMono && currentInput.channelIndex == channel.index
        InputOptionRow(
            badge = "${channel.index + 1}",
            title = "${channel.index + 1} • ${channel.name}",
            subtitle = "Audio Mono (I_RECINPUT = ${channel.index})",
            icon = Icons.Default.Mic,
            isSelected = isActive,
            onClick = { onSelect(channel.index) }
        )
    }
}

@Composable
private fun StereoAudioInputsTab(
    audioInputs: List<AudioInputChannel>,
    showOverlappingPairs: Boolean,
    onToggleOverlapping: (Boolean) -> Unit,
    currentInput: TrackInput?,
    onSelect: (Int) -> Unit
) {
    if (audioInputs.size < 2) {
        EmptyInputsPlaceholder(
            text = "At least 2 hardware audio inputs are required for Stereo pairs. Tap Refresh if you recently connected an interface."
        )
        return
    }

    // Optional toggle to include overlapping odd-even pairs (2/3, 4/5, ...)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(StudioColors.ElevatedSurface)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Show overlapping pairs (2/3, 4/5...)",
                color = StudioColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Includes offset adjacent channel pairs",
                color = StudioColors.TextMuted,
                fontSize = 10.sp
            )
        }
        Switch(
            checked = showOverlappingPairs,
            onCheckedChange = onToggleOverlapping,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF001F24),
                checkedTrackColor = StudioColors.SelectedAccent,
                uncheckedThumbColor = StudioColors.TextSecondary,
                uncheckedTrackColor = StudioColors.ChannelStrip
            )
        )
    }

    val step = if (showOverlappingPairs) 1 else 2
    var i = 0
    while (i + 1 < audioInputs.size) {
        val left = audioInputs[i]
        val right = audioInputs[i + 1]
        val isActive = currentInput is TrackInput.AudioStereo && currentInput.firstChannelIndex == left.index
        val bitmask = TrackInput.AudioStereo(left.index).toBitmask()
        InputOptionRow(
            badge = "${left.index + 1}/${right.index + 1}",
            title = "${left.index + 1}/${right.index + 1} • ${left.name} / ${right.name}",
            subtitle = "Audio Stereo Pair (I_RECINPUT = $bitmask)",
            icon = Icons.Default.GraphicEq,
            isSelected = isActive,
            onClick = { onSelect(left.index) }
        )
        i += step
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MidiInputsTab(
    inputsSnapshot: InputsSnapshot,
    selectedDeviceId: Int,
    selectedChannel: Int,
    currentInput: TrackInput?,
    onSelectDevice: (Int) -> Unit,
    onSelectChannel: (Int) -> Unit
) {
    // 1. MIDI Channel Selector (All Channels + Ch 1..16)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.ElevatedSurface)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "MIDI CHANNEL",
                color = StudioColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (selectedChannel == 0) "All Channels" else "Channel $selectedChannel",
                color = StudioColors.SelectedAccent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            MidiChannelChip(
                label = "All Channels",
                selected = selectedChannel == 0,
                onClick = { onSelectChannel(0) }
            )
            for (ch in 1..16) {
                MidiChannelChip(
                    label = "Ch $ch",
                    selected = selectedChannel == ch,
                    onClick = { onSelectChannel(ch) }
                )
            }
        }
    }

    // 2. MIDI Devices List (All MIDI Inputs + Virtual MIDI Keyboard always at top)
    Text(
        text = "MIDI INPUT DEVICE",
        color = StudioColors.TextSecondary,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
    )

    val allMidiBitmask = TrackInput.Midi(TrackInput.MIDI_ALL_DEVICES, selectedChannel).toBitmask()
    InputOptionRow(
        badge = "ALL",
        title = "All MIDI Inputs",
        subtitle = "Receives from every enabled MIDI port (${if (selectedChannel == 0) "All Ch" else "Ch $selectedChannel"} • $allMidiBitmask)",
        icon = Icons.Default.Piano,
        isSelected = currentInput is TrackInput.Midi &&
            currentInput.deviceId == TrackInput.MIDI_ALL_DEVICES &&
            currentInput.channel == selectedChannel,
        isHighlighted = selectedDeviceId == TrackInput.MIDI_ALL_DEVICES,
        onClick = { onSelectDevice(TrackInput.MIDI_ALL_DEVICES) }
    )

    val vkbBitmask = TrackInput.Midi(TrackInput.MIDI_VIRTUAL_KEYBOARD, selectedChannel).toBitmask()
    InputOptionRow(
        badge = "VKB",
        title = "Virtual MIDI Keyboard",
        subtitle = "REAPER built-in virtual keyboard (${if (selectedChannel == 0) "All Ch" else "Ch $selectedChannel"} • $vkbBitmask)",
        icon = Icons.Default.Piano,
        isSelected = currentInput is TrackInput.Midi &&
            currentInput.deviceId == TrackInput.MIDI_VIRTUAL_KEYBOARD &&
            currentInput.channel == selectedChannel,
        isHighlighted = selectedDeviceId == TrackInput.MIDI_VIRTUAL_KEYBOARD,
        onClick = { onSelectDevice(TrackInput.MIDI_VIRTUAL_KEYBOARD) }
    )

    if (inputsSnapshot.midiInputs.isEmpty()) {
        Text(
            text = "No physical/OS MIDI input devices reported by REAPER. Enable MIDI devices in REAPER Preferences > MIDI Devices and tap Refresh.",
            color = StudioColors.TextMuted,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        )
    } else {
        inputsSnapshot.midiInputs.forEach { dev ->
            val bitmask = TrackInput.Midi(dev.deviceId, selectedChannel).toBitmask()
            InputOptionRow(
                badge = "M${dev.deviceId + 1}",
                title = dev.name,
                subtitle = "MIDI Port #${dev.deviceId} (${if (selectedChannel == 0) "All Ch" else "Ch $selectedChannel"} • $bitmask)",
                icon = Icons.Default.Piano,
                isSelected = currentInput is TrackInput.Midi &&
                    currentInput.deviceId == dev.deviceId &&
                    currentInput.channel == selectedChannel,
                isHighlighted = selectedDeviceId == dev.deviceId,
                onClick = { onSelectDevice(dev.deviceId) }
            )
        }
    }
}

@Composable
private fun NoneInputTab(
    isCurrentlyNone: Boolean,
    onDisableInput: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.ElevatedSurface)
            .border(
                width = if (isCurrentlyNone) 1.5.dp else 1.dp,
                color = if (isCurrentlyNone) StudioColors.SelectedAccent else StudioColors.Border,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Block,
            contentDescription = "No Input",
            tint = if (isCurrentlyNone) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = if (isCurrentlyNone) "Track Input Is Currently Disabled" else "Disable Track Recording Input",
            color = StudioColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Sets REAPER I_RECINPUT = -1 so no audio or MIDI input is routed to this track.",
            color = StudioColors.TextSecondary,
            fontSize = 11.5.sp
        )
        Button(
            onClick = onDisableInput,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isCurrentlyNone) StudioColors.SelectedAccent.copy(alpha = 0.22f) else StudioColors.MuteActive,
                contentColor = if (isCurrentlyNone) StudioColors.SelectedAccent else Color.White
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isCurrentlyNone) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = if (isCurrentlyNone) "Input Disabled (None)" else "Disable Input (None)",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun InputOptionRow(
    badge: String,
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    isHighlighted: Boolean = false,
    onClick: () -> Unit
) {
    val borderColor = when {
        isSelected -> StudioColors.SelectedAccent
        isHighlighted -> StudioColors.SelectedAccent.copy(alpha = 0.45f)
        else -> StudioColors.Border
    }
    val bgColor = when {
        isSelected -> StudioColors.SelectedAccent.copy(alpha = 0.16f)
        else -> StudioColors.ElevatedSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(
                    if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.25f)
                    else StudioColors.RecessedSlot
                )
                .padding(horizontal = 7.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                color = if (isSelected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isSelected) Color.White else StudioColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = StudioColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Active Input",
                tint = StudioColors.SelectedAccent,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StudioColors.TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun MidiChannelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (selected) StudioColors.SelectedAccent.copy(alpha = 0.24f)
                else StudioColors.ChannelStrip
            )
            .border(
                width = 1.dp,
                color = if (selected) StudioColors.SelectedAccent else StudioColors.Border,
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun EmptyInputsPlaceholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.ElevatedSurface)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = StudioColors.TextSecondary,
            fontSize = 12.sp
        )
    }
}
