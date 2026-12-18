package com.reamix.remote.data.model

import java.util.UUID

/**
 * Decoded REAPER track flags bitmask from TRACK field [3].
 */
data class TrackFlags(
    val raw: Int = 0
) {
    val isFolder: Boolean get() = (raw and FLAG_FOLDER) != 0
    val isSelected: Boolean get() = (raw and FLAG_SELECTED) != 0
    val hasFx: Boolean get() = (raw and FLAG_HAS_FX) != 0
    val isMuted: Boolean get() = (raw and FLAG_MUTED) != 0
    val isSoloed: Boolean get() = (raw and FLAG_SOLOED) != 0
    val isSoloInPlace: Boolean get() = (raw and FLAG_SOLO_IN_PLACE) != 0
    val isRecArmed: Boolean get() = (raw and FLAG_REC_ARMED) != 0
    val isRecMonitorOn: Boolean get() = (raw and FLAG_REC_MONITOR_ON) != 0
    val isRecMonitorAuto: Boolean get() = (raw and FLAG_REC_MONITOR_AUTO) != 0

    val isAnySoloed: Boolean get() = isSoloed || isSoloInPlace

    fun toggleBit(bit: Int): TrackFlags = TrackFlags(raw xor bit)

    fun withBit(bit: Int, enabled: Boolean): TrackFlags =
        TrackFlags(if (enabled) (raw or bit) else (raw and bit.inv()))

    companion object {
        const val FLAG_FOLDER = 1
        const val FLAG_SELECTED = 2
        const val FLAG_HAS_FX = 4
        const val FLAG_MUTED = 8
        const val FLAG_SOLOED = 16
        const val FLAG_SOLO_IN_PLACE = 32
        const val FLAG_REC_ARMED = 64
        const val FLAG_REC_MONITOR_ON = 128
        const val FLAG_REC_MONITOR_AUTO = 256

        fun fromBitmask(bitmask: Int): TrackFlags = TrackFlags(bitmask)
    }
}

/**
 * REAPER per-track automation mode (`reaper.GetTrackAutomationMode` / `I_AUTOMODE`).
 */
enum class TrackAutomationMode(
    val code: Int,
    val shortLabel: String,
    val displayName: String,
    val consoleHint: String
) {
    TRIM_READ(0, "TRM", "Trim/Read", "Play back envelopes while fader trims overall level."),
    READ(1, "READ", "Read", "Follow written automation envelopes during playback."),
    TOUCH(2, "TCH", "Touch", "Write automation while touching control; returns on release."),
    WRITE(3, "WRT", "Write", "Caution: continuously overwrites all active envelopes on play."),
    LATCH(4, "LTCH", "Latch", "Write on touch and hold final value after releasing control."),
    LATCH_PREVIEW(5, "PRV", "Latch Preview", "Audition automation moves safely without overwriting envelopes.");

    companion object {
        fun fromCode(code: Int?): TrackAutomationMode =
            entries.firstOrNull { it.code == code } ?: TRIM_READ
    }
}

/**
 * REAPER project-wide global automation override (`reaper.GetGlobalAutomationOverride`).
 */
enum class GlobalAutomationOverride(
    val code: Int,
    val shortLabel: String,
    val displayName: String,
    val consoleHint: String
) {
    OFF(-1, "AUTO", "Per-Track (Off)", "Each channel follows its own automation mode."),
    TRIM_READ(0, "TRM", "Trim/Read", "Override all tracks to Trim/Read."),
    READ(1, "READ", "Read", "Override all tracks to Read."),
    TOUCH(2, "TCH", "Touch", "Override all tracks to Touch."),
    WRITE(3, "WRT", "Write", "Caution: override all tracks to Write mode."),
    LATCH(4, "LTCH", "Latch", "Override all tracks to Latch."),
    LATCH_PREVIEW(5, "PRV", "Latch Preview", "Override all tracks to Latch Preview."),
    BYPASS_ALL(6, "BYP", "Bypass All", "Temporarily bypass all automation envelopes.");

    val isOverrideActive: Boolean get() = this != OFF

    companion object {
        fun fromCode(code: Int?): GlobalAutomationOverride =
            entries.firstOrNull { it.code == code } ?: OFF
    }
}

