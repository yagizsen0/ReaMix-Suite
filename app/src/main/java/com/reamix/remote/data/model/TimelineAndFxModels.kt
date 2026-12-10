package com.reamix.remote.data.model

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Single media item (audio/MIDI clip) on a REAPER track lane.
 */
data class TimelineMediaItem(
    val positionSeconds: Double,
    val lengthSeconds: Double,
    val isMuted: Boolean = false,
    val colorArgb: Long? = null,
    val name: String = ""
) {
    val endSeconds: Double get() = positionSeconds + lengthSeconds.coerceAtLeast(0.0)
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
    PARALLEL_BAND_PASS(11, "parallel_band_pass", "Parallel BP", "PB", false);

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
            val lower = paramName?.trim()?.lowercase(Locale.US) ?: return null
            if (lower.isEmpty()) return null
            return when {
                lower.contains("parallel band pass") -> PARALLEL_BAND_PASS
                lower.contains("band pass") -> BAND_PASS
                lower.contains("low shelf") -> LOW_SHELF
                lower.contains("high shelf") -> HIGH_SHELF
                lower.contains("low pass") || lower.contains("lpf") -> LOW_PASS
                lower.contains("high pass") || lower.contains("hpf") -> HIGH_PASS
                lower.contains("all pass") -> ALL_PASS
                lower.contains("notch") -> NOTCH
                lower.contains("band") -> BAND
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
 * Live plugin state & paginated parameters returned by `GET_FX_INFO`.
 */
data class FxPluginInfo(
    val trackIndex: Int,
    val fxIndex: Int,
    val name: String,
    val isEnabled: Boolean = true,
    val presetName: String = "",
    val totalParamCount: Int = 0,
    val page: Int = 0,
    val pageSize: Int = 32,
    val parameters: List<FxParameter> = emptyList(),
    val wetParam: FxParameter? = null,
    val reaEqBands: List<ReaEqBandConfig> = emptyList(),
    val reaEqInfo: ReaEqInfo? = null,
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val bridgeError: String? = null
) {
    val isReaEq: Boolean
        get() = name.contains("ReaEQ", ignoreCase = true)

    val hasMorePages: Boolean
        get() = parameters.size < totalParamCount
}

/**
 * Real-time parameter feedback acknowledgment returned by `SET_FX_PARAM`.
 */
data class FxParamAck(
    val trackIndex: Int,
    val fxIndex: Int,
    val paramIndex: Int,
    val normalizedValue: Float,
    val formattedValue: String,
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L
)

/**
 * Real-time physical-unit acknowledgment returned by `SET_REAEQ_BAND`.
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
    val gainRaw: Double = 1.0
)

/**
 * Explicit command execution status returned by ReaMix_Bridge.lua via `EXTSTATE/ReaMix/cmd_result`.
 */
data class BridgeCmdResult(
    val seqTag: Long,
    val ok: Boolean,
    val errorMessage: String,
    val timestampMs: Long = 0L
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
    val colorArgb: Long
) {
    val supportsGain: Boolean get() = filterType.supportsGain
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
