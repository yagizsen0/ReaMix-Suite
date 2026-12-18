package com.reamix.remote.ui.fx

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.DynamicsParam
import com.reamix.remote.data.model.EqBandMapper
import com.reamix.remote.data.model.EqFilterType
import com.reamix.remote.data.model.EqMath
import com.reamix.remote.data.model.EqQMode
import com.reamix.remote.data.model.EqShapeOption
import com.reamix.remote.data.model.FxParameter
import com.reamix.remote.data.model.FxPluginInfo
import com.reamix.remote.data.model.MappedEqBand
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.RtaData
import com.reamix.remote.data.model.RtaTapPosition
import com.reamix.remote.data.model.UniversalEqInfo
import com.reamix.remote.ui.theme.HardwareLedDot
import com.reamix.remote.ui.theme.ImmersiveWindowEffect
import com.reamix.remote.ui.theme.RackHexScrew
import com.reamix.remote.ui.theme.StudioColors
import com.reamix.remote.ui.theme.brushedAluminumSurface
import com.reamix.remote.ui.theme.consoleEdgePadding
import com.reamix.remote.ui.theme.recessedGlassBezel
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class FxEditorTab {
    EQ_GRAPH,
    DYNAMICS_VISUALIZER,
    ALL_PARAMS
}

/**
 * Full Interactive Plugin (FX) Parameter Editor + Calibrated Parametric EQ Dialog.
 * Uses a full-bleed non-swipe-dismissable Dialog so vertical EQ/knob drags are NEVER hijacked
 * by a BottomSheet gesture detector. Explicit top-right Close (X) and Back key dismiss cleanly.
 */