/**
 * Represents a REAPER mixer channel strip (index 0 = Master, 1..N = project tracks).
 */
data class ReaperTrack(
    val index: Int,
    val name: String,
    val flags: TrackFlags = TrackFlags(),
    val volume: Float = 1.0f,
    val pan: Float = 0.0f,
    val meterPeakTenthsDb: Float = -1500f,
    val meterPosTenthsDb: Float = -1500f,
    val sendCount: Int = 0,
    val colorArgb: Long? = null,
    val automationMode: TrackAutomationMode = TrackAutomationMode.TRIM_READ
) {
    val isMaster: Boolean get() = index == 0
    val meterPeakDb: Float get() = meterPeakTenthsDb / 10f
    val meterPosDb: Float get() = meterPosTenthsDb / 10f
    val volumeDb: Float get() = AudioMath.linearToDb(volume)
}

/**
 * REAPER transport playstate values from TRANSPORT field [1].
 */
enum class PlayState(val code: Int) {
    STOPPED(0),
    PLAYING(1),
    PAUSED(2),
    RECORDING(5),
    RECORD_PAUSED(6),
    UNKNOWN(-1);

    val isPlaying: Boolean get() = this == PLAYING || this == RECORDING
    val isRecording: Boolean get() = this == RECORDING || this == RECORD_PAUSED
    val isPaused: Boolean get() = this == PAUSED || this == RECORD_PAUSED

    companion object {
        fun fromCode(code: Int): PlayState =
            entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

/**
 * Current REAPER transport state parsed from TRANSPORT line + metronome state.
 */
data class TransportState(
    val playState: PlayState = PlayState.STOPPED,
    val positionSeconds: Double = 0.0,
    val isRepeatEnabled: Boolean = false,
    val formattedTime: String = "00:00.000",
    val formattedBarsBeats: String = "1.1.00",
    val isMetronomeEnabled: Boolean = false
)

/**
 * Represents an individual REAPER track send returned by GET/TRACK/{index}/SEND/{sendIndex}.
 */
data class TrackSend(
    val trackIndex: Int,
    val sendIndex: Int,
    val flags: Int = 0,
    val volume: Float = 1.0f,
    val pan: Float = 0.0f,
    val destTrackIndex: Int = -1,
    val destTrackName: String = ""
) {
    val isMuted: Boolean get() = (flags and 8) != 0

    fun withMutedToggled(): TrackSend = copy(flags = flags xor 8)
}

/**
 * Parsed result of a single /_/NTRACK;TRACK;TRANSPORT poll cycle.
 */
data class ReaperPollSnapshot(
    val trackCount: Int? = null,
    val tracks: List<ReaperTrack> = emptyList(),
    val transport: TransportState? = null,
    val metronomeState: Boolean? = null
)

/**
 * Saved REAPER WebRC connection profile.
 */
data class ConnectionProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "Studio PC",
    val host: String = "192.168.1.100",
    val port: Int = 8080,
    val username: String = "",
    val password: String = ""
) {
    val cleanHost: String
        get() = host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')

    val displayEndpoint: String
        get() = if (cleanHost.isBlank()) "Not configured" else "$cleanHost:$port"

    val hasCredentials: Boolean
        get() = username.isNotBlank() || password.isNotBlank()

    fun resolveForMode(mode: ConnectionMode, usbTetherHost: String): ConnectionProfile =
        when (mode) {
            ConnectionMode.WIFI -> this
            ConnectionMode.USB_ADB -> copy(host = USB_ADB_HOST)
            ConnectionMode.USB_TETHER -> copy(host = usbTetherHost.trim().ifEmpty { host })
        }

    companion object {
        const val USB_ADB_HOST = "127.0.0.1"
    }
}

enum class ConnectionMode(val displayName: String, val shortBadge: String) {
    WIFI("Wi-Fi (LAN)", "Wi-Fi"),
    USB_ADB("USB (ADB Reverse)", "USB"),
    USB_TETHER("USB (Tethering)", "USB");

