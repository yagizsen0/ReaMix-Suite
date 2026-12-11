package com.reamix.remote.ui.mixer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.network.ReaperApiClient
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.recessedGlassBezel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Tempo (BPM) Control Sheet:
 * - Large digital BPM readout (+ time signature when Bridge active)
 * - Direct numeric BPM entry + Apply button (20.0 - 400.0 BPM via Bridge)
 * - Large tactile TAP TEMPO pad with pulse animation & haptic feedback
 * - Coarse & fine step nudge buttons (-10, -1, -0.1, +0.1, +1, +10)
 * - Quick Metronome toggle
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TempoControlSheet(
    displayBpm: Double?,
    bridgeState: BridgeState,
    isMetronomeEnabled: Boolean,
    hapticEnabled: Boolean,
    onDismiss: () -> Unit,
    onTapTempo: () -> Unit,
    onNudgeTempo: (actionId: String, deltaBpm: Double) -> Unit,
    onApplyExactBpm: (Double) -> Unit,
    onToggleMetronome: () -> Unit,
    onOpenBridgeSetup: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val pulseScale = remember { Animatable(1f) }
    val pulseGlow = remember { Animatable(0f) }

    var bpmInput by remember(displayBpm) {
        mutableStateOf(displayBpm?.let { String.format(Locale.US, "%.1f", it) } ?: "120.0")
    }

    fun triggerHaptic() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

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
            // Brushed Rack Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .brushedAluminumSurface(cornerRadius = 7.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RackHexScrew(size = 6.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TEMPO & CLICK CONTROL",
                        color = StudioColors.LedAmber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Project Tempo (BPM)",
                        color = StudioColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Quick Metronome Toggle inside Tempo Sheet
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (isMetronomeEnabled) StudioColors.SoloActive.copy(alpha = 0.22f)
                            else StudioColors.ElevatedSurface
                        )
                        .border(
                            1.dp,
                            if (isMetronomeEnabled) StudioColors.SoloActive else StudioColors.Border,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable {
                            triggerHaptic()
                            onToggleMetronome()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Metronome",
                        tint = if (isMetronomeEnabled) StudioColors.SoloActive else StudioColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isMetronomeEnabled) "CLICK ON" else "CLICK OFF",
                        color = if (isMetronomeEnabled) StudioColors.SoloActive else StudioColors.TextSecondary,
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

            // Large Recessed Smoked-Glass Digital BPM LED Readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .recessedGlassBezel(cornerRadius = 8.dp, borderColor = StudioColors.LedAmber.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (bridgeState.isOnline) "LIVE REAPER TEMPO" else "ESTIMATED / TAP TEMPO",
                        color = if (bridgeState.isOnline) StudioColors.Connected else StudioColors.TextMuted,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = displayBpm?.let { String.format(Locale.US, "%.2f", it) } ?: "---.--",
                            color = StudioColors.LedAmber,
                            fontSize = 34.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "BPM",
                            color = StudioColors.TextSecondary,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }

                if (bridgeState.isOnline && bridgeState.timeSigNum != null && bridgeState.timeSigDen != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "TIME SIG",
                            color = StudioColors.TextMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${bridgeState.timeSigNum}/${bridgeState.timeSigDen}",
                            color = StudioColors.TextPrimary,
                            fontSize = 22.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Large Tactile TAP TEMPO Pad with Pulse Animation
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .scale(pulseScale.value)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        StudioColors.SelectedAccent.copy(alpha = 0.15f + (pulseGlow.value * 0.25f))
                    )
                    .border(
                        width = 1.5.dp,
                        color = StudioColors.SelectedAccent.copy(alpha = 0.65f + (pulseGlow.value * 0.35f)),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        triggerHaptic()
                        onTapTempo()
                        scope.launch {
                            pulseScale.snapTo(0.96f)
                            pulseGlow.snapTo(1f)
                            launch { pulseScale.animateTo(1f, tween(160)) }
                            launch { pulseGlow.animateTo(0f, tween(280)) }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = StudioColors.SelectedAccent,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = "TAP TEMPO",
                            color = StudioColors.TextPrimary,
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Tap rhythmically to sync REAPER tempo",
                            color = StudioColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Fine and Coarse Step Nudge Buttons (-10, -1, -0.1, +0.1, +1, +10)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TempoNudgeKey("-10") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_MINUS_10, -10.0)
                }
                TempoNudgeKey("-1") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_MINUS_1, -1.0)
                }
                TempoNudgeKey("-0.1") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_MINUS_0_1, -0.1)
                }
                TempoNudgeKey("+0.1") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_PLUS_0_1, 0.1)
                }
                TempoNudgeKey("+1") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_PLUS_1, 1.0)
                }
                TempoNudgeKey("+10") {
                    triggerHaptic()
                    onNudgeTempo(ReaperApiClient.CMD_TEMPO_PLUS_10, 10.0)
                }
            }

            // Direct Numeric BPM Input + Apply (via Bridge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = bpmInput,
                    onValueChange = { raw ->
                        bpmInput = raw.filter { it.isDigit() || it == '.' }.take(6)
                    },
                    label = { Text("Direct BPM (20–400)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.SelectedAccent,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary,
                        focusedLabelColor = StudioColors.SelectedAccent,
                        unfocusedLabelColor = StudioColors.TextSecondary,
                        cursorColor = StudioColors.SelectedAccent
                    ),
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = {
                        triggerHaptic()
                        val parsed = bpmInput.toDoubleOrNull()
                        if (parsed != null) {
                            onApplyExactBpm(parsed)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.SelectedAccent,
                        contentColor = Color(0xFF001F24)
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Apply", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            if (!bridgeState.isOnline) {
                Text(
                    text = "Tap Tempo & step buttons work natively via WebRC. Load ReaMix_Bridge.lua to read exact live BPM and apply direct BPM values (tap here for setup).",
                    color = StudioColors.SoloActive,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = onOpenBridgeSetup)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TempoNudgeKey(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(40.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(StudioColors.ElevatedSurface)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = StudioColors.TextPrimary,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
