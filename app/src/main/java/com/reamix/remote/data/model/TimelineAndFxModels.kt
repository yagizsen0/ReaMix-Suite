package com.reamix.remote.data.model

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

enum class TimelineMediaType {
    AUDIO,
    MIDI,
    UNKNOWN
}

/**
 * Single MIDI note bar preview inside a timeline clip (coordinates normalized to [0..1] within the item).
 */
data class TimelineMidiNote(
    val startNorm: Float,
    val endNorm: Float,
    val pitch: Int
)

/**
 * Decoded bipolar waveform peak pairs (`maxPeaks[c]` >= `minPeaks[c]`, each in `[-1.0, +1.0]`)
 * for a single audio channel (Left or Right).
 */
data class BipolarChannelPeaks(
    val maxPeaks: FloatArray,
    val minPeaks: FloatArray
) {
    val columnCount: Int get() = minOf(maxPeaks.size, minPeaks.size)
    val isNotEmpty: Boolean get() = columnCount > 0
}

/**
 * Compact waveform decoders matching ReaMix_Bridge.lua v2.10:
 * - High-res 6-bit bipolar alphabet (`A-Z a-z 0-9 - _`, 2 chars per column: `max`, `min`)
 * - Legacy base-36 envelope (`0`..`Z` -> 0.0..1.0)
 */
object TimelineWaveformDecoder {
    val EMPTY_WAVEFORM = FloatArray(0)
    val EMPTY_BIPOLAR = BipolarChannelPeaks(FloatArray(0), FloatArray(0))

    const val BIPOLAR_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val CHAR_TO_INDEX: IntArray = IntArray(128) { -1 }.apply {
        for (i in BIPOLAR_ALPHABET.indices) {
            this[BIPOLAR_ALPHABET[i].code] = i
        }
    }

    fun decodeBipolar6BitChar(ch: Char): Float {
        val code = ch.code
        val q = if (code in 0..127) CHAR_TO_INDEX[code] else -1
        if (q < 0 || q == 32) return 0f
        if (q == 0) return -1f
        if (q == 63) return 1f
        return ((q - 31.5f) / 31.5f).coerceIn(-1f, 1f)
    }

    fun encodeBipolar6BitValue(v: Float): Char {
        val clamped = if (v.isNaN()) 0f else v.coerceIn(-1f, 1f)
        val q = kotlin.math.floor((clamped + 1.0f) * 31.5f + 0.5f).toInt().coerceIn(0, 63)
        return BIPOLAR_ALPHABET[q]
    }

    fun encodeBipolar6Bit(maxPeaks: FloatArray, minPeaks: FloatArray): String {
        val cols = minOf(maxPeaks.size, minPeaks.size)
        if (cols <= 0) return ""
        val sb = StringBuilder(cols * 2)
        for (c in 0 until cols) {
            sb.append(encodeBipolar6BitValue(maxPeaks[c]))
            sb.append(encodeBipolar6BitValue(minPeaks[c]))
        }
        return sb.toString()
    }

    fun decodeBipolar6Bit(encoded: String?): BipolarChannelPeaks {
        if (encoded.isNullOrEmpty() || encoded.length < 2) return EMPTY_BIPOLAR
        val cols = encoded.length / 2
        val maxArr = FloatArray(cols)
        val minArr = FloatArray(cols)
        for (c in 0 until cols) {
            val rawMax = decodeBipolar6BitChar(encoded[c * 2])
            val rawMin = decodeBipolar6BitChar(encoded[c * 2 + 1])
            if (rawMax >= rawMin) {
                maxArr[c] = rawMax
                minArr[c] = rawMin
            } else {
                maxArr[c] = rawMin
                minArr[c] = rawMax
            }
        }
        return BipolarChannelPeaks(maxPeaks = maxArr, minPeaks = minArr)
    }

    fun decodeBase36Waveform(encoded: String?): FloatArray {
        if (encoded.isNullOrEmpty()) return EMPTY_WAVEFORM
        val out = FloatArray(encoded.length)
        for (i in encoded.indices) {
            val ch = encoded[i]
            val q = when (ch) {
                in '0'..'9' -> ch - '0'
                in 'A'..'Z' -> (ch - 'A') + 10
                in 'a'..'z' -> (ch - 'a') + 10
                else -> 0
            }
            out[i] = (q / 35f).coerceIn(0f, 1f)
        }
        return out
    }
}

/**
 * Viewport-adaptive high-resolution bipolar peak slice returned by `GET_TIMELINE_PEAKS`.
 */
data class TimelinePeakSlice(
    val trackIndex: Int,
    val itemId: String,
    val positionSeconds: Double,
    val lengthSeconds: Double,
    val channelCount: Int = 1,
    val windowStartSeconds: Double,
    val windowEndSeconds: Double,
    val gainDb: Double? = null,
    val peaksLeft: BipolarChannelPeaks,
    val peaksRight: BipolarChannelPeaks? = null
)

data class TimelinePeaksSnapshot(
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val viewStartSeconds: Double = 0.0,
    val viewEndSeconds: Double = 0.0,
    val slices: List<TimelinePeakSlice> = emptyList()
)

/**
 * Single media item (audio/MIDI clip) on a REAPER track lane.
 */