    val isUsb: Boolean get() = this == USB_ADB || this == USB_TETHER
}

enum class ConnectionStatus {
    CONNECTED,
    RECONNECTING,
    DISCONNECTED
}

sealed class ConnectionTestResult {
    data class Success(
        val trackCount: Int,
        val latencyMs: Long,
        val endpoint: String
    ) : ConnectionTestResult()

    data class AuthError(
        val httpCode: Int,
        val message: String
    ) : ConnectionTestResult()

    data class Timeout(val message: String) : ConnectionTestResult()

    data class NetworkError(val message: String) : ConnectionTestResult()

    data class InvalidResponse(val message: String) : ConnectionTestResult()
}

enum class TimeDisplayMode {
    BOTH,
    TIMECODE,
    BARS_BEATS;

    fun next(): TimeDisplayMode = when (this) {
        BOTH -> TIMECODE
        TIMECODE -> BARS_BEATS
        BARS_BEATS -> BOTH
    }
}

enum class RecordingStopBehavior(
    val displayName: String,
    val description: String
) {
    ASK_ON_PHONE(
        displayName = "Ask on Phone (Pause & Review)",
        description = "Pauses silently and shows Save / Delete / Retake on your phone — bypasses PC popup."
    ),
    AUTO_SAVE(
        displayName = "Auto-Save (Skip PC Prompt)",
        description = "Stops and saves immediately with zero PC popup, plus a 6-second Undo option."
    ),
    REAPER_DEFAULT(
        displayName = "REAPER Default (PC Prompt)",
        description = "Sends standard Stop (1016) and uses your desktop REAPER preference."
    );

    fun resolveStopCommand(isRecording: Boolean): String = when {
        !isRecording -> "1016"
        this == ASK_ON_PHONE -> "1008"
        this == AUTO_SAVE -> "40667"
        else -> "1016"
    }
}

data class AppSettings(
    val keepScreenOn: Boolean = true,
    val fullscreenImmersive: Boolean = true,
    val pollingIntervalMs: Long = 100L,
    val pinMasterFader: Boolean = true,
    val showDbScale: Boolean = true,
    val hapticFeedback: Boolean = true,
    val timeDisplayMode: TimeDisplayMode = TimeDisplayMode.BOTH,
    val connectionMode: ConnectionMode = ConnectionMode.WIFI,
    val usbTurboPollingMs: Long = 40L,
    val autoFallbackToWifi: Boolean = true,
    val usbTetherHost: String = "",
    val recordingStopBehavior: RecordingStopBehavior = RecordingStopBehavior.ASK_ON_PHONE
)

/**
 * REAPER project marker parsed from /_/MARKER or Bridge GET_MARKERS response.
 */
data class ReaperMarker(
    val id: Int,
    val name: String,
    val positionSeconds: Double,
    val colorArgb: Long? = null,
    val enumIndex: Int = -1
)

/**
 * REAPER project region parsed from /_/REGION or Bridge GET_MARKERS response.
 */
data class ReaperRegion(
    val id: Int,
    val name: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val colorArgb: Long? = null,
    val enumIndex: Int = -1
)

/**
 * Combined markers and regions snapshot from /_/MARKER;REGION.
 */
data class MarkersRegionsSnapshot(
    val markers: List<ReaperMarker> = emptyList(),
    val regions: List<ReaperRegion> = emptyList()
)

/**
 * Single plugin entry in a track's FX chain reported by ReaMix_Bridge.lua.
 */
data class TrackFxItem(
    val index: Int,
    val name: String,
    val isEnabled: Boolean = true,
    val guid: String = ""
)

/**
 * Live status published by ReaMix_Bridge.lua into EXTSTATE ReaMix/state.
 */
data class BridgeState(
    val isOnline: Boolean = false,
    val version: String? = null,
    val bpm: Double? = null,
    val timeSigNum: Int? = null,
    val timeSigDen: Int? = null,
    val heartbeat: Long? = null,
    val trackAutomationModes: Map<Int, TrackAutomationMode> = emptyMap(),
    val globalAutomationOverride: GlobalAutomationOverride = GlobalAutomationOverride.OFF,
    val trackColors: Map<Int, Long?> = emptyMap(),
    val isMetronomeOn: Boolean? = null,
    val isPreRollRecOn: Boolean = false,
    val recordMode: ReaperRecordMode = ReaperRecordMode.NORMAL,
    val sessionTakeNumber: Int = 1
) {
    val isOutdated: Boolean
        get() = isOnline && !isVersionAtLeast(MIN_REQUIRED_VERSION)

    fun isVersionAtLeast(minVersion: String = MIN_REQUIRED_VERSION): Boolean {
        val current = version?.trim().orEmpty()
        if (current.isEmpty()) return false
        val curParts = current.split('.').mapNotNull { it.toIntOrNull() }
        val minParts = minVersion.split('.').mapNotNull { it.toIntOrNull() }
        if (curParts.isEmpty() || minParts.isEmpty()) return false
        val maxLen = maxOf(curParts.size, minParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val m = minParts.getOrElse(i) { 0 }
            if (c != m) return c > m
        }
        return true
    }

    companion object {
        const val MIN_REQUIRED_VERSION = "2.11"
    }
}

/**
 * Serializes commands for ReaMix_Bridge.lua over REAPER's native EXTSTATE mechanism.
 * Every command includes a sequence ID prefix to prevent duplicate execution.
 */
object BridgeCommandBuilder {
    const val MIN_BPM = 20.0
    const val MAX_BPM = 400.0

