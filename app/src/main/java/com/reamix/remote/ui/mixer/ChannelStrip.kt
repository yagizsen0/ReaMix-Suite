package com.reamix.remote.ui.mixer

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.ui.components.ConsoleFader
import com.reamix.remote.ui.components.PanControl
import com.reamix.remote.ui.components.VuMeter
import com.reamix.remote.ui.theme.StudioColors

/**
 * Authentic studio console channel strip representing one REAPER track (or Master Track 0).
 * Tap header to open Track Inspector; long-press header for quick context menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelStrip(
    track: ReaperTrack,
    showDbScale: Boolean,
    hapticEnabled: Boolean,
    stripWidth: Dp = if (track.isMaster) 96.dp else 90.dp,
    inputChipLabel: String? = null,
    onInputChipClick: () -> Unit = {},
    onHeaderClick: () -> Unit,
    onFxBadgeClick: () -> Unit = onHeaderClick,
    onQuickRename: () -> Unit,
    onQuickChangeColor: () -> Unit,
    onQuickAddPlugin: () -> Unit,
    onDuplicateTrack: () -> Unit,
    onDeleteTrack: () -> Unit,
    onSelectToggle: () -> Unit,
    onMuteToggle: () -> Unit,
    onSoloToggle: () -> Unit,
    onRecArmToggle: () -> Unit,
    onVolumeDragStart: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeDragEnd: (Float) -> Unit,
    onVolumeResetUnity: () -> Unit,
    onPanDragStart: () -> Unit,
    onPanChange: (Float) -> Unit,
    onPanDragEnd: (Float) -> Unit,
    onPanResetCenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isSelected = track.flags.isSelected
    var menuExpanded by remember { mutableStateOf(false) }

    val trackColor = when {
        track.colorArgb != null -> Color(track.colorArgb)
        track.isMaster -> StudioColors.SoloActive
        else -> Color(0xFF4C5B73)
    }

    val panelBg = if (track.isMaster) Color(0xFF1F242E) else StudioColors.ChannelStrip
    val borderColor = when {
        isSelected -> StudioColors.SelectedAccent
        track.isMaster -> StudioColors.SoloActive.copy(alpha = 0.45f)
        else -> StudioColors.Border
    }

    fun tapWithHaptic(action: () -> Unit) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    Column(
        modifier = modifier
            .width(stripWidth)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(panelBg)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(6.dp)
            )
            .padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Top Track Color Bar + Track Number + Track Name (tap = Inspector, long-press = Context Menu)
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { tapWithHaptic(onHeaderClick) },
                        onLongClick = {
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            menuExpanded = true
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(trackColor)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.14f)
                            else StudioColors.ElevatedSurface.copy(alpha = 0.65f)
                        )
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (track.isMaster) "MST" else "#${track.index}",
                        color = if (track.isMaster) StudioColors.SoloActive else StudioColors.TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (track.flags.hasFx) {
                            MiniFlagBadge(
                                text = "FX",
                                color = StudioColors.PlayActive,
                                onClick = { tapWithHaptic(onFxBadgeClick) }
                            )
                        }
                        if (track.sendCount > 0) {
                            MiniFlagBadge(text = "S${track.sendCount}", color = StudioColors.SelectedAccent)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(StudioColors.RecessedSlot.copy(alpha = 0.65f))
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = track.name,
                        color = if (isSelected) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Long-press quick track context menu
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = StudioColors.ElevatedSurface
            ) {
                DropdownMenuItem(
                    text = { Text("Rename", color = StudioColors.TextPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onQuickRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Change Color", color = StudioColors.TextPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = StudioColors.SoloActive,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onQuickChangeColor()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add Plugin (FX)", color = StudioColors.TextPrimary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Extension,
                            contentDescription = null,
                            tint = StudioColors.PlayActive,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onQuickAddPlugin()
                    }
                )
                if (!track.isMaster) {
                    HorizontalDivider(color = StudioColors.Border)
                    DropdownMenuItem(
                        text = { Text("Duplicate Track", color = StudioColors.TextPrimary, fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = StudioColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDuplicateTrack()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Track", color = StudioColors.MuteActive, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = StudioColors.MuteActive,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteTrack()
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        // 2. Pan Control (with live label & double-tap center reset)
        PanControl(
            pan = track.pan,
            hapticEnabled = hapticEnabled,
            onDragStart = onPanDragStart,
            onPanChange = onPanChange,
            onDragEnd = onPanDragEnd,
            onResetCenter = onPanResetCenter,
            modifier = Modifier.padding(horizontal = 5.dp)
        )

        Spacer(modifier = Modifier.height(5.dp))

        // 3. Illuminated M / S / R Hardware Tactile Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            StripToggleButton(
                label = "M",
                isActive = track.flags.isMuted,
                activeColor = StudioColors.MuteActive,
                onClick = { tapWithHaptic(onMuteToggle) },
                modifier = Modifier.weight(1f)
            )
            StripToggleButton(
                label = "S",
                isActive = track.flags.isAnySoloed,
                activeColor = StudioColors.SoloActive,
                onClick = { tapWithHaptic(onSoloToggle) },
                modifier = Modifier.weight(1f)
            )
            if (track.isMaster) {
                StripToggleButton(
                    label = "SEL",
                    isActive = track.flags.isSelected,
                    activeColor = StudioColors.SelectedAccent,
                    onClick = { tapWithHaptic(onSelectToggle) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                StripToggleButton(
                    label = "R",
                    isActive = track.flags.isRecArmed,
                    activeColor = StudioColors.RecArmActive,
                    onClick = { tapWithHaptic(onRecArmToggle) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Compact tappable Recording Input Chip on non-Master tracks (highlighted when Record Armed)
        if (!track.isMaster) {
            Spacer(modifier = Modifier.height(4.dp))
            val isArmed = track.flags.isRecArmed
            val chipLabel = inputChipLabel ?: "Input"
            val chipBorder = when {
                isArmed -> StudioColors.RecArmActive.copy(alpha = 0.85f)
                inputChipLabel == "No Input" -> StudioColors.Border
                inputChipLabel != null -> StudioColors.SelectedAccent.copy(alpha = 0.45f)
                else -> StudioColors.Border
            }
            val chipBg = when {
                isArmed -> StudioColors.RecArmActive.copy(alpha = 0.16f)
                else -> StudioColors.RecessedSlot
            }
            val chipTextColor = when {
                isArmed -> Color(0xFFFFCDD2)
                inputChipLabel == "No Input" -> StudioColors.TextMuted
                inputChipLabel != null -> StudioColors.SelectedAccent
                else -> StudioColors.TextSecondary
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(chipBg)
                    .border(1.dp, chipBorder, RoundedCornerShape(4.dp))
                    .clickable { tapWithHaptic(onInputChipClick) }
                    .padding(horizontal = 4.dp, vertical = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chipLabel,
                    color = chipTextColor,
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. Long-throw Multi-Touch Fader + Vertical VU Meter side by side
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ConsoleFader(
                linearVolume = track.volume,
                showDbScale = showDbScale,
                hapticEnabled = hapticEnabled,
                isMaster = track.isMaster,
                accentColor = if (track.isMaster) StudioColors.SoloActive else StudioColors.SelectedAccent,
                onDragStart = onVolumeDragStart,
                onVolumeChange = onVolumeChange,
                onDragEnd = onVolumeDragEnd,
                onResetToUnity = onVolumeResetUnity,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )

            Spacer(modifier = Modifier.width(3.dp))

            VuMeter(
                meterPeakDb = track.meterPeakDb,
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        // 5. Live Numeric dB Readout (tap to toggle track selection)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.RecessedSlot)
                .border(
                    width = 1.dp,
                    color = if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.65f) else StudioColors.Border,
                    shape = RoundedCornerShape(4.dp)
                )
                .clickable { tapWithHaptic(onSelectToggle) }
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            val dbText = AudioMath.formatDb(track.volume, includeUnit = true)
            val textColor = when {
                track.volume > 1.005f -> StudioColors.SoloActive
                track.volume <= 0.0001f -> StudioColors.TextMuted
                else -> StudioColors.TextPrimary
            }
            Text(
                text = dbText,
                color = textColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StripToggleButton(
    label: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isActive) activeColor else StudioColors.ElevatedSurface
    val borderColor = if (isActive) activeColor else StudioColors.Border
    val textColor = if (isActive) Color(0xFF0E1117) else StudioColors.TextSecondary

    Box(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = if (label.length > 1) 8.5.sp else 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniFlagBadge(
    text: String,
    color: Color,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(color.copy(alpha = 0.18f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 3.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            lineHeight = 9.sp
        )
    }
}