@Composable
fun PluginEditorSheet(
    track: ReaperTrack?,
    fxInfo: FxPluginInfo,
    bridgeState: BridgeState,
    isLoading: Boolean,
    errorMessage: String?,
    snackbarEvent: Pair<Long, String>?,
    pinnedParamIndices: Set<Int>,
    hapticEnabled: Boolean,
    rtaData: RtaData? = null,
    rtaEnabled: Boolean = true,
    rtaTapPosition: RtaTapPosition = RtaTapPosition.POST,
    rtaTiltEnabled: Boolean = true,
    onToggleRta: () -> Unit = {},
    onToggleRtaPosition: () -> Unit = {},
    onToggleRtaTilt: () -> Unit = {},
    onDynamicsParamDragStart: (DynamicsParam) -> Unit = {},
    onDynamicsParamChange: (DynamicsParam, Double, String) -> Unit = { _, _, _ -> },
    onDynamicsParamDragEnd: (DynamicsParam, Double, String) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onSnackbarConsumed: () -> Unit,
    onOpenBridgeSetup: () -> Unit,
    onRefresh: () -> Unit,
    onToggleEnabled: () -> Unit,
    onNavigatePreset: (delta: Int) -> Unit,
    onParamDragStart: (paramIndex: Int) -> Unit,
    onParamChange: (paramIndex: Int, normalizedValue: Float, optimisticFormatted: String?) -> Unit,
    onParamDragEnd: (paramIndex: Int, finalNormalizedValue: Float, optimisticFormatted: String?) -> Unit,
    onReaEqBandDragStart: (bandIndex: Int) -> Unit,
    onReaEqBandChange: (bandIndex: Int, freqHz: Double?, gainDb: Double?, bwOct: Double?) -> Unit,
    onReaEqBandDragEnd: (bandIndex: Int, freqHz: Double?, gainDb: Double?, bwOct: Double?) -> Unit,
    onSetReaEqBandType: (bandIndex: Int, filterType: EqFilterType) -> Unit,
    onAddReaEqBand: (bandType: EqFilterType, freqHz: Double) -> Unit,
    onDeleteReaEqBand: (bandIndex: Int) -> Unit,
    onResetReaEqBand: (bandIndex: Int) -> Unit,
    onUniversalEqBandDragStart: (slot: Int) -> Unit = {},
    onUniversalEqBandChange: (slot: Int, freqHz: Double?, gainDb: Double?, qOrBw: Double?) -> Unit = { _, _, _, _ -> },
    onUniversalEqBandDragEnd: (slot: Int, freqHz: Double?, gainDb: Double?, qOrBw: Double?) -> Unit = { _, _, _, _ -> },
    onToggleUniversalEqBandEnabled: (slot: Int, enabled: Boolean) -> Unit = { _, _ -> },
    onSetUniversalEqBandShape: (slot: Int, shape: EqShapeOption) -> Unit = { _, _ -> },
    onAddUniversalEqBand: (freqHz: Double, filterType: EqFilterType) -> Unit = { _, _ -> },
    onDeleteUniversalEqBand: (slot: Int) -> Unit = {},
    onResetUniversalEqBand: (slot: Int) -> Unit = {},
    onSetNamedConfigParm: (parmName: String, value: String) -> Unit,
    onLoadMoreParams: () -> Unit,
    onTogglePinParam: (paramIndex: Int) -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp >= 640
    val view = LocalView.current
    val fxKey = "${fxInfo.trackIndex}_${fxInfo.fxIndex}_${fxInfo.name}"

    val eqBands = remember(fxInfo.name, fxInfo.parameters, fxInfo.reaEqBands, fxInfo.reaEqInfo, fxInfo.eqInfo) {
        EqBandMapper.extractBands(fxInfo)
    }
    val hasEqView = fxInfo.hasUnifiedEq || eqBands.isNotEmpty()
    val hasDynamicsView = !hasEqView && fxInfo.hasDynamicsVisualizer
    val hasCalibratedReaEq = fxInfo.isReaEq && fxInfo.reaEqInfo != null
    val hasUniversalEq = !hasCalibratedReaEq && fxInfo.eqInfo != null

    var activeTab by remember(fxInfo.trackIndex, fxInfo.fxIndex, hasEqView, hasDynamicsView) {
        mutableStateOf(
            when {
                hasEqView -> FxEditorTab.EQ_GRAPH
                hasDynamicsView -> FxEditorTab.DYNAMICS_VISUALIZER
                else -> FxEditorTab.ALL_PARAMS
            }
        )
    }
    var selectedBandIndex by remember(fxInfo.trackIndex, fxInfo.fxIndex) { mutableIntStateOf(0) }
    var maxGainScaleDb by remember(fxInfo.trackIndex, fxInfo.fxIndex) {
        mutableDoubleStateOf(EqMath.DEFAULT_MAX_GAIN_DB)
    }
    var paramSearchQuery by remember(fxInfo.trackIndex, fxInfo.fxIndex) { mutableStateOf("") }
    var showPinnedOnly by remember(fxInfo.trackIndex, fxInfo.fxIndex) { mutableStateOf(false) }

    LaunchedEffect(eqBands) {
        if (eqBands.isNotEmpty() && eqBands.none { it.bandIndex == selectedBandIndex }) {
            selectedBandIndex = eqBands.last().bandIndex
        }
        // Auto-expand vertical scale once if any active band exceeds ±12 dB (e.g. Pro-Q 4)
        val peakAbsGain = eqBands.filter { it.supportsGain }.maxOfOrNull { abs(it.gainDb) } ?: 0.0
        if (peakAbsGain > 18.5 && maxGainScaleDb < EqMath.SCALE_30_DB) {
            maxGainScaleDb = EqMath.SCALE_30_DB
        } else if (peakAbsGain > 12.5 && maxGainScaleDb < EqMath.SCALE_18_DB) {
            maxGainScaleDb = EqMath.SCALE_18_DB
        }
    }

    val trackColor = track?.colorArgb?.let { Color(it) } ?: StudioColors.SelectedAccent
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

    fun tapHaptic(action: () -> Unit) {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        action()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveWindowEffect()
        Surface(
            color = StudioColors.Background,
            contentColor = StudioColors.TextPrimary,
            modifier = Modifier
                .fillMaxSize()
                .consoleEdgePadding(includeIme = true)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                // 1. 19-Inch Outboard Rack Plugin Header Faceplate
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .brushedAluminumSurface(cornerRadius = 7.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RackHexScrew(size = 7.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(trackColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.let {
                                if (it.isMaster) "MASTER • FX ${fxInfo.fxIndex + 1}" else "TRACK #${it.index} ${it.name} • FX ${fxInfo.fxIndex + 1}"
                            } ?: "FX ${fxInfo.fxIndex + 1}",
                            color = StudioColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = fxInfo.name,
                            color = StudioColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Illuminated Enable / Bypass Toggle
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (fxInfo.isEnabled) StudioColors.PlayActive.copy(alpha = 0.2f)
                                else StudioColors.MuteActive.copy(alpha = 0.2f)
                            )
                            .border(
                                1.dp,
                                if (fxInfo.isEnabled) StudioColors.PlayActive else StudioColors.MuteActive,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { tapHaptic(onToggleEnabled) }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = "Toggle Plugin Bypass",
                            tint = if (fxInfo.isEnabled) StudioColors.PlayActive else StudioColors.MuteActive,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (fxInfo.isEnabled) "ON" else "BYPASS",
                            color = if (fxInfo.isEnabled) StudioColors.PlayActive else StudioColors.MuteActive,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = StudioColors.SelectedAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Plugin",
                                tint = StudioColors.SelectedAccent
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Plugin Editor",
                            tint = StudioColors.TextPrimary
                        )
                    }
                    RackHexScrew(size = 7.dp)
                }

                // 2. Preset Navigation Bar + View Switcher + Optional Compact Wet Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.RecessedSlot)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.ElevatedSurface)
                                .clickable { tapHaptic { onNavigatePreset(-1) } },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Previous Preset",
                                tint = StudioColors.TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = fxInfo.presetName.ifBlank { "No Preset / Default" },
                            color = StudioColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.ElevatedSurface)
                                .clickable { tapHaptic { onNavigatePreset(1) } },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Next Preset",
                                tint = StudioColors.TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    if (hasEqView || hasDynamicsView) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(StudioColors.RecessedSlot)
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
                                .padding(2.dp)
                        ) {
                            if (hasEqView) {
                                EditorTabChip(
                                    label = "EQ Graph",
                                    icon = Icons.Default.Equalizer,
                                    selected = activeTab == FxEditorTab.EQ_GRAPH,
                                    onClick = { activeTab = FxEditorTab.EQ_GRAPH }
                                )
                            } else if (hasDynamicsView) {
                                EditorTabChip(
                                    label = "Visualizer",
                                    icon = Icons.Default.Equalizer,
                                    selected = activeTab == FxEditorTab.DYNAMICS_VISUALIZER,
                                    onClick = { activeTab = FxEditorTab.DYNAMICS_VISUALIZER }
                                )
                            }
                            EditorTabChip(
                                label = "All Params",
                                icon = Icons.Default.Tune,
                                selected = activeTab == FxEditorTab.ALL_PARAMS,
                                onClick = { activeTab = FxEditorTab.ALL_PARAMS }
                            )
                        }
                    }
                }

                // Wet / Dry Mix Quick Slider
                fxInfo.wetParam?.let { wet ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.ElevatedSurface)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WET",
                            color = StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(34.dp)
                        )
                        Slider(
                            value = wet.normalizedValue,
                            onValueChange = { v ->
                                onParamChange(wet.index, v, "${(v * 100f).toInt()}%")
                            },
                            onValueChangeFinished = {
                                onParamDragEnd(wet.index, wet.normalizedValue, null)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = StudioColors.SelectedAccent,
                                activeTrackColor = StudioColors.SelectedAccent,
                                inactiveTrackColor = StudioColors.RecessedSlot
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                        )
                        Text(
                            text = wet.formattedValue.ifBlank { "${(wet.normalizedValue * 100f).toInt()}%" },
                            color = StudioColors.SelectedAccent,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(46.dp)
                        )
                    }
                }

                // Outdated ReaMix_Bridge.lua version warning bar (< 2.7 or missing "v")
                if (bridgeState.isOutdated) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.SoloActive.copy(alpha = 0.16f))
                            .border(1.dp, StudioColors.SoloActive.copy(alpha = 0.78f), RoundedCornerShape(7.dp))
                            .clickable(onClick = onOpenBridgeSetup)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Outdated Bridge Script",
                            tint = StudioColors.SoloActive,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Outdated ReaMix_Bridge.lua detected (${bridgeState.version ?: "legacy"}). Update to v2.11 in REAPER for Save & New Take, Studio Deck Actions, Accurate 4096-pt RTA & Safe FX Bypass.",
                            color = StudioColors.SoloActive,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.MuteActive.copy(alpha = 0.16f))
                            .border(1.dp, StudioColors.MuteActive.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            color = StudioColors.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // 3. Main Scrollable Workspace (Canvas + Controls never clipped in Landscape or Portrait)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTab == FxEditorTab.EQ_GRAPH && hasEqView) {
                        ParametricEqEditorContent(
                            fxKey = fxKey,
                            bands = eqBands,
                            eqInfo = fxInfo.eqInfo,
                            selectedBandIndex = selectedBandIndex,
                            maxGainScaleDb = maxGainScaleDb,
                            isReaEq = fxInfo.isReaEq,
                            useCalibratedPhysicalReaEq = hasCalibratedReaEq,
                            useUniversalEq = hasUniversalEq,
                            isLandscape = isLandscape,
                            hapticEnabled = hapticEnabled,
                            rtaData = rtaData,
                            rtaEnabled = rtaEnabled,
                            rtaTapPosition = rtaTapPosition,
                            rtaTiltEnabled = rtaTiltEnabled,
                            onToggleRta = onToggleRta,
                            onToggleRtaPosition = onToggleRtaPosition,
                            onToggleRtaTilt = onToggleRtaTilt,
                            onToggleGainScale = {
                                maxGainScaleDb = EqMath.nextGainScale(maxGainScaleDb)
                            },
                            onSelectBand = { selectedBandIndex = it },
                            onParamDragStart = onParamDragStart,
                            onParamChange = onParamChange,
                            onParamDragEnd = onParamDragEnd,
                            onReaEqBandDragStart = onReaEqBandDragStart,
                            onReaEqBandChange = onReaEqBandChange,
                            onReaEqBandDragEnd = onReaEqBandDragEnd,
                            onSetReaEqBandType = onSetReaEqBandType,
                            onAddReaEqBand = onAddReaEqBand,
                            onDeleteReaEqBand = onDeleteReaEqBand,
                            onResetReaEqBand = onResetReaEqBand,
                            onUniversalEqBandDragStart = onUniversalEqBandDragStart,
                            onUniversalEqBandChange = onUniversalEqBandChange,
                            onUniversalEqBandDragEnd = onUniversalEqBandDragEnd,
                            onToggleUniversalEqBandEnabled = onToggleUniversalEqBandEnabled,
                            onSetUniversalEqBandShape = onSetUniversalEqBandShape,
                            onAddUniversalEqBand = onAddUniversalEqBand,
                            onDeleteUniversalEqBand = onDeleteUniversalEqBand,
                            onResetUniversalEqBand = onResetUniversalEqBand,
                            onSetNamedConfigParm = onSetNamedConfigParm
                        )
                    } else if (activeTab == FxEditorTab.DYNAMICS_VISUALIZER && hasDynamicsView && fxInfo.dynamicsInfo != null) {
                        DynamicsVisualizerContent(
                            fxKey = fxKey,
                            dynamics = fxInfo.dynamicsInfo,
                            rtaData = rtaData,
                            fallbackPeakDb = track?.meterPeakDb ?: -60f,
                            isLandscape = isLandscape,
                            hapticEnabled = hapticEnabled,
                            onParamDragStart = onDynamicsParamDragStart,
                            onParamChange = onDynamicsParamChange,
                            onParamDragEnd = onDynamicsParamDragEnd
                        )
                    } else {
                        UniversalParamsGridContent(
                            fxInfo = fxInfo,
                            pinnedParamIndices = pinnedParamIndices,
                            searchQuery = paramSearchQuery,
                            onSearchQueryChange = { paramSearchQuery = it },
                            showPinnedOnly = showPinnedOnly,
                            onToggleShowPinnedOnly = { showPinnedOnly = !showPinnedOnly },
                            isLandscape = isLandscape,
                            isLoading = isLoading,
                            hapticEnabled = hapticEnabled,
                            onParamDragStart = onParamDragStart,
                            onParamChange = onParamChange,
                            onParamDragEnd = onParamDragEnd,
                            onTogglePinParam = onTogglePinParam,
                            onLoadMore = onLoadMoreParams
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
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

@Composable
private fun ParametricEqEditorContent(
    fxKey: String,
    bands: List<MappedEqBand>,
    eqInfo: UniversalEqInfo?,
    selectedBandIndex: Int,
    maxGainScaleDb: Double,
    isReaEq: Boolean,
    useCalibratedPhysicalReaEq: Boolean,
    useUniversalEq: Boolean,
    isLandscape: Boolean,
    hapticEnabled: Boolean,
    rtaData: RtaData?,
    rtaEnabled: Boolean,
    rtaTapPosition: RtaTapPosition,
    rtaTiltEnabled: Boolean,
    onToggleRta: () -> Unit,
    onToggleRtaPosition: () -> Unit,
    onToggleRtaTilt: () -> Unit,
    onToggleGainScale: () -> Unit,
    onSelectBand: (Int) -> Unit,
    onParamDragStart: (Int) -> Unit,
    onParamChange: (Int, Float, String?) -> Unit,
    onParamDragEnd: (Int, Float, String?) -> Unit,
    onReaEqBandDragStart: (Int) -> Unit,
    onReaEqBandChange: (Int, Double?, Double?, Double?) -> Unit,
    onReaEqBandDragEnd: (Int, Double?, Double?, Double?) -> Unit,
    onSetReaEqBandType: (Int, EqFilterType) -> Unit,
    onAddReaEqBand: (EqFilterType, Double) -> Unit,
    onDeleteReaEqBand: (Int) -> Unit,
    onResetReaEqBand: (Int) -> Unit,
    onUniversalEqBandDragStart: (Int) -> Unit,
    onUniversalEqBandChange: (Int, Double?, Double?, Double?) -> Unit,
    onUniversalEqBandDragEnd: (Int, Double?, Double?, Double?) -> Unit,
    onToggleUniversalEqBandEnabled: (Int, Boolean) -> Unit,
    onSetUniversalEqBandShape: (Int, EqShapeOption) -> Unit,
    onAddUniversalEqBand: (Double, EqFilterType) -> Unit,
    onDeleteUniversalEqBand: (Int) -> Unit,
    onResetUniversalEqBand: (Int) -> Unit,
    onSetNamedConfigParm: (String, String) -> Unit
) {
    val selectedBand = bands.firstOrNull { it.bandIndex == selectedBandIndex } ?: bands.firstOrNull()
    var addBandMenuExpanded by remember { mutableStateOf(false) }

    val canAddBand = isReaEq || (useUniversalEq && eqInfo?.canAddBand == true)
    val canDeleteBand = when {
        isReaEq -> bands.size > 1
        useUniversalEq -> eqInfo?.canDeleteBand == true && bands.isNotEmpty()
        else -> false
    }

    fun freqToNormFallback(band: MappedEqBand, hz: Double): Float =
        if (band.isReaEq) EqMath.reaEqFreqHzToNorm(hz, band.logScale) else EqMath.freqToNormalizedX(hz)

    fun gainToNormFallback(band: MappedEqBand, db: Double): Float =
        if (band.isReaEq) EqMath.gainDbToReaEqNorm(db, band.gainMaxRaw) else EqMath.gainDbToGenericNorm(db)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Real-Time Calibrated Frequency Response Canvas
        EqGraphCanvas(
            fxKey = fxKey,
            bands = bands,
            selectedBandIndex = selectedBand?.bandIndex ?: -1,
            maxGainDb = maxGainScaleDb,
            hapticEnabled = hapticEnabled,
            rtaData = rtaData,
            rtaEnabled = rtaEnabled,
            rtaTapPosition = rtaTapPosition,
            rtaTiltEnabled = rtaTiltEnabled,
            onToggleRta = onToggleRta,
            onToggleRtaPosition = onToggleRtaPosition,
            onToggleRtaTilt = onToggleRtaTilt,
            onToggleGainScale = onToggleGainScale,
            onSelectBand = onSelectBand,
            onBandDragStart = { band ->
                when {
                    useCalibratedPhysicalReaEq -> onReaEqBandDragStart(band.bandIndex)
                    useUniversalEq -> onUniversalEqBandDragStart(band.slot)
                    else -> {
                        onParamDragStart(band.freqParamIndex)
                        band.gainParamIndex?.let(onParamDragStart)
                    }
                }
            },
            onBandDrag = { band, freqHz, gainDb ->
                when {
                    useCalibratedPhysicalReaEq -> onReaEqBandChange(band.bandIndex, freqHz, gainDb, null)
                    useUniversalEq -> onUniversalEqBandChange(band.slot, freqHz, gainDb, null)
                    else -> {
                        onParamChange(band.freqParamIndex, freqToNormFallback(band, freqHz), EqMath.formatFreqHz(freqHz))
                        if (gainDb != null) {
                            band.gainParamIndex?.let { gIdx ->
                                onParamChange(gIdx, gainToNormFallback(band, gainDb), EqMath.formatGainDb(gainDb))
                            }
                        }
                    }
                }
            },
            onBandDragEnd = { band, freqHz, gainDb ->
                when {
                    useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(band.bandIndex, freqHz, gainDb, null)
                    useUniversalEq -> onUniversalEqBandDragEnd(band.slot, freqHz, gainDb, null)
                    else -> {
                        onParamDragEnd(band.freqParamIndex, freqToNormFallback(band, freqHz), EqMath.formatFreqHz(freqHz))
                        if (gainDb != null) {
                            band.gainParamIndex?.let { gIdx ->
                                onParamDragEnd(gIdx, gainToNormFallback(band, gainDb), EqMath.formatGainDb(gainDb))
                            }
                        }
                    }
                }
            },
            onBandDoubleTapResetGain = { band ->
                when {
                    useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(band.bandIndex, null, 0.0, null)
                    useUniversalEq -> onUniversalEqBandDragEnd(band.slot, null, 0.0, null)
                    else -> {
                        band.gainParamIndex?.let { gIdx ->
                            val unityNorm = if (band.isReaEq) EqMath.gainDbToReaEqNorm(0.0, band.gainMaxRaw) else 0.5f
                            onParamDragEnd(gIdx, unityNorm, "0.0 dB")
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 185.dp else 225.dp)
        )

        // Horizontally scrollable Band Selector Pills + Pinned "+ Add" button on the right (never clips in Portrait)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (bands.isEmpty()) {
                    Text(
                        text = "0 active bands",
                        color = StudioColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                } else {
                    bands.forEach { band ->
                        val isSelected = selectedBand != null && band.bandIndex == selectedBand.bandIndex
                        val bandColor = Color(band.colorArgb)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isSelected) bandColor.copy(alpha = 0.22f) else StudioColors.ElevatedSurface
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) bandColor else StudioColors.Border,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable { onSelectBand(band.bandIndex) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (band.isEnabled) bandColor else StudioColors.TextMuted)
                            )
                            Text(
                                text = "${band.slot} ${band.filterType.shortLabel}",
                                color = if (isSelected) Color.White else StudioColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Pinned "+ Add" button always visible on the right edge in Portrait & Landscape
            if (canAddBand) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(StudioColors.SelectedAccent.copy(alpha = 0.18f))
                            .border(1.dp, StudioColors.SelectedAccent.copy(alpha = 0.75f), RoundedCornerShape(7.dp))
                            .clickable { addBandMenuExpanded = true }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add EQ Band",
                            tint = StudioColors.SelectedAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Add",
                            color = StudioColors.SelectedAccent,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    DropdownMenu(
                        expanded = addBandMenuExpanded,
                        onDismissRequest = { addBandMenuExpanded = false },
                        containerColor = StudioColors.ElevatedSurface
                    ) {
                        val addTypes = if (isReaEq) {
                            EqFilterType.SELECTABLE_TYPES
                        } else {
                            listOf(
                                EqFilterType.BAND,
                                EqFilterType.LOW_SHELF,
                                EqFilterType.HIGH_SHELF,
                                EqFilterType.HIGH_PASS,
                                EqFilterType.LOW_PASS,
                                EqFilterType.NOTCH,
                                EqFilterType.BAND_PASS,
                                EqFilterType.TILT_SHELF
                            )
                        }
                        addTypes.forEach { filterType ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "+ ${filterType.displayName}",
                                        color = StudioColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                onClick = {
                                    addBandMenuExpanded = false
                                    val freq = EqMath.suggestNextBandFrequency(bands)
                                    if (isReaEq) {
                                        onAddReaEqBand(filterType, freq)
                                    } else {
                                        onAddUniversalEqBand(freq, filterType)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (selectedBand == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .brushedAluminumSurface(cornerRadius = 8.dp)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (canAddBand) {
                        "No active bands in this EQ yet. Tap + Add to create your first band."
                    } else {
                        "No editable EQ bands detected. Switch to All Params to inspect every parameter."
                    },
                    color = StudioColors.TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        // Selected Band Control Strip (19-inch Rack Panel: On/Off + Delete + Reset + Filter Types + Precision Sliders)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .brushedAluminumSurface(cornerRadius = 8.dp)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val bandColor = Color(selectedBand.colorArgb)
            val showBandActionsRow = isReaEq || useUniversalEq

            if (showBandActionsRow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val canToggleEnable = isReaEq || selectedBand.enableParamIndex != null
                    if (canToggleEnable) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (selectedBand.isEnabled) bandColor.copy(alpha = 0.22f)
                                    else StudioColors.ChannelStrip
                                )
                                .border(
                                    1.dp,
                                    if (selectedBand.isEnabled) bandColor else StudioColors.Border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    if (isReaEq) {
                                        val nextVal = if (selectedBand.isEnabled) "0" else "1"
                                        onSetNamedConfigParm("BANDENABLED${selectedBand.bandIndex}", nextVal)
                                    } else {
                                        onToggleUniversalEqBandEnabled(selectedBand.slot, !selectedBand.isEnabled)
                                    }
                                }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (selectedBand.isEnabled) "BAND ${selectedBand.slot} ON" else "BAND ${selectedBand.slot} OFF",
                                color = if (selectedBand.isEnabled) bandColor else StudioColors.TextMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = "BAND ${selectedBand.slot}",
                            color = bandColor,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Reset Band (0.0 dB, Unity Q/BW)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioColors.ChannelStrip)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                            .clickable {
                                if (isReaEq) {
                                    onResetReaEqBand(selectedBand.bandIndex)
                                } else {
                                    onResetUniversalEqBand(selectedBand.slot)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset Band",
                            tint = StudioColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Reset",
                            color = StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Delete Band Button (shown for ReaEQ & dynamic third-party EQs like Pro-Q 3/4)
                    if (isReaEq || eqInfo?.canDeleteBand == true) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (canDeleteBand) StudioColors.MuteActive.copy(alpha = 0.14f)
                                    else StudioColors.ChannelStrip
                                )
                                .border(
                                    1.dp,
                                    if (canDeleteBand) StudioColors.MuteActive.copy(alpha = 0.7f) else StudioColors.Border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable(enabled = canDeleteBand) {
                                    if (isReaEq) {
                                        onDeleteReaEqBand(selectedBand.bandIndex)
                                    } else {
                                        onDeleteUniversalEqBand(selectedBand.slot)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Band",
                                tint = if (canDeleteBand) StudioColors.MuteActive else StudioColors.TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Delete",
                                color = if (canDeleteBand) StudioColors.MuteActive else StudioColors.TextMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (useUniversalEq && selectedBand.rawTypeLabel.isNotBlank()) {
                        Text(
                            text = selectedBand.rawTypeLabel,
                            color = StudioColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                // Filter Shape / Type Chips Row (ReaEQ fixed list OR dynamic third-party shapeOptions)
                if (isReaEq) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        EqFilterType.SELECTABLE_TYPES.forEach { type ->
                            val isTypeSelected = selectedBand.filterType == type
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        if (isTypeSelected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                        else StudioColors.ChannelStrip
                                    )
                                    .border(
                                        1.dp,
                                        if (isTypeSelected) StudioColors.SelectedAccent else StudioColors.Border,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable {
                                        onSetReaEqBandType(selectedBand.bandIndex, type)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = type.displayName,
                                    color = if (isTypeSelected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else if (useUniversalEq && selectedBand.shapeOptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        selectedBand.shapeOptions.forEach { opt ->
                            val isTypeSelected = selectedBand.rawTypeLabel.equals(opt.label, ignoreCase = true) ||
                                (selectedBand.rawTypeLabel.isBlank() && selectedBand.filterType == opt.filterType)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        if (isTypeSelected) StudioColors.SelectedAccent.copy(alpha = 0.22f)
                                        else StudioColors.ChannelStrip
                                    )
                                    .border(
                                        1.dp,
                                        if (isTypeSelected) StudioColors.SelectedAccent else StudioColors.Border,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable {
                                        onSetUniversalEqBandShape(selectedBand.slot, opt)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = opt.label,
                                    color = if (isTypeSelected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Three Precision Physical Controls: Frequency, Gain, Bandwidth/Q
            val freqLogPos = EqMath.freqToNormalizedX(selectedBand.freqHz)
            EqPrecisionSliderRow(
                label = "FREQ",
                valueText = selectedBand.freqFormatted,
                value = freqLogPos,
                valueRange = 0f..1f,
                accentColor = bandColor,
                enabled = true,
                onValueChange = { pos ->
                    val hz = EqMath.normalizedXToFreq(pos)
                    when {
                        useCalibratedPhysicalReaEq -> onReaEqBandChange(selectedBand.bandIndex, hz, null, null)
                        useUniversalEq -> onUniversalEqBandChange(selectedBand.slot, hz, null, null)
                        else -> onParamChange(selectedBand.freqParamIndex, freqToNormFallback(selectedBand, hz), EqMath.formatFreqHz(hz))
                    }
                },
                onValueChangeFinished = {
                    when {
                        useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(selectedBand.bandIndex, selectedBand.freqHz, null, null)
                        useUniversalEq -> onUniversalEqBandDragEnd(selectedBand.slot, selectedBand.freqHz, null, null)
                        else -> onParamDragEnd(
                            selectedBand.freqParamIndex,
                            freqToNormFallback(selectedBand, selectedBand.freqHz),
                            EqMath.formatFreqHz(selectedBand.freqHz)
                        )
                    }
                }
            )

            if (selectedBand.gainParamIndex != null) {
                // ReaEQ slider maps [-24.0 dB, +12.0 dB]; third-party EQs map exact plugin range (e.g. [-30, +30 dB])
                val minSliderDb = when {
                    selectedBand.isReaEq -> -24.0f
                    useUniversalEq -> (eqInfo?.minGainDb ?: -maxGainScaleDb).toFloat().coerceIn(-36f, -6f)
                    else -> -maxGainScaleDb.toFloat()
                }
                val maxSliderDb = when {
                    selectedBand.isReaEq -> 12.0f
                    useUniversalEq -> (eqInfo?.maxGainDb ?: maxGainScaleDb).toFloat().coerceIn(6f, 36f)
                    else -> maxGainScaleDb.toFloat()
                }
                val clampedGainF = selectedBand.gainDb.toFloat().coerceIn(minSliderDb, maxSliderDb)

                EqPrecisionSliderRow(
                    label = "GAIN",
                    valueText = if (selectedBand.supportsGain) EqMath.formatGainDb(selectedBand.gainDb) else "N/A",
                    value = if (selectedBand.supportsGain) clampedGainF else 0f,
                    valueRange = minSliderDb..maxSliderDb,
                    accentColor = bandColor,
                    enabled = selectedBand.supportsGain,
                    notchValue = if (selectedBand.supportsGain) 0.0f else null,
                    onValueLabelTap = if (selectedBand.supportsGain) {
                        {
                            when {
                                useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(selectedBand.bandIndex, null, 0.0, null)
                                useUniversalEq -> onUniversalEqBandDragEnd(selectedBand.slot, null, 0.0, null)
                                else -> {
                                    val unityNorm = if (selectedBand.isReaEq) 0.25f else 0.5f
                                    onParamDragEnd(selectedBand.gainParamIndex, unityNorm, "0.0 dB")
                                }
                            }
                        }
                    } else null,
                    onValueChange = { db ->
                        when {
                            useCalibratedPhysicalReaEq -> onReaEqBandChange(selectedBand.bandIndex, null, db.toDouble(), null)
                            useUniversalEq -> onUniversalEqBandChange(selectedBand.slot, null, db.toDouble(), null)
                            else -> onParamChange(
                                selectedBand.gainParamIndex,
                                gainToNormFallback(selectedBand, db.toDouble()),
                                EqMath.formatGainDb(db.toDouble())
                            )
                        }
                    },
                    onValueChangeFinished = {
                        when {
                            useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(selectedBand.bandIndex, null, selectedBand.gainDb, null)
                            useUniversalEq -> onUniversalEqBandDragEnd(selectedBand.slot, null, selectedBand.gainDb, null)
                            else -> onParamDragEnd(
                                selectedBand.gainParamIndex,
                                gainToNormFallback(selectedBand, selectedBand.gainDb),
                                EqMath.formatGainDb(selectedBand.gainDb)
                            )
                        }
                    }
                )
            }

            if (selectedBand.bwParamIndex != null) {
                if (selectedBand.qMode == EqQMode.Q) {
                    val qPos = EqMath.qToSliderPos(selectedBand.qOrBw)
                    EqPrecisionSliderRow(
                        label = "Q",
                        valueText = selectedBand.bwFormatted.ifBlank { EqMath.formatQFactor(selectedBand.qOrBw) },
                        value = qPos,
                        valueRange = 0f..1f,
                        accentColor = bandColor,
                        enabled = true,
                        onValueLabelTap = {
                            if (useUniversalEq) {
                                onUniversalEqBandDragEnd(selectedBand.slot, null, null, 1.0)
                            }
                        },
                        onValueChange = { pos ->
                            val q = EqMath.sliderPosToQ(pos)
                            if (useUniversalEq) {
                                onUniversalEqBandChange(selectedBand.slot, null, null, q)
                            } else {
                                onParamChange(selectedBand.bwParamIndex, pos, EqMath.formatQFactor(q))
                            }
                        },
                        onValueChangeFinished = {
                            if (useUniversalEq) {
                                onUniversalEqBandDragEnd(selectedBand.slot, null, null, selectedBand.qOrBw)
                            } else {
                                onParamDragEnd(
                                    selectedBand.bwParamIndex,
                                    EqMath.qToSliderPos(selectedBand.qOrBw),
                                    EqMath.formatQFactor(selectedBand.qOrBw)
                                )
                            }
                        }
                    )
                } else {
                    val bwVal = selectedBand.bandwidthOctaves.toFloat().coerceIn(0.05f, 4.0f)
                    EqPrecisionSliderRow(
                        label = if (selectedBand.isReaEq) "BW" else "Q",
                        valueText = selectedBand.bwFormatted,
                        value = bwVal,
                        valueRange = 0.05f..4.0f,
                        accentColor = bandColor,
                        enabled = true,
                        onValueChange = { oct ->
                            when {
                                useCalibratedPhysicalReaEq -> onReaEqBandChange(selectedBand.bandIndex, null, null, oct.toDouble())
                                useUniversalEq -> onUniversalEqBandChange(selectedBand.slot, null, null, oct.toDouble())
                                else -> onParamChange(
                                    selectedBand.bwParamIndex,
                                    EqMath.octavesToReaEqNorm(oct.toDouble()),
                                    EqMath.formatBandwidthOct(oct.toDouble())
                                )
                            }
                        },
                        onValueChangeFinished = {
                            when {
                                useCalibratedPhysicalReaEq -> onReaEqBandDragEnd(selectedBand.bandIndex, null, null, selectedBand.bandwidthOctaves)
                                useUniversalEq -> onUniversalEqBandDragEnd(selectedBand.slot, null, null, selectedBand.bandwidthOctaves)
                                else -> onParamDragEnd(
                                    selectedBand.bwParamIndex,
                                    EqMath.octavesToReaEqNorm(selectedBand.bandwidthOctaves),
                                    EqMath.formatBandwidthOct(selectedBand.bandwidthOctaves)
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EqPrecisionSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    enabled: Boolean,
    notchValue: Float? = null,
    onValueLabelTap: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) StudioColors.TextSecondary else StudioColors.TextMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(38.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
            contentAlignment = Alignment.Center
        ) {
            if (notchValue != null && valueRange.endInclusive > valueRange.start) {
                val frac = ((notchValue - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 10.dp.toPx()
                    val x = pad + frac * (size.width - pad * 2f)
                    drawLine(
                        color = StudioColors.TextSecondary.copy(alpha = 0.65f),
                        start = Offset(x, 3.dp.toPx()),
                        end = Offset(x, size.height - 3.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = StudioColors.RecessedSlot,
                    disabledThumbColor = StudioColors.TextMuted,
                    disabledActiveTrackColor = StudioColors.Border
                ),
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            text = valueText,
            color = if (enabled) StudioColors.TextPrimary else StudioColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .width(68.dp)
                .then(
                    if (onValueLabelTap != null && enabled) {
                        Modifier.clickable(onClick = onValueLabelTap)
                    } else {
                        Modifier
                    }
                )
        )
    }
}

@Composable
private fun UniversalParamsGridContent(
    fxInfo: FxPluginInfo,
    pinnedParamIndices: Set<Int>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    showPinnedOnly: Boolean,
    onToggleShowPinnedOnly: () -> Unit,
    isLandscape: Boolean,
    isLoading: Boolean,
    hapticEnabled: Boolean,
    onParamDragStart: (Int) -> Unit,
    onParamChange: (Int, Float, String?) -> Unit,
    onParamDragEnd: (Int, Float, String?) -> Unit,
    onTogglePinParam: (Int) -> Unit,
    onLoadMore: () -> Unit
) {
    val filteredParams = remember(fxInfo.parameters, searchQuery, showPinnedOnly, pinnedParamIndices) {
        val q = searchQuery.trim()
        fxInfo.parameters
            .filter { p ->
                val matchesSearch = q.isEmpty() || p.name.contains(q, ignoreCase = true)
                val matchesPin = !showPinnedOnly || pinnedParamIndices.contains(p.index)
                matchesSearch && matchesPin
            }
            .sortedByDescending { pinnedParamIndices.contains(it.index) }
    }

    val columns = if (isLandscape) 4 else 2

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Search Bar + Pinned Only Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(StudioColors.RecessedSlot)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(7.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search parameters",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Filter ${fxInfo.totalParamCount} parameters...",
                            color = StudioColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = StudioColors.TextPrimary, fontSize = 12.5.sp),
                        cursorBrush = SolidColor(StudioColors.SelectedAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (showPinnedOnly) StudioColors.SoloActive.copy(alpha = 0.22f)
                        else StudioColors.ElevatedSurface
                    )
                    .border(
                        1.dp,
                        if (showPinnedOnly) StudioColors.SoloActive else StudioColors.Border,
                        RoundedCornerShape(7.dp)
                    )
                    .clickable(onClick = onToggleShowPinnedOnly)
                    .padding(horizontal = 9.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (showPinnedOnly) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Pinned Parameters",
                    tint = if (showPinnedOnly) StudioColors.SoloActive else StudioColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Pinned (${pinnedParamIndices.size})",
                    color = if (showPinnedOnly) StudioColors.SoloActive else StudioColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Responsive Parameter Knob Grid
        if (filteredParams.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        isLoading -> "Loading plugin parameters..."
                        showPinnedOnly -> "No pinned parameters yet. Tap the star icon on any parameter to pin it."
                        searchQuery.isNotBlank() -> "No loaded parameters match \"$searchQuery\"."
                        else -> "No parameters reported for this plugin."
                    },
                    color = StudioColors.TextMuted,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val rows = filteredParams.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { param ->
                            ParameterKnobTile(
                                param = param,
                                isPinned = pinnedParamIndices.contains(param.index),
                                hapticEnabled = hapticEnabled,
                                onTogglePin = { onTogglePinParam(param.index) },
                                onDragStart = { onParamDragStart(param.index) },
                                onChange = { v -> onParamChange(param.index, v, null) },
                                onDragEnd = { v -> onParamDragEnd(param.index, v, null) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (fxInfo.hasMorePages) {
            HorizontalDivider(color = StudioColors.Border)
            OutlinedButton(
                onClick = onLoadMore,
                enabled = !isLoading,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Load More Parameters (${fxInfo.parameters.size} / ${fxInfo.totalParamCount} loaded)",
                    color = StudioColors.SelectedAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ParameterKnobTile(
    param: FxParameter,
    isPinned: Boolean,
    hapticEnabled: Boolean,
    onTogglePin: () -> Unit,
    onDragStart: () -> Unit,
    onChange: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .brushedAluminumSurface(
                cornerRadius = 7.dp,
                accentBorder = if (isPinned) StudioColors.SoloActive.copy(alpha = 0.65f) else null
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = param.name,
                color = StudioColors.TextPrimary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (isPinned) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "Pin Parameter",
                tint = if (isPinned) StudioColors.SoloActive else StudioColors.TextMuted,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onTogglePin)
            )
        }

        StudioRotaryKnob(
            normalizedValue = param.normalizedValue,
            accentColor = if (isPinned) StudioColors.SoloActive else StudioColors.LedAmber,
            hapticEnabled = hapticEnabled,
            onDragStart = onDragStart,
            onChange = onChange,
            onDragEnd = onDragEnd,
            onDoubleTapReset = { onDragEnd(0.5f) },
            modifier = Modifier.size(56.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .recessedGlassBezel(cornerRadius = 4.dp)
                .padding(horizontal = 5.dp, vertical = 2.5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = param.formattedValue.ifBlank { "${(param.normalizedValue * 100f).toInt()}%" },
                color = if (isPinned) StudioColors.SoloActive else StudioColors.LedAmber,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioRotaryKnob(
    normalizedValue: Float,
    accentColor: Color,
    hapticEnabled: Boolean,
    onDragStart: () -> Unit,
    onChange: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDoubleTapReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestValue by rememberUpdatedState(normalizedValue)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnChange by rememberUpdatedState(onChange)
    val latestOnEnd by rememberUpdatedState(onDragEnd)
    val latestOnReset by rememberUpdatedState(onDoubleTapReset)

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            var lastTapTimeMs = 0L

            awaitPointerEventScope {
                while (true) {
                    val downEv = awaitPointerEvent()
                    val down = downEv.changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: continue
                    val pointerId = down.id
                    down.consume()

                    var curVal = latestValue
                    var moved = 0f
                    var dragging = false
                    val dragSpanPx = 150.dp.toPx()

                    while (true) {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull { it.id == pointerId } ?: break
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            change.consume()
                            break
                        }
                        val dy = change.position.y - change.previousPosition.y
                        val dx = change.position.x - change.previousPosition.x
                        moved += abs(dy) + abs(dx)
                        if (!dragging && moved > 3f) {
                            dragging = true
                            latestOnStart()
                        }
                        if (dragging) {
                            change.consume()
                            val deltaVal = (-dy + dx * 0.35f) / dragSpanPx
                            curVal = (curVal + deltaVal).coerceIn(0f, 1f)
                            latestOnChange(curVal)
                        }
                    }

                    if (dragging) {
                        latestOnEnd(curVal)
                    } else {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTimeMs <= 300L) {
                            lastTapTimeMs = 0L
                            if (latestHaptic) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            latestOnReset()
                        } else {
                            lastTapTimeMs = now
                        }
                    }
                }
            }
        }
    ) {
        val diameter = minOf(size.width, size.height)
        val strokeW = 3.2.dp.toPx()
        val arcPad = strokeW / 2f + 2.dp.toPx()
        val arcSize = Size(diameter - arcPad * 2f, diameter - arcPad * 2f)
        val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)

        val startAngle = 135f
        val sweepTotal = 270f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Recessed scale track
        drawArc(
            color = StudioColors.RecessedSlot,
            startAngle = startAngle,
            sweepAngle = sweepTotal,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        val clamped = normalizedValue.coerceIn(0f, 1f)
        if (clamped > 0.005f) {
            drawArc(
                color = accentColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal * clamped,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        // Physical cast shadow + knurled outer skirt + brushed metallic cap
        val skirtRadius = (arcSize.width / 2f) - 4.dp.toPx()
        val capRadius = skirtRadius * 0.72f
        drawCircle(
            color = Color.Black.copy(alpha = 0.55f),
            radius = skirtRadius,
            center = Offset(center.x, center.y + 2.dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(StudioColors.KnobSkirtLight, StudioColors.KnobSkirtDark, Color(0xFF0A0B0D)),
                center = Offset(center.x - skirtRadius * 0.25f, center.y - skirtRadius * 0.25f),
                radius = skirtRadius * 1.3f
            ),
            radius = skirtRadius,
            center = center
        )
        drawCircle(
            brush = Brush.verticalGradient(
                colors = listOf(StudioColors.KnobCapTop, StudioColors.KnobCapBottom),
                startY = center.y - capRadius,
                endY = center.y + capRadius
            ),
            radius = capRadius,
            center = center
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = capRadius,
            center = center,
            style = Stroke(width = 0.8.dp.toPx())
        )

        val angleRad = ((startAngle + sweepTotal * clamped) * PI / 180.0)
        val pStart = Offset(
            center.x + (cos(angleRad) * capRadius * 0.22).toFloat(),
            center.y + (sin(angleRad) * capRadius * 0.22).toFloat()
        )
        val pEnd = Offset(
            center.x + (cos(angleRad) * (skirtRadius - 1.2.dp.toPx())).toFloat(),
            center.y + (sin(angleRad) * (skirtRadius - 1.2.dp.toPx())).toFloat()
        )
        drawLine(
            color = Color(0xFFF5F2EA),
            start = pStart,
            end = pEnd,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun EditorTabChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) StudioColors.SelectedAccent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = if (selected) StudioColors.SelectedAccent else StudioColors.TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}