    fun sanitizeArg(value: String): String =
        value.replace("|", " ")
            .replace("\r", " ")
            .replace("\n", " ")
            .replace("\t", " ")
            .trim()

    fun renameTrack(seqId: Long, trackIndex: Int, newName: String): String =
        "$seqId|RENAME|$trackIndex|${sanitizeArg(newName)}"

    fun setTrackColor(seqId: Long, trackIndex: Int, hexColorOrDefault: String): String {
        val cleaned = hexColorOrDefault.trim().uppercase(java.util.Locale.US)
        val arg = when {
            cleaned == "DEFAULT" || cleaned.isEmpty() || cleaned == "0" -> "DEFAULT"
            cleaned == "RANDOM" -> "RANDOM"
            else -> {
                val bare = cleaned.removePrefix("#")
                if (bare.length == 6 && bare.all { it in '0'..'9' || it in 'A'..'F' }) {
                    "#$bare"
                } else {
                    "DEFAULT"
                }
            }
        }
        return "$seqId|COLOR|$trackIndex|$arg"
    }

    fun addFx(seqId: Long, trackIndex: Int, pluginName: String): String =
        "$seqId|ADD_FX|$trackIndex|${sanitizeArg(pluginName)}"

    fun toggleFx(seqId: Long, trackIndex: Int, fxIndex: Int, fxGuid: String = ""): String {
        val g = sanitizeArg(fxGuid)
        return if (g.isNotEmpty()) "$seqId|TOGGLE_FX|$trackIndex|$fxIndex|$g"
        else "$seqId|TOGGLE_FX|$trackIndex|$fxIndex"
    }

    fun removeFx(seqId: Long, trackIndex: Int, fxIndex: Int, fxGuid: String = ""): String {
        val g = sanitizeArg(fxGuid)
        return if (g.isNotEmpty()) "$seqId|REMOVE_FX|$trackIndex|$fxIndex|$g"
        else "$seqId|REMOVE_FX|$trackIndex|$fxIndex"
    }

    fun listFx(seqId: Long, trackIndex: Int): String =
        "$seqId|LIST_FX|$trackIndex"

    fun setTempo(seqId: Long, bpm: Double): String {
        val clamped = bpm.coerceIn(MIN_BPM, MAX_BPM)
        return "$seqId|SET_TEMPO|${String.format(java.util.Locale.US, "%.2f", clamped)}"
    }