data class TimelineMediaItem(
    val positionSeconds: Double,
    val lengthSeconds: Double,
    val isMuted: Boolean = false,
    val colorArgb: Long? = null,
    val name: String = "",
    val mediaType: TimelineMediaType = TimelineMediaType.UNKNOWN,
    val waveformB36: String = "",
    val waveformAmplitudes: FloatArray = TimelineWaveformDecoder.EMPTY_WAVEFORM,
    val midiPitchMin: Int = 48,
    val midiPitchMax: Int = 72,
    val midiNotes: List<TimelineMidiNote> = emptyList(),
    val itemId: String = "",
    val channelCount: Int = 1,
    val gainDb: Double? = null,
    val peakWindowStartSeconds: Double = positionSeconds,
    val peakWindowEndSeconds: Double = positionSeconds + lengthSeconds.coerceAtLeast(0.0),
    val peaksLeft: BipolarChannelPeaks? = null,
    val peaksRight: BipolarChannelPeaks? = null
) {
    val endSeconds: Double get() = positionSeconds + lengthSeconds.coerceAtLeast(0.0)
    val hasBipolarPeaks: Boolean get() = peaksLeft != null && peaksLeft.isNotEmpty
}

/**
 * Arrangement track lane exported by ReaMix_Bridge.lua GET_TIMELINE.
 */
data class TimelineTrackLane(
    val trackIndex: Int,
    val name: String,
    val colorArgb: Long? = null,
    val items: List<TimelineMediaItem> = emptyList()
)

/**
 * Full timeline snapshot returned by GET_TIMELINE.
 */
data class TimelineData(
    val timestampMs: Long = 0L,
    val projectLengthSeconds: Double = 60.0,
    val loopStartSeconds: Double = 0.0,
    val loopEndSeconds: Double = 0.0,
    val isTruncated: Boolean = false,
    val tracks: List<TimelineTrackLane> = emptyList()
) {
    val hasLoopRange: Boolean
        get() = loopEndSeconds > loopStartSeconds + 0.001
}

/**
 * Single plugin parameter exposed by REAPER TrackFX_* APIs.
 */
data class FxParameter(
    val index: Int,
    val name: String,
    val normalizedValue: Float,
    val formattedValue: String
)

/**
 * Standard ReaEQ & Parametric EQ filter types matching REAPER v5/v6/v7 BANDTYPE codes:
 * 0=Low Shelf, 1=High Shelf, 2=Band (legacy), 3=Low Pass, 4=High Pass, 5=All Pass,
 * 6=Notch, 7=Band Pass, 8=Band (REAPER v5/6/7 default standard Band/Peak),
 * 9=Low Shelf (alt), 10=High Shelf (alt), 11=Parallel Band Pass.
 */
enum class EqFilterType(
    val reaEqCode: Int,
    val canonicalName: String,
    val displayName: String,
    val shortLabel: String,
    val supportsGain: Boolean
) {
    LOW_SHELF(0, "low_shelf", "Low Shelf", "LS", true),
    HIGH_SHELF(1, "high_shelf", "High Shelf", "HS", true),
    BAND(8, "band", "Band", "PK", true),
    LOW_PASS(3, "low_pass", "Low Pass", "LP", false),
    HIGH_PASS(4, "high_pass", "High Pass", "HP", false),
    ALL_PASS(5, "all_pass", "All Pass", "AP", false),
    NOTCH(6, "notch", "Notch", "NT", false),
    BAND_PASS(7, "band_pass", "Band Pass", "BP", false),
    PARALLEL_BAND_PASS(11, "parallel_band_pass", "Parallel BP", "PB", false),
    TILT_SHELF(-1, "tilt_shelf", "Tilt Shelf", "TL", true);

    companion object {
        val SELECTABLE_TYPES: List<EqFilterType> = listOf(
            BAND,
            LOW_SHELF,
            HIGH_SHELF,
            HIGH_PASS,
            LOW_PASS,
            NOTCH
        )

        fun fromCanonicalName(name: String?): EqFilterType? {
            val cleaned = name?.trim()?.lowercase(Locale.US) ?: return null
            return entries.firstOrNull { it.canonicalName == cleaned }
        }

        fun fromParamName(paramName: String?): EqFilterType? {
            val lower = paramName?.trim()?.lowercase(Locale.US)?.replace('-', ' ')?.replace('_', ' ') ?: return null
            if (lower.isEmpty()) return null
            return when {
                lower.contains("parallel") && lower.contains("band") -> PARALLEL_BAND_PASS
                lower.contains("band pass") || lower.contains("bandpass") -> BAND_PASS
                lower.contains("tilt") -> TILT_SHELF
                lower.contains("low shelf") || lower.contains("lowshelf") -> LOW_SHELF
                lower.contains("high shelf") || lower.contains("highshelf") -> HIGH_SHELF
                lower.contains("low cut") || lower.contains("lowcut") || lower.contains("high pass") ||
                    lower.contains("highpass") || lower.contains("hpf") -> HIGH_PASS
                lower.contains("high cut") || lower.contains("highcut") || lower.contains("low pass") ||
                    lower.contains("lowpass") || lower.contains("lpf") -> LOW_PASS
                lower.contains("all pass") || lower.contains("allpass") -> ALL_PASS
                lower.contains("notch") -> NOTCH
                lower.contains("bell") || lower.contains("peak") || lower.contains("band") -> BAND
                else -> null
            }
        }

        fun fromReaEqCode(code: Int): EqFilterType = when (code) {
            0, 9 -> LOW_SHELF
            1, 10 -> HIGH_SHELF
            2, 8 -> BAND
            3 -> LOW_PASS
            4 -> HIGH_PASS
            5 -> ALL_PASS
            6 -> NOTCH
            7 -> BAND_PASS
            11 -> PARALLEL_BAND_PASS
            else -> BAND
        }
    }
}

