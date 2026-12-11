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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.reamix.remote.ui.theme.BacklitConsoleButton
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.recessedGlassBezel
import java.util.Locale

/**
 * Analog Studio Console Channel Strip (SSL / Neve / API hardware aesthetic):
 * - Brushed gunmetal aluminum recessed channel module with engraved bevel seams
 * - Hardware OLED/Tape Scribble Strip (track color bar + CH XX silkscreen + FX/Send LEDs + nameplate)
 * - Knurled Analog Rotary Pan Potentiometer
 * - Illuminated SSL-style beveled M / S / R (or SEL) tactile pushbuttons
 * - Recessed hardware Input Patchbay Chip (highlights crimson when Record Armed)
 * - Long-throw 3D Concave Fader (Anodized Crimson Red on Master) + 20-segment LED Ladder VU Meter
 * - Smoked-glass dB readout window
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelStrip(
    track: ReaperTrack,
    showDbScale: Boolean,
    hapticEnabled: Boolean,
    stripWidth: Dp = if (track.isMaster) 98.dp else 92.dp,
    inputChipLabel: String? = null,
    onInputChipClick: () -> Unit = {},
    onAutomationClick: () -> Unit = {},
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
        track.isMaster -> StudioColors.MasterCapBody
        else -> Color(0xFF5A6577)
    }

    val accentBorder = when {
        isSelected -> StudioColors.SelectedAccent
        track.isMaster -> StudioColors.BrassTrim.copy(alpha = 0.72f)
        else -> null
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
            .brushedAluminumSurface(
                cornerRadius = 6.dp,
                topColor = if (track.isMaster) Color(0xFF2F333B) else StudioColors.ChassisHighlight,
                midColor = if (track.isMaster) StudioColors.MasterStrip else StudioColors.ChassisFaceplate,
                bottomColor = StudioColors.ChannelStrip,
                accentBorder = accentBorder
            )
            .padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Hardware Console Scribble Strip (tap = Track Inspector, long-press = Quick Context Menu)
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
                // Anodized top channel color strip with subtle gloss
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(trackColor, trackColor.copy(alpha = 0.78f))
                            )
                        )
                )

                // Silkscreen Channel Index (CH 01 / MASTER) + Backlit FX/Send micro LEDs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.16f)
                            else Color(0xFF1F2228)
                        )
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val chLabel = if (track.isMaster) {
                        "MASTER"
                    } else {
                        String.format(Locale.US, "CH %02d", track.index)
                    }
                    Text(
                        text = chLabel,
                        color = if (track.isMaster) StudioColors.LedAmber else StudioColors.TextSecondary,
                        fontSize = 8.5.sp,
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

                // Recessed OLED / Console Tape Scribble Nameplate
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .height(27.dp)
                        .recessedGlassBezel(
                            cornerRadius = 4.dp,
                            borderColor = if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.75f)
                            else StudioColors.Border.copy(alpha = 0.85f)
                        )
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = track.name,
                        color = if (isSelected) StudioColors.SelectedAccent else StudioColors.TextPrimary,
                        fontSize = 10.5.sp,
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

        Spacer(modifier = Modifier.height(3.dp))

        // Engraved silkscreen seam + Analog Rotary Pan Knob
        StripEngravedRule()
        Text(
            text = "PAN",
            color = StudioColors.TextMuted,
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        PanControl(
            pan = track.pan,
            hapticEnabled = hapticEnabled,
            onDragStart = onPanDragStart,
            onPanChange = onPanChange,
            onDragEnd = onPanDragEnd,
            onResetCenter = onPanResetCenter,
            barHeightDp = 38,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        // 3. Illuminated Beveled SSL-Style Console Pushbuttons (M / S / R or SEL)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            BacklitConsoleButton(
                label = "M",
                isActive = track.flags.isMuted,
                activeColor = StudioColors.MuteActive,
                onClick = { tapWithHaptic(onMuteToggle) },
                modifier = Modifier.weight(1f)
            )
            BacklitConsoleButton(
                label = "S",
                isActive = track.flags.isAnySoloed,
                activeColor = StudioColors.SoloActive,
                onClick = { tapWithHaptic(onSoloToggle) },
                modifier = Modifier.weight(1f)
            )
            if (track.isMaster) {
                BacklitConsoleButton(
                    label = "SEL",
                    isActive = track.flags.isSelected,
                    activeColor = StudioColors.SelectedAccent,
                    onClick = { tapWithHaptic(onSelectToggle) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                BacklitConsoleButton(
                    label = "R",
                    isActive = track.flags.isRecArmed,
                    activeColor = StudioColors.RecArmActive,
                    onClick = { tapWithHaptic(onRecArmToggle) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Backlit Hardware Automation Mode Button on EVERY strip (including Master Track 0)
        Spacer(modifier = Modifier.height(3.dp))
        val autoMode = track.automationMode
        val autoColor = AutomationColors.forTrackMode(autoMode)
        val autoLit = AutomationColors.isLitMode(autoMode)
        val autoShape = RoundedCornerShape(4.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .height(20.dp)
                .drawBehind {
                    if (autoLit) {
                        drawRoundRect(
                            color = autoColor.copy(alpha = 0.22f),
                            topLeft = Offset(-1.dp.toPx(), -1.dp.toPx()),
                            size = Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }
                .clip(autoShape)
                .background(
                    if (autoLit) {
                        Brush.verticalGradient(
                            colors = listOf(
                                autoColor.copy(alpha = 0.28f),
                                autoColor.copy(alpha = 0.14f),
                                Color(0xFF15181D)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF252930), Color(0xFF1B1E24))
                        )
                    }
                )
                .border(
                    width = if (autoLit) 1.dp else 0.8.dp,
                    color = if (autoLit) autoColor.copy(alpha = 0.9f) else StudioColors.Border,
                    shape = autoShape
                )
                .clickable { tapWithHaptic(onAutomationClick) }
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            HardwareLedDot(
                color = autoColor,
                isLit = autoLit,
                size = 5.5.dp
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = autoMode.shortLabel,
                color = if (autoLit) autoColor else StudioColors.TextSecondary,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        // Recessed Hardware Input Patch Chip on non-Master tracks (glows crimson when Record Armed)
        if (!track.isMaster) {
            Spacer(modifier = Modifier.height(4.dp))
            val isArmed = track.flags.isRecArmed
            val chipLabel = inputChipLabel ?: "INPUT"
            val chipBorder = when {
                isArmed -> StudioColors.RecArmActive.copy(alpha = 0.88f)
                inputChipLabel == "No Input" -> StudioColors.Border
                inputChipLabel != null -> StudioColors.SelectedAccent.copy(alpha = 0.55f)
                else -> StudioColors.Border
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
                    .recessedGlassBezel(cornerRadius = 4.dp, borderColor = chipBorder)
                    .then(
                        if (isArmed) Modifier.background(StudioColors.RecArmActive.copy(alpha = 0.18f))
                        else Modifier
                    )
                    .clickable { tapWithHaptic(onInputChipClick) }
                    .padding(horizontal = 4.dp, vertical = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chipLabel,
                    color = chipTextColor,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        StripEngravedRule()
        Spacer(modifier = Modifier.height(3.dp))

        // 4. Long-throw 3D Concave Console Fader + 20-Segment LED Ladder VU Meter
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
                accentColor = if (track.isMaster) StudioColors.MasterCapTop else StudioColors.SelectedAccent,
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
                    .width(13.dp)
                    .fillMaxHeight()
                    .padding(vertical = 3.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 5. Recessed Smoked-Glass Numeric dB Readout (tap to toggle track selection)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp)
                .recessedGlassBezel(
                    cornerRadius = 4.dp,
                    borderColor = if (isSelected) StudioColors.SelectedAccent.copy(alpha = 0.78f)
                    else StudioColors.Border
                )
                .clickable { tapWithHaptic(onSelectToggle) }
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            val dbText = AudioMath.formatDb(track.volume, includeUnit = true)
            val textColor = when {
                track.volume > 1.005f -> StudioColors.LedAmber
                track.volume <= 0.0001f -> StudioColors.TextMuted
                else -> StudioColors.TextPrimary
            }
            Text(
                text = dbText,
                color = textColor,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StripEngravedRule() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(StudioColors.OuterShadow.copy(alpha = 0.85f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.7.dp)
                .background(StudioColors.SurfaceHighlight.copy(alpha = 0.45f))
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
            .background(color.copy(alpha = 0.22f))
            .border(0.7.dp, color.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 3.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 7.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 9.sp
        )
    }
}