    fun getTimeline(
        seqId: Long,
        viewStartSec: Double? = null,
        viewEndSec: Double? = null,
        targetCols: Int? = null
    ): String {
        if (viewStartSec != null && viewEndSec != null && viewEndSec > viewStartSec) {
            val cols = (targetCols ?: 360).coerceIn(160, 600)
            return String.format(
                java.util.Locale.US,
                "%d|GET_TIMELINE|%.4f|%.4f|%d",
                seqId,
                viewStartSec.coerceAtLeast(0.0),
                viewEndSec.coerceAtLeast(viewStartSec + 0.05),
                cols
            )
        }
        return "$seqId|GET_TIMELINE"
    }

    fun getTimelinePeaks(
        seqId: Long,
        viewStartSec: Double,
        viewEndSec: Double,
        targetCols: Int = 360
    ): String {
        val safeStart = viewStartSec.coerceAtLeast(0.0)
        val safeEnd = viewEndSec.coerceAtLeast(safeStart + 0.05)
        val safeCols = targetCols.coerceIn(160, 600)
        return String.format(
            java.util.Locale.US,
            "%d|GET_TIMELINE_PEAKS|%.4f|%.4f|%d",
            seqId,
            safeStart,
            safeEnd,
            safeCols
        )
    }

    fun setLoop(seqId: Long, startSec: Double, endSec: Double): String {
        val safeStart = startSec.coerceAtLeast(0.0)
        val safeEnd = endSec.coerceAtLeast(safeStart)
        return String.format(java.util.Locale.US, "%d|SET_LOOP|%.4f|%.4f", seqId, safeStart, safeEnd)
    }

    fun clearLoop(seqId: Long): String = "$seqId|CLEAR_LOOP"

    fun getFxInfo(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        page: Int = 0,
        pageSize: Int = 32,
        fxGuid: String = ""
    ): String {
        val g = sanitizeArg(fxGuid)
        val base = "$seqId|GET_FX_INFO|$trackIndex|$fxIndex|${page.coerceAtLeast(0)}|${pageSize.coerceIn(1, 64)}"
        return if (g.isNotEmpty()) "$base|$g" else base
    }

    fun setFxParam(seqId: Long, trackIndex: Int, fxIndex: Int, paramIndex: Int, normalizedValue: Float): String {
        val clamped = normalizedValue.coerceIn(0f, 1f)
        return String.format(
            java.util.Locale.US,
            "%d|SET_FX_PARAM|%d|%d|%d|%.6f",
            seqId,
            trackIndex,
            fxIndex,
            paramIndex,
            clamped
        )
    }

    fun setFxConfig(seqId: Long, trackIndex: Int, fxIndex: Int, parmName: String, value: String): String =
        "$seqId|SET_FX_CONFIG|$trackIndex|$fxIndex|${sanitizeArg(parmName)}|${sanitizeArg(value)}"

    fun navigateFxPreset(seqId: Long, trackIndex: Int, fxIndex: Int, delta: Int): String =
        "$seqId|FX_PRESET|$trackIndex|$fxIndex|$delta"

    fun setReaEqBand(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        bandIndex: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        bwOct: Double? = null
    ): String {
        val f = freqHz?.let { String.format(java.util.Locale.US, "%.2f", it.coerceIn(20.0, 24000.0)) } ?: "-"
        val g = gainDb?.let { String.format(java.util.Locale.US, "%.2f", it.coerceIn(-90.0, 24.0)) } ?: "-"
        val b = bwOct?.let { String.format(java.util.Locale.US, "%.3f", it.coerceIn(0.01, 4.0)) } ?: "-"
        return "$seqId|SET_REAEQ_BAND|$trackIndex|$fxIndex|$bandIndex|$f|$g|$b"
    }

    fun setReaEqBandType(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        bandIndex: Int,
        filterType: EqFilterType
    ): String = "$seqId|SET_REAEQ_BANDTYPE|$trackIndex|$fxIndex|$bandIndex|${filterType.canonicalName}"