/**
 * Fallback ReaEQ named config metadata (`BANDTYPE{b}` and `BANDENABLED{b}`).
 */
data class ReaEqBandConfig(
    val bandIndex: Int,
    val filterType: EqFilterType = EqFilterType.BAND,
    val isEnabled: Boolean = true
)

/**
 * Exact calibrated physical-unit ReaEQ band exported by ReaMix_Bridge.lua v3.1.
 */
data class ReaEqBandDetail(
    val bandIndex: Int,
    val filterType: EqFilterType,
    val isEnabled: Boolean,
    val freqParamIndex: Int,
    val gainParamIndex: Int,
    val bwParamIndex: Int,
    val freqHz: Double,
    val gainDb: Double,
    val bwOct: Double,
    val freqNorm: Float,
    val gainNorm: Float,
    val bwNorm: Float,
    val gainRaw: Double = 1.0,
    val gainMinDb: Double = -90.0,
    val gainMaxDb: Double = 12.04,
    val gainMinRaw: Double = 0.0,
    val gainMaxRaw: Double = 4.0
)

/**
 * Dedicated calibrated ReaEQ section inside `GET_FX_INFO`.
 */
data class ReaEqInfo(
    val bandCount: Int,
    val logScale: Boolean,
    val bands: List<ReaEqBandDetail>
)

/**
 * Unified parametric EQ engine type exported by ReaMix_Bridge.lua v2.7.
 */
enum class EqEngine {
    REAEQ,
    GENERIC_EQ;

    companion object {
        fun fromWire(value: String?): EqEngine = when (value?.trim()?.lowercase(Locale.US)) {
            "reaeq" -> REAEQ
            else -> GENERIC_EQ
        }
    }
}

/**
 * Width parameter unit mode for EQ transfer functions & sliders (`oct` for ReaEQ, `q` for Pro-Q 4 / standard EQs).
 */
enum class EqQMode {
    OCT,
    Q;

    companion object {
        fun fromWire(value: String?): EqQMode = when (value?.trim()?.lowercase(Locale.US)) {
            "oct", "octaves", "bw" -> OCT
            else -> Q
        }
    }
}

/**
 * Single discrete filter shape discovered on a third-party EQ's Shape parameter via TrackFX_FormatParamValueNormalized.
 */
data class EqShapeOption(
    val label: String,
    val typeName: String,
    val filterType: EqFilterType,
    val norm: Float
)

/**
 * Single active EQ band exported inside the unified `"eq"` JSON payload (ReaEQ or third-party EQ like Pro-Q 4).
 */
data class UniversalEqBandDetail(
    val idx: Int,
    val slot: Int,
    val isEnabled: Boolean,
    val filterType: EqFilterType,
    val rawTypeLabel: String = "",
    val shapeOptions: List<EqShapeOption> = emptyList(),
    val freqHz: Double,
    val gainDb: Double,
    val qOrBw: Double,
    val freqParamIndex: Int,
    val gainParamIndex: Int? = null,
    val qParamIndex: Int? = null,
    val enableParamIndex: Int? = null,
    val usedParamIndex: Int? = null,
    val shapeParamIndex: Int? = null,
    val freqNorm: Float = 0.5f,
    val gainNorm: Float = 0.5f,
    val qNorm: Float = 0.5f,
    val freqFormatted: String = "",
    val gainFormatted: String = "",
    val qFormatted: String = ""
)

/**
 * Unified parametric EQ descriptor exported by ReaMix_Bridge.lua v2.7 for BOTH ReaEQ and third-party EQs.
 */
data class UniversalEqInfo(
    val engine: EqEngine = EqEngine.GENERIC_EQ,
    val qMode: EqQMode = EqQMode.Q,
    val minFreqHz: Double = 20.0,
    val maxFreqHz: Double = 20_000.0,
    val minGainDb: Double = -24.0,
    val maxGainDb: Double = 24.0,
    val canAddBand: Boolean = false,
    val canDeleteBand: Boolean = false,
    val maxBands: Int = 24,
    val bands: List<UniversalEqBandDetail> = emptyList()
) {
    val isReaEq: Boolean get() = engine == EqEngine.REAEQ
}

/**
 * Installed plugin entry discovered on the studio PC by `LIST_INSTALLED_FX`.
 */
data class InstalledFxItem(
    val id: String,
    val name: String,
    val vendor: String = "",
    val format: String = "VST"
)

/**
 * Defensive plugin display name sanitizer ensuring file paths (`C:\...`, `/Library/...`, `utility/volume_pan`),
 * extensions (`.vst3`, `.dll`, `.jsfx`, etc.), leading format prefixes, and non-vendor tags never appear in the UI.
 */
