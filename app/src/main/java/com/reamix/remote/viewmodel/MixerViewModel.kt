package com.reamix.remote.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reamix.remote.data.model.AppSettings
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.BridgeCommandBuilder
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.ConnectionMode
import com.reamix.remote.data.model.ConnectionProfile
import com.reamix.remote.data.model.ConnectionStatus
import com.reamix.remote.data.model.ConnectionTestResult
import com.reamix.remote.data.model.CustomDeckPad
import com.reamix.remote.data.model.CustomDeckPadCodec
import com.reamix.remote.data.model.DeckPage
import com.reamix.remote.data.model.DynamicsInfo
import com.reamix.remote.data.model.DynamicsParam
import com.reamix.remote.data.model.EqBandLockTracker
import com.reamix.remote.data.model.EqFilterType
import com.reamix.remote.data.model.EqMath
import com.reamix.remote.data.model.EqQMode
import com.reamix.remote.data.model.EqShapeOption
import com.reamix.remote.data.model.FxParameter
import com.reamix.remote.data.model.FxPluginInfo
import com.reamix.remote.data.model.GlobalAutomationOverride
import com.reamix.remote.data.model.InputsSnapshot
import com.reamix.remote.data.model.InstalledFxItem
import com.reamix.remote.data.model.InstalledFxPage
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.PluginNameSanitizer
import com.reamix.remote.data.model.ReaEqBandDetail
import com.reamix.remote.data.model.ReaperMarker
import com.reamix.remote.data.model.ReaperPollSnapshot
import com.reamix.remote.data.model.ReaperRecordMode
import com.reamix.remote.data.model.ReaperRegion
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.RecordingStopBehavior
import com.reamix.remote.data.model.RtaData
import com.reamix.remote.data.model.RtaTapPosition
import com.reamix.remote.data.model.StudioColorGenerator
import com.reamix.remote.data.model.TimelineData
import com.reamix.remote.data.model.TimelineMediaItem
import com.reamix.remote.data.model.TrackAutomationMode
import com.reamix.remote.data.model.TrackFlags
import com.reamix.remote.data.model.TrackFxItem
import com.reamix.remote.data.model.TrackInput
import com.reamix.remote.data.model.TrackSend
import com.reamix.remote.data.model.TransportState
import com.reamix.remote.data.model.UniversalEqBandDetail
import com.reamix.remote.data.network.ReaperApiClient
import com.reamix.remote.data.network.UsbNetworkDiscovery
import com.reamix.remote.data.network.UsbTetherScanResult
import com.reamix.remote.data.parser.ReaMixQrConnectConfig
import com.reamix.remote.data.repository.PreferencesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class AppScreen {
    MIXER,
    CONNECTION_SETTINGS
}

enum class WorkspaceMode {
    MIXER,
    TIMELINE,
    DECK
}

data class AddedFxBanner(
    val id: Long,
    val trackIndex: Int,
    val fxIndex: Int?,
    val pluginName: String
)

data class MixerUiState(
    val currentScreen: AppScreen = AppScreen.MIXER,
    val workspaceMode: WorkspaceMode = WorkspaceMode.MIXER,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val connectionMessage: String? = null,
    val activeProfile: ConnectionProfile = ConnectionProfile(),
    val savedProfiles: List<ConnectionProfile> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val transport: TransportState = TransportState(),
    val tracks: List<ReaperTrack> = emptyList(),
    val searchQuery: String = "",
    val isSearchVisible: Boolean = false,
    // Track Inspector Sheet
    val detailTrackIndex: Int? = null,
    val detailSends: List<TrackSend> = emptyList(),
    val isLoadingSends: Boolean = false,
    val sendsError: String? = null,
    val detailFxList: List<TrackFxItem> = emptyList(),
    val isLoadingFx: Boolean = false,
    val fxError: String? = null,
    val favoritePlugins: List<String> = emptyList(),
    val recentPlugins: List<InstalledFxItem> = emptyList(),
    // Automatic Installed Plugin Browser (v2.7)
    val installedFxPage: InstalledFxPage? = null,
    val installedFxItems: List<InstalledFxItem> = emptyList(),
    val installedFxSearchQuery: String = "",
    val installedFxFormatFilter: String = "ALL",
    val isLoadingInstalledFx: Boolean = false,
    val installedFxError: String? = null,
    val addedFxBanner: AddedFxBanner? = null,
    // Track & Global Automation Modes (v2.7)
    val automationPickerTrackIndex: Int? = null,
    val isGlobalAutomationSheetOpen: Boolean = false,
    // Companion Bridge & Tempo
    val bridgeState: BridgeState = BridgeState(),
    val estimatedTapBpm: Double? = null,
    // Markers & Regions
    val markers: List<ReaperMarker> = emptyList(),
    val regions: List<ReaperRegion> = emptyList(),
    // Timeline Workspace
    val timelineData: TimelineData? = null,
    val isLoadingTimeline: Boolean = false,
    val scrubPositionOverride: Double? = null,
    val optimisticLoopRange: Pair<Double, Double>? = null,
    // Plugin (FX) Parameter Editor & Real-Time Spectrum Analyzer (RTA)
    val activeFxEditor: FxPluginInfo? = null,
    val isLoadingFxEditor: Boolean = false,
    val fxEditorError: String? = null,
    val fxEditorSnackbar: Pair<Long, String>? = null,
    val pinnedFxParams: Map<String, Set<Int>> = emptyMap(),
    val rtaEnabled: Boolean = true,
    val rtaTapPosition: RtaTapPosition = RtaTapPosition.POST,
    val rtaTiltEnabled: Boolean = true,
    val rtaData: RtaData? = null,
    // Post-Recording Mobile Review & Live Rec Bar
    val showRecordingReviewDialog: Boolean = false,
    val recordingElapsedSeconds: Double = 0.0,
    val optimisticTakeNumber: Int? = null,
    val statusToastUndoAction: Boolean = false,
    // Studio Deck & Solo Recording Booth (v2.3.0)
    val deckPage: DeckPage = DeckPage.REC_BOOTH,
    val deckFocusedTrackIndex: Int? = null,
    val deckWakeLockEnabled: Boolean = true,
    val customDeckPads: List<CustomDeckPad> = CustomDeckPadCodec.defaultPads(),
    // Track Recording Inputs (Audio Mono, Audio Stereo, MIDI, None)
    val inputsSnapshot: InputsSnapshot = InputsSnapshot(),
    val isLoadingInputs: Boolean = false,
    val inputPickerTrackIndex: Int? = null,
    val inputPickerSnackbar: Pair<Long, String>? = null,
    // Modals & Dialogs
    val isMarkersSheetOpen: Boolean = false,
    val isTempoSheetOpen: Boolean = false,
    val isAddTrackDialogOpen: Boolean = false,
    val isBridgeSetupDialogOpen: Boolean = false,
    val pendingDeleteTrack: ReaperTrack? = null,
    val quickRenameTrack: ReaperTrack? = null,
    val quickColorTrack: ReaperTrack? = null,
    val quickAddFxTrackIndex: Int? = null,
    val statusToastMessage: String? = null,
    // Connection test & USB Low-Latency Mode telemetry
    val isTestingConnection: Boolean = false,
    val connectionTestResult: ConnectionTestResult? = null,
    val liveLatencyMs: Long? = null,
    val isFallbackToWifiActive: Boolean = false,
    val isScanningUsbTether: Boolean = false,
    val usbTetherScanResult: UsbTetherScanResult? = null
) {
    val effectiveConnectionMode: ConnectionMode
        get() = if (isFallbackToWifiActive) ConnectionMode.WIFI else settings.connectionMode

    val effectiveProfile: ConnectionProfile
        get() = activeProfile.resolveForMode(effectiveConnectionMode, settings.usbTetherHost)

    val connectionModeBadgeLabel: String
        get() {
            val modePrefix = effectiveConnectionMode.shortBadge
            val rtt = liveLatencyMs
            return if (connectionStatus == ConnectionStatus.CONNECTED && rtt != null) {
                "$modePrefix • $rtt ms"
            } else {
                "$modePrefix • ${effectiveProfile.displayEndpoint}"
            }
        }
    val masterTrack: ReaperTrack?
        get() = tracks.firstOrNull { it.isMaster }

    val channelTracks: List<ReaperTrack>
        get() {
            val nonMaster = tracks.filterNot { it.isMaster }
            val query = searchQuery.trim()
            if (query.isEmpty()) return nonMaster
            return nonMaster.filter { track ->
                track.name.contains(query, ignoreCase = true) ||
                    track.index.toString().contains(query)
            }
        }

    val detailTrack: ReaperTrack?
        get() = detailTrackIndex?.let { idx -> tracks.firstOrNull { it.index == idx } }

    /**
     * Exact BPM from ReaMix_Bridge.lua when active, otherwise last local tap-tempo estimate.
     */
    val displayBpm: Double?
        get() = if (bridgeState.isOnline && bridgeState.bpm != null) bridgeState.bpm else estimatedTapBpm

    val formattedBpmBadge: String
        get() = displayBpm?.let { String.format(Locale.US, "%.1f BPM", it) } ?: "BPM"

    val effectivePlayheadSeconds: Double
        get() = scrubPositionOverride ?: transport.positionSeconds

    val effectiveLoopRange: Pair<Double, Double>?
        get() {
            optimisticLoopRange?.let { (s, e) ->
                return if (e > s + 0.001) s to e else null
            }
            val td = timelineData ?: return null
            return if (td.hasLoopRange) td.loopStartSeconds to td.loopEndSeconds else null
        }

    val activeTakeNumber: Int
        get() = (optimisticTakeNumber ?: bridgeState.sessionTakeNumber).coerceAtLeast(1)

    val effectiveMetronomeEnabled: Boolean
        get() = if (bridgeState.isOnline && bridgeState.isMetronomeOn != null) {
            bridgeState.isMetronomeOn
        } else {
            transport.isMetronomeEnabled
        }

    val armedTracks: List<ReaperTrack>
        get() = tracks.filter { !it.isMaster && it.flags.isRecArmed }

    val deckActiveArmedTrack: ReaperTrack?
        get() {
            val armed = armedTracks
            if (armed.isEmpty()) return null
            return deckFocusedTrackIndex?.let { idx -> armed.firstOrNull { it.index == idx } }
                ?: armed.first()
        }
}

private enum class LockedParam {
    VOLUME,
    PAN,
    MUTE,
    SOLO,
    RECARM,
    SELECT,
    SEND_VOLUME,
    SEND_MUTE,
    PLAYHEAD_SCRUB,
    LOOP_RANGE,
    FX_PARAM,
    FX_ENABLED,
    AUTOMATION_MODE,
    GLOBAL_AUTOMATION,
    COLOR,
    METRONOME,
    PRE_ROLL,
    RECORD_MODE
}

private data class ParamLockKey(
    val trackIndex: Int,
    val param: LockedParam,
    val subIndex: Int = 0
)

class MixerViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepository = PreferencesRepository(application.applicationContext)
    private val apiClient = ReaperApiClient()

    private val _uiState = MutableStateFlow(MixerUiState())
    val uiState: StateFlow<MixerUiState> = _uiState.asStateFlow()

    // Anti-jitter lock & throttle maps (thread-safe for multi-touch concurrent updates)
    private val activeDrags = ConcurrentHashMap<ParamLockKey, Boolean>()
    private val cooldownUntilMs = ConcurrentHashMap<ParamLockKey, Long>()
    private val lastCommandSentMs = ConcurrentHashMap<ParamLockKey, Long>()
    private val trailingThrottleJobs = ConcurrentHashMap<ParamLockKey, Job>()
    private val eqBandLockTracker = EqBandLockTracker(cooldownMs = EQ_POST_RELEASE_COOLDOWN_MS)

    private val bridgeSeqCounter = AtomicLong(System.currentTimeMillis() and 0xFFFFF)
    private val tapTimestampsMs = ArrayDeque<Long>()

    private var pollingJob: Job? = null
    private var secondaryPollingJob: Job? = null
    private var timelinePollingJob: Job? = null
    private var timelinePeaksJob: Job? = null
    private var lastTimelineViewStart: Double? = null
    private var lastTimelineViewEnd: Double? = null
    private var lastTimelineTargetCols: Int = 360
    private var rtaPollingJob: Job? = null
    private var rtaAttachedTrackIndex: Int? = null
    private var rtaAttachedFxIndex: Int? = null
    private var rtaAttachedPosition: RtaTapPosition? = null
    private var recordingStartClockMs: Long? = null
    private var toastClearJob: Job? = null
    private var installedFxSearchJob: Job? = null
    private var addedFxBannerClearJob: Job? = null
    private var isForeground: Boolean = true
    private var hasEverConnectedInSession: Boolean = false
    private var consecutiveFailures: Int = 0
    private var pollTickCounter: Int = 0

    // Bridge heartbeat tracking to detect if user stops ReaMix_Bridge.lua inside REAPER
    private var lastSeenBridgeHeartbeat: Long? = null
    private var lastBridgeHeartbeatChangedAtMs: Long = 0L

    init {
        observePreferences()
        startPollingLoops()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            val corePrefs = combine(
                preferencesRepository.activeProfileFlow,
                preferencesRepository.savedProfilesFlow,
                preferencesRepository.settingsFlow
            ) { active, saved, settings ->
                Triple(active, saved, settings)
            }
            val fxPrefs = combine(
                preferencesRepository.favoritePluginsFlow,
                preferencesRepository.recentPluginsFlow,
                preferencesRepository.pinnedFxParamsFlow
            ) { favorites, recent, pinnedFx ->
                Triple(favorites, recent, pinnedFx)
            }
            combine(corePrefs, fxPrefs, preferencesRepository.customDeckPadsFlow) { core, fx, deckPads ->
                PrefsBundle(
                    active = core.first,
                    saved = core.second,
                    settings = core.third,
                    favorites = fx.first,
                    recent = fx.second,
                    pinnedFx = fx.third,
                    customDeckPads = deckPads
                )
            }.collect { bundle ->
                _uiState.update { state ->
                    state.copy(
                        activeProfile = bundle.active,
                        savedProfiles = bundle.saved,
                        settings = bundle.settings,
                        favoritePlugins = bundle.favorites,
                        recentPlugins = bundle.recent,
                        pinnedFxParams = bundle.pinnedFx,
                        customDeckPads = bundle.customDeckPads
                    )
                }
            }
        }
    }

    private data class PrefsBundle(
        val active: ConnectionProfile,
        val saved: List<ConnectionProfile>,
        val settings: AppSettings,
        val favorites: List<String>,
        val recent: List<InstalledFxItem>,
        val pinnedFx: Map<String, Set<Int>>,
        val customDeckPads: List<CustomDeckPad>
    )

    // --- Lifecycle Hooks ---

    fun setAppForeground(foreground: Boolean) {
        isForeground = foreground
        if (foreground) {
            if (pollingJob?.isActive != true) {
                startPollingLoops()
            }
        } else {
            pollingJob?.cancel()
            pollingJob = null
            secondaryPollingJob?.cancel()
            secondaryPollingJob = null
            timelinePollingJob?.cancel()
            timelinePollingJob = null
        }
    }

    // --- Workspace Mode & Timeline Controls ---

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _uiState.update { it.copy(workspaceMode = mode) }
        if (mode == WorkspaceMode.TIMELINE) {
            refreshTimeline()
            startTimelinePollLoop()
        } else {
            timelinePollingJob?.cancel()
            timelinePollingJob = null
            timelinePeaksJob?.cancel()
            timelinePeaksJob = null
            if (mode == WorkspaceMode.DECK && _uiState.value.bridgeState.isOnline) {
                refreshBridgeStateOnce()
                refreshTrackInputs()
            }
        }
    }

    fun refreshTimeline() {
        val state = _uiState.value
        if (!state.bridgeState.isOnline || state.activeProfile.cleanHost.isBlank()) {
            _uiState.update { it.copy(isLoadingTimeline = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTimeline = true) }
            fetchTimelineOnce()
            _uiState.update { it.copy(isLoadingTimeline = false) }
        }
    }

    private fun targetProfile(): ConnectionProfile = _uiState.value.effectiveProfile

    private fun currentDragThrottleMs(): Long =
        if (_uiState.value.effectiveConnectionMode.isUsb) USB_COMMAND_THROTTLE_MS else COMMAND_THROTTLE_MS

    private suspend fun fetchTimelineOnce() {
        val profile = targetProfile()
        if (profile.cleanHost.isBlank() || !_uiState.value.bridgeState.isOnline) return
        val prevTs = _uiState.value.timelineData?.timestampMs ?: 0L
        val cmd = BridgeCommandBuilder.getTimeline(
            seqId = nextSeq(),
            viewStartSec = lastTimelineViewStart,
            viewEndSec = lastTimelineViewEnd,
            targetCols = lastTimelineTargetCols
        )
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return

        for (attempt in 0 until 4) {
            delay(if (attempt == 0) 130L else 110L)
            val parsed = apiClient.getBridgeTimelineData(profile).getOrNull() ?: continue
            if (parsed.timestampMs != prevTs || attempt == 3) {
                val now = nowMs()
                val loopLocked = isLocked(ParamLockKey(0, LockedParam.LOOP_RANGE), now)
                _uiState.update { current ->
                    val merged = mergePreservingHigherResPeaks(current.timelineData, parsed)
                    current.copy(
                        timelineData = merged,
                        optimisticLoopRange = if (loopLocked) current.optimisticLoopRange else null
                    )
                }
                break
            }
        }
    }

    /**
     * Viewport-adaptive high-resolution peak refresh called after Timeline zoom/pan settles.
     * Merges decoded Mono/Stereo bipolar peak slices without clearing or flickering existing waveforms.
     */
    fun requestTimelinePeaks(viewStartSec: Double, viewEndSec: Double, targetCols: Int = 360) {
        val safeStart = viewStartSec.coerceAtLeast(0.0)
        val safeEnd = viewEndSec.coerceAtLeast(safeStart + 0.05)
        val safeCols = targetCols.coerceIn(160, 600)
        lastTimelineViewStart = safeStart
        lastTimelineViewEnd = safeEnd
        lastTimelineTargetCols = safeCols

        val state = _uiState.value
        if (!state.bridgeState.isOnline || !state.bridgeState.isVersionAtLeast("2.10")) return
        val profile = targetProfile()
        if (profile.cleanHost.isBlank()) return

        timelinePeaksJob?.cancel()
        timelinePeaksJob = viewModelScope.launch {
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.getTimelinePeaks(seq, safeStart, safeEnd, safeCols)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return@launch

            for (attempt in 0 until 5) {
                delay(if (attempt == 0) 100L else 95L)
                val snap = apiClient.getBridgeTimelinePeaks(profile).getOrNull() ?: continue
                if (snap.seqTag == seq || attempt == 4) {
                    if (snap.slices.isNotEmpty()) {
                        _uiState.update { current ->
                            val td = current.timelineData ?: return@update current
                            val byId = snap.slices.filter { it.itemId.isNotEmpty() }
                                .associateBy { it.trackIndex to it.itemId }
                            val byTrack = snap.slices.groupBy { it.trackIndex }
                            val updatedTracks = td.tracks.map { lane ->
                                val laneSlices = byTrack[lane.trackIndex]
                                if (laneSlices.isNullOrEmpty()) {
                                    lane
                                } else {
                                    lane.copy(
                                        items = lane.items.map { item ->
                                            val matched = (if (item.itemId.isNotEmpty()) {
                                                byId[lane.trackIndex to item.itemId]
                                            } else null) ?: laneSlices.firstOrNull { s ->
                                                kotlin.math.abs(s.positionSeconds - item.positionSeconds) < 0.01 &&
                                                    kotlin.math.abs(s.lengthSeconds - item.lengthSeconds) < 0.02
                                            }
                                            if (matched != null) {
                                                item.copy(
                                                    channelCount = matched.channelCount,
                                                    gainDb = matched.gainDb ?: item.gainDb,
                                                    peakWindowStartSeconds = matched.windowStartSeconds,
                                                    peakWindowEndSeconds = matched.windowEndSeconds,
                                                    peaksLeft = matched.peaksLeft,
                                                    peaksRight = matched.peaksRight
                                                )
                                            } else item
                                        }
                                    )
                                }
                            }
                            current.copy(timelineData = td.copy(tracks = updatedTracks))
                        }
                    }
                    break
                }
            }
        }
    }

    private fun mergePreservingHigherResPeaks(
        existing: TimelineData?,
        incoming: TimelineData
    ): TimelineData {
        if (existing == null) return incoming
        val existingByTrackAndId = HashMap<Pair<Int, String>, TimelineMediaItem>()
        existing.tracks.forEach { lane ->
            lane.items.forEach { item ->
                if (item.itemId.isNotEmpty() && item.hasBipolarPeaks) {
                    existingByTrackAndId[lane.trackIndex to item.itemId] = item
                }
            }
        }
        if (existingByTrackAndId.isEmpty()) return incoming
        val mergedTracks = incoming.tracks.map { lane ->
            lane.copy(
                items = lane.items.map { item ->
                    val prev = if (item.itemId.isNotEmpty()) existingByTrackAndId[lane.trackIndex to item.itemId] else null
                    if (prev != null && !item.hasBipolarPeaks) {
                        item.copy(
                            channelCount = prev.channelCount,
                            gainDb = prev.gainDb ?: item.gainDb,
                            peakWindowStartSeconds = prev.peakWindowStartSeconds,
                            peakWindowEndSeconds = prev.peakWindowEndSeconds,
                            peaksLeft = prev.peaksLeft,
                            peaksRight = prev.peaksRight
                        )
                    } else item
                }
            )
        }
        return incoming.copy(tracks = mergedTracks)
    }

    fun onTimelineScrubStart() {
        activeDrags[ParamLockKey(0, LockedParam.PLAYHEAD_SCRUB)] = true
    }

    fun onTimelineScrubMove(positionSeconds: Double) {
        val safeSec = positionSeconds.coerceAtLeast(0.0)
        val key = ParamLockKey(0, LockedParam.PLAYHEAD_SCRUB)
        activeDrags[key] = true
        _uiState.update { it.copy(scrubPositionOverride = safeSec) }

        dispatchThrottled(key, throttleMs = SCRUB_THROTTLE_MS) {
            apiClient.setPlaybackPosition(targetProfile(), safeSec)
        }
    }

    fun onTimelineScrubEnd(finalPositionSeconds: Double) {
        val safeSec = finalPositionSeconds.coerceAtLeast(0.0)
        val key = ParamLockKey(0, LockedParam.PLAYHEAD_SCRUB)
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        _uiState.update {
            it.copy(
                scrubPositionOverride = safeSec,
                transport = it.transport.copy(
                    positionSeconds = safeSec,
                    formattedTime = AudioMath.formatTransportTime(safeSec)
                )
            )
        }

        viewModelScope.launch {
            apiClient.setPlaybackPosition(targetProfile(), safeSec)
            delay(POST_RELEASE_COOLDOWN_MS)
            if (!isLocked(key, nowMs())) {
                _uiState.update { it.copy(scrubPositionOverride = null) }
            }
        }
    }

    fun onLoopRangeDragStart() {
        activeDrags[ParamLockKey(0, LockedParam.LOOP_RANGE)] = true
    }

    fun onLoopRangeDragMove(startSec: Double, endSec: Double) {
        val s = startSec.coerceAtLeast(0.0)
        val e = endSec.coerceAtLeast(s)
        val key = ParamLockKey(0, LockedParam.LOOP_RANGE)
        activeDrags[key] = true
        _uiState.update { it.copy(optimisticLoopRange = s to e) }
    }

    fun onLoopRangeDragEnd(startSec: Double, endSec: Double) {
        val s = startSec.coerceAtLeast(0.0)
        val e = endSec.coerceAtLeast(s)
        val key = ParamLockKey(0, LockedParam.LOOP_RANGE)
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        _uiState.update { it.copy(optimisticLoopRange = s to e) }

        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Loop handle dragging requires ReaMix_Bridge.lua. Use Loop In / Out buttons in Basic Mode.")
            return
        }
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.setLoop(nextSeq(), s, e)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            delay(180L)
            fetchTimelineOnce()
        }
    }

    fun setLoopInAtPlayhead() {
        viewModelScope.launch {
            apiClient.setLoopStartAtPlayhead(targetProfile())
            if (_uiState.value.bridgeState.isOnline) {
                delay(150L)
                fetchTimelineOnce()
            }
        }
    }

    fun setLoopOutAtPlayhead() {
        viewModelScope.launch {
            apiClient.setLoopEndAtPlayhead(targetProfile())
            if (_uiState.value.bridgeState.isOnline) {
                delay(150L)
                fetchTimelineOnce()
            }
        }
    }

    fun clearLoopRange() {
        _uiState.update {
            it.copy(
                optimisticLoopRange = 0.0 to 0.0,
                timelineData = it.timelineData?.copy(loopStartSeconds = 0.0, loopEndSeconds = 0.0)
            )
        }
        viewModelScope.launch {
            val profile = targetProfile()
            if (_uiState.value.bridgeState.isOnline) {
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.clearLoop(nextSeq()))
                delay(160L)
                fetchTimelineOnce()
            } else {
                apiClient.clearLoopNative(profile)
            }
        }
    }

    // --- Interactive Plugin (FX) Parameter Editor & Parametric EQ ---

    fun openPluginEditor(trackIndex: Int, fxIndex: Int) {
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Live plugin parameter editing requires ReaMix_Bridge.lua v2.11.")
            openBridgeSetupDialog()
            return
        }
        stopRtaSession(sendDetach = true)
        eqBandLockTracker.clear()
        val existingFxItem = _uiState.value.detailFxList.firstOrNull { fx -> fx.index == fxIndex }
        val knownGuid = existingFxItem?.guid.orEmpty()
        _uiState.update {
            it.copy(
                isLoadingFxEditor = true,
                fxEditorError = null,
                rtaData = null,
                activeFxEditor = FxPluginInfo(
                    trackIndex = trackIndex,
                    fxIndex = fxIndex,
                    name = existingFxItem?.name ?: "Loading Plugin...",
                    isEnabled = existingFxItem?.isEnabled ?: true,
                    fxGuid = knownGuid
                )
            )
        }
        viewModelScope.launch {
            fetchFxInfoPage(trackIndex = trackIndex, fxIndex = fxIndex, page = 0, append = false, fxGuid = knownGuid)
            maybeStartRtaForActiveEditor()
        }
    }

    fun openTrackFxQuick(trackIndex: Int) {
        if (_uiState.value.bridgeState.isOnline) {
            openPluginEditor(trackIndex, 0)
        } else {
            openChannelDetail(trackIndex)
        }
    }

    fun closePluginEditor() {
        stopRtaSession(sendDetach = true)
        eqBandLockTracker.clear()
        _uiState.update {
            it.copy(
                activeFxEditor = null,
                isLoadingFxEditor = false,
                fxEditorError = null,
                fxEditorSnackbar = null,
                rtaData = null
            )
        }
    }

    // --- Universal Real-Time Spectrum Analyzer (RTA) & GR Telemetry ---

    fun toggleRtaEnabled() {
        val next = !_uiState.value.rtaEnabled
        _uiState.update { it.copy(rtaEnabled = next, rtaData = if (!next) null else it.rtaData) }
        if (next) {
            maybeStartRtaForActiveEditor()
        } else {
            stopRtaSession(sendDetach = true)
        }
    }

    fun toggleRtaTapPosition() {
        val nextPos = _uiState.value.rtaTapPosition.toggle()
        _uiState.update { it.copy(rtaTapPosition = nextPos) }
        if (_uiState.value.rtaEnabled) {
            maybeStartRtaForActiveEditor(forceReattach = true)
        }
    }

    fun toggleRtaTilt() {
        _uiState.update { it.copy(rtaTiltEnabled = !it.rtaTiltEnabled) }
    }

    private fun maybeStartRtaForActiveEditor(forceReattach: Boolean = false) {
        val state = _uiState.value
        val editor = state.activeFxEditor ?: return
        if (!state.bridgeState.isOnline || !state.bridgeState.isVersionAtLeast("2.9")) return
        val needsRta = editor.isReaEq || editor.hasUnifiedEq || editor.hasDynamicsVisualizer
        if (!needsRta) return
        if (!state.rtaEnabled && !editor.hasDynamicsVisualizer) return

        val desiredPos = if (editor.hasDynamicsVisualizer) RtaTapPosition.PRE else state.rtaTapPosition
        if (!forceReattach &&
            rtaPollingJob?.isActive == true &&
            rtaAttachedTrackIndex == editor.trackIndex &&
            rtaAttachedFxIndex == editor.fxIndex &&
            rtaAttachedPosition == desiredPos
        ) {
            return
        }

        rtaPollingJob?.cancel()
        rtaAttachedTrackIndex = editor.trackIndex
        rtaAttachedFxIndex = editor.fxIndex
        rtaAttachedPosition = desiredPos

        rtaPollingJob = viewModelScope.launch {
            val profile = targetProfile()
            val attachCmd = BridgeCommandBuilder.rtaAttach(
                seqId = nextSeq(),
                trackIndex = editor.trackIndex,
                targetFxIndex = editor.fxIndex,
                position = desiredPos,
                targetGuid = editor.fxGuid
            )
            apiClient.sendBridgeCommand(profile, attachCmd)
            delay(80L)

            var lastPingMs = nowMs()
            while (isActive && isForeground) {
                val curState = _uiState.value
                val activeEd = curState.activeFxEditor
                if (activeEd == null || activeEd.trackIndex != editor.trackIndex || activeEd.fxIndex != editor.fxIndex) {
                    break
                }
                if (!curState.rtaEnabled && !activeEd.hasDynamicsVisualizer) {
                    break
                }
                val isUsb = curState.effectiveConnectionMode.isUsb
                val pollInterval = if (isUsb) 33L else 60L
                val curProfile = curState.effectiveProfile

                val now = nowMs()
                if (now - lastPingMs >= 2000L) {
                    lastPingMs = now
                    apiClient.sendBridgeCommand(curProfile, BridgeCommandBuilder.rtaPing(nextSeq()))
                }

                apiClient.getBridgeRtaData(curProfile, useUsbTimeouts = isUsb).onSuccess { rta ->
                    if (rta != null) {
                        _uiState.update { st ->
                            if (st.activeFxEditor?.trackIndex == editor.trackIndex &&
                                st.activeFxEditor.fxIndex == editor.fxIndex
                            ) {
                                st.copy(rtaData = rta)
                            } else st
                        }
                    }
                }
                delay(pollInterval)
            }
        }
    }

    private fun stopRtaSession(sendDetach: Boolean) {
        rtaPollingJob?.cancel()
        rtaPollingJob = null
        val hadAttach = rtaAttachedTrackIndex != null
        rtaAttachedTrackIndex = null
        rtaAttachedFxIndex = null
        rtaAttachedPosition = null
        if (sendDetach && hadAttach && _uiState.value.bridgeState.isOnline) {
            val profile = targetProfile()
            viewModelScope.launch {
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.rtaDetach(nextSeq()))
            }
        }
    }

    // --- Calibrated Dynamics Parameter Editing (Compressor / Gate / Limiter) ---

    fun onDynamicsParamDragStart(param: DynamicsParam) {
        val editor = _uiState.value.activeFxEditor ?: return
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + param.paramIndex)
        activeDrags[key] = true
    }

    fun onDynamicsParamChange(param: DynamicsParam, targetValue: Double, optimisticFormatted: String) {
        val editor = _uiState.value.activeFxEditor ?: return
        val clamped = targetValue.coerceIn(param.minValue, param.maxValue)
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + param.paramIndex)
        activeDrags[key] = true

        updateDynamicsParamOptimistically(param.key, clamped, optimisticFormatted)

        dispatchThrottled(key, throttleMs = currentDragThrottleMs()) {
            sendDynamicsParamAndReadAck(editor.trackIndex, editor.fxIndex, param, clamped)
        }
    }

    fun onDynamicsParamDragEnd(param: DynamicsParam, finalValue: Double, optimisticFormatted: String) {
        val editor = _uiState.value.activeFxEditor ?: return
        val clamped = finalValue.coerceIn(param.minValue, param.maxValue)
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + param.paramIndex)

        updateDynamicsParamOptimistically(param.key, clamped, optimisticFormatted)
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            sendDynamicsParamAndReadAck(editor.trackIndex, editor.fxIndex, param, clamped)
        }
    }

    private suspend fun sendDynamicsParamAndReadAck(
        trackIndex: Int,
        fxIndex: Int,
        param: DynamicsParam,
        targetValue: Double
    ) {
        val profile = targetProfile()
        val cmd = BridgeCommandBuilder.setDynamicsParam(
            seqId = nextSeq(),
            trackIndex = trackIndex,
            fxIndex = fxIndex,
            paramIndex = param.paramIndex,
            targetValue = targetValue,
            unit = param.unit,
            fallbackMin = param.minValue,
            fallbackMax = param.maxValue
        )
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return

        delay(45L)
        val ack = apiClient.getBridgeFxParamAck(profile).getOrNull() ?: return
        if (ack.trackIndex == trackIndex && ack.fxIndex == fxIndex && ack.paramIndex == param.paramIndex) {
            val key = ParamLockKey(trackIndex, LockedParam.FX_PARAM, fxIndex * 10_000 + param.paramIndex)
            val dragging = activeDrags[key] == true
            _uiState.update { state ->
                val cur = state.activeFxEditor ?: return@update state
                val dyn = cur.dynamicsInfo ?: return@update state
                val existing = dyn.params[param.key] ?: return@update state
                val updatedMap = dyn.params.toMutableMap()
                updatedMap[param.key] = existing.copy(
                    normalizedValue = if (dragging) existing.normalizedValue else ack.normalizedValue,
                    formattedValue = ack.formattedValue.ifBlank { existing.formattedValue },
                    physicalValue = if (dragging) existing.physicalValue else (ack.physicalValue ?: existing.physicalValue)
                )
                state.copy(activeFxEditor = cur.copy(dynamicsInfo = dyn.copy(params = updatedMap)))
            }
        }
    }

    private fun updateDynamicsParamOptimistically(
        paramKey: String,
        targetValue: Double,
        formatted: String
    ) {
        _uiState.update { state ->
            val cur = state.activeFxEditor ?: return@update state
            val dyn = cur.dynamicsInfo ?: return@update state
            val existing = dyn.params[paramKey] ?: return@update state
            val span = (existing.maxValue - existing.minValue).takeIf { kotlin.math.abs(it) > 1e-6 } ?: 1.0
            val estNorm = ((targetValue - existing.minValue) / span).toFloat().coerceIn(0f, 1f)
            val updatedMap = dyn.params.toMutableMap()
            updatedMap[paramKey] = existing.copy(
                physicalValue = targetValue,
                normalizedValue = estNorm,
                formattedValue = formatted
            )
            state.copy(activeFxEditor = cur.copy(dynamicsInfo = dyn.copy(params = updatedMap)))
        }
    }

    fun consumeFxEditorSnackbar() {
        _uiState.update { it.copy(fxEditorSnackbar = null) }
    }

    private fun postFxEditorSnackbar(message: String) {
        _uiState.update { it.copy(fxEditorSnackbar = nextSeq() to message) }
    }

    // --- Calibrated ReaEQ Physical-Unit Operations & Anti-Jump Control ---

    fun onReaEqBandDragStart(bandIndex: Int) {
        eqBandLockTracker.onDragStart(bandIndex)
    }

    fun onReaEqBandChange(
        bandIndex: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        bwOct: Double? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragStart(bandIndex)
        eqBandLockTracker.onEditDispatched(bandIndex, seq, nowMs())

        updateReaEqBandOptimistically(bandIndex, freqHz, gainDb, bwOct)

        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + 9000 + bandIndex)
        dispatchThrottled(key, throttleMs = currentDragThrottleMs()) {
            sendReaEqBandAndReadAck(
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                bandIndex = bandIndex,
                freqHz = freqHz,
                gainDb = gainDb,
                bwOct = bwOct,
                seqId = seq
            )
        }
    }

    fun onReaEqBandDragEnd(
        bandIndex: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        bwOct: Double? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        val now = nowMs()
        eqBandLockTracker.onDragEnd(bandIndex, seq, now)

        updateReaEqBandOptimistically(bandIndex, freqHz, gainDb, bwOct)

        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + 9000 + bandIndex)
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            sendReaEqBandAndReadAck(
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                bandIndex = bandIndex,
                freqHz = freqHz,
                gainDb = gainDb,
                bwOct = bwOct,
                seqId = seq
            )
        }
    }

    fun setReaEqBandType(bandIndex: Int, filterType: EqFilterType) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        // Optimistic band type update
        _uiState.update { state ->
            val cur = state.activeFxEditor ?: return@update state
            val reaInfo = cur.reaEqInfo
            val updatedRea = reaInfo?.copy(
                bands = reaInfo.bands.map { b ->
                    if (b.bandIndex == bandIndex) b.copy(filterType = filterType) else b
                }
            )
            state.copy(activeFxEditor = cur.copy(reaEqInfo = updatedRea))
        }
        viewModelScope.launch {
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.setReaEqBandType(seq, editor.trackIndex, editor.fxIndex, bandIndex, filterType)
            apiClient.sendBridgeCommand(profile, cmd)
            delay(160L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    fun addReaEqBand(bandType: EqFilterType, freqHz: Double) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true, fxEditorError = null) }
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.addReaEqBand(seq, editor.trackIndex, editor.fxIndex, bandType, freqHz)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                val msg = "Failed to send Add Band command to REAPER."
                _uiState.update { it.copy(isLoadingFxEditor = false, fxEditorError = msg) }
                postFxEditorSnackbar(msg)
                return@launch
            }
            waitAndApplyFxInfoAfterMutation(editor.trackIndex, editor.fxIndex, seq, "Added ${bandType.displayName} band.")
        }
    }

    fun deleteReaEqBand(bandIndex: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        val currentCount = editor.reaEqInfo?.bandCount ?: editor.reaEqBands.size
        if (currentCount <= 1) {
            showToast("At least one EQ band must remain.")
            return
        }
        val seq = nextSeq()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true, fxEditorError = null) }
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.deleteReaEqBand(seq, editor.trackIndex, editor.fxIndex, bandIndex)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                val msg = "Failed to send Delete Band command to REAPER."
                _uiState.update { it.copy(isLoadingFxEditor = false, fxEditorError = msg) }
                postFxEditorSnackbar(msg)
                return@launch
            }
            eqBandLockTracker.clear()
            waitAndApplyFxInfoAfterMutation(editor.trackIndex, editor.fxIndex, seq, "Deleted Band ${bandIndex + 1}.")
        }
    }

    fun resetReaEqBand(bandIndex: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragEnd(bandIndex, seq, nowMs())
        updateReaEqBandOptimistically(bandIndex, freqHz = null, gainDb = 0.0, bwOct = 1.0)
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.resetReaEqBand(seq, editor.trackIndex, editor.fxIndex, bandIndex)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            delay(180L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    private suspend fun waitAndApplyFxInfoAfterMutation(
        trackIndex: Int,
        fxIndex: Int,
        expectedSeq: Long,
        successToast: String
    ) {
        val profile = targetProfile()
        var refreshed: FxPluginInfo? = null
        var matchedCmdOk: Boolean? = null
        var matchedCmdErr: String? = null
        val startMs = nowMs()
        val timeoutMs = 1500L

        while (nowMs() - startMs < timeoutMs) {
            delay(140L)
            val cmdRes = apiClient.getBridgeCmdResult(profile).getOrNull()
            if (cmdRes != null && cmdRes.seqTag == expectedSeq) {
                matchedCmdOk = cmdRes.ok
                matchedCmdErr = cmdRes.errorMessage.takeIf { it.isNotBlank() }
            }
            val parsed = apiClient.getBridgeFxInfo(profile).getOrNull()
            if (parsed != null && parsed.trackIndex == trackIndex && parsed.fxIndex == fxIndex &&
                parsed.seqTag == expectedSeq
            ) {
                refreshed = parsed
                if (matchedCmdOk != null) break
            }
            if (matchedCmdOk == false) {
                // Error already reported by bridge; grab latest fx_info once and stop waiting
                if (refreshed == null && parsed != null && parsed.trackIndex == trackIndex && parsed.fxIndex == fxIndex) {
                    refreshed = parsed
                }
                break
            }
        }

        // If seq never arrived in cmd_result within 1500ms, surface an explicit timeout error (never fail silently)
        val finalError = when {
            matchedCmdOk == false -> matchedCmdErr
                ?: refreshed?.bridgeError?.takeIf { it.isNotBlank() }
                ?: "REAPER bridge failed to update EQ bands."
            matchedCmdOk == null -> refreshed?.bridgeError?.takeIf { it.isNotBlank() }
                ?: "No confirmation from ReaMix_Bridge.lua within 1500ms. Replace ReaMix_Bridge.lua (v2.8) and restart REAPER."
            else -> refreshed?.bridgeError?.takeIf { it.isNotBlank() }
        }

        if (refreshed != null) {
            _uiState.update { state ->
                state.copy(
                    activeFxEditor = refreshed,
                    isLoadingFxEditor = false,
                    fxEditorError = finalError
                )
            }
            if (!finalError.isNullOrBlank()) {
                postFxEditorSnackbar(finalError)
            } else {
                postFxEditorSnackbar(successToast)
            }
        } else {
            val errMsg = finalError
                ?: "No confirmation from ReaMix_Bridge.lua within 1500ms. Replace ReaMix_Bridge.lua (v2.8) and restart REAPER."
            _uiState.update {
                it.copy(
                    isLoadingFxEditor = false,
                    fxEditorError = errMsg
                )
            }
            postFxEditorSnackbar(errMsg)
        }
    }

    // --- Universal Third-Party Parametric EQ Operations (Pro-Q 4, Kirchhoff, TDR Nova, etc.) ---

    fun onUniversalEqBandDragStart(slot: Int) {
        eqBandLockTracker.onDragStart(slot)
    }

    fun onUniversalEqBandChange(
        slot: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        qOrBw: Double? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragStart(slot)
        eqBandLockTracker.onEditDispatched(slot, seq, nowMs())

        updateUniversalEqBandOptimistically(slot, freqHz, gainDb, qOrBw, enabled = null, shape = null)

        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + 8000 + slot)
        dispatchThrottled(key, throttleMs = currentDragThrottleMs()) {
            sendUniversalEqBandAndReadAck(
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                slot = slot,
                freqHz = freqHz,
                gainDb = gainDb,
                qOrBw = qOrBw,
                enabled = null,
                shapeNorm = null,
                seqId = seq
            )
        }
    }

    fun onUniversalEqBandDragEnd(
        slot: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        qOrBw: Double? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragEnd(slot, seq, nowMs())

        updateUniversalEqBandOptimistically(slot, freqHz, gainDb, qOrBw, enabled = null, shape = null)

        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + 8000 + slot)
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            sendUniversalEqBandAndReadAck(
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                slot = slot,
                freqHz = freqHz,
                gainDb = gainDb,
                qOrBw = qOrBw,
                enabled = null,
                shapeNorm = null,
                seqId = seq
            )
        }
    }

    fun toggleUniversalEqBandEnabled(slot: Int, enabled: Boolean) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragEnd(slot, seq, nowMs())
        updateUniversalEqBandOptimistically(slot, null, null, null, enabled = enabled, shape = null)
        viewModelScope.launch {
            sendUniversalEqBandAndReadAck(
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                slot = slot,
                freqHz = null,
                gainDb = null,
                qOrBw = null,
                enabled = enabled,
                shapeNorm = null,
                seqId = seq
            )
        }
    }

    fun setUniversalEqBandShape(slot: Int, shape: EqShapeOption) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        eqBandLockTracker.onDragEnd(slot, seq, nowMs())
        updateUniversalEqBandOptimistically(slot, null, null, null, enabled = null, shape = shape)
        viewModelScope.launch {
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.setEqBand(
                seqId = seq,
                trackIndex = editor.trackIndex,
                fxIndex = editor.fxIndex,
                slotIndex = slot,
                shapeNorm = shape.norm
            )
            apiClient.sendBridgeCommand(profile, cmd)
            delay(160L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    fun addUniversalEqBand(freqHz: Double, filterType: EqFilterType = EqFilterType.BAND) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true, fxEditorError = null) }
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.addEqBand(seq, editor.trackIndex, editor.fxIndex, filterType, freqHz)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                val msg = "Failed to send Add Band command to REAPER."
                _uiState.update { it.copy(isLoadingFxEditor = false, fxEditorError = msg) }
                postFxEditorSnackbar(msg)
                return@launch
            }
            waitAndApplyFxInfoAfterMutation(editor.trackIndex, editor.fxIndex, seq, "Added ${filterType.displayName} band.")
        }
    }

    fun deleteUniversalEqBand(slot: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true, fxEditorError = null) }
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.deleteEqBand(seq, editor.trackIndex, editor.fxIndex, slot)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                val msg = "Failed to send Delete Band command to REAPER."
                _uiState.update { it.copy(isLoadingFxEditor = false, fxEditorError = msg) }
                postFxEditorSnackbar(msg)
                return@launch
            }
            eqBandLockTracker.clear()
            waitAndApplyFxInfoAfterMutation(editor.trackIndex, editor.fxIndex, seq, "Deleted Band $slot.")
        }
    }

    fun resetUniversalEqBand(slot: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        val seq = nextSeq()
        val isQ = editor.eqInfo?.qMode == EqQMode.Q
        eqBandLockTracker.onDragEnd(slot, seq, nowMs())
        updateUniversalEqBandOptimistically(
            slot = slot,
            freqHz = null,
            gainDb = 0.0,
            qOrBw = if (isQ) 1.0 else 1.0,
            enabled = null,
            shape = null
        )
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.resetEqBand(seq, editor.trackIndex, editor.fxIndex, slot)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            delay(180L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    private suspend fun sendUniversalEqBandAndReadAck(
        trackIndex: Int,
        fxIndex: Int,
        slot: Int,
        freqHz: Double?,
        gainDb: Double?,
        qOrBw: Double?,
        enabled: Boolean?,
        shapeNorm: Float?,
        seqId: Long
    ) {
        val profile = targetProfile()
        val cmd = BridgeCommandBuilder.setEqBand(
            seqId = seqId,
            trackIndex = trackIndex,
            fxIndex = fxIndex,
            slotIndex = slot,
            freqHz = freqHz,
            gainDb = gainDb,
            qOrBw = qOrBw,
            enabled = enabled,
            shapeNorm = shapeNorm
        )
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return

        delay(if (_uiState.value.effectiveConnectionMode.isUsb) 28L else 55L)
        val ack = apiClient.getBridgeReaEqBandAck(profile).getOrNull() ?: return
        if (ack.trackIndex != trackIndex || ack.fxIndex != fxIndex || ack.slot != slot) return

        if (!eqBandLockTracker.shouldAcceptServerUpdate(slot, ack.seqTag, nowMs())) return

        updateUniversalEqBandOptimistically(
            slot = slot,
            freqHz = ack.freqHz,
            gainDb = ack.gainDb,
            qOrBw = ack.qOrBw,
            enabled = ack.isEnabled,
            shape = null,
            freqFmt = ack.freqFormatted.takeIf { it.isNotBlank() },
            gainFmt = ack.gainFormatted.takeIf { it.isNotBlank() },
            qFmt = ack.bwFormatted.takeIf { it.isNotBlank() }
        )
    }

    private fun updateUniversalEqBandOptimistically(
        slot: Int,
        freqHz: Double?,
        gainDb: Double?,
        qOrBw: Double?,
        enabled: Boolean?,
        shape: EqShapeOption?,
        freqFmt: String? = null,
        gainFmt: String? = null,
        qFmt: String? = null
    ) {
        _uiState.update { state ->
            val cur = state.activeFxEditor ?: return@update state
            val eqInfo = cur.eqInfo ?: return@update state
            val isQ = eqInfo.qMode == EqQMode.Q
            val updatedBands = eqInfo.bands.map { b ->
                if (b.slot != slot) {
                    b
                } else {
                    val nextFreq = freqHz?.coerceIn(eqInfo.minFreqHz, eqInfo.maxFreqHz) ?: b.freqHz
                    val nextGain = gainDb?.coerceIn(eqInfo.minGainDb, eqInfo.maxGainDb) ?: b.gainDb
                    val nextQ = qOrBw?.let {
                        if (isQ) it.coerceIn(0.025, 40.0) else it.coerceIn(EqMath.MIN_BW_OCT, EqMath.MAX_BW_OCT)
                    } ?: b.qOrBw
                    b.copy(
                        freqHz = nextFreq,
                        gainDb = nextGain,
                        qOrBw = nextQ,
                        isEnabled = enabled ?: b.isEnabled,
                        filterType = shape?.filterType ?: b.filterType,
                        rawTypeLabel = shape?.label ?: b.rawTypeLabel,
                        freqFormatted = freqFmt ?: EqMath.formatFreqHz(nextFreq),
                        gainFormatted = gainFmt ?: EqMath.formatGainDb(nextGain),
                        qFormatted = qFmt ?: if (isQ) EqMath.formatQFactor(nextQ) else EqMath.formatBandwidthOct(nextQ)
                    )
                }
            }
            state.copy(activeFxEditor = cur.copy(eqInfo = eqInfo.copy(bands = updatedBands)))
        }
    }

    private suspend fun sendReaEqBandAndReadAck(
        trackIndex: Int,
        fxIndex: Int,
        bandIndex: Int,
        freqHz: Double?,
        gainDb: Double?,
        bwOct: Double?,
        seqId: Long
    ) {
        val profile = targetProfile()
        val cmd = BridgeCommandBuilder.setReaEqBand(seqId, trackIndex, fxIndex, bandIndex, freqHz, gainDb, bwOct)
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return

        delay(if (_uiState.value.effectiveConnectionMode.isUsb) 25L else 50L)
        val ack = apiClient.getBridgeReaEqBandAck(profile).getOrNull() ?: return
        if (ack.trackIndex != trackIndex || ack.fxIndex != fxIndex || ack.bandIndex != bandIndex) return

        // Discard stale acks or overwrites while user is actively dragging that band
        if (!eqBandLockTracker.shouldAcceptServerUpdate(bandIndex, ack.seqTag, nowMs())) return

        updateReaEqBandOptimistically(
            bandIndex = bandIndex,
            freqHz = ack.freqHz,
            gainDb = ack.gainDb,
            bwOct = ack.bwOct
        )
    }

    private fun updateReaEqBandOptimistically(
        bandIndex: Int,
        freqHz: Double?,
        gainDb: Double?,
        bwOct: Double?
    ) {
        _uiState.update { state ->
            val cur = state.activeFxEditor ?: return@update state
            val reaInfo = cur.reaEqInfo ?: return@update state
            val logScale = reaInfo.logScale

            val updatedBands = reaInfo.bands.map { b ->
                if (b.bandIndex != bandIndex) {
                    b
                } else {
                    val nextFreq = freqHz?.coerceIn(EqMath.MIN_FREQ_HZ, EqMath.MAX_FREQ_HZ) ?: b.freqHz
                    val nextGain = gainDb?.coerceIn(-90.0, b.gainMaxDb.coerceAtLeast(12.04)) ?: b.gainDb
                    val nextBw = bwOct?.coerceIn(EqMath.MIN_BW_OCT, EqMath.MAX_BW_OCT) ?: b.bwOct
                    val nextRaw = EqMath.gainDbToReaEqRawLinear(nextGain, b.gainMinRaw, b.gainMaxRaw)
                    b.copy(
                        freqHz = nextFreq,
                        gainDb = nextGain,
                        gainRaw = nextRaw,
                        bwOct = nextBw,
                        freqNorm = EqMath.reaEqFreqHzToNorm(nextFreq, logScale),
                        gainNorm = EqMath.gainDbToReaEqNorm(nextGain, b.gainMaxRaw),
                        bwNorm = EqMath.octavesToReaEqNorm(nextBw)
                    )
                }
            }

            val targetBand = updatedBands.firstOrNull { it.bandIndex == bandIndex }
            val updatedParams = if (targetBand != null) {
                cur.parameters.map { p ->
                    when (p.index) {
                        targetBand.freqParamIndex -> p.copy(
                            normalizedValue = targetBand.freqNorm,
                            formattedValue = EqMath.formatFreqHz(targetBand.freqHz)
                        )
                        targetBand.gainParamIndex -> p.copy(
                            normalizedValue = targetBand.gainNorm,
                            formattedValue = EqMath.formatGainDb(targetBand.gainDb)
                        )
                        targetBand.bwParamIndex -> p.copy(
                            normalizedValue = targetBand.bwNorm,
                            formattedValue = EqMath.formatBandwidthOct(targetBand.bwOct)
                        )
                        else -> p
                    }
                }
            } else {
                cur.parameters
            }

            state.copy(
                activeFxEditor = cur.copy(
                    parameters = updatedParams,
                    reaEqInfo = reaInfo.copy(bands = updatedBands)
                )
            )
        }
    }

    fun refreshActiveFxEditor() {
        val current = _uiState.value.activeFxEditor ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true, fxEditorError = null) }
            fetchFxInfoPage(current.trackIndex, current.fxIndex, page = 0, append = false)
        }
    }

    fun loadMoreFxParameters() {
        val current = _uiState.value.activeFxEditor ?: return
        if (!current.hasMorePages || _uiState.value.isLoadingFxEditor) return
        val nextPage = (current.parameters.size / current.pageSize.coerceAtLeast(1))
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFxEditor = true) }
            fetchFxInfoPage(current.trackIndex, current.fxIndex, page = nextPage, append = true)
        }
    }

    private suspend fun fetchFxInfoPage(
        trackIndex: Int,
        fxIndex: Int,
        page: Int,
        append: Boolean,
        fxGuid: String = ""
    ) {
        val profile = targetProfile()
        val prevEditor = _uiState.value.activeFxEditor
        val prevTs = prevEditor?.timestampMs ?: 0L
        val resolvedGuid = fxGuid.ifBlank {
            prevEditor?.takeIf { it.trackIndex == trackIndex && it.fxIndex == fxIndex }?.fxGuid.orEmpty()
        }
        val cmd = BridgeCommandBuilder.getFxInfo(nextSeq(), trackIndex, fxIndex, page, FX_EDITOR_PAGE_SIZE, resolvedGuid)
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
            _uiState.update {
                it.copy(isLoadingFxEditor = false, fxEditorError = "Failed to query plugin parameters.")
            }
            return
        }

        var loaded: FxPluginInfo? = null
        for (attempt in 0 until 5) {
            delay(if (attempt == 0) 140L else 120L)
            val parsed = apiClient.getBridgeFxInfo(profile).getOrNull() ?: continue
            if (parsed.trackIndex == trackIndex && parsed.fxIndex == fxIndex &&
                (parsed.timestampMs != prevTs || attempt >= 3)
            ) {
                loaded = parsed
                break
            }
        }

        if (loaded == null) {
            _uiState.update {
                it.copy(
                    isLoadingFxEditor = false,
                    fxEditorError = "Bridge did not respond with plugin info. Make sure ReaMix_Bridge.lua v2.11 is running in REAPER."
                )
            }
            return
        }

        val now = nowMs()
        val enabledLocked = isLocked(ParamLockKey(trackIndex, LockedParam.FX_ENABLED, fxIndex), now)
        _uiState.update { state ->
            val prev = state.activeFxEditor
            if (prev == null || prev.trackIndex != trackIndex || prev.fxIndex != fxIndex) {
                return@update state
            }
            val mergedParams = if (append) {
                val byIdx = LinkedHashMap<Int, FxParameter>()
                prev.parameters.forEach { byIdx[it.index] = it }
                loaded.parameters.forEach { incoming ->
                    val lockKey = ParamLockKey(trackIndex, LockedParam.FX_PARAM, fxIndex * 10_000 + incoming.index)
                    if (!isLocked(lockKey, now) || !byIdx.containsKey(incoming.index)) {
                        byIdx[incoming.index] = incoming
                    }
                }
                byIdx.values.sortedBy { it.index }
            } else {
                val prevByIdx = prev.parameters.associateBy { it.index }
                loaded.parameters.map { incoming ->
                    val lockKey = ParamLockKey(trackIndex, LockedParam.FX_PARAM, fxIndex * 10_000 + incoming.index)
                    if (isLocked(lockKey, now) && prevByIdx[incoming.index] != null) {
                        prevByIdx[incoming.index]!!
                    } else {
                        incoming
                    }
                }
            }

            // Anti-jump ReaEQ merge: preserve locked bands (actively dragged or within 500ms cooldown)
            val mergedReaEq = loaded.reaEqInfo?.let { incomingRea ->
                val prevBandsByIdx = prev.reaEqInfo?.bands?.associateBy { it.bandIndex }.orEmpty()
                val mergedBands: List<ReaEqBandDetail> = incomingRea.bands.map { incBand ->
                    val prevBand = prevBandsByIdx[incBand.bandIndex]
                    if (prevBand != null && !eqBandLockTracker.shouldAcceptServerUpdate(incBand.bandIndex, loaded.seqTag, now)) {
                        prevBand.copy(
                            filterType = incBand.filterType,
                            isEnabled = incBand.isEnabled
                        )
                    } else {
                        incBand
                    }
                }
                incomingRea.copy(bands = mergedBands)
            }

            // Anti-jump Universal EQ merge: preserve locked slots (actively dragged or within 500ms cooldown)
            val mergedEq = loaded.eqInfo?.let { incomingEq ->
                val prevBySlot = prev.eqInfo?.bands?.associateBy { it.slot }.orEmpty()
                val mergedEqBands: List<UniversalEqBandDetail> = incomingEq.bands.map { incBand ->
                    val prevBand = prevBySlot[incBand.slot]
                    if (prevBand != null && !eqBandLockTracker.shouldAcceptServerUpdate(incBand.slot, loaded.seqTag, now)) {
                        prevBand.copy(
                            shapeOptions = if (incBand.shapeOptions.isNotEmpty()) incBand.shapeOptions else prevBand.shapeOptions
                        )
                    } else {
                        incBand
                    }
                }
                incomingEq.copy(bands = mergedEqBands)
            }

            // Anti-jump Dynamics merge: preserve locked dynamics knobs during drag/cooldown
            val mergedDynamics = loaded.dynamicsInfo?.let { incomingDyn ->
                val prevParams = prev.dynamicsInfo?.params.orEmpty()
                val mergedMap = linkedMapOf<String, DynamicsParam>()
                incomingDyn.params.forEach { (k, incParam) ->
                    val lockKey = ParamLockKey(trackIndex, LockedParam.FX_PARAM, fxIndex * 10_000 + incParam.paramIndex)
                    val prevParam = prevParams[k]
                    mergedMap[k] = if (prevParam != null && isLocked(lockKey, now)) prevParam else incParam
                }
                incomingDyn.copy(params = mergedMap)
            }

            state.copy(
                activeFxEditor = loaded.copy(
                    isEnabled = if (enabledLocked) prev.isEnabled else loaded.isEnabled,
                    fxGuid = loaded.fxGuid.ifBlank { prev.fxGuid },
                    parameters = mergedParams,
                    reaEqInfo = mergedReaEq,
                    eqInfo = mergedEq,
                    dynamicsInfo = mergedDynamics
                ),
                isLoadingFxEditor = false,
                fxEditorError = loaded.bridgeError
            )
        }
    }

    fun onFxParamDragStart(paramIndex: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + paramIndex)
        activeDrags[key] = true
    }

    fun onFxParamChange(
        paramIndex: Int,
        normalizedValue: Float,
        optimisticFormatted: String? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val clamped = normalizedValue.coerceIn(0f, 1f)
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + paramIndex)
        activeDrags[key] = true

        updateFxParamOptimistically(paramIndex, clamped, optimisticFormatted)

        dispatchThrottled(key, throttleMs = currentDragThrottleMs()) {
            sendFxParamAndReadAck(editor.trackIndex, editor.fxIndex, paramIndex, clamped)
        }
    }

    fun onFxParamDragEnd(
        paramIndex: Int,
        finalNormalizedValue: Float,
        optimisticFormatted: String? = null
    ) {
        val editor = _uiState.value.activeFxEditor ?: return
        val clamped = finalNormalizedValue.coerceIn(0f, 1f)
        val key = ParamLockKey(editor.trackIndex, LockedParam.FX_PARAM, editor.fxIndex * 10_000 + paramIndex)

        updateFxParamOptimistically(paramIndex, clamped, optimisticFormatted)
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            sendFxParamAndReadAck(editor.trackIndex, editor.fxIndex, paramIndex, clamped)
        }
    }

    private suspend fun sendFxParamAndReadAck(
        trackIndex: Int,
        fxIndex: Int,
        paramIndex: Int,
        normalizedValue: Float
    ) {
        val profile = targetProfile()
        val cmd = BridgeCommandBuilder.setFxParam(nextSeq(), trackIndex, fxIndex, paramIndex, normalizedValue)
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return

        delay(45L)
        val ack = apiClient.getBridgeFxParamAck(profile).getOrNull() ?: return
        if (ack.trackIndex == trackIndex && ack.fxIndex == fxIndex && ack.paramIndex == paramIndex) {
            val key = ParamLockKey(trackIndex, LockedParam.FX_PARAM, fxIndex * 10_000 + paramIndex)
            val dragging = activeDrags[key] == true
            _uiState.update { state ->
                val cur = state.activeFxEditor ?: return@update state
                if (cur.trackIndex != trackIndex || cur.fxIndex != fxIndex) return@update state
                val updatedParams = cur.parameters.map { p ->
                    if (p.index == paramIndex) {
                        p.copy(
                            normalizedValue = if (dragging) p.normalizedValue else ack.normalizedValue,
                            formattedValue = ack.formattedValue.ifBlank { p.formattedValue }
                        )
                    } else p
                }
                val updatedWet = cur.wetParam?.let { w ->
                    if (w.index == paramIndex) {
                        w.copy(
                            normalizedValue = if (dragging) w.normalizedValue else ack.normalizedValue,
                            formattedValue = ack.formattedValue.ifBlank { w.formattedValue }
                        )
                    } else w
                }
                state.copy(activeFxEditor = cur.copy(parameters = updatedParams, wetParam = updatedWet))
            }
        }
    }

    private fun updateFxParamOptimistically(
        paramIndex: Int,
        normalizedValue: Float,
        optimisticFormatted: String?
    ) {
        _uiState.update { state ->
            val cur = state.activeFxEditor ?: return@update state
            val updatedParams = cur.parameters.map { p ->
                if (p.index == paramIndex) {
                    p.copy(
                        normalizedValue = normalizedValue,
                        formattedValue = optimisticFormatted ?: p.formattedValue
                    )
                } else p
            }
            val updatedWet = cur.wetParam?.let { w ->
                if (w.index == paramIndex) {
                    w.copy(
                        normalizedValue = normalizedValue,
                        formattedValue = optimisticFormatted ?: w.formattedValue
                    )
                } else w
            }
            state.copy(activeFxEditor = cur.copy(parameters = updatedParams, wetParam = updatedWet))
        }
    }

    fun setFxNamedConfigParm(parmName: String, value: String) {
        val editor = _uiState.value.activeFxEditor ?: return
        viewModelScope.launch {
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.setFxConfig(nextSeq(), editor.trackIndex, editor.fxIndex, parmName, value)
            apiClient.sendBridgeCommand(profile, cmd)
            delay(160L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    fun navigateFxPreset(delta: Int) {
        val editor = _uiState.value.activeFxEditor ?: return
        viewModelScope.launch {
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.navigateFxPreset(nextSeq(), editor.trackIndex, editor.fxIndex, delta)
            apiClient.sendBridgeCommand(profile, cmd)
            delay(180L)
            fetchFxInfoPage(editor.trackIndex, editor.fxIndex, page = 0, append = false)
        }
    }

    fun toggleActiveFxEnabled() {
        val editor = _uiState.value.activeFxEditor ?: return
        togglePluginEnabled(editor.trackIndex, editor.fxIndex, editor.fxGuid)
    }

    fun togglePinnedFxParam(pluginName: String, paramIndex: Int) {
        viewModelScope.launch {
            preferencesRepository.togglePinnedFxParam(pluginName, paramIndex)
        }
    }

    // --- Navigation & Dialog Controls ---

    fun openConnectionScreen() {
        _uiState.update { it.copy(currentScreen = AppScreen.CONNECTION_SETTINGS) }
    }

    fun openMixerScreen() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.MIXER,
                connectionTestResult = null
            )
        }
    }

    fun toggleSearchVisible() {
        _uiState.update { state ->
            val nextVisible = !state.isSearchVisible
            state.copy(
                isSearchVisible = nextVisible,
                searchQuery = if (!nextVisible) "" else state.searchQuery
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun cycleTimeDisplayMode() {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(timeDisplayMode = it.timeDisplayMode.next()) }
        }
    }

    fun togglePinMasterFader() {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(pinMasterFader = !it.pinMasterFader) }
        }
    }

    fun openMarkersSheet() {
        _uiState.update { it.copy(isMarkersSheetOpen = true) }
        refreshMarkersAndRegions()
    }

    fun closeMarkersSheet() {
        _uiState.update { it.copy(isMarkersSheetOpen = false) }
    }

    fun openTempoSheet() {
        _uiState.update { it.copy(isTempoSheetOpen = true) }
        refreshBridgeStateOnce()
    }

    fun closeTempoSheet() {
        _uiState.update { it.copy(isTempoSheetOpen = false) }
    }

    fun openAddTrackDialog() {
        _uiState.update { it.copy(isAddTrackDialogOpen = true) }
    }

    fun closeAddTrackDialog() {
        _uiState.update { it.copy(isAddTrackDialogOpen = false) }
    }

    fun openBridgeSetupDialog() {
        _uiState.update { it.copy(isBridgeSetupDialogOpen = true) }
    }

    fun closeBridgeSetupDialog() {
        _uiState.update { it.copy(isBridgeSetupDialogOpen = false) }
    }

    fun requestDeleteTrack(track: ReaperTrack) {
        if (track.isMaster) return
        _uiState.update { it.copy(pendingDeleteTrack = track) }
    }

    fun dismissDeleteTrack() {
        _uiState.update { it.copy(pendingDeleteTrack = null) }
    }

    fun openQuickRename(track: ReaperTrack) {
        _uiState.update { it.copy(quickRenameTrack = track) }
    }

    fun closeQuickRename() {
        _uiState.update { it.copy(quickRenameTrack = null) }
    }

    fun openQuickColor(track: ReaperTrack) {
        _uiState.update { it.copy(quickColorTrack = track) }
    }

    fun closeQuickColor() {
        _uiState.update { it.copy(quickColorTrack = null) }
    }

    fun openAddPluginDialog(trackIndex: Int) {
        _uiState.update {
            it.copy(
                quickAddFxTrackIndex = trackIndex,
                installedFxError = null
            )
        }
        val state = _uiState.value
        if (state.bridgeState.isOnline && state.installedFxPage == null && !state.isLoadingInstalledFx) {
            refreshInstalledFxCatalog(forceRefresh = false)
        }
    }

    fun closeAddPluginDialog() {
        installedFxSearchJob?.cancel()
        _uiState.update { it.copy(quickAddFxTrackIndex = null) }
    }

    fun consumeAddedFxBanner() {
        addedFxBannerClearJob?.cancel()
        _uiState.update { it.copy(addedFxBanner = null) }
    }

    fun updateInstalledFxSearch(query: String) {
        _uiState.update { it.copy(installedFxSearchQuery = query) }
        val filter = _uiState.value.installedFxFormatFilter
        if (filter == "FAVORITES" || filter == "RECENT") return
        if (!_uiState.value.bridgeState.isOnline) return

        installedFxSearchJob?.cancel()
        installedFxSearchJob = viewModelScope.launch {
            delay(200L)
            fetchInstalledFxPage(page = 0, append = false, forceRefresh = false)
        }
    }

    fun selectInstalledFxFormat(format: String) {
        val cleaned = format.uppercase(Locale.US)
        _uiState.update { it.copy(installedFxFormatFilter = cleaned, installedFxError = null) }
        if (cleaned == "FAVORITES" || cleaned == "RECENT") return
        if (_uiState.value.bridgeState.isOnline) {
            installedFxSearchJob?.cancel()
            viewModelScope.launch {
                fetchInstalledFxPage(page = 0, append = false, forceRefresh = false)
            }
        }
    }

    fun refreshInstalledFxCatalog(forceRefresh: Boolean = true) {
        if (!_uiState.value.bridgeState.isOnline) {
            _uiState.update {
                it.copy(
                    isLoadingInstalledFx = false,
                    installedFxError = "Bridge offline. Start ReaMix_Bridge.lua v2.8 in REAPER to browse all installed plugins."
                )
            }
            return
        }
        installedFxSearchJob?.cancel()
        viewModelScope.launch {
            fetchInstalledFxPage(page = 0, append = false, forceRefresh = forceRefresh)
        }
    }

    fun loadMoreInstalledFx() {
        val state = _uiState.value
        val pageInfo = state.installedFxPage ?: return
        if (state.isLoadingInstalledFx || !pageInfo.hasMore) return
        if (state.installedFxFormatFilter == "FAVORITES" || state.installedFxFormatFilter == "RECENT") return
        val nextPage = pageInfo.page + 1
        viewModelScope.launch {
            fetchInstalledFxPage(page = nextPage, append = true, forceRefresh = false)
        }
    }

    private suspend fun fetchInstalledFxPage(
        page: Int,
        append: Boolean,
        forceRefresh: Boolean
    ) {
        val state = _uiState.value
        val profile = state.effectiveProfile
        if (profile.cleanHost.isBlank() || !state.bridgeState.isOnline) return

        _uiState.update { it.copy(isLoadingInstalledFx = true, installedFxError = null) }
        val seq = nextSeq()
        val formatParam = when (state.installedFxFormatFilter.uppercase(Locale.US)) {
            "ALL", "FAVORITES", "RECENT" -> "ALL"
            else -> state.installedFxFormatFilter
        }
        val cmd = BridgeCommandBuilder.listInstalledFx(
            seqId = seq,
            query = state.installedFxSearchQuery,
            formatFilter = formatParam,
            page = page,
            pageSize = INSTALLED_FX_PAGE_SIZE,
            forceRefresh = forceRefresh
        )
        if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
            _uiState.update {
                it.copy(isLoadingInstalledFx = false, installedFxError = "Failed to query installed plugins from REAPER.")
            }
            return
        }

        var loaded: InstalledFxPage? = null
        val startMs = nowMs()
        val timeoutMs = if (forceRefresh || state.installedFxPage == null) 3500L else 1800L
        while (nowMs() - startMs < timeoutMs) {
            delay(130L)
            val parsed = apiClient.getBridgeInstalledFx(profile).getOrNull() ?: continue
            if (parsed.seqTag == seq) {
                loaded = parsed
                break
            }
        }

        if (loaded == null) {
            _uiState.update {
                it.copy(
                    isLoadingInstalledFx = false,
                    installedFxError = "No plugin catalog received. Update ReaMix_Bridge.lua to v2.8 and restart REAPER."
                )
            }
            return
        }

        _uiState.update { current ->
            val combinedItems = if (append) {
                val seen = HashSet<String>()
                buildList {
                    current.installedFxItems.forEach {
                        if (seen.add(it.id.lowercase(Locale.US))) add(it)
                    }
                    loaded.items.forEach {
                        if (seen.add(it.id.lowercase(Locale.US))) add(it)
                    }
                }
            } else {
                loaded.items
            }
            current.copy(
                installedFxPage = loaded,
                installedFxItems = combinedItems,
                isLoadingInstalledFx = false,
                installedFxError = null
            )
        }
    }

    // --- Track & Global Automation Modes (v2.7) ---

    fun openTrackAutomationPicker(trackIndex: Int) {
        _uiState.update { it.copy(automationPickerTrackIndex = trackIndex) }
    }

    fun closeTrackAutomationPicker() {
        _uiState.update { it.copy(automationPickerTrackIndex = null) }
    }

    fun openGlobalAutomationSheet() {
        _uiState.update { it.copy(isGlobalAutomationSheetOpen = true) }
    }

    fun closeGlobalAutomationSheet() {
        _uiState.update { it.copy(isGlobalAutomationSheetOpen = false) }
    }

    fun setTrackAutomationMode(trackIndex: Int, mode: TrackAutomationMode) {
        val lockKey = ParamLockKey(trackIndex, LockedParam.AUTOMATION_MODE)
        cooldownUntilMs[lockKey] = nowMs() + AUTOMATION_LOCK_COOLDOWN_MS

        _uiState.update { state ->
            val updatedMap = state.bridgeState.trackAutomationModes.toMutableMap()
            updatedMap[trackIndex] = mode
            state.copy(
                tracks = state.tracks.map { t ->
                    if (t.index == trackIndex) t.copy(automationMode = mode) else t
                },
                bridgeState = state.bridgeState.copy(trackAutomationModes = updatedMap),
                automationPickerTrackIndex = null
            )
        }

        viewModelScope.launch {
            val profile = targetProfile()
            val result = if (_uiState.value.bridgeState.isOnline) {
                apiClient.sendBridgeCommand(
                    profile,
                    BridgeCommandBuilder.setTrackAutomationMode(nextSeq(), trackIndex, mode)
                )
            } else {
                apiClient.setTrackAutomationModeNative(profile, trackIndex, mode.code)
            }
            if (result.isFailure) {
                showToast("Failed to set automation mode.")
            } else if (_uiState.value.bridgeState.isOnline) {
                delay(160L)
                refreshBridgeStateOnce()
            }
        }
    }

    fun setGlobalAutomationOverride(override: GlobalAutomationOverride) {
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Global automation override requires ReaMix_Bridge.lua v2.8.")
            _uiState.update { it.copy(isGlobalAutomationSheetOpen = false) }
            openBridgeSetupDialog()
            return
        }
        val lockKey = ParamLockKey(0, LockedParam.GLOBAL_AUTOMATION)
        cooldownUntilMs[lockKey] = nowMs() + AUTOMATION_LOCK_COOLDOWN_MS
        _uiState.update { state ->
            state.copy(
                bridgeState = state.bridgeState.copy(globalAutomationOverride = override),
                isGlobalAutomationSheetOpen = false
            )
        }
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.setGlobalAutomationOverride(nextSeq(), override)
            if (apiClient.sendBridgeCommand(targetProfile(), cmd).isFailure) {
                showToast("Failed to set global automation override.")
            } else {
                delay(160L)
                refreshBridgeStateOnce()
            }
        }
    }

    fun showToast(message: String, showUndo: Boolean = false, durationMs: Long = 2800L) {
        toastClearJob?.cancel()
        _uiState.update { it.copy(statusToastMessage = message, statusToastUndoAction = showUndo) }
        toastClearJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { it.copy(statusToastMessage = null, statusToastUndoAction = false) }
        }
    }

    fun dismissToast() {
        toastClearJob?.cancel()
        _uiState.update { it.copy(statusToastMessage = null, statusToastUndoAction = false) }
    }

    // --- Channel Detail / Track Inspector Sheet ---

    fun openChannelDetail(trackIndex: Int) {
        _uiState.update {
            it.copy(
                detailTrackIndex = trackIndex,
                detailSends = emptyList(),
                sendsError = null,
                detailFxList = emptyList(),
                fxError = null
            )
        }
        refreshSelectedTrackSends(trackIndex)
        refreshTrackFxList(trackIndex)
        if (trackIndex > 0 && _uiState.value.bridgeState.isOnline) {
            refreshTrackInputs()
        }
    }

    fun closeChannelDetail() {
        _uiState.update {
            it.copy(
                detailTrackIndex = null,
                detailSends = emptyList(),
                isLoadingSends = false,
                sendsError = null,
                detailFxList = emptyList(),
                isLoadingFx = false,
                fxError = null
            )
        }
    }

    fun refreshSelectedTrackSends(trackIndex: Int? = _uiState.value.detailTrackIndex) {
        val idx = trackIndex ?: return
        val state = _uiState.value
        val track = state.tracks.firstOrNull { it.index == idx } ?: return

        if (track.sendCount <= 0) {
            _uiState.update {
                it.copy(detailSends = emptyList(), isLoadingSends = false, sendsError = null)
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSends = true, sendsError = null) }
            val namesMap = _uiState.value.tracks.associate { it.index to it.name }
            val result = apiClient.getTrackSends(
                profile = targetProfile(),
                trackIndex = idx,
                sendCount = track.sendCount,
                trackNamesByIndex = namesMap
            )
            result.fold(
                onSuccess = { sends ->
                    _uiState.update { current ->
                        if (current.detailTrackIndex != idx) current
                        else current.copy(
                            detailSends = sends,
                            isLoadingSends = false,
                            sendsError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        if (current.detailTrackIndex != idx) current
                        else current.copy(
                            isLoadingSends = false,
                            sendsError = error.localizedMessage ?: "Failed to load track sends."
                        )
                    }
                }
            )
        }
    }

    // --- Track Management (Native WebRC + ReaMix_Bridge.lua) ---

    fun createNewTrack(name: String, colorHex: String?) {
        _uiState.update { it.copy(isAddTrackDialogOpen = false) }
        viewModelScope.launch {
            val profile = targetProfile()
            val addResult = apiClient.addTrackAtEnd(profile)
            if (addResult.isFailure) {
                showToast("Failed to create track in REAPER.")
                return@launch
            }

            // Wait briefly for REAPER to append the track, then inspect NTRACK
            delay(130L)
            val newTrackIndex = apiClient.getTrackCount(profile).getOrNull()
            val cleanedName = name.trim()

            if (newTrackIndex != null && newTrackIndex > 0 && _uiState.value.bridgeState.isOnline) {
                if (cleanedName.isNotEmpty()) {
                    val renameCmd = BridgeCommandBuilder.renameTrack(nextSeq(), newTrackIndex, cleanedName)
                    apiClient.sendBridgeCommand(profile, renameCmd)
                    delay(120L)
                }
                if (!colorHex.isNullOrBlank()) {
                    val colorCmd = BridgeCommandBuilder.setTrackColor(nextSeq(), newTrackIndex, colorHex)
                    apiClient.sendBridgeCommand(profile, colorCmd)
                }
            } else if ((cleanedName.isNotEmpty() || !colorHex.isNullOrBlank()) && !_uiState.value.bridgeState.isOnline) {
                showToast("Track created. Enable ReaMix_Bridge.lua to apply custom name/color automatically.")
            } else {
                showToast("Track created.")
            }
        }
    }

    fun insertTrackAfter(trackIndex: Int) {
        viewModelScope.launch {
            val profile = targetProfile()
            apiClient.insertTrackAfter(profile, trackIndex).fold(
                onSuccess = { showToast("Inserted new track after #$trackIndex.") },
                onFailure = { showToast("Failed to insert track.") }
            )
        }
    }

    fun duplicateTrack(trackIndex: Int) {
        if (trackIndex <= 0) return
        viewModelScope.launch {
            val profile = targetProfile()
            apiClient.duplicateTrack(profile, trackIndex).fold(
                onSuccess = { showToast("Duplicated Track #$trackIndex.") },
                onFailure = { showToast("Failed to duplicate track.") }
            )
        }
    }

    fun confirmDeleteTrack() {
        val track = _uiState.value.pendingDeleteTrack ?: return
        _uiState.update { state ->
            state.copy(
                pendingDeleteTrack = null,
                detailTrackIndex = if (state.detailTrackIndex == track.index) null else state.detailTrackIndex
            )
        }
        viewModelScope.launch {
            val profile = targetProfile()
            apiClient.deleteTrack(profile, track.index).fold(
                onSuccess = { showToast("Deleted Track #${track.index} (${track.name}).") },
                onFailure = { showToast("Failed to delete track.") }
            )
        }
    }

    fun renameTrack(trackIndex: Int, newName: String) {
        val cleaned = newName.trim()
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Track rename requires ReaMix_Bridge.lua running in REAPER.")
            openBridgeSetupDialog()
            return
        }
        updateTrackOptimistically(trackIndex) {
            it.copy(name = cleaned.ifEmpty { if (trackIndex == 0) "MASTER" else "Track $trackIndex" })
        }
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.renameTrack(nextSeq(), trackIndex, cleaned)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            showToast("Renamed track.")
        }
    }

    fun setTrackColorHex(trackIndex: Int, hexColor: String) {
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Exact track colors require ReaMix_Bridge.lua. Use Random/Default in Basic Mode.")
            openBridgeSetupDialog()
            return
        }
        val parsedArgb = com.reamix.remote.data.parser.ReaperResponseParser.parseTrackColor(hexColor)
        cooldownUntilMs[ParamLockKey(trackIndex, LockedParam.COLOR)] = nowMs() + COLOR_LOCK_COOLDOWN_MS
        _uiState.update { state ->
            val updatedColors = state.bridgeState.trackColors.toMutableMap()
            updatedColors[trackIndex] = parsedArgb
            state.copy(
                tracks = state.tracks.map { t -> if (t.index == trackIndex) t.copy(colorArgb = parsedArgb) else t },
                bridgeState = state.bridgeState.copy(trackColors = updatedColors)
            )
        }
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.setTrackColor(nextSeq(), trackIndex, hexColor)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            delay(160L)
            refreshBridgeStateOnce()
        }
    }

    fun setTrackRandomColor(trackIndex: Int) {
        val state = _uiState.value
        if (state.bridgeState.isOnline) {
            val currentColorArgb = state.tracks.firstOrNull { it.index == trackIndex }?.colorArgb
            val vividHex = StudioColorGenerator.generateVividRandomColorHex(currentColorArgb)
            val parsedArgb = com.reamix.remote.data.parser.ReaperResponseParser.parseTrackColor(vividHex)
            cooldownUntilMs[ParamLockKey(trackIndex, LockedParam.COLOR)] = nowMs() + COLOR_LOCK_COOLDOWN_MS
            _uiState.update { cur ->
                val updatedColors = cur.bridgeState.trackColors.toMutableMap()
                updatedColors[trackIndex] = parsedArgb
                cur.copy(
                    tracks = cur.tracks.map { t -> if (t.index == trackIndex) t.copy(colorArgb = parsedArgb) else t },
                    bridgeState = cur.bridgeState.copy(trackColors = updatedColors)
                )
            }
            viewModelScope.launch {
                val cmd = BridgeCommandBuilder.setTrackColor(nextSeq(), trackIndex, vividHex)
                apiClient.sendBridgeCommand(targetProfile(), cmd)
                delay(160L)
                refreshBridgeStateOnce()
            }
        } else {
            // Basic WebRC fallback: action 40359 ("Track: Set to one random color")
            viewModelScope.launch {
                apiClient.setTrackRandomColorNative(targetProfile(), trackIndex)
            }
        }
    }

    fun resetTrackDefaultColor(trackIndex: Int) {
        cooldownUntilMs[ParamLockKey(trackIndex, LockedParam.COLOR)] = nowMs() + COLOR_LOCK_COOLDOWN_MS
        _uiState.update { cur ->
            val updatedColors = cur.bridgeState.trackColors.toMutableMap()
            updatedColors[trackIndex] = null
            cur.copy(
                tracks = cur.tracks.map { t -> if (t.index == trackIndex) t.copy(colorArgb = null) else t },
                bridgeState = cur.bridgeState.copy(trackColors = updatedColors)
            )
        }
        viewModelScope.launch {
            val profile = targetProfile()
            if (_uiState.value.bridgeState.isOnline) {
                val cmd = BridgeCommandBuilder.setTrackColor(nextSeq(), trackIndex, "DEFAULT")
                apiClient.sendBridgeCommand(profile, cmd)
                delay(160L)
                refreshBridgeStateOnce()
            } else {
                apiClient.resetTrackDefaultColorNative(profile, trackIndex)
            }
        }
    }

    fun toggleTrackFxChainBypass(trackIndex: Int) {
        viewModelScope.launch {
            apiClient.toggleTrackFxChainBypass(targetProfile(), trackIndex)
        }
    }

    // --- Track FX Chain Management (via ReaMix_Bridge.lua) ---

    fun refreshTrackFxList(trackIndex: Int? = _uiState.value.detailTrackIndex) {
        val idx = trackIndex ?: return
        if (!_uiState.value.bridgeState.isOnline) {
            _uiState.update {
                it.copy(
                    detailFxList = emptyList(),
                    isLoadingFx = false,
                    fxError = null
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFx = true, fxError = null) }
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.listFx(nextSeq(), idx)
            val sendRes = apiClient.sendBridgeCommand(profile, cmd)
            if (sendRes.isFailure) {
                _uiState.update {
                    if (it.detailTrackIndex != idx) it
                    else it.copy(isLoadingFx = false, fxError = "Unable to query FX chain.")
                }
                return@launch
            }

            // Poll briefly for ReaMix_Bridge.lua defer loop to publish fx_list
            var matched: List<TrackFxItem>? = null
            for (attempt in 0 until 4) {
                delay(if (attempt == 0) 140L else 120L)
                val parsed = apiClient.getBridgeFxList(profile).getOrNull()
                if (parsed != null && parsed.first == idx) {
                    matched = parsed.second
                    break
                }
            }

            val now = nowMs()
            _uiState.update { current ->
                if (current.detailTrackIndex != idx) current
                else if (matched != null) {
                    val prevByIdx = current.detailFxList.associateBy { it.index }
                    val mergedList = matched.map { incoming ->
                        val lockKey = ParamLockKey(idx, LockedParam.FX_ENABLED, incoming.index)
                        val prev = prevByIdx[incoming.index]
                        if (prev != null && isLocked(lockKey, now)) {
                            incoming.copy(isEnabled = prev.isEnabled)
                        } else {
                            incoming
                        }
                    }
                    current.copy(detailFxList = mergedList, isLoadingFx = false, fxError = null)
                } else {
                    current.copy(isLoadingFx = false, fxError = "Bridge did not return FX list yet. Tap Refresh.")
                }
            }
        }
    }

    fun addPluginToTrack(
        trackIndex: Int,
        pluginName: String,
        displayName: String? = null,
        format: String = "FX",
        vendor: String = ""
    ) {
        val cleaned = pluginName.trim()
        if (cleaned.isEmpty()) return
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Adding plugins requires ReaMix_Bridge.lua running in REAPER.")
            openBridgeSetupDialog()
            return
        }

        val resolvedLabel = displayName?.trim()?.ifEmpty { null }
            ?.let { PluginNameSanitizer.sanitizePluginDisplayName(it).ifBlank { it } }
            ?: PluginNameSanitizer.sanitizePluginDisplayName(cleaned).ifBlank { cleaned }
        viewModelScope.launch {
            val profile = targetProfile()
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.addFx(seq, trackIndex, cleaned)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                showToast("Failed to add plugin.")
                return@launch
            }

            var cmdRes: com.reamix.remote.data.model.BridgeCmdResult? = null
            val startMs = nowMs()
            while (nowMs() - startMs < 1500L) {
                delay(130L)
                val parsed = apiClient.getBridgeCmdResult(profile).getOrNull()
                if (parsed != null && parsed.seqTag == seq) {
                    cmdRes = parsed
                    break
                }
            }

            if (cmdRes != null && !cmdRes.ok) {
                showToast(cmdRes.errorMessage.ifBlank { "Plugin \"$resolvedLabel\" not found in REAPER." })
                return@launch
            }

            val finalName = (cmdRes?.addedFxName ?: resolvedLabel)
                .let { PluginNameSanitizer.sanitizePluginDisplayName(it).ifBlank { resolvedLabel } }
            val addedIdx = cmdRes?.addedFxIndex
            preferencesRepository.recordRecentPlugin(
                InstalledFxItem(
                    id = cleaned,
                    name = finalName,
                    vendor = vendor,
                    format = format.ifBlank { "FX" }
                )
            )

            if (_uiState.value.detailTrackIndex == trackIndex) {
                delay(140L)
                fetchFxListWithoutSendingListCmd(trackIndex)
            }

            if (addedIdx != null && addedIdx >= 0) {
                addedFxBannerClearJob?.cancel()
                val bannerId = nextSeq()
                _uiState.update {
                    it.copy(
                        addedFxBanner = AddedFxBanner(
                            id = bannerId,
                            trackIndex = trackIndex,
                            fxIndex = addedIdx,
                            pluginName = finalName
                        )
                    )
                }
                addedFxBannerClearJob = viewModelScope.launch {
                    delay(4500L)
                    _uiState.update { st ->
                        if (st.addedFxBanner?.id == bannerId) st.copy(addedFxBanner = null) else st
                    }
                }
            } else {
                showToast("Added plugin \"$finalName\".")
            }
        }
    }

    fun togglePluginEnabled(trackIndex: Int, fxIndex: Int, fxGuid: String? = null) {
        val stateSnap = _uiState.value
        if (!stateSnap.bridgeState.isOnline) return

        val resolvedGuid = fxGuid?.takeIf { it.isNotBlank() }
            ?: stateSnap.activeFxEditor
                ?.takeIf { it.trackIndex == trackIndex && it.fxIndex == fxIndex }
                ?.fxGuid?.takeIf { it.isNotBlank() }
            ?: stateSnap.detailFxList.firstOrNull { it.index == fxIndex }?.guid.orEmpty()

        val currentEnabled = stateSnap.activeFxEditor
            ?.takeIf { it.trackIndex == trackIndex && it.fxIndex == fxIndex }
            ?.isEnabled
            ?: stateSnap.detailFxList.firstOrNull { it.index == fxIndex }?.isEnabled
            ?: true
        val optimisticEnabled = !currentEnabled

        val lockKey = ParamLockKey(trackIndex, LockedParam.FX_ENABLED, fxIndex)
        cooldownUntilMs[lockKey] = nowMs() + FX_ENABLED_LOCK_MS

        // Optimistic toggle across BOTH active editor header & Track Inspector FX list
        _uiState.update { state ->
            val updatedEditor = state.activeFxEditor?.let { ed ->
                if (ed.trackIndex == trackIndex && ed.fxIndex == fxIndex) {
                    ed.copy(isEnabled = optimisticEnabled)
                } else ed
            }
            val updatedList = if (state.detailTrackIndex == trackIndex) {
                state.detailFxList.map { fx ->
                    if (fx.index == fxIndex) fx.copy(isEnabled = optimisticEnabled) else fx
                }
            } else {
                state.detailFxList
            }
            state.copy(activeFxEditor = updatedEditor, detailFxList = updatedList)
        }

        viewModelScope.launch {
            val profile = targetProfile()
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.toggleFx(seq, trackIndex, fxIndex, resolvedGuid)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) return@launch

            var confirmed: com.reamix.remote.data.model.BridgeCmdResult? = null
            for (attempt in 0 until 5) {
                delay(if (attempt == 0) 80L else 100L)
                val res = apiClient.getBridgeCmdResult(profile).getOrNull()
                if (res != null && res.seqTag == seq) {
                    confirmed = res
                    break
                }
            }

            if (confirmed != null) {
                if (!confirmed.ok) {
                    // Revert optimistic toggle if bridge explicitly refused
                    cooldownUntilMs.remove(lockKey)
                    val errText = confirmed.errorMessage.ifBlank { "Unable to toggle plugin bypass." }
                    _uiState.update { state ->
                        val revertedEditor = state.activeFxEditor?.let { ed ->
                            if (ed.trackIndex == trackIndex && ed.fxIndex == fxIndex) {
                                ed.copy(isEnabled = currentEnabled)
                            } else ed
                        }
                        val revertedList = if (state.detailTrackIndex == trackIndex) {
                            state.detailFxList.map { fx ->
                                if (fx.index == fxIndex) fx.copy(isEnabled = currentEnabled) else fx
                            }
                        } else state.detailFxList
                        state.copy(activeFxEditor = revertedEditor, detailFxList = revertedList)
                    }
                    postFxEditorSnackbar(errText)
                    return@launch
                }

                val truth = confirmed.confirmedEnabled
                if (truth != null) {
                    cooldownUntilMs[lockKey] = nowMs() + FX_ENABLED_LOCK_MS
                    _uiState.update { state ->
                        val syncedEditor = state.activeFxEditor?.let { ed ->
                            if (ed.trackIndex == trackIndex && ed.fxIndex == fxIndex) {
                                ed.copy(
                                    isEnabled = truth,
                                    fxGuid = confirmed.fxGuid?.takeIf { it.isNotBlank() } ?: ed.fxGuid
                                )
                            } else ed
                        }
                        val syncedList = if (state.detailTrackIndex == trackIndex) {
                            state.detailFxList.map { fx ->
                                if (fx.index == fxIndex) {
                                    fx.copy(
                                        isEnabled = truth,
                                        guid = confirmed.fxGuid?.takeIf { it.isNotBlank() } ?: fx.guid
                                    )
                                } else fx
                            }
                        } else state.detailFxList
                        state.copy(activeFxEditor = syncedEditor, detailFxList = syncedList)
                    }
                }
            }
            fetchFxListWithoutSendingListCmd(trackIndex)
        }
    }

    fun removePluginFromTrack(trackIndex: Int, fxIndex: Int) {
        if (!_uiState.value.bridgeState.isOnline) return
        val knownGuid = _uiState.value.detailFxList.firstOrNull { it.index == fxIndex }?.guid.orEmpty()
        // Optimistic removal
        _uiState.update { state ->
            state.copy(
                detailFxList = state.detailFxList
                    .filterNot { it.index == fxIndex }
                    .mapIndexed { newIdx, item -> item.copy(index = newIdx) }
            )
        }
        viewModelScope.launch {
            val profile = targetProfile()
            val cmd = BridgeCommandBuilder.removeFx(nextSeq(), trackIndex, fxIndex, knownGuid)
            apiClient.sendBridgeCommand(profile, cmd)
            delay(200L)
            fetchFxListWithoutSendingListCmd(trackIndex)
        }
    }

    private suspend fun fetchFxListWithoutSendingListCmd(trackIndex: Int) {
        val parsed = apiClient.getBridgeFxList(targetProfile()).getOrNull()
        if (parsed != null && parsed.first == trackIndex) {
            val now = nowMs()
            _uiState.update { current ->
                if (current.detailTrackIndex != trackIndex) current
                else {
                    val prevByIdx = current.detailFxList.associateBy { it.index }
                    val mergedList = parsed.second.map { incoming ->
                        val lockKey = ParamLockKey(trackIndex, LockedParam.FX_ENABLED, incoming.index)
                        val prev = prevByIdx[incoming.index]
                        if (prev != null && isLocked(lockKey, now)) {
                            incoming.copy(isEnabled = prev.isEnabled)
                        } else {
                            incoming
                        }
                    }
                    current.copy(detailFxList = mergedList, isLoadingFx = false, fxError = null)
                }
            }
        }
    }

    fun addFavoritePlugin(pluginName: String) {
        viewModelScope.launch {
            preferencesRepository.addFavoritePlugin(pluginName)
        }
    }

    fun removeFavoritePlugin(pluginName: String) {
        viewModelScope.launch {
            preferencesRepository.removeFavoritePlugin(pluginName)
        }
    }

    fun toggleFavoritePlugin(pluginKey: String) {
        viewModelScope.launch {
            preferencesRepository.toggleFavoritePlugin(pluginKey)
        }
    }

    // --- Markers & Regions Navigation & Full CRUD (v2.9 Bridge) ---

    fun refreshMarkersAndRegions() {
        viewModelScope.launch {
            val profile = targetProfile()
            val bridge = _uiState.value.bridgeState
            if (bridge.isOnline && bridge.isVersionAtLeast("2.9")) {
                val seq = nextSeq()
                if (apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.getMarkers(seq)).isSuccess) {
                    for (attempt in 0 until 3) {
                        delay(if (attempt == 0) 110L else 90L)
                        val parsed = apiClient.getBridgeMarkers(profile).getOrNull()
                        if (parsed != null) {
                            _uiState.update {
                                it.copy(markers = parsed.markers, regions = parsed.regions)
                            }
                            return@launch
                        }
                    }
                }
            }
            apiClient.getMarkersAndRegions(profile).onSuccess { snapshot ->
                _uiState.update { current ->
                    mergeWebRcMarkersWithBridgeMeta(current, snapshot.markers, snapshot.regions)
                }
            }
        }
    }

    fun jumpToPosition(positionSeconds: Double) {
        viewModelScope.launch {
            apiClient.setPlaybackPosition(targetProfile(), positionSeconds)
        }
    }

    fun previousMarker() {
        viewModelScope.launch {
            apiClient.goToPreviousMarker(targetProfile())
        }
    }

    fun nextMarker() {
        viewModelScope.launch {
            apiClient.goToNextMarker(targetProfile())
        }
    }

    fun addMarkerAtPlayhead() {
        val bridge = _uiState.value.bridgeState
        if (bridge.isOnline && bridge.isVersionAtLeast("2.9")) {
            addMarkerWithDetails(positionSeconds = null, name = "", hexColorOrDefault = "DEFAULT")
            return
        }
        viewModelScope.launch {
            val profile = targetProfile()
            apiClient.addMarkerAtPlayhead(profile).onSuccess {
                delay(120L)
                refreshMarkersAndRegions()
                showToast("Marker added at playhead.")
            }
        }
    }

    fun addMarkerWithDetails(
        positionSeconds: Double?,
        name: String,
        hexColorOrDefault: String = "DEFAULT"
    ) {
        val bridge = _uiState.value.bridgeState
        if (!bridge.isOnline || !bridge.isVersionAtLeast("2.9")) {
            if (positionSeconds == null && name.isBlank()) {
                addMarkerAtPlayhead()
            } else {
                showToast("Named & colored markers require ReaMix_Bridge.lua v2.9.")
                openBridgeSetupDialog()
            }
            return
        }
        viewModelScope.launch {
            val profile = targetProfile()
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.addMarker(seq, positionSeconds, name, hexColorOrDefault)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                showToast("Failed to add marker.")
                return@launch
            }
            delay(140L)
            apiClient.getBridgeMarkers(profile).getOrNull()?.let { snap ->
                _uiState.update { it.copy(markers = snap.markers, regions = snap.regions) }
            }
            val label = name.trim().ifEmpty { "Marker" }
            showToast("Added $label.")
        }
    }

    fun addRegionFromLoop(name: String, hexColorOrDefault: String = "DEFAULT") {
        val bridge = _uiState.value.bridgeState
        if (!bridge.isOnline || !bridge.isVersionAtLeast("2.9")) {
            showToast("Creating regions requires ReaMix_Bridge.lua v2.9.")
            openBridgeSetupDialog()
            return
        }
        val state = _uiState.value
        val loop = state.optimisticLoopRange ?: state.timelineData?.takeIf { it.hasLoopRange }?.let {
            it.loopStartSeconds to it.loopEndSeconds
        }
        if (loop == null || loop.second <= loop.first + 0.01) {
            showToast("Set a loop/time selection first to create a region.")
            return
        }
        viewModelScope.launch {
            val profile = targetProfile()
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.addRegion(seq, loop.first, loop.second, name, hexColorOrDefault)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                showToast("Failed to add region.")
                return@launch
            }
            delay(140L)
            apiClient.getBridgeMarkers(profile).getOrNull()?.let { snap ->
                _uiState.update { it.copy(markers = snap.markers, regions = snap.regions) }
            }
            val label = name.trim().ifEmpty { "Region" }
            showToast("Added $label.")
        }
    }

    fun editMarkerOrRegion(
        enumIndex: Int,
        isRegion: Boolean,
        id: Int,
        startSec: Double,
        endSec: Double,
        newName: String,
        hexColorOrDefault: String = "KEEP"
    ) {
        val bridge = _uiState.value.bridgeState
        if (!bridge.isOnline || !bridge.isVersionAtLeast("2.9")) {
            showToast("Editing markers/regions requires ReaMix_Bridge.lua v2.9.")
            openBridgeSetupDialog()
            return
        }
        viewModelScope.launch {
            val profile = targetProfile()
            var resolvedEnum = enumIndex
            if (resolvedEnum < 0) {
                // Fetch fresh Bridge markers to resolve exact enumIndex
                val fetchSeq = nextSeq()
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.getMarkers(fetchSeq))
                delay(120L)
                val fresh = apiClient.getBridgeMarkers(profile).getOrNull()
                resolvedEnum = if (isRegion) {
                    fresh?.regions?.firstOrNull { it.id == id && kotlin.math.abs(it.startSeconds - startSec) < 0.05 }?.enumIndex ?: -1
                } else {
                    fresh?.markers?.firstOrNull { it.id == id && kotlin.math.abs(it.positionSeconds - startSec) < 0.05 }?.enumIndex ?: -1
                }
            }
            if (resolvedEnum < 0) {
                showToast("Could not resolve marker index. Refresh and try again.")
                return@launch
            }
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.editMarker(
                seqId = seq,
                enumIndex = resolvedEnum,
                isRegion = isRegion,
                id = id,
                startSec = startSec,
                endSec = endSec,
                newName = newName,
                hexColorOrDefault = hexColorOrDefault
            )
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                showToast("Failed to update ${if (isRegion) "region" else "marker"}.")
                return@launch
            }
            delay(140L)
            apiClient.getBridgeMarkers(profile).getOrNull()?.let { snap ->
                _uiState.update { it.copy(markers = snap.markers, regions = snap.regions) }
            }
            showToast("Updated ${newName.trim().ifEmpty { if (isRegion) "Region #$id" else "Marker #$id" }}.")
        }
    }

    fun deleteMarkerOrRegion(
        enumIndex: Int,
        isRegion: Boolean,
        id: Int,
        positionSeconds: Double,
        displayName: String
    ) {
        val bridge = _uiState.value.bridgeState
        if (!bridge.isOnline || !bridge.isVersionAtLeast("2.9")) {
            showToast("Deleting markers/regions requires ReaMix_Bridge.lua v2.9.")
            openBridgeSetupDialog()
            return
        }
        viewModelScope.launch {
            val profile = targetProfile()
            var resolvedEnum = enumIndex
            if (resolvedEnum < 0) {
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.getMarkers(nextSeq()))
                delay(120L)
                val fresh = apiClient.getBridgeMarkers(profile).getOrNull()
                resolvedEnum = if (isRegion) {
                    fresh?.regions?.firstOrNull { it.id == id && kotlin.math.abs(it.startSeconds - positionSeconds) < 0.05 }?.enumIndex ?: -1
                } else {
                    fresh?.markers?.firstOrNull { it.id == id && kotlin.math.abs(it.positionSeconds - positionSeconds) < 0.05 }?.enumIndex ?: -1
                }
            }
            if (resolvedEnum < 0) {
                showToast("Could not resolve marker index to delete.")
                return@launch
            }
            val seq = nextSeq()
            if (apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.deleteMarker(seq, resolvedEnum)).isFailure) {
                showToast("Failed to delete $displayName.")
                return@launch
            }
            delay(140L)
            apiClient.getBridgeMarkers(profile).getOrNull()?.let { snap ->
                _uiState.update { it.copy(markers = snap.markers, regions = snap.regions) }
            }
            showToast("Deleted $displayName", showUndo = true, durationMs = 5500L)
        }
    }

    private fun mergeWebRcMarkersWithBridgeMeta(
        current: MixerUiState,
        incomingMarkers: List<ReaperMarker>,
        incomingRegions: List<ReaperRegion>
    ): MixerUiState {
        val mergedMarkers = incomingMarkers.map { inc ->
            val prev = current.markers.firstOrNull {
                it.id == inc.id && kotlin.math.abs(it.positionSeconds - inc.positionSeconds) < 0.05
            }
            if (prev != null && prev.enumIndex >= 0) {
                inc.copy(enumIndex = prev.enumIndex, colorArgb = prev.colorArgb ?: inc.colorArgb)
            } else inc
        }
        val mergedRegions = incomingRegions.map { inc ->
            val prev = current.regions.firstOrNull {
                it.id == inc.id && kotlin.math.abs(it.startSeconds - inc.startSeconds) < 0.05
            }
            if (prev != null && prev.enumIndex >= 0) {
                inc.copy(enumIndex = prev.enumIndex, colorArgb = prev.colorArgb ?: inc.colorArgb)
            } else inc
        }
        return current.copy(markers = mergedMarkers, regions = mergedRegions)
    }

    // --- Tempo (BPM) Control ---

    fun tapTempo() {
        val now = nowMs()
        if (tapTimestampsMs.isNotEmpty() && (now - tapTimestampsMs.last()) > 2500L) {
            tapTimestampsMs.clear()
        }
        tapTimestampsMs.addLast(now)
        while (tapTimestampsMs.size > 5) {
            tapTimestampsMs.removeFirst()
        }

        if (tapTimestampsMs.size >= 2) {
            val intervals = mutableListOf<Long>()
            val list = tapTimestampsMs.toList()
            for (i in 1 until list.size) {
                val dt = list[i] - list[i - 1]
                if (dt in 150L..3000L) intervals.add(dt)
            }
            if (intervals.isNotEmpty()) {
                val avgMs = intervals.average()
                val bpm = (60_000.0 / avgMs).coerceIn(BridgeCommandBuilder.MIN_BPM, BridgeCommandBuilder.MAX_BPM)
                _uiState.update { it.copy(estimatedTapBpm = bpm) }
            }
        }

        viewModelScope.launch {
            apiClient.tapTempo(targetProfile())
            if (_uiState.value.bridgeState.isOnline) {
                delay(160L)
                refreshBridgeStateOnce()
            }
        }
    }

    fun nudgeTempo(actionId: String, deltaBpm: Double) {
        // Update local estimate immediately if we have a known BPM
        _uiState.update { state ->
            val current = state.displayBpm
            if (current != null) {
                val next = (current + deltaBpm).coerceIn(BridgeCommandBuilder.MIN_BPM, BridgeCommandBuilder.MAX_BPM)
                state.copy(
                    estimatedTapBpm = next,
                    bridgeState = if (state.bridgeState.isOnline) state.bridgeState.copy(bpm = next) else state.bridgeState
                )
            } else {
                state
            }
        }
        viewModelScope.launch {
            apiClient.nudgeTempo(targetProfile(), actionId)
            if (_uiState.value.bridgeState.isOnline) {
                delay(160L)
                refreshBridgeStateOnce()
            }
        }
    }

    fun setExactBpm(bpm: Double) {
        val clamped = bpm.coerceIn(BridgeCommandBuilder.MIN_BPM, BridgeCommandBuilder.MAX_BPM)
        if (!_uiState.value.bridgeState.isOnline) {
            showToast("Direct BPM entry requires ReaMix_Bridge.lua. Use Tap Tempo or step buttons in Basic Mode.")
            openBridgeSetupDialog()
            return
        }
        _uiState.update { state ->
            state.copy(
                estimatedTapBpm = clamped,
                bridgeState = state.bridgeState.copy(bpm = clamped)
            )
        }
        viewModelScope.launch {
            val cmd = BridgeCommandBuilder.setTempo(nextSeq(), clamped)
            apiClient.sendBridgeCommand(targetProfile(), cmd)
            delay(180L)
            refreshBridgeStateOnce()
        }
    }

    private fun refreshBridgeStateOnce() {
        viewModelScope.launch {
            apiClient.getBridgeState(targetProfile()).onSuccess { parsed ->
                applyBridgeState(parsed)
            }
        }
    }

    // --- Track Volume (Multi-Touch Optimistic + 40ms Throttle + 250ms Release Cooldown) ---

    fun onVolumeDragStart(trackIndex: Int) {
        val key = ParamLockKey(trackIndex, LockedParam.VOLUME)
        activeDrags[key] = true
    }

    fun onVolumeChange(trackIndex: Int, linearVolume: Float) {
        val clamped = linearVolume.coerceIn(0f, AudioMath.MAX_LINEAR_VOLUME)
        val key = ParamLockKey(trackIndex, LockedParam.VOLUME)
        activeDrags[key] = true

        updateTrackOptimistically(trackIndex) { it.copy(volume = clamped) }

        dispatchThrottled(key) {
            apiClient.setTrackVolume(targetProfile(), trackIndex, clamped)
        }
    }

    fun onVolumeDragEnd(trackIndex: Int, finalLinearVolume: Float) {
        val clamped = finalLinearVolume.coerceIn(0f, AudioMath.MAX_LINEAR_VOLUME)
        val key = ParamLockKey(trackIndex, LockedParam.VOLUME)

        updateTrackOptimistically(trackIndex) { it.copy(volume = clamped) }
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            apiClient.setTrackVolume(targetProfile(), trackIndex, clamped)
        }
    }

    fun setTrackVolumeImmediate(trackIndex: Int, linearVolume: Float) {
        val clamped = linearVolume.coerceIn(0f, AudioMath.MAX_LINEAR_VOLUME)
        val key = ParamLockKey(trackIndex, LockedParam.VOLUME)
        updateTrackOptimistically(trackIndex) { it.copy(volume = clamped) }
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            apiClient.setTrackVolume(targetProfile(), trackIndex, clamped)
        }
    }

    // --- Track Pan (Optimistic + 40ms Throttle + 250ms Release Cooldown) ---

    fun onPanDragStart(trackIndex: Int) {
        activeDrags[ParamLockKey(trackIndex, LockedParam.PAN)] = true
    }

    fun onPanChange(trackIndex: Int, pan: Float) {
        val clamped = pan.coerceIn(-1f, 1f)
        val key = ParamLockKey(trackIndex, LockedParam.PAN)
        activeDrags[key] = true

        updateTrackOptimistically(trackIndex) { it.copy(pan = clamped) }

        dispatchThrottled(key) {
            apiClient.setTrackPan(targetProfile(), trackIndex, clamped)
        }
    }

    fun onPanDragEnd(trackIndex: Int, finalPan: Float) {
        val clamped = finalPan.coerceIn(-1f, 1f)
        val key = ParamLockKey(trackIndex, LockedParam.PAN)

        updateTrackOptimistically(trackIndex) { it.copy(pan = clamped) }
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        viewModelScope.launch {
            apiClient.setTrackPan(targetProfile(), trackIndex, clamped)
        }
    }

    fun resetPanToCenter(trackIndex: Int) {
        onPanDragEnd(trackIndex, 0f)
    }

    // --- Track Toggle Buttons (Mute, Solo, Rec Arm, Select) ---

    fun toggleTrackMute(trackIndex: Int) {
        val key = ParamLockKey(trackIndex, LockedParam.MUTE)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        updateTrackOptimistically(trackIndex) {
            it.copy(flags = it.flags.toggleBit(TrackFlags.FLAG_MUTED))
        }
        viewModelScope.launch {
            apiClient.toggleTrackMute(targetProfile(), trackIndex)
        }
    }

    fun toggleTrackSolo(trackIndex: Int) {
        val key = ParamLockKey(trackIndex, LockedParam.SOLO)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        updateTrackOptimistically(trackIndex) { track ->
            val nextSolo = !track.flags.isAnySoloed
            val nextFlags = track.flags
                .withBit(TrackFlags.FLAG_SOLOED, nextSolo)
                .withBit(TrackFlags.FLAG_SOLO_IN_PLACE, false)
            track.copy(flags = nextFlags)
        }
        viewModelScope.launch {
            apiClient.toggleTrackSolo(targetProfile(), trackIndex)
        }
    }

    fun toggleTrackRecArm(trackIndex: Int) {
        if (trackIndex == 0) return
        val key = ParamLockKey(trackIndex, LockedParam.RECARM)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        val willArm = !(_uiState.value.tracks.firstOrNull { it.index == trackIndex }?.flags?.isRecArmed ?: false)
        updateTrackOptimistically(trackIndex) {
            it.copy(flags = it.flags.toggleBit(TrackFlags.FLAG_REC_ARMED))
        }
        viewModelScope.launch {
            apiClient.toggleTrackRecArm(targetProfile(), trackIndex)
            if (willArm && _uiState.value.bridgeState.isOnline) {
                refreshTrackInputs()
            }
        }
    }

    fun setTrackRecMonitor(trackIndex: Int, mode: Int) {
        if (trackIndex <= 0) return
        val safeMode = mode.coerceIn(0, 2)
        updateTrackOptimistically(trackIndex) { track ->
            val nextFlags = track.flags
                .withBit(TrackFlags.FLAG_REC_MONITOR_ON, safeMode == 1)
                .withBit(TrackFlags.FLAG_REC_MONITOR_AUTO, safeMode == 2)
            track.copy(flags = nextFlags)
        }
        viewModelScope.launch {
            apiClient.setTrackRecMonitor(targetProfile(), trackIndex, safeMode)
        }
    }

    // --- Track Recording Input Discovery & Assignment (I_RECINPUT) ---

    fun openTrackInputPicker(trackIndex: Int) {
        if (trackIndex <= 0) return
        _uiState.update {
            it.copy(
                inputPickerTrackIndex = trackIndex,
                inputPickerSnackbar = null
            )
        }
        if (_uiState.value.bridgeState.isOnline) {
            refreshTrackInputs()
        }
    }

    fun closeTrackInputPicker() {
        _uiState.update {
            it.copy(
                inputPickerTrackIndex = null,
                inputPickerSnackbar = null
            )
        }
    }

    fun consumeInputPickerSnackbar() {
        _uiState.update { it.copy(inputPickerSnackbar = null) }
    }

    private fun postInputPickerSnackbar(message: String) {
        _uiState.update { it.copy(inputPickerSnackbar = nextSeq() to message) }
    }

    fun refreshTrackInputs() {
        val state = _uiState.value
        val profile = state.effectiveProfile
        if (profile.cleanHost.isBlank() || !state.bridgeState.isOnline) {
            _uiState.update { it.copy(isLoadingInputs = false) }
            if (state.inputPickerTrackIndex != null) {
                postInputPickerSnackbar("ReaMix_Bridge.lua is offline. Start the bridge script in REAPER to load inputs.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingInputs = true) }
            val seq = nextSeq()
            val prevTs = _uiState.value.inputsSnapshot.timestampMs
            val sendRes = apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.getInputs(seq))
            if (sendRes.isFailure) {
                _uiState.update { it.copy(isLoadingInputs = false) }
                if (_uiState.value.inputPickerTrackIndex != null) {
                    postInputPickerSnackbar("Failed to query inputs from REAPER.")
                }
                return@launch
            }

            var loaded: InputsSnapshot? = null
            for (attempt in 0 until 8) {
                delay(if (attempt == 0) 130L else 120L)
                val parsed = apiClient.getBridgeInputsData(profile).getOrNull() ?: continue
                if (parsed.seqTag == seq || parsed.timestampMs != prevTs || attempt >= 5) {
                    loaded = parsed
                    break
                }
            }

            if (loaded != null) {
                _uiState.update { current ->
                    current.copy(
                        inputsSnapshot = loaded,
                        isLoadingInputs = false
                    )
                }
            } else {
                _uiState.update { it.copy(isLoadingInputs = false) }
                if (_uiState.value.inputPickerTrackIndex != null) {
                    postInputPickerSnackbar("No input list received. Make sure ReaMix_Bridge.lua v2.8 is running in REAPER.")
                }
            }
        }
    }

    fun setTrackInput(trackIndex: Int, input: TrackInput) {
        if (trackIndex <= 0) return
        if (!_uiState.value.bridgeState.isOnline) {
            postInputPickerSnackbar("Bridge offline. Start ReaMix_Bridge.lua v2.8 in REAPER to change track inputs.")
            return
        }

        val bitmask = input.toBitmask()
        val prevSnapshot = _uiState.value.inputsSnapshot

        // Optimistic UI update
        _uiState.update { state ->
            val updatedMap = state.inputsSnapshot.trackInputsByIndex.toMutableMap()
            updatedMap[trackIndex] = bitmask
            state.copy(
                inputsSnapshot = state.inputsSnapshot.copy(trackInputsByIndex = updatedMap),
                isLoadingInputs = true
            )
        }

        viewModelScope.launch {
            val profile = targetProfile()
            val seq = nextSeq()
            val cmd = BridgeCommandBuilder.setTrackInput(seq, trackIndex, bitmask)
            if (apiClient.sendBridgeCommand(profile, cmd).isFailure) {
                _uiState.update { it.copy(inputsSnapshot = prevSnapshot, isLoadingInputs = false) }
                postInputPickerSnackbar("Failed to send input command to REAPER.")
                return@launch
            }

            var cmdOk: Boolean? = null
            var cmdErr: String? = null
            var refreshed: InputsSnapshot? = null
            val startMs = nowMs()

            while (nowMs() - startMs < 1500L) {
                delay(130L)
                val res = apiClient.getBridgeCmdResult(profile).getOrNull()
                if (res != null && res.seqTag == seq) {
                    cmdOk = res.ok
                    cmdErr = res.errorMessage.takeIf { it.isNotBlank() }
                }
                val parsed = apiClient.getBridgeInputsData(profile).getOrNull()
                if (parsed != null && parsed.seqTag == seq) {
                    refreshed = parsed
                    if (cmdOk != null) break
                }
                if (cmdOk == false) break
            }

            if (cmdOk == false) {
                val msg = cmdErr ?: "REAPER rejected track input change."
                _uiState.update { it.copy(inputsSnapshot = prevSnapshot, isLoadingInputs = false) }
                postInputPickerSnackbar(msg)
            } else if (cmdOk == null) {
                val msg = "No confirmation from ReaMix_Bridge.lua within 1500ms. Verify ReaMix_Bridge.lua v2.8 is running."
                _uiState.update { it.copy(isLoadingInputs = false) }
                postInputPickerSnackbar(msg)
            } else {
                _uiState.update { current ->
                    current.copy(
                        inputsSnapshot = refreshed ?: current.inputsSnapshot,
                        isLoadingInputs = false
                    )
                }
                val label = input.toFullDisplayName(refreshed ?: _uiState.value.inputsSnapshot)
                postInputPickerSnackbar("Input set: $label")
            }
        }
    }

    fun toggleTrackSelect(trackIndex: Int) {
        val key = ParamLockKey(trackIndex, LockedParam.SELECT)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        updateTrackOptimistically(trackIndex) {
            it.copy(flags = it.flags.toggleBit(TrackFlags.FLAG_SELECTED))
        }
        viewModelScope.launch {
            apiClient.toggleTrackSelect(targetProfile(), trackIndex)
        }
    }

    // --- Track Sends Controls ---

    fun onSendVolumeChange(trackIndex: Int, sendIndex: Int, linearVolume: Float) {
        val clamped = linearVolume.coerceIn(0f, AudioMath.MAX_LINEAR_VOLUME)
        val key = ParamLockKey(trackIndex, LockedParam.SEND_VOLUME, sendIndex)
        activeDrags[key] = true

        _uiState.update { state ->
            state.copy(
                detailSends = state.detailSends.map { send ->
                    if (send.trackIndex == trackIndex && send.sendIndex == sendIndex) {
                        send.copy(volume = clamped)
                    } else send
                }
            )
        }

        dispatchThrottled(key) {
            apiClient.setTrackSendVolume(targetProfile(), trackIndex, sendIndex, clamped)
        }
    }

    fun onSendVolumeDragEnd(trackIndex: Int, sendIndex: Int, finalLinearVolume: Float) {
        val clamped = finalLinearVolume.coerceIn(0f, AudioMath.MAX_LINEAR_VOLUME)
        val key = ParamLockKey(trackIndex, LockedParam.SEND_VOLUME, sendIndex)
        activeDrags.remove(key)
        cooldownUntilMs[key] = nowMs() + POST_RELEASE_COOLDOWN_MS
        trailingThrottleJobs.remove(key)?.cancel()

        _uiState.update { state ->
            state.copy(
                detailSends = state.detailSends.map { send ->
                    if (send.trackIndex == trackIndex && send.sendIndex == sendIndex) {
                        send.copy(volume = clamped)
                    } else send
                }
            )
        }

        viewModelScope.launch {
            apiClient.setTrackSendVolume(targetProfile(), trackIndex, sendIndex, clamped)
        }
    }

    fun toggleSendMute(trackIndex: Int, sendIndex: Int) {
        _uiState.update { state ->
            state.copy(
                detailSends = state.detailSends.map { send ->
                    if (send.trackIndex == trackIndex && send.sendIndex == sendIndex) {
                        send.withMutedToggled()
                    } else send
                }
            )
        }
        viewModelScope.launch {
            apiClient.toggleTrackSendMute(targetProfile(), trackIndex, sendIndex)
        }
    }

    // --- Transport & Global Actions ---

    fun play() = sendTransportAction(
        optimistic = { it.copy(playState = PlayState.PLAYING) }
    ) { apiClient.play(it) }

    fun pause() = sendTransportAction(
        optimistic = {
            val next = if (it.playState == PlayState.PAUSED) PlayState.PLAYING else PlayState.PAUSED
            it.copy(playState = next)
        }
    ) { apiClient.pause(it) }

    fun stop() {
        val state = _uiState.value
        val isRec = state.transport.playState == PlayState.RECORDING ||
            state.transport.playState == PlayState.RECORD_PAUSED
        if (!isRec) {
            sendTransportAction(optimistic = { it.copy(playState = PlayState.STOPPED) }) {
                apiClient.stop(it)
            }
            return
        }

        when (state.settings.recordingStopBehavior) {
            RecordingStopBehavior.ASK_ON_PHONE -> {
                // Pause silently (1008) so REAPER freezes WITHOUT opening PC's Save/Delete dialog
                if (state.transport.playState == PlayState.RECORDING) {
                    sendTransportAction(optimistic = { it.copy(playState = PlayState.RECORD_PAUSED) }) {
                        apiClient.pause(it)
                    }
                }
                _uiState.update { it.copy(showRecordingReviewDialog = true) }
            }
            RecordingStopBehavior.AUTO_SAVE -> {
                saveRecordingTake(showUndoSnackbar = true)
            }
            RecordingStopBehavior.REAPER_DEFAULT -> {
                recordingStartClockMs = null
                _uiState.update { it.copy(showRecordingReviewDialog = false, recordingElapsedSeconds = 0.0) }
                sendTransportAction(optimistic = { it.copy(playState = PlayState.STOPPED) }) {
                    apiClient.stop(it)
                }
            }
        }
    }

    fun saveRecordingTake(showUndoSnackbar: Boolean = false) {
        recordingStartClockMs = null
        _uiState.update {
            it.copy(
                showRecordingReviewDialog = false,
                recordingElapsedSeconds = 0.0,
                optimisticTakeNumber = null
            )
        }
        sendTransportAction(optimistic = { it.copy(playState = PlayState.STOPPED) }) {
            apiClient.stopAndSaveAllRecording(it)
        }
        if (showUndoSnackbar) {
            showToast("Recording saved", showUndo = true, durationMs = 6000L)
        } else {
            showToast("Take saved.")
        }
    }

    fun discardRecordingTake() {
        recordingStartClockMs = null
        _uiState.update {
            it.copy(
                showRecordingReviewDialog = false,
                recordingElapsedSeconds = 0.0,
                optimisticTakeNumber = null
            )
        }
        sendTransportAction(optimistic = { it.copy(playState = PlayState.STOPPED) }) {
            apiClient.stopAndDeleteAllRecording(it)
        }
        showToast("Take discarded.")
    }

    fun saveAndNewTake() {
        val currentState = _uiState.value
        val nextTake = currentState.activeTakeNumber + 1
        recordingStartClockMs = nowMs()
        _uiState.update {
            it.copy(
                showRecordingReviewDialog = false,
                recordingElapsedSeconds = 0.0,
                optimisticTakeNumber = nextTake,
                transport = it.transport.copy(playState = PlayState.RECORDING)
            )
        }
        val bridge = currentState.bridgeState
        val profile = targetProfile()
        viewModelScope.launch {
            if (bridge.isOnline && bridge.isVersionAtLeast("2.11")) {
                val seq = nextSeq()
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.stopRecNewTake(seq))
                delay(180L)
                apiClient.getBridgeCmdResult(profile).getOrNull()?.takeIf { it.seqTag == seq }?.takeNumber?.let { confirmed ->
                    _uiState.update { st -> st.copy(optimisticTakeNumber = confirmed.coerceAtLeast(1)) }
                }
            } else {
                apiClient.stopAndSaveAllRecording(profile)
                delay(140L)
                apiClient.record(profile)
            }
            showToast("Take saved — rolling Take #$nextTake")
        }
    }

    fun retakeRecording() {
        val currentTake = _uiState.value.activeTakeNumber
        recordingStartClockMs = nowMs()
        _uiState.update {
            it.copy(
                showRecordingReviewDialog = false,
                recordingElapsedSeconds = 0.0,
                transport = it.transport.copy(playState = PlayState.RECORDING)
            )
        }
        val bridge = _uiState.value.bridgeState
        val profile = targetProfile()
        viewModelScope.launch {
            if (bridge.isOnline && bridge.isVersionAtLeast("2.9")) {
                apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.stopRecRetake(nextSeq()))
            } else {
                apiClient.stopAndDeleteAllRecording(profile)
                delay(140L)
                apiClient.record(profile)
            }
            showToast("Discarded — retaking Take #$currentTake")
        }
    }

    fun resumeRecording() {
        _uiState.update { it.copy(showRecordingReviewDialog = false) }
        if (_uiState.value.transport.playState == PlayState.RECORD_PAUSED) {
            sendTransportAction(optimistic = { it.copy(playState = PlayState.RECORDING) }) {
                apiClient.pause(it)
            }
        }
    }

    fun dismissRecordingReviewDialog() {
        _uiState.update { it.copy(showRecordingReviewDialog = false) }
    }

    fun updateRecordingStopBehavior(behavior: RecordingStopBehavior) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(recordingStopBehavior = behavior) }
        }
    }

    fun cycleRecordingStopBehavior() {
        val all = RecordingStopBehavior.entries
        val current = _uiState.value.settings.recordingStopBehavior
        val next = all[(all.indexOf(current) + 1) % all.size]
        updateRecordingStopBehavior(next)
        showToast("Rec Stop Mode: ${next.displayName}")
    }

    fun record() {
        val wasRecording = _uiState.value.transport.playState == PlayState.RECORDING ||
            _uiState.value.transport.playState == PlayState.RECORD_PAUSED
        if (recordingStartClockMs == null) {
            recordingStartClockMs = nowMs()
        }
        if (!wasRecording) {
            _uiState.update { it.copy(optimisticTakeNumber = null) }
        }
        sendTransportAction(
            optimistic = { it.copy(playState = PlayState.RECORDING) }
        ) { apiClient.record(it) }
    }

    fun playStopToggle() {
        val playState = _uiState.value.transport.playState
        if (playState == PlayState.RECORDING || playState == PlayState.RECORD_PAUSED) {
            stop()
            return
        }
        val willPlay = playState != PlayState.PLAYING
        sendTransportAction(
            optimistic = { it.copy(playState = if (willPlay) PlayState.PLAYING else PlayState.STOPPED) }
        ) { apiClient.runNativeAction(it, "40044") }
    }

    fun toggleRepeat() = sendTransportAction(
        optimistic = { it.copy(isRepeatEnabled = !it.isRepeatEnabled) }
    ) { apiClient.toggleRepeat(it) }

    fun toggleMetronome() {
        val key = ParamLockKey(0, LockedParam.METRONOME)
        cooldownUntilMs[key] = nowMs() + 800L
        val nextEnabled = !_uiState.value.effectiveMetronomeEnabled
        _uiState.update {
            it.copy(
                transport = it.transport.copy(isMetronomeEnabled = nextEnabled),
                bridgeState = if (it.bridgeState.isOnline) {
                    it.bridgeState.copy(isMetronomeOn = nextEnabled)
                } else it.bridgeState
            )
        }
        viewModelScope.launch {
            val profile = targetProfile()
            apiClient.toggleMetronome(profile)
            delay(100L)
            apiClient.getMetronomeState(profile).getOrNull()?.let { enabled ->
                _uiState.update { state ->
                    state.copy(
                        transport = state.transport.copy(isMetronomeEnabled = enabled),
                        bridgeState = if (state.bridgeState.isOnline) {
                            state.bridgeState.copy(isMetronomeOn = enabled)
                        } else state.bridgeState
                    )
                }
            }
        }
    }

    fun togglePreRollRecording() {
        val key = ParamLockKey(0, LockedParam.PRE_ROLL)
        cooldownUntilMs[key] = nowMs() + 900L
        val nextPreRoll = !_uiState.value.bridgeState.isPreRollRecOn
        _uiState.update {
            it.copy(bridgeState = it.bridgeState.copy(isPreRollRecOn = nextPreRoll))
        }
        runReaperAction(
            actionIdOrName = "41819",
            toastMessage = if (nextPreRoll) "Pre-Roll before recording ON" else "Pre-Roll before recording OFF"
        )
    }

    fun cycleRecordMode() {
        val key = ParamLockKey(0, LockedParam.RECORD_MODE)
        cooldownUntilMs[key] = nowMs() + 900L
        val nextMode = _uiState.value.bridgeState.recordMode.next()
        _uiState.update {
            it.copy(bridgeState = it.bridgeState.copy(recordMode = nextMode))
        }
        runReaperAction(
            actionIdOrName = nextMode.reaperActionId.toString(),
            toastMessage = "Record Mode: ${nextMode.displayName}"
        )
    }

    // --- Studio Deck State & Universal REAPER Action Runner ---

    fun setDeckPage(page: DeckPage) {
        _uiState.update { it.copy(deckPage = page) }
    }

    fun setDeckFocusedTrack(trackIndex: Int?) {
        _uiState.update { it.copy(deckFocusedTrackIndex = trackIndex) }
    }

    fun toggleDeckWakeLock() {
        val next = !_uiState.value.deckWakeLockEnabled
        _uiState.update { it.copy(deckWakeLockEnabled = next) }
        showToast(if (next) "Booth Wake Lock enabled" else "Booth Wake Lock disabled")
    }

    fun saveCustomDeckPad(pad: CustomDeckPad) {
        viewModelScope.launch {
            preferencesRepository.saveCustomDeckPad(pad)
        }
    }

    fun resetCustomDeckPads() {
        viewModelScope.launch {
            preferencesRepository.resetCustomDeckPads()
            showToast("Custom Deck pads restored to defaults.")
        }
    }

    fun runReaperAction(
        actionIdOrName: String,
        toastMessage: String? = null,
        showUndo: Boolean = false
    ) {
        val cleaned = actionIdOrName.trim()
        if (cleaned.isEmpty()) return
        val state = _uiState.value
        val profile = targetProfile()
        val useBridge = state.bridgeState.isOnline && state.bridgeState.isVersionAtLeast("2.11")
        val isNumeric = cleaned.all { it.isDigit() }

        viewModelScope.launch {
            if (useBridge) {
                val seq = nextSeq()
                val sendRes = apiClient.sendBridgeCommand(profile, BridgeCommandBuilder.runAction(seq, cleaned))
                if (sendRes.isFailure) {
                    showToast("Failed to reach REAPER.")
                    return@launch
                }
                var cmdResult = null as com.reamix.remote.data.model.BridgeCmdResult?
                for (attempt in 0 until 3) {
                    delay(if (attempt == 0) 75L else 85L)
                    val res = apiClient.getBridgeCmdResult(profile).getOrNull()
                    if (res != null && res.seqTag == seq) {
                        cmdResult = res
                        break
                    }
                }
                if (cmdResult != null && !cmdResult.ok) {
                    showToast(cmdResult.errorMessage.ifBlank { "Unknown REAPER action: $cleaned" })
                } else if (!toastMessage.isNullOrBlank()) {
                    showToast(toastMessage, showUndo = showUndo, durationMs = if (showUndo) 5500L else 2400L)
                }
                delay(120L)
                refreshBridgeStateOnce()
            } else if (isNumeric) {
                val res = apiClient.runNativeAction(profile, cleaned)
                if (res.isFailure) {
                    showToast("Failed to run REAPER action $cleaned.")
                } else if (!toastMessage.isNullOrBlank()) {
                    showToast(toastMessage, showUndo = showUndo, durationMs = if (showUndo) 5500L else 2400L)
                }
            } else {
                showToast("Named actions ($cleaned) require ReaMix_Bridge.lua v2.11+.")
            }
        }
    }

    fun goToStart() {
        viewModelScope.launch {
            apiClient.goToStart(targetProfile())
        }
    }

    fun undo() {
        viewModelScope.launch {
            apiClient.undo(targetProfile())
        }
    }

    fun redo() {
        viewModelScope.launch {
            apiClient.redo(targetProfile())
        }
    }

    private fun sendTransportAction(
        optimistic: (TransportState) -> TransportState,
        command: suspend (ConnectionProfile) -> Result<String>
    ) {
        _uiState.update { it.copy(transport = optimistic(it.transport)) }
        viewModelScope.launch {
            command(targetProfile())
        }
    }

    // --- Connection Profiles & Settings ---

    fun testConnection(profile: ConnectionProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = apiClient.testConnection(profile)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestResult = result
                )
            }
        }
    }

    fun connectWithProfile(profile: ConnectionProfile, saveToList: Boolean = true) {
        val cleaned = profile.copy(
            id = profile.id.ifBlank { UUID.randomUUID().toString() },
            host = profile.cleanHost,
            port = profile.port.coerceIn(1, 65535),
            label = profile.label.trim().ifEmpty { profile.displayEndpoint }
        )
        viewModelScope.launch {
            preferencesRepository.saveActiveProfile(cleaned)
            if (saveToList && cleaned.cleanHost.isNotBlank()) {
                preferencesRepository.upsertSavedProfile(cleaned)
            }
            consecutiveFailures = 0
            hasEverConnectedInSession = false
            lastSeenBridgeHeartbeat = null
            _uiState.update {
                it.copy(
                    activeProfile = cleaned,
                    connectionStatus = ConnectionStatus.RECONNECTING,
                    connectionMessage = "Connecting to ${cleaned.displayEndpoint}...",
                    connectionTestResult = null,
                    currentScreen = AppScreen.MIXER
                )
            }
            restartPollingLoops()
        }
    }

    /**
     * Handles a scanned `reamix://connect?...` QR payload:
     * saves the profile, runs an immediate connection test, and jumps straight to the Mixer
     * on success with confirmation toast `"Connected to <host>:<port>"`.
     */
    fun connectFromQrScan(config: ReaMixQrConnectConfig) {
        val existingMatch = _uiState.value.savedProfiles.firstOrNull {
            it.cleanHost.equals(config.host, ignoreCase = true) && it.port == config.port
        }
        val profile = ConnectionProfile(
            id = existingMatch?.id ?: UUID.randomUUID().toString(),
            label = existingMatch?.label ?: "PC (${config.host})",
            host = config.host,
            port = config.port,
            username = config.username,
            password = config.password
        )

        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(connectionMode = ConnectionMode.WIFI) }
            preferencesRepository.saveActiveProfile(profile)
            preferencesRepository.upsertSavedProfile(profile)

            _uiState.update {
                it.copy(
                    activeProfile = profile,
                    isTestingConnection = true,
                    connectionTestResult = null,
                    isFallbackToWifiActive = false
                )
            }

            val result = apiClient.testConnection(profile)
            if (result is ConnectionTestResult.Success) {
                consecutiveFailures = 0
                hasEverConnectedInSession = true
                lastSeenBridgeHeartbeat = null
                _uiState.update {
                    it.copy(
                        activeProfile = profile,
                        isTestingConnection = false,
                        connectionTestResult = result,
                        connectionStatus = ConnectionStatus.CONNECTED,
                        connectionMessage = "Connected to ${profile.displayEndpoint}",
                        liveLatencyMs = result.latencyMs,
                        currentScreen = AppScreen.MIXER
                    )
                }
                showToast("Connected to ${config.host}:${config.port}")
                restartPollingLoops()
            } else {
                _uiState.update {
                    it.copy(
                        activeProfile = profile,
                        isTestingConnection = false,
                        connectionTestResult = result
                    )
                }
            }
        }
    }

    fun saveProfileOnly(profile: ConnectionProfile) {
        if (profile.cleanHost.isBlank()) return
        viewModelScope.launch {
            preferencesRepository.upsertSavedProfile(profile)
        }
    }

    fun deleteSavedProfile(profileId: String) {
        viewModelScope.launch {
            preferencesRepository.deleteSavedProfile(profileId)
        }
    }

    fun updateKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(keepScreenOn = enabled) }
        }
    }

    fun updateFullscreenImmersive(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(fullscreenImmersive = enabled) }
        }
    }

    fun updatePollingIntervalMs(intervalMs: Long) {
        viewModelScope.launch {
            preferencesRepository.updateSettings {
                it.copy(pollingIntervalMs = intervalMs.coerceIn(50L, 250L))
            }
        }
    }

    fun updatePinMasterFader(pinned: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(pinMasterFader = pinned) }
        }
    }

    fun updateShowDbScale(show: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(showDbScale = show) }
        }
    }

    fun updateHapticFeedback(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(hapticFeedback = enabled) }
        }
    }

    // --- USB Low-Latency Mode Settings & Discovery ---

    fun setConnectionMode(mode: ConnectionMode) {
        consecutiveFailures = 0
        hasEverConnectedInSession = false
        lastSeenBridgeHeartbeat = null
        _uiState.update {
            it.copy(
                isFallbackToWifiActive = false,
                connectionTestResult = null,
                usbTetherScanResult = null,
                liveLatencyMs = null
            )
        }
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(connectionMode = mode) }
            delay(50L)
            restartPollingLoops()
        }
    }

    fun updateUsbTurboPollingMs(intervalMs: Long) {
        viewModelScope.launch {
            preferencesRepository.updateSettings {
                it.copy(usbTurboPollingMs = intervalMs.coerceIn(30L, 75L))
            }
        }
    }

    fun updateAutoFallbackToWifi(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(autoFallbackToWifi = enabled) }
        }
    }

    fun updateUsbTetherHost(host: String) {
        viewModelScope.launch {
            preferencesRepository.updateSettings { it.copy(usbTetherHost = host.trim()) }
        }
    }

    fun scanUsbTetherNetwork() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningUsbTether = true, usbTetherScanResult = null) }
            val active = _uiState.value.activeProfile
            val result = UsbNetworkDiscovery.probeUsbTetherHost(
                port = active.port,
                username = active.username,
                password = active.password,
                apiClient = apiClient
            )
            if (result is UsbTetherScanResult.Found) {
                preferencesRepository.updateSettings {
                    it.copy(
                        connectionMode = ConnectionMode.USB_TETHER,
                        usbTetherHost = result.pcHostIp
                    )
                }
                _uiState.update {
                    it.copy(
                        isScanningUsbTether = false,
                        usbTetherScanResult = result,
                        isFallbackToWifiActive = false
                    )
                }
                restartPollingLoops()
            } else {
                _uiState.update {
                    it.copy(
                        isScanningUsbTether = false,
                        usbTetherScanResult = result
                    )
                }
            }
        }
    }

    fun testActiveModeConnection(formProfile: ConnectionProfile) {
        val state = _uiState.value
        val resolved = formProfile.resolveForMode(state.settings.connectionMode, state.settings.usbTetherHost)
        val useUsb = state.settings.connectionMode.isUsb
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = apiClient.testConnection(resolved, useUsbTimeouts = useUsb)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestResult = result
                )
            }
        }
    }

    // --- Background Polling Loops ---

    private fun restartPollingLoops() {
        pollingJob?.cancel()
        secondaryPollingJob?.cancel()
        timelinePollingJob?.cancel()
        startPollingLoops()
    }

    private fun startPollingLoops() {
        startPrimaryMixerPollLoop()
        startSecondaryMarkersAndBridgeLoop()
        if (_uiState.value.workspaceMode == WorkspaceMode.TIMELINE) {
            startTimelinePollLoop()
        }
    }

    /**
     * Polls GET_TIMELINE every ~1500ms ONLY while the Timeline screen is open
     * so Mixer mode incurs zero extra overhead.
     */
    private fun startTimelinePollLoop() {
        timelinePollingJob?.cancel()
        timelinePollingJob = viewModelScope.launch {
            while (isActive && isForeground && _uiState.value.workspaceMode == WorkspaceMode.TIMELINE) {
                val state = _uiState.value
                if (state.connectionStatus == ConnectionStatus.CONNECTED && state.bridgeState.isOnline) {
                    fetchTimelineOnce()
                }
                delay(TIMELINE_POLL_INTERVAL_MS)
            }
        }
    }

    private fun startPrimaryMixerPollLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            preferencesRepository.activeProfileFlow.first()

            while (isActive && isForeground) {
                val state = _uiState.value
                val effectiveMode = state.effectiveConnectionMode
                val isUsb = effectiveMode.isUsb
                val profile = state.effectiveProfile
                val intervalMs = if (isUsb) {
                    state.settings.usbTurboPollingMs.coerceIn(30L, 75L)
                } else {
                    state.settings.pollingIntervalMs.coerceIn(50L, 250L)
                }

                if (profile.cleanHost.isBlank()) {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            connectionMessage = if (isUsb) "Configure USB connection or scan USB network" else "Configure REAPER host IP to connect",
                            liveLatencyMs = null
                        )
                    }
                    delay(1000L)
                    continue
                }

                val pollStart = nowMs()
                val result = apiClient.pollStateWithLatency(profile, useUsbTimeouts = isUsb)

                result.fold(
                    onSuccess = { (snapshot, rttMs) ->
                        consecutiveFailures = 0
                        val wasDisconnected = !hasEverConnectedInSession ||
                            _uiState.value.connectionStatus != ConnectionStatus.CONNECTED
                        hasEverConnectedInSession = true

                        mergeSnapshotWithLocks(snapshot, rttMs)

                        pollTickCounter++
                        if (wasDisconnected || pollTickCounter % 20 == 0) {
                            apiClient.getMetronomeState(profile).getOrNull()?.let { metro ->
                                _uiState.update { current ->
                                    current.copy(
                                        transport = current.transport.copy(isMetronomeEnabled = metro)
                                    )
                                }
                            }
                        }
                    },
                    onFailure = { error ->
                        consecutiveFailures++
                        val isAuth = error is ReaperApiClient.ReaperAuthException

                        // Optional Auto-Fallback to Wi-Fi if USB Mode disconnects
                        if (!isAuth && isUsb && state.settings.autoFallbackToWifi &&
                            consecutiveFailures >= 3 && state.activeProfile.cleanHost.isNotBlank()
                        ) {
                            consecutiveFailures = 0
                            _uiState.update {
                                it.copy(
                                    isFallbackToWifiActive = true,
                                    connectionStatus = ConnectionStatus.RECONNECTING,
                                    connectionMessage = "USB disconnected — switching to Wi-Fi (${state.activeProfile.displayEndpoint})...",
                                    liveLatencyMs = null
                                )
                            }
                            showToast("USB disconnected — switched to Wi-Fi LAN.")
                        } else {
                            val nextStatus = when {
                                isAuth -> ConnectionStatus.DISCONNECTED
                                hasEverConnectedInSession && consecutiveFailures <= 4 -> ConnectionStatus.RECONNECTING
                                else -> ConnectionStatus.DISCONNECTED
                            }
                            val msg = when {
                                isAuth -> "Authentication required. Tap to update credentials."
                                nextStatus == ConnectionStatus.RECONNECTING -> "Reconnecting to ${profile.displayEndpoint}..."
                                else -> "Disconnected from ${profile.displayEndpoint}"
                            }
                            _uiState.update {
                                it.copy(
                                    connectionStatus = nextStatus,
                                    connectionMessage = msg,
                                    liveLatencyMs = if (nextStatus == ConnectionStatus.DISCONNECTED) null else it.liveLatencyMs,
                                    bridgeState = if (nextStatus == ConnectionStatus.DISCONNECTED) {
                                        it.bridgeState.copy(isOnline = false)
                                    } else it.bridgeState
                                )
                            }
                        }
                    }
                )

                val elapsed = nowMs() - pollStart
                val nextDelay = if (consecutiveFailures > 0) {
                    (consecutiveFailures * 300L).coerceIn(300L, 1500L)
                } else {
                    (intervalMs - elapsed).coerceAtLeast(10L)
                }
                delay(nextDelay)
            }
        }
    }

    /**
     * Low-frequency (1000ms) loop polling `/_/MARKER;REGION;GET/EXTSTATE/ReaMix/state`
     * so markers, regions, bridge health, and live project BPM stay synchronized
     * without bloating the 100ms high-frequency mixer poll.
     */
    private fun startSecondaryMarkersAndBridgeLoop() {
        secondaryPollingJob?.cancel()
        secondaryPollingJob = viewModelScope.launch {
            preferencesRepository.activeProfileFlow.first()

            while (isActive && isForeground) {
                val state = _uiState.value
                val profile = state.effectiveProfile
                if (state.connectionStatus == ConnectionStatus.CONNECTED && profile.cleanHost.isNotBlank()) {
                    apiClient.pollSecondaryState(profile).onSuccess { (markersRegions, bridge) ->
                        _uiState.update { current ->
                            mergeWebRcMarkersWithBridgeMeta(current, markersRegions.markers, markersRegions.regions)
                        }
                        applyBridgeState(bridge)
                    }
                }
                delay(SECONDARY_POLL_INTERVAL_MS)
            }
        }
    }

    private fun applyBridgeState(incoming: BridgeState) {
        val now = nowMs()
        val effectiveOnline = if (!incoming.isOnline) {
            false
        } else if (incoming.heartbeat != null) {
            if (lastSeenBridgeHeartbeat != incoming.heartbeat) {
                lastSeenBridgeHeartbeat = incoming.heartbeat
                lastBridgeHeartbeatChangedAtMs = now
                true
            } else {
                // Allow up to 6s of identical heartbeat before considering script stopped
                (now - lastBridgeHeartbeatChangedAtMs) <= BRIDGE_HEARTBEAT_TIMEOUT_MS
            }
        } else {
            true
        }

        val wasBridgeOnline = _uiState.value.bridgeState.isOnline
        _uiState.update { current ->
            val gaoLocked = isLocked(ParamLockKey(0, LockedParam.GLOBAL_AUTOMATION), now)
            val resolvedGao = if (gaoLocked) {
                current.bridgeState.globalAutomationOverride
            } else {
                incoming.globalAutomationOverride
            }

            // Merge track automation modes while respecting active cooldown locks
            val mergedAutoMap = LinkedHashMap<Int, TrackAutomationMode>(current.bridgeState.trackAutomationModes)
            incoming.trackAutomationModes.forEach { (idx, mode) ->
                if (!isLocked(ParamLockKey(idx, LockedParam.AUTOMATION_MODE), now)) {
                    mergedAutoMap[idx] = mode
                }
            }

            // Merge OS-independent exact track colors ("tc") while respecting 700ms optimistic color locks
            val mergedColorMap = LinkedHashMap<Int, Long?>(current.bridgeState.trackColors)
            incoming.trackColors.forEach { (idx, argb) ->
                if (!isLocked(ParamLockKey(idx, LockedParam.COLOR), now)) {
                    mergedColorMap[idx] = argb
                }
            }

            val updatedTracks = if (mergedAutoMap.isNotEmpty() || mergedColorMap.isNotEmpty()) {
                current.tracks.map { track ->
                    val targetMode = mergedAutoMap[track.index] ?: track.automationMode
                    val targetColor = if (effectiveOnline && mergedColorMap.containsKey(track.index)) {
                        mergedColorMap[track.index]
                    } else {
                        track.colorArgb
                    }
                    if (track.automationMode != targetMode || track.colorArgb != targetColor) {
                        track.copy(automationMode = targetMode, colorArgb = targetColor)
                    } else {
                        track
                    }
                }
            } else {
                current.tracks
            }

            val metLocked = isLocked(ParamLockKey(0, LockedParam.METRONOME), now)
            val preLocked = isLocked(ParamLockKey(0, LockedParam.PRE_ROLL), now)
            val recModeLocked = isLocked(ParamLockKey(0, LockedParam.RECORD_MODE), now)

            val resolvedMet = if (metLocked) current.bridgeState.isMetronomeOn else incoming.isMetronomeOn
            val resolvedPre = if (preLocked) current.bridgeState.isPreRollRecOn else incoming.isPreRollRecOn
            val resolvedRecMode = if (recModeLocked) current.bridgeState.recordMode else incoming.recordMode

            val isRecordingNow = current.transport.playState == PlayState.RECORDING ||
                current.transport.playState == PlayState.RECORD_PAUSED
            val nextOptimisticTake = when {
                !isRecordingNow -> null
                current.optimisticTakeNumber != null && incoming.sessionTakeNumber >= current.optimisticTakeNumber -> null
                else -> current.optimisticTakeNumber
            }

            val updatedTransport = if (effectiveOnline && resolvedMet != null && !metLocked) {
                current.transport.copy(isMetronomeEnabled = resolvedMet)
            } else {
                current.transport
            }

            current.copy(
                bridgeState = incoming.copy(
                    isOnline = effectiveOnline,
                    globalAutomationOverride = resolvedGao,
                    trackAutomationModes = mergedAutoMap,
                    trackColors = mergedColorMap,
                    isMetronomeOn = resolvedMet,
                    isPreRollRecOn = resolvedPre,
                    recordMode = resolvedRecMode
                ),
                tracks = updatedTracks,
                transport = updatedTransport,
                optimisticTakeNumber = nextOptimisticTake
            )
        }
        // Automatically fetch hardware inputs & per-track I_RECINPUT when bridge comes online
        if (!wasBridgeOnline && effectiveOnline) {
            refreshTrackInputs()
        }
    }

    private fun mergeSnapshotWithLocks(snapshot: ReaperPollSnapshot, rttMs: Long) {
        val now = nowMs()
        _uiState.update { current ->
            val existingByIndex = current.tracks.associateBy { it.index }
            val useBridgeColors = current.bridgeState.isOnline && current.bridgeState.trackColors.isNotEmpty()

            val mergedTracks = if (snapshot.tracks.isNotEmpty()) {
                snapshot.tracks.map { incoming ->
                    val prev = existingByIndex[incoming.index]
                    val resolvedAutoMode = prev?.automationMode
                        ?: current.bridgeState.trackAutomationModes[incoming.index]
                        ?: TrackAutomationMode.TRIM_READ
                    val resolvedColor = when {
                        isLocked(ParamLockKey(incoming.index, LockedParam.COLOR), now) && prev != null -> prev.colorArgb
                        useBridgeColors && current.bridgeState.trackColors.containsKey(incoming.index) ->
                            current.bridgeState.trackColors[incoming.index]
                        else -> incoming.colorArgb
                    }
                    if (prev == null) {
                        incoming.copy(
                            automationMode = resolvedAutoMode,
                            colorArgb = resolvedColor
                        )
                    } else {
                        val mergedVolume = if (isLocked(ParamLockKey(incoming.index, LockedParam.VOLUME), now)) {
                            prev.volume
                        } else {
                            incoming.volume
                        }
                        val mergedPan = if (isLocked(ParamLockKey(incoming.index, LockedParam.PAN), now)) {
                            prev.pan
                        } else {
                            incoming.pan
                        }

                        var mergedFlags = incoming.flags
                        if (isLocked(ParamLockKey(incoming.index, LockedParam.MUTE), now)) {
                            mergedFlags = mergedFlags.withBit(TrackFlags.FLAG_MUTED, prev.flags.isMuted)
                        }
                        if (isLocked(ParamLockKey(incoming.index, LockedParam.SOLO), now)) {
                            mergedFlags = mergedFlags
                                .withBit(TrackFlags.FLAG_SOLOED, prev.flags.isSoloed)
                                .withBit(TrackFlags.FLAG_SOLO_IN_PLACE, prev.flags.isSoloInPlace)
                        }
                        if (isLocked(ParamLockKey(incoming.index, LockedParam.RECARM), now)) {
                            mergedFlags = mergedFlags.withBit(TrackFlags.FLAG_REC_ARMED, prev.flags.isRecArmed)
                        }
                        if (isLocked(ParamLockKey(incoming.index, LockedParam.SELECT), now)) {
                            mergedFlags = mergedFlags.withBit(TrackFlags.FLAG_SELECTED, prev.flags.isSelected)
                        }

                        incoming.copy(
                            volume = mergedVolume,
                            pan = mergedPan,
                            flags = mergedFlags,
                            colorArgb = resolvedColor,
                            automationMode = resolvedAutoMode
                        )
                    }
                }
            } else {
                current.tracks
            }

            val scrubLocked = isLocked(ParamLockKey(0, LockedParam.PLAYHEAD_SCRUB), now)
            val mergedTransport = snapshot.transport?.let { incoming ->
                val base = incoming.copy(
                    isMetronomeEnabled = snapshot.metronomeState ?: current.transport.isMetronomeEnabled
                )
                if (scrubLocked && current.scrubPositionOverride != null) {
                    base.copy(
                        positionSeconds = current.scrubPositionOverride,
                        formattedTime = AudioMath.formatTransportTime(current.scrubPositionOverride)
                    )
                } else {
                    base
                }
            } ?: current.transport

            val isRecActive = mergedTransport.playState == PlayState.RECORDING
            val isRecPaused = mergedTransport.playState == PlayState.RECORD_PAUSED
            val nextElapsed = when {
                isRecActive -> {
                    val startMs = recordingStartClockMs ?: now.also { recordingStartClockMs = it }
                    ((now - startMs).coerceAtLeast(0L)) / 1000.0
                }
                isRecPaused -> current.recordingElapsedSeconds
                else -> {
                    recordingStartClockMs = null
                    0.0
                }
            }

            current.copy(
                connectionStatus = ConnectionStatus.CONNECTED,
                connectionMessage = null,
                liveLatencyMs = rttMs,
                tracks = mergedTracks,
                transport = mergedTransport,
                recordingElapsedSeconds = nextElapsed,
                showRecordingReviewDialog = if (!isRecActive && !isRecPaused) false else current.showRecordingReviewDialog
            )
        }
    }

    private fun updateTrackOptimistically(
        trackIndex: Int,
        transform: (ReaperTrack) -> ReaperTrack
    ) {
        _uiState.update { state ->
            state.copy(
                tracks = state.tracks.map { track ->
                    if (track.index == trackIndex) transform(track) else track
                }
            )
        }
    }

    private fun isLocked(key: ParamLockKey, now: Long): Boolean {
        if (activeDrags[key] == true) return true
        val until = cooldownUntilMs[key] ?: return false
        if (now < until) return true
        cooldownUntilMs.remove(key)
        return false
    }

    private fun dispatchThrottled(
        key: ParamLockKey,
        throttleMs: Long = currentDragThrottleMs(),
        action: suspend () -> Unit
    ) {
        val now = nowMs()
        val lastSent = lastCommandSentMs[key] ?: 0L
        val elapsed = now - lastSent

        if (elapsed >= throttleMs) {
            lastCommandSentMs[key] = now
            trailingThrottleJobs.remove(key)?.cancel()
            viewModelScope.launch { action() }
        } else {
            val remaining = throttleMs - elapsed
            trailingThrottleJobs[key]?.cancel()
            trailingThrottleJobs[key] = viewModelScope.launch {
                delay(remaining)
                lastCommandSentMs[key] = nowMs()
                action()
            }
        }
    }

    private fun nextSeq(): Long = bridgeSeqCounter.incrementAndGet()

    private fun nowMs(): Long = SystemClock.elapsedRealtime()

    override fun onCleared() {
        super.onCleared()
        stopRtaSession(sendDetach = true)
        pollingJob?.cancel()
        secondaryPollingJob?.cancel()
        timelinePollingJob?.cancel()
        timelinePeaksJob?.cancel()
        toastClearJob?.cancel()
        installedFxSearchJob?.cancel()
        addedFxBannerClearJob?.cancel()
        trailingThrottleJobs.values.forEach { it.cancel() }
    }

    companion object {
        const val COMMAND_THROTTLE_MS = 40L
        const val USB_COMMAND_THROTTLE_MS = 20L
        const val SCRUB_THROTTLE_MS = 50L
        const val POST_RELEASE_COOLDOWN_MS = 250L
        const val FX_ENABLED_LOCK_MS = 450L
        const val EQ_POST_RELEASE_COOLDOWN_MS = 500L
        const val COLOR_LOCK_COOLDOWN_MS = 700L
        const val AUTOMATION_LOCK_COOLDOWN_MS = 1600L
        const val SECONDARY_POLL_INTERVAL_MS = 1000L
        const val TIMELINE_POLL_INTERVAL_MS = 1500L
        const val BRIDGE_HEARTBEAT_TIMEOUT_MS = 6000L
        const val FX_EDITOR_PAGE_SIZE = 32
        const val INSTALLED_FX_PAGE_SIZE = 50
    }
}