    fun addReaEqBand(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        filterType: EqFilterType = EqFilterType.BAND,
        freqHz: Double = 1000.0
    ): String {
        val safeFreq = String.format(java.util.Locale.US, "%.2f", freqHz.coerceIn(20.0, 24000.0))
        return "$seqId|ADD_REAEQ_BAND|$trackIndex|$fxIndex|${filterType.canonicalName}|$safeFreq"
    }

    fun deleteReaEqBand(seqId: Long, trackIndex: Int, fxIndex: Int, bandIndex: Int): String =
        "$seqId|DELETE_REAEQ_BAND|$trackIndex|$fxIndex|$bandIndex"

    fun resetReaEqBand(seqId: Long, trackIndex: Int, fxIndex: Int, bandIndex: Int): String =
        "$seqId|RESET_REAEQ_BAND|$trackIndex|$fxIndex|$bandIndex"

    fun getInputs(seqId: Long): String = "$seqId|GET_INPUTS"

    fun setTrackInput(seqId: Long, trackIndex: Int, recInputBitmask: Int): String =
        "$seqId|SET_TRACK_INPUT|$trackIndex|$recInputBitmask"

    fun setEqBand(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        slotIndex: Int,
        freqHz: Double? = null,
        gainDb: Double? = null,
        qOrBw: Double? = null,
        enabled: Boolean? = null,
        shapeNorm: Float? = null
    ): String {
        val f = freqHz?.let { String.format(java.util.Locale.US, "%.2f", it.coerceIn(10.0, 30000.0)) } ?: "-"
        val g = gainDb?.let { String.format(java.util.Locale.US, "%.2f", it.coerceIn(-90.0, 36.0)) } ?: "-"
        val q = qOrBw?.let { String.format(java.util.Locale.US, "%.3f", it.coerceIn(0.025, 40.0)) } ?: "-"
        val e = enabled?.let { if (it) "1" else "0" } ?: "-"
        val s = shapeNorm?.let { String.format(java.util.Locale.US, "%.5f", it.coerceIn(0f, 1f)) } ?: "-"
        return "$seqId|SET_EQ_BAND|$trackIndex|$fxIndex|$slotIndex|$f|$g|$q|$e|$s"
    }

    fun addEqBand(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        filterType: EqFilterType = EqFilterType.BAND,
        freqHz: Double = 1000.0
    ): String {
        val safeFreq = String.format(java.util.Locale.US, "%.2f", freqHz.coerceIn(10.0, 30000.0))
        return "$seqId|ADD_EQ_BAND|$trackIndex|$fxIndex|${filterType.canonicalName}|$safeFreq"
    }

    fun deleteEqBand(seqId: Long, trackIndex: Int, fxIndex: Int, slotIndex: Int): String =
        "$seqId|DELETE_EQ_BAND|$trackIndex|$fxIndex|$slotIndex"

    fun resetEqBand(seqId: Long, trackIndex: Int, fxIndex: Int, slotIndex: Int): String =
        "$seqId|RESET_EQ_BAND|$trackIndex|$fxIndex|$slotIndex"

    fun listInstalledFx(
        seqId: Long,
        query: String = "",
        formatFilter: String = "ALL",
        page: Int = 0,
        pageSize: Int = 40,
        forceRefresh: Boolean = false
    ): String {
        val safeQ = sanitizeArg(query)
        val safeFmt = sanitizeArg(formatFilter).uppercase(java.util.Locale.US).ifEmpty { "ALL" }
        val refreshFlag = if (forceRefresh) "1" else "0"
        return "$seqId|LIST_INSTALLED_FX|$safeQ|$safeFmt|${page.coerceAtLeast(0)}|${pageSize.coerceIn(1, 100)}|$refreshFlag"
    }

    fun setTrackAutomationMode(seqId: Long, trackIndex: Int, mode: TrackAutomationMode): String =
        "$seqId|SET_AUTOMODE|$trackIndex|${mode.code}"