object PluginNameSanitizer {
    data class CleanPluginMeta(
        val displayName: String,
        val vendor: String,
        val format: String?
    )

    private val FILE_EXTENSIONS = listOf(
        ".jsfx-inc", ".component", ".vst3", ".clap", ".jsfx", ".dll", ".lv2", ".vst", ".so", ".au"
    )

    private val PREFIX_REGEX = Regex("^([A-Za-z0-9]+):\\s*(.+)$")
    private val TRAILING_PAREN_REGEX = Regex("^(.*?)\\s*\\(([^()]+)\\)\\s*$")
    private val OUT_TAG_REGEX = Regex("^\\d+\\s*out$")
    private val IN_OUT_TAG_REGEX = Regex("^\\d+\\s*in,\\s*\\d+\\s*out$")
    private val CH_TAG_REGEX = Regex("^(\\d+\\s*ch|\\d+\\s*->\\s*\\d+.*)$")

    private val NON_VENDOR_TAGS = setOf(
        "x86", "x64", "64-bit", "32-bit", "64bit", "32bit", "mono", "stereo", "sc", "sidechain"
    )

    fun sanitizePluginDisplayName(raw: String): String =
        parsePluginMeta(raw).displayName

    fun parsePluginMeta(
        raw: String,
        explicitVendor: String = "",
        explicitFormat: String? = null
    ): CleanPluginMeta {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return CleanPluginMeta(
                displayName = "",
                vendor = explicitVendor.trim(),
                format = explicitFormat?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
            )
        }

        // 1. Detect & strip leading format prefix (VST3i:, VST3:, VSTi:, VST:, CLAP:, AU:, JS:, LV2:, DX:)
        var detectedFormat: String? = null
        var rest = trimmed
        val prefMatch = PREFIX_REGEX.matchEntire(trimmed)
        if (prefMatch != null) {
            val prefixUpper = prefMatch.groupValues[1].uppercase(Locale.US)
            val after = prefMatch.groupValues[2].trim()
            val mapped = mapFormatPrefix(prefixUpper)
            if (mapped != null && after.isNotEmpty()) {
                detectedFormat = mapped
                rest = after
            }
        }
        if (detectedFormat == null) {
            detectedFormat = detectFormatFromExtension(trimmed)
        }

        // 2. Strip Windows ('\') and POSIX ('/' directory) paths while preserving spaced " / " (e.g., "EQ / Filter")
        rest = stripDirectoryPaths(rest)

        // 3. Strip trailing file extensions case-insensitively
        rest = stripFileExtensions(rest)

        // 4. Extract trailing vendor in parentheses while ignoring non-vendor tags
        var vendor = explicitVendor.trim()
        var working = rest
        while (true) {
            val match = TRAILING_PAREN_REGEX.matchEntire(working) ?: break
            val basePart = match.groupValues[1].trim()
            val parenPart = match.groupValues[2].trim()
            if (basePart.isEmpty() || parenPart.isEmpty()) break
            val lower = parenPart.lowercase(Locale.US)
            if (isNonVendorTag(lower)) {
                working = basePart
            } else {
                if (vendor.isEmpty()) {
                    vendor = parenPart
                }
                working = basePart
                break
            }
        }

        val cleanName = stripFileExtensions(working).trim().ifEmpty {
            stripFileExtensions(rest).trim()
        }
        val finalFormat = explicitFormat?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() && it != "FX" }
            ?: detectedFormat

        return CleanPluginMeta(
            displayName = cleanName,
            vendor = vendor,
            format = finalFormat
        )
    }

    private fun mapFormatPrefix(prefixUpper: String): String? = when (prefixUpper) {
        "VST3", "VST3I" -> "VST3"
        "VST", "VSTI" -> "VST"
        "CLAP", "CLAPI" -> "CLAP"
        "JS", "JSFX" -> "JS"
        "AU", "AUI" -> "AU"
        "LV2", "LV2I" -> "LV2"
        "DX", "DXI" -> "DX"
        else -> null
    }

    private fun detectFormatFromExtension(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains(".vst3") -> "VST3"
            lower.contains(".clap") -> "CLAP"
            lower.contains(".jsfx") -> "JS"
            lower.contains(".component") || lower.endsWith(".au") -> "AU"
            lower.contains(".lv2") -> "LV2"
            lower.contains(".dll") || lower.endsWith(".vst") -> "VST"
            else -> null
        }
    }

    private fun stripDirectoryPaths(input: String): String {
        var s = input.trim()
        val lastBackslash = s.lastIndexOf('\\')
        if (lastBackslash >= 0 && lastBackslash < s.length - 1) {
            s = s.substring(lastBackslash + 1)
        }
        // Strip POSIX / JSFX folder paths (any '/' NOT surrounded by spaces on both sides)
        var lastDirSlash = -1
        for (i in s.indices) {
            if (s[i] == '/') {
                val prevIsSpace = i > 0 && s[i - 1] == ' '
                val nextIsSpace = i < s.lastIndex && s[i + 1] == ' '
                if (!(prevIsSpace && nextIsSpace)) {
                    lastDirSlash = i
                }
            }
        }
        if (lastDirSlash >= 0 && lastDirSlash < s.length - 1) {
            s = s.substring(lastDirSlash + 1)
        }
        return s.trim()
    }

    private fun stripFileExtensions(input: String): String {
        var s = input.trim()
        var changed = true
        while (changed) {
            changed = false
            val lower = s.lowercase(Locale.US)
            for (ext in FILE_EXTENSIONS) {
                if (lower.length > ext.length && lower.endsWith(ext)) {
                    s = s.substring(0, s.length - ext.length).trim()
                    changed = true
                    break
                }
            }
        }
        return s
    }

    private fun isNonVendorTag(lower: String): Boolean =
        lower in NON_VENDOR_TAGS ||
            OUT_TAG_REGEX.matches(lower) ||
            IN_OUT_TAG_REGEX.matches(lower) ||
            CH_TAG_REGEX.matches(lower)
}

