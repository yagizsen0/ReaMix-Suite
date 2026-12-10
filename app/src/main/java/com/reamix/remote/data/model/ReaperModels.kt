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
    val colorArgb: Long? = null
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

data class AppSettings(
    val keepScreenOn: Boolean = true,
    val pollingIntervalMs: Long = 100L,
    val pinMasterFader: Boolean = true,
    val showDbScale: Boolean = true,
    val hapticFeedback: Boolean = true,
    val timeDisplayMode: TimeDisplayMode = TimeDisplayMode.BOTH,
    val connectionMode: ConnectionMode = ConnectionMode.WIFI,
    val usbTurboPollingMs: Long = 40L,
    val autoFallbackToWifi: Boolean = true,
    val usbTetherHost: String = ""
)

/**
 * REAPER project marker parsed from /_/MARKER response.
 */
data class ReaperMarker(
    val id: Int,
    val name: String,
    val positionSeconds: Double,
    val colorArgb: Long? = null
)

/**
 * REAPER project region parsed from /_/REGION response.
 */
data class ReaperRegion(
    val id: Int,
    val name: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val colorArgb: Long? = null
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
    val isEnabled: Boolean = true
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
    val heartbeat: Long? = null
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
        const val MIN_REQUIRED_VERSION = "2.6"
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
        val arg = if (cleaned == "DEFAULT" || cleaned.isEmpty() || cleaned == "0") {
            "DEFAULT"
        } else {
            val bare = cleaned.removePrefix("#")
            if (bare.length == 6 && bare.all { it in '0'..'9' || it in 'A'..'F' }) {
                "#$bare"
            } else {
                "DEFAULT"
            }
        }
        return "$seqId|COLOR|$trackIndex|$arg"
    }

    fun addFx(seqId: Long, trackIndex: Int, pluginName: String): String =
        "$seqId|ADD_FX|$trackIndex|${sanitizeArg(pluginName)}"

    fun toggleFx(seqId: Long, trackIndex: Int, fxIndex: Int): String =
        "$seqId|TOGGLE_FX|$trackIndex|$fxIndex"

    fun removeFx(seqId: Long, trackIndex: Int, fxIndex: Int): String =
        "$seqId|REMOVE_FX|$trackIndex|$fxIndex"

    fun listFx(seqId: Long, trackIndex: Int): String =
        "$seqId|LIST_FX|$trackIndex"

    fun setTempo(seqId: Long, bpm: Double): String {
        val clamped = bpm.coerceIn(MIN_BPM, MAX_BPM)
        return "$seqId|SET_TEMPO|${String.format(java.util.Locale.US, "%.2f", clamped)}"
    }

    fun getTimeline(seqId: Long): String = "$seqId|GET_TIMELINE"

    fun setLoop(seqId: Long, startSec: Double, endSec: Double): String {
        val safeStart = startSec.coerceAtLeast(0.0)
        val safeEnd = endSec.coerceAtLeast(safeStart)
        return String.format(java.util.Locale.US, "%d|SET_LOOP|%.4f|%.4f", seqId, safeStart, safeEnd)
    }

    fun clearLoop(seqId: Long): String = "$seqId|CLEAR_LOOP"

    fun getFxInfo(seqId: Long, trackIndex: Int, fxIndex: Int, page: Int = 0, pageSize: Int = 32): String =
        "$seqId|GET_FX_INFO|$trackIndex|$fxIndex|${page.coerceAtLeast(0)}|${pageSize.coerceIn(1, 64)}"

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