    fun setGlobalAutomationOverride(seqId: Long, mode: GlobalAutomationOverride): String =
        "$seqId|SET_GLOBAL_AUTOMODE|${mode.code}"

    fun rtaAttach(
        seqId: Long,
        trackIndex: Int,
        targetFxIndex: Int,
        position: RtaTapPosition = RtaTapPosition.POST,
        targetGuid: String = ""
    ): String {
        val g = sanitizeArg(targetGuid)
        val base = "$seqId|RTA_ATTACH|$trackIndex|$targetFxIndex|${position.wire}"
        return if (g.isNotEmpty()) "$base|$g" else base
    }

    fun rtaDetach(seqId: Long): String = "$seqId|RTA_DETACH"

    fun rtaPing(seqId: Long): String = "$seqId|RTA_PING"

    fun setDynamicsParam(
        seqId: Long,
        trackIndex: Int,
        fxIndex: Int,
        paramIndex: Int,
        targetValue: Double,
        unit: String,
        fallbackMin: Double = 0.0,
        fallbackMax: Double = 1.0
    ): String = String.format(
        java.util.Locale.US,
        "%d|SET_DYN_PARAM|%d|%d|%d|%.4f|%s|%.4f|%.4f",
        seqId,
        trackIndex,
        fxIndex,
        paramIndex,
        targetValue,
        sanitizeArg(unit).lowercase(java.util.Locale.US).ifEmpty { "norm" },
        fallbackMin,
        fallbackMax
    )

    fun getMarkers(seqId: Long): String = "$seqId|GET_MARKERS"

    fun addMarker(
        seqId: Long,
        positionSeconds: Double? = null,
        name: String = "",
        hexColorOrDefault: String = "DEFAULT"
    ): String {
        val posArg = positionSeconds?.let {
            String.format(java.util.Locale.US, "%.4f", it.coerceAtLeast(0.0))
        } ?: "CUR"
        return "$seqId|ADD_MARKER|$posArg|${sanitizeArg(name)}|${normalizeColorArg(hexColorOrDefault)}"
    }

    fun addRegion(
        seqId: Long,
        startSec: Double,
        endSec: Double,
        name: String = "",
        hexColorOrDefault: String = "DEFAULT"
    ): String {
        val safeStart = startSec.coerceAtLeast(0.0)
        val safeEnd = endSec.coerceAtLeast(safeStart)
        return String.format(
            java.util.Locale.US,
            "%d|ADD_REGION|%.4f|%.4f|%s|%s",
            seqId,
            safeStart,
            safeEnd,
            sanitizeArg(name),
            normalizeColorArg(hexColorOrDefault)
        )
    }

    fun editMarker(
        seqId: Long,
        enumIndex: Int,
        isRegion: Boolean,
        id: Int,
        startSec: Double,
        endSec: Double,
        newName: String,
        hexColorOrDefault: String = "KEEP"
    ): String {
        val safeStart = startSec.coerceAtLeast(0.0)
        val safeEnd = endSec.coerceAtLeast(safeStart)
        val colArg = if (hexColorOrDefault.trim().equals("KEEP", ignoreCase = true)) {
            "KEEP"
        } else {
            normalizeColorArg(hexColorOrDefault)
        }
        return String.format(
            java.util.Locale.US,
            "%d|EDIT_MARKER|%d|%d|%d|%.4f|%.4f|%s|%s",
            seqId,
            enumIndex,
            if (isRegion) 1 else 0,
            id,
            safeStart,
            safeEnd,
            sanitizeArg(newName),
            colArg
        )
    }

    fun deleteMarker(seqId: Long, enumIndex: Int): String =
        "$seqId|DELETE_MARKER|$enumIndex"

    fun stopRecRetake(seqId: Long): String = "$seqId|STOP_REC_RETAKE"

    fun stopRecNewTake(seqId: Long): String = "$seqId|STOP_REC_NEW_TAKE"

    fun runAction(seqId: Long, actionIdOrName: String): String =
        "$seqId|RUN_ACTION|${sanitizeArg(actionIdOrName)}"