/**
 * Paginated installed plugin catalog snapshot returned by `EXTSTATE/ReaMix/installed_fx`.
 */
data class InstalledFxPage(
    val seqTag: Long = 0L,
    val timestampMs: Long = 0L,
    val total: Int = 0,
    val catalogTotal: Int = 0,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val formats: List<String> = emptyList(),
    val items: List<InstalledFxItem> = emptyList()
)

/**
 * Real-time RTA spectrum tap placement relative to the active FX plugin.
 */
enum class RtaTapPosition(val wire: String, val label: String) {
    PRE("pre", "PRE"),
    POST("post", "POST");

    fun toggle(): RtaTapPosition = if (this == POST) PRE else POST

    companion object {
        fun fromWire(value: String?): RtaTapPosition =
            if (value?.trim()?.equals("pre", ignoreCase = true) == true) PRE else POST
    }
}

/**
 * Pure user-index & GUID FX resolver mirroring ReaMix_Bridge.lua v2.10:
 * guarantees temporary `ReaMix_RTA.jsfx` instances NEVER shift user plugin indices
 * and NEVER become the target of bypass/delete operations.
 */
object FxIndexResolver {
    data class PhysicalFxSlot(
        val physicalIndex: Int,
        val name: String,
        val guid: String,
        val isEnabled: Boolean = true
    )

    fun isRtaFx(name: String, guid: String = "", trackedRtaGuid: String? = null): Boolean {
        if (!trackedRtaGuid.isNullOrEmpty() && guid == trackedRtaGuid) return true
        val low = name.lowercase(Locale.US)
        return low.contains("reamix_rta") || low.contains("reamix rta")
    }

    fun visibleUserSlots(
        physicalChain: List<PhysicalFxSlot>,
        trackedRtaGuid: String? = null
    ): List<TrackFxItem> {
        val out = mutableListOf<TrackFxItem>()
        var visibleIdx = 0
        for (slot in physicalChain) {
            if (!isRtaFx(slot.name, slot.guid, trackedRtaGuid)) {
                out.add(
                    TrackFxItem(
                        index = visibleIdx,
                        name = slot.name,
                        isEnabled = slot.isEnabled,
                        guid = slot.guid
                    )
                )
                visibleIdx++
            }
        }
        return out
    }

    fun resolvePhysicalIndex(
        physicalChain: List<PhysicalFxSlot>,
        userFxIndex: Int,
        optionalGuid: String? = null,
        trackedRtaGuid: String? = null
    ): Int? {
        if (!optionalGuid.isNullOrBlank() && optionalGuid != "-") {
            val byGuid = physicalChain.firstOrNull { it.guid == optionalGuid }
            if (byGuid != null) {
                return if (isRtaFx(byGuid.name, byGuid.guid, trackedRtaGuid)) null else byGuid.physicalIndex
            }
        }
        if (userFxIndex < 0) return null
        var visible = 0
        for (slot in physicalChain) {
            if (!isRtaFx(slot.name, slot.guid, trackedRtaGuid)) {
                if (visible == userFxIndex) return slot.physicalIndex
                visible++
            }
        }
        return null
    }
}

/**
 * Pure RTA frequency alignment, independent dBFS Y-axis mapping, and +3 dB/oct analyzer tilt math.
 */
object RtaMath {
    const val DEFAULT_F_MIN_HZ = 20.0
    const val DEFAULT_F_MAX_HZ = 20_000.0
    const val DEFAULT_MIN_DBFS = -90f
    const val DEFAULT_MAX_DBFS = 0f
    const val DEFAULT_TILT_DB_PER_OCT = 3.0

    fun binCenterFreqHz(
        binIndex: Int,
        binCount: Int = 64,
        fMinHz: Double = DEFAULT_F_MIN_HZ,
        fMaxHz: Double = DEFAULT_F_MAX_HZ
    ): Double {
        val denom = (binCount - 1).coerceAtLeast(1).toDouble()
        val frac = (binIndex.toDouble() / denom).coerceIn(0.0, 1.0)
        return fMinHz * Math.pow(fMaxHz / fMinHz, frac)
    }

    fun applyTiltDb(
        rawDb: Float,
        freqHz: Double,
        tiltDbPerOctave: Double = DEFAULT_TILT_DB_PER_OCT
    ): Float {
        if (tiltDbPerOctave == 0.0 || freqHz <= 0.0) return rawDb
        val octavesFrom1k = kotlin.math.ln(freqHz / 1000.0) / kotlin.math.ln(2.0)
        return (rawDb + (tiltDbPerOctave * octavesFrom1k).toFloat())
    }

