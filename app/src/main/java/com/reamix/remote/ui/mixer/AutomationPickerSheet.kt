package com.reamix.remote.ui.mixer

import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.reamix.remote.data.model.GlobalAutomationOverride
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.TrackAutomationMode
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface

/**
 * Analog Studio Console hardware LED color mappings for REAPER Track Automation Modes & Global Overrides.
 */
object AutomationColors {
    val TrimNeutral = Color(0xFF9EA4B0)
    val ReadGreen = Color(0xFF00E676)
    val TouchAmber = Color(0xFFFFB300)
    val WriteRed = Color(0xFFFF1744)
    val LatchPurple = Color(0xFFCE93D8)
    val LatchPreviewCyan = Color(0xFF29B6F6)
    val BypassGray = Color(0xFF90A4AE)

    fun forTrackMode(mode: TrackAutomationMode): Color = when (mode) {
        TrackAutomationMode.TRIM_READ -> TrimNeutral
        TrackAutomationMode.READ -> ReadGreen
        TrackAutomationMode.TOUCH -> TouchAmber
        TrackAutomationMode.WRITE -> WriteRed
        TrackAutomationMode.LATCH -> LatchPurple
        TrackAutomationMode.LATCH_PREVIEW -> LatchPreviewCyan
    }

    fun isLitMode(mode: TrackAutomationMode): Boolean = mode != TrackAutomationMode.TRIM_READ

    fun forGlobalOverride(override: GlobalAutomationOverride): Color = when (override) {
        GlobalAutomationOverride.OFF -> TrimNeutral
        GlobalAutomationOverride.TRIM_READ -> TrimNeutral
        GlobalAutomationOverride.READ -> ReadGreen
        GlobalAutomationOverride.TOUCH -> TouchAmber
        GlobalAutomationOverride.WRITE -> WriteRed
        GlobalAutomationOverride.LATCH -> LatchPurple
        GlobalAutomationOverride.LATCH_PREVIEW -> LatchPreviewCyan
        GlobalAutomationOverride.BYPASS_ALL -> BypassGray
    }
}

/**
 * Analog Rack Track Automation Mode Picker Dialog (SSL / Neve / API backlit hardware rows).
 * Highlights the active mode with its exact REAPER LED color and puts a clear caution frame on Write.
 */
@Composable
fun TrackAutomationPickerDialog(
    track: ReaperTrack,
    hapticEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelectMode: (TrackAutomationMode) -> Unit
) {
    val view = LocalView.current

    fun selectWithHaptic(mode: TrackAutomationMode) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        onSelectMode(mode)
    }

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveWindowEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 10.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Rack Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RackHexScrew(size = 7.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TRACK AUTOMATION MODE",
                        color = StudioColors.LedAmber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (track.isMaster) "MASTER BUS" else "Track #${track.index} • ${track.name}",
                        color = StudioColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Automation Picker",
                        tint = StudioColors.TextSecondary
                    )
                }
                RackHexScrew(size = 7.dp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrackAutomationMode.entries.forEach { mode ->
                    val isSelected = track.automationMode == mode
                    val modeColor = AutomationColors.forTrackMode(mode)
                    val isWrite = mode == TrackAutomationMode.WRITE

                    AutomationOptionRow(
                        shortLabel = mode.shortLabel,
                        title = mode.displayName,
                        hint = mode.consoleHint,
                        ledColor = modeColor,
                        isSelected = isSelected,
                        isCaution = isWrite,
                        onClick = { selectWithHaptic(mode) }
                    )
                }
            }
        }
    }
}

/**
 * Analog Rack Global Automation Override Picker Dialog (triggered from the top Meter Bridge `AUTO` key).
 */
@Composable
fun GlobalAutomationOverrideDialog(
    currentOverride: GlobalAutomationOverride,
    isBridgeOnline: Boolean,
    hapticEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelectOverride: (GlobalAutomationOverride) -> Unit
) {
    val view = LocalView.current

    fun selectWithHaptic(override: GlobalAutomationOverride) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        onSelectOverride(override)
    }

    Dialog(onDismissRequest = onDismiss) {
        ImmersiveWindowEffect()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 10.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RackHexScrew(size = 7.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GLOBAL AUTOMATION OVERRIDE",
                        color = StudioColors.LedAmber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Current: ${currentOverride.displayName}",
                        color = AutomationColors.forGlobalOverride(currentOverride),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Global Automation Override",
                        tint = StudioColors.TextSecondary
                    )
                }
                RackHexScrew(size = 7.dp)
            }

            if (!isBridgeOnline) {
                Text(
                    text = "Requires ReaMix_Bridge.lua v2.8 running in REAPER.",
                    color = StudioColors.SoloActive,
                    fontSize = 11.sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlobalAutomationOverride.entries.forEach { override ->
                    val isSelected = currentOverride == override
                    val modeColor = AutomationColors.forGlobalOverride(override)
                    val isWrite = override == GlobalAutomationOverride.WRITE

                    AutomationOptionRow(
                        shortLabel = override.shortLabel,
                        title = override.displayName,
                        hint = override.consoleHint,
                        ledColor = modeColor,
                        isSelected = isSelected,
                        isCaution = isWrite,
                        onClick = { selectWithHaptic(override) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AutomationOptionRow(
    shortLabel: String,
    title: String,
    hint: String,
    ledColor: Color,
    isSelected: Boolean,
    isCaution: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        isSelected -> ledColor
        isCaution -> AutomationColors.WriteRed.copy(alpha = 0.58f)
        else -> StudioColors.Border
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (isSelected) {
                    Brush.horizontalGradient(
                        colors = listOf(ledColor.copy(alpha = 0.24f), StudioColors.ChannelStrip)
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(StudioColors.ElevatedSurface, StudioColors.ChannelStrip)
                    )
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HardwareLedDot(
            color = ledColor,
            isLit = isSelected,
            size = 9.dp
        )

        Box(
            modifier = Modifier
                .width(44.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isSelected) ledColor else StudioColors.RecessedSlot)
                .border(1.dp, ledColor.copy(alpha = if (isSelected) 1f else 0.55f), RoundedCornerShape(4.dp))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = shortLabel,
                color = if (isSelected) Color(0xFF0A0B0E) else ledColor,
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    color = if (isSelected) Color.White else StudioColors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (isCaution) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Caution: Overwrites Automation",
                        tint = AutomationColors.WriteRed,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = hint,
                color = if (isCaution && !isSelected) AutomationColors.WriteRed.copy(alpha = 0.85f) else StudioColors.TextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