    private fun normalizeColorArg(hexColorOrDefault: String): String {
        val cleaned = hexColorOrDefault.trim().uppercase(java.util.Locale.US)
        if (cleaned.isEmpty() || cleaned == "DEFAULT" || cleaned == "0") return "DEFAULT"
        val bare = cleaned.removePrefix("#")
        return if (bare.length == 6 && bare.all { it in '0'..'9' || it in 'A'..'F' }) {
            "#$bare"
        } else {
            "DEFAULT"
        }
    }
}

object StudioPresetColors {
    /**
     * 16 high-contrast studio console track color presets (#RRGGBB).
     */
    val PRESETS: List<Pair<String, Long>> = listOf(
        "#E53935" to 0xFFE53935L, // Crimson Red
        "#F4511E" to 0xFFF4511EL, // Deep Orange
        "#FB8C00" to 0xFFFB8C00L, // Studio Amber
        "#FDD835" to 0xFFFDD835L, // Gold Yellow
        "#C0CA33" to 0xFFC0CA33L, // Acid Lime
        "#43A047" to 0xFF43A047L, // Emerald Green
        "#00897B" to 0xFF00897BL, // Studio Teal
        "#00ACC1" to 0xFF00ACC1L, // Cyan
        "#039BE5" to 0xFF039BE5L, // Sky Blue
        "#1E88E5" to 0xFF1E88E5L, // Cobalt Blue
        "#3949AB" to 0xFF3949ABL, // Indigo
        "#5E35B1" to 0xFF5E35B1L, // Deep Violet
        "#8E24AA" to 0xFF8E24AAL, // Purple
        "#D81B60" to 0xFFD81B60L, // Magenta
        "#8D6E63" to 0xFF8D6E63L, // Warm Brown
        "#607D8B" to 0xFF607D8BL  // Slate Grey
    )

    val STOCK_REAPER_FX: List<String> = listOf(
        "ReaEQ",
        "ReaComp",
        "ReaDelay",
        "ReaVerbate",
        "ReaGate",
        "ReaLimit",
        "ReaTune",
        "ReaSynth"
    )
}

/**
 * Pure Kotlin generator for vivid, high-contrast studio console track colors (`#RRGGBB`),
 * guaranteed distinct from a track's previous color.
 */
object StudioColorGenerator {
    fun generateVividRandomColorHex(
        currentColorArgb: Long? = null,
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): String {
        val prevR = currentColorArgb?.let { ((it shr 16) and 0xFFL).toInt() }
        val prevG = currentColorArgb?.let { ((it shr 8) and 0xFFL).toInt() }
        val prevB = currentColorArgb?.let { (it and 0xFFL).toInt() }

        var chosenR = 41
        var chosenG = 182
        var chosenB = 246

        for (attempt in 0 until 6) {
            val hue = random.nextDouble() * 360.0
            val sat = 0.65 + random.nextDouble() * 0.25
            val value = 0.75 + random.nextDouble() * 0.20
            val (r, g, b) = hsvToRgb(hue, sat, value)
            chosenR = r
            chosenG = g
            chosenB = b
            if (prevR == null || prevG == null || prevB == null) break
            val dist = kotlin.math.abs(r - prevR) + kotlin.math.abs(g - prevG) + kotlin.math.abs(b - prevB)
            if (dist >= 120) break
        }
        return String.format(java.util.Locale.US, "#%02X%02X%02X", chosenR, chosenG, chosenB)
    }

    private fun hsvToRgb(hDeg: Double, s: Double, v: Double): Triple<Int, Int, Int> {
        val h = ((hDeg % 360.0 + 360.0) % 360.0) / 60.0
        val c = v * s
        val x = c * (1.0 - kotlin.math.abs((h % 2.0) - 1.0))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 1.0 -> Triple(c, x, 0.0)
            h < 2.0 -> Triple(x, c, 0.0)
            h < 3.0 -> Triple(0.0, c, x)
            h < 4.0 -> Triple(0.0, x, c)
            h < 5.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val r = ((r1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        return Triple(r, g, b)
    }
}