    fun dbfsToNormalizedY(
        db: Float,
        minDbfs: Float = DEFAULT_MIN_DBFS,
        maxDbfs: Float = DEFAULT_MAX_DBFS
    ): Float {
        val span = (maxDbfs - minDbfs).coerceAtLeast(1f)
        val normFromBottom = ((db - minDbfs) / span).coerceIn(0f, 1f)
        return (1f - normFromBottom).coerceIn(0f, 1f)
    }
}

/**
 * 64-band log-spaced real-time spectrum + level/GR telemetry streamed from `ReaMix_RTA.jsfx` v2.10 via `gmem`.
 */
data class RtaData(
    val timestampMs: Long = 0L,
    val trackIndex: Int = 0,
    val position: RtaTapPosition = RtaTapPosition.POST,
    val binsDb: FloatArray = FloatArray(64) { -96f },
    val peakDb: Float = -96f,
    val rmsDb: Float = -96f,
    val gainReductionDb: Float = 0f,
    val heartbeat: Long = 0L,
    val freqMinHz: Double = RtaMath.DEFAULT_F_MIN_HZ,
    val freqMaxHz: Double = RtaMath.DEFAULT_F_MAX_HZ,
    val sampleRate: Int = 48_000
)

/**
 * Core dynamics processor category detected by ReaMix_Bridge.lua v2.9.
 */
enum class DynamicsKind(val displayName: String) {
    COMPRESSOR("Compressor"),
    GATE("Gate / Expander"),
    LIMITER("Limiter");

    companion object {
        fun fromWire(value: String?): DynamicsKind? = when (value?.trim()?.lowercase(Locale.US)) {
            "compressor", "comp" -> COMPRESSOR
            "gate", "expander" -> GATE
            "limiter", "maximizer" -> LIMITER
            else -> null
        }
    }
}

/**
 * Single calibrated dynamics control parameter mapped by ReaMix_Bridge.lua v2.9.
 */
data class DynamicsParam(
    val key: String,
    val paramIndex: Int,
    val name: String,
    val normalizedValue: Float,
    val formattedValue: String,
    val physicalValue: Double,
    val minValue: Double,
    val maxValue: Double,
    val unit: String
)

/**
 * Structured dynamics descriptor exported inside `GET_FX_INFO` for Compressors, Gates, and Limiters.
 */
data class DynamicsInfo(
    val kind: DynamicsKind,
    val hasNativeGr: Boolean = false,
    val gainReductionDb: Double = 0.0,
    val params: Map<String, DynamicsParam> = emptyMap()
) {
    val threshold: DynamicsParam? get() = params["threshold"]
    val ratio: DynamicsParam? get() = params["ratio"]
    val attack: DynamicsParam? get() = params["attack"]
    val release: DynamicsParam? get() = params["release"]
    val knee: DynamicsParam? get() = params["knee"]
    val makeup: DynamicsParam? get() = params["makeup"]
    val wet: DynamicsParam? get() = params["wet"]
    val rms: DynamicsParam? get() = params["rms"]
    val peakReduction: DynamicsParam? get() = params["peakReduction"]
    val hysteresis: DynamicsParam? get() = params["hysteresis"]
    val hold: DynamicsParam? get() = params["hold"]
    val ceiling: DynamicsParam? get() = params["ceiling"]
    val lookahead: DynamicsParam? get() = params["lookahead"]
    val highPass: DynamicsParam? get() = params["highPass"]
    val lowPass: DynamicsParam? get() = params["lowPass"]
}

/**
 * Pure transfer-function math for real-time Compressor, Gate, and Limiter graphs (-60..0 dB).
 */
object DynamicsMath {
    /**
     * Standard soft-knee downward compressor transfer function (Input dB -> Output dB, before makeup).
     */
    fun compressorOutputDb(
        inputDb: Double,
        thresholdDb: Double,
        ratio: Double,
        kneeDb: Double = 0.0,
        makeupDb: Double = 0.0
    ): Double {
        val safeRatio = ratio.coerceAtLeast(1.0)
        val safeKnee = kneeDb.coerceAtLeast(0.0)
        val diff = inputDb - thresholdDb
        val compressed = when {
            safeKnee <= 0.001 -> {
                if (diff <= 0.0) inputDb else thresholdDb + diff / safeRatio
            }
            2.0 * diff < -safeKnee -> inputDb
            2.0 * diff > safeKnee -> thresholdDb + diff / safeRatio
            else -> {
                val x = diff + safeKnee / 2.0
                inputDb + ((1.0 / safeRatio) - 1.0) * (x * x) / (2.0 * safeKnee)
            }
        }
        return compressed + makeupDb
    }

    /**
     * Downward gate / expander transfer function (Input dB -> Output dB).
     */
    fun gateOutputDb(
        inputDb: Double,
        thresholdDb: Double,
        ratio: Double = 8.0,
        rangeDb: Double = -48.0
    ): Double {
        if (inputDb >= thresholdDb) return inputDb
        val below = thresholdDb - inputDb
        val attenuated = inputDb - below * (ratio.coerceAtLeast(1.0) - 1.0)
        return attenuated.coerceAtLeast((inputDb + rangeDb).coerceAtLeast(-60.0))
    }

    /**
     * Brickwall limiter transfer function (Input dB -> Output dB).
     */
    fun limiterOutputDb(
        inputDb: Double,
        thresholdDb: Double,
        ceilingDb: Double
    ): Double {
        val drive = (ceilingDb - thresholdDb).coerceAtLeast(0.0)
        val boosted = inputDb + drive
        return boosted.coerceAtMost(ceilingDb)
    }
}

/**
 * Live plugin state & paginated parameters returned by `GET_FX_INFO`.
 */
data class FxPluginInfo(
    val trackIndex: Int,
    val fxIndex: Int,
    val name: String,
    val isEnabled: Boolean = true,
    val fxGuid: String = "",
    val presetName: String = "",
    val totalParamCount: Int = 0,
    val page: Int = 0,
    val pageSize: Int = 32,
    val parameters: List<FxParameter> = emptyList(),
    val wetParam: FxParameter? = null,
    val reaEqBands: List<ReaEqBandConfig> = emptyList(),
    val reaEqInfo: ReaEqInfo? = null,
    val eqInfo: UniversalEqInfo? = null,
    val dynamicsInfo: DynamicsInfo? = null,
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val bridgeError: String? = null
) {
    val isReaEq: Boolean
        get() = name.contains("ReaEQ", ignoreCase = true)

    val hasUnifiedEq: Boolean
        get() = eqInfo != null

    val hasDynamicsVisualizer: Boolean
        get() = dynamicsInfo != null

    val hasMorePages: Boolean
        get() = parameters.size < totalParamCount
}

/**
 * Real-time parameter feedback acknowledgment returned by `SET_FX_PARAM` and `SET_DYN_PARAM`.
 */
data class FxParamAck(
    val trackIndex: Int,
    val fxIndex: Int,
    val paramIndex: Int,
    val normalizedValue: Float,
    val formattedValue: String,
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val physicalValue: Double? = null
)

/**
 * Real-time physical-unit acknowledgment returned by `SET_REAEQ_BAND` and `SET_EQ_BAND`.
 */
data class ReaEqBandAck(
    val trackIndex: Int,
    val fxIndex: Int,
    val bandIndex: Int,
    val freqHz: Double,
    val gainDb: Double,
    val bwOct: Double,
    val freqFormatted: String,
    val gainFormatted: String,
    val bwFormatted: String,
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val gainRaw: Double = 1.0,
    val slot: Int = bandIndex + 1,
    val qOrBw: Double = bwOct,
    val typeName: String? = null,
    val rawTypeLabel: String? = null,
    val isEnabled: Boolean? = null
)

/**
 * Explicit command execution status returned by ReaMix_Bridge.lua via `EXTSTATE/ReaMix/cmd_result`.
 */
data class BridgeCmdResult(
    val seqTag: Long,
    val ok: Boolean,
    val errorMessage: String,
    val timestampMs: Long = 0L,
    val addedFxIndex: Int? = null,
    val addedFxName: String? = null,
    val addedSlot: Int? = null,
    val confirmedEnabled: Boolean? = null,
    val fxGuid: String? = null,
    val takeNumber: Int? = null,
    val executedCommandId: Int? = null,
    val toggleState: Int? = null
)

/**
 * Resolved EQ band ready for interactive rendering & touch editing on the EQ Graph Canvas.
 */
data class MappedEqBand(
    val bandIndex: Int,
    val freqParamIndex: Int,
    val gainParamIndex: Int?,
    val bwParamIndex: Int?,
    val filterType: EqFilterType,
    val isEnabled: Boolean,
    val freqHz: Double,
    val gainDb: Double,
    val bandwidthOctaves: Double,
    val freqNormalized: Float,
    val gainNormalized: Float,
    val bwNormalized: Float,
    val freqFormatted: String,
    val gainFormatted: String,
    val bwFormatted: String,
    val isReaEq: Boolean,
    val logScale: Boolean = false,
    val gainRaw: Double = 1.0,
    val gainMinDb: Double = -90.0,
    val gainMaxDb: Double = 12.04,
    val gainMinRaw: Double = 0.0,
    val gainMaxRaw: Double = 4.0,
    val colorArgb: Long,
    val slot: Int = bandIndex + 1,
    val qMode: EqQMode = EqQMode.OCT,
    val rawTypeLabel: String = filterType.displayName,
    val shapeOptions: List<EqShapeOption> = emptyList(),
    val enableParamIndex: Int? = null,
    val usedParamIndex: Int? = null,
    val shapeParamIndex: Int? = null
) {
    val supportsGain: Boolean get() = filterType.supportsGain
    val qOrBw: Double get() = bandwidthOctaves
}

/**
 * 33-byte little-endian ReaEQ band binary record (`<i4i4dddB`), matching Cockos ReaEQ chunk format.
 */
data class ReaEqBinaryBandRecord(
    val bandTypeInt: Int,
    val enabled: Boolean,
    val freqHz: Double,
    val gainRaw: Double,
    val bwOct: Double,
    val logFlag: Int = 1
) {
    fun pack(): ByteArray {
        val buf = ByteBuffer.allocate(STRUCT_SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(bandTypeInt)
        buf.putInt(if (enabled) 1 else 0)
        buf.putDouble(freqHz)
        buf.putDouble(gainRaw)
        buf.putDouble(bwOct)
        buf.put((logFlag and 0xFF).toByte())
        return buf.array()
    }

    companion object {
        const val STRUCT_SIZE_BYTES = 33

        fun unpack(bytes: ByteArray, offset: Int = 0): ReaEqBinaryBandRecord {
            require(offset >= 0 && offset + STRUCT_SIZE_BYTES <= bytes.size) {
                "Insufficient bytes for 33-byte ReaEQ band record"
            }
            val buf = ByteBuffer.wrap(bytes, offset, STRUCT_SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            val typeInt = buf.int
            val enabledInt = buf.int
            val freq = buf.double
            val gain = buf.double
            val bw = buf.double
            val log = buf.get().toInt() and 0xFF
            return ReaEqBinaryBandRecord(
                bandTypeInt = typeInt,
                enabled = enabledInt != 0,
                freqHz = freq,
                gainRaw = gain,
                bwOct = bw,
                logFlag = log
            )
        }
    }
}

/**
 * Pure binary editor mirroring ReaMix_Bridge.lua v2.3's native `vst_chunk` ReaEQ band table mutation:
 * - Offset 0: int32 LE version
 * - Offset 4: int32 LE bandCount
 * - Offset 8: `bandCount` consecutive 33-byte `<i4i4dddB` band structs
 * - Trailing footer bytes preserved untouched
 */
object ReaEqVstChunkEditor {
    private const val HEADER_SIZE_BYTES = 8

    fun readBandCount(chunk: ByteArray): Int {
        require(chunk.size >= HEADER_SIZE_BYTES) { "Chunk smaller than 8-byte header" }
        return ByteBuffer.wrap(chunk, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    fun readBands(chunk: ByteArray): List<ReaEqBinaryBandRecord> {
        val count = readBandCount(chunk)
        require(count >= 0 && HEADER_SIZE_BYTES + count * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES <= chunk.size) {
            "Invalid bandCount $count for chunk length ${chunk.size}"
        }
        return List(count) { i ->
            ReaEqBinaryBandRecord.unpack(chunk, HEADER_SIZE_BYTES + i * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES)
        }
    }

    fun readFooter(chunk: ByteArray): ByteArray {
        val count = readBandCount(chunk)
        val footerStart = HEADER_SIZE_BYTES + count * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        require(footerStart <= chunk.size) { "Chunk truncated before footer" }
        return chunk.copyOfRange(footerStart, chunk.size)
    }

    fun addBand(chunk: ByteArray, newBand: ReaEqBinaryBandRecord): ByteArray {
        val count = readBandCount(chunk)
        val bandsEnd = HEADER_SIZE_BYTES + count * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        require(count >= 1 && bandsEnd <= chunk.size) { "Invalid ReaEQ vst_chunk layout" }

        val out = ByteArray(chunk.size + ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES)
        // Copy version (0..3)
        System.arraycopy(chunk, 0, out, 0, 4)
        // Write incremented bandCount at 4..7
        ByteBuffer.wrap(out, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(count + 1)
        // Copy existing band records
        System.arraycopy(chunk, HEADER_SIZE_BYTES, out, HEADER_SIZE_BYTES, count * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES)
        // Append new 33-byte band
        val packedNew = newBand.pack()
        System.arraycopy(packedNew, 0, out, bandsEnd, ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES)
        // Preserve footer bytes verbatim
        val footerLen = chunk.size - bandsEnd
        if (footerLen > 0) {
            System.arraycopy(chunk, bandsEnd, out, bandsEnd + ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES, footerLen)
        }
        return out
    }

    fun deleteBand(chunk: ByteArray, bandIndex: Int): ByteArray {
        val count = readBandCount(chunk)
        val bandsEnd = HEADER_SIZE_BYTES + count * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        require(count > 1 && bandIndex in 0 until count && bandsEnd <= chunk.size) {
            "Cannot delete band $bandIndex from chunk with $count bands"
        }

        val out = ByteArray(chunk.size - ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES)
        // Copy version (0..3)
        System.arraycopy(chunk, 0, out, 0, 4)
        // Write decremented bandCount at 4..7
        ByteBuffer.wrap(out, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(count - 1)
        // Copy bands before bandIndex
        val beforeBytes = bandIndex * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        if (beforeBytes > 0) {
            System.arraycopy(chunk, HEADER_SIZE_BYTES, out, HEADER_SIZE_BYTES, beforeBytes)
        }
        // Copy bands after bandIndex
        val afterSrcStart = HEADER_SIZE_BYTES + (bandIndex + 1) * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        val afterBytes = (count - 1 - bandIndex) * ReaEqBinaryBandRecord.STRUCT_SIZE_BYTES
        if (afterBytes > 0) {
            System.arraycopy(chunk, afterSrcStart, out, HEADER_SIZE_BYTES + beforeBytes, afterBytes)
        }
        // Preserve footer bytes verbatim
        val footerLen = chunk.size - bandsEnd
        if (footerLen > 0) {
            System.arraycopy(chunk, bandsEnd, out, HEADER_SIZE_BYTES + beforeBytes + afterBytes, footerLen)
        }
        return out
    }
}
