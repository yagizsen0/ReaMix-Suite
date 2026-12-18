package com.reamix.remote.data.parser

import com.reamix.remote.data.model.AudioInputChannel
import com.reamix.remote.data.model.AudioMath
import com.reamix.remote.data.model.BridgeCmdResult
import com.reamix.remote.data.model.BridgeState
import com.reamix.remote.data.model.DynamicsInfo
import com.reamix.remote.data.model.DynamicsKind
import com.reamix.remote.data.model.DynamicsParam
import com.reamix.remote.data.model.EqEngine
import com.reamix.remote.data.model.EqFilterType
import com.reamix.remote.data.model.EqQMode
import com.reamix.remote.data.model.EqShapeOption
import com.reamix.remote.data.model.FxParamAck
import com.reamix.remote.data.model.FxParameter
import com.reamix.remote.data.model.FxPluginInfo
import com.reamix.remote.data.model.GlobalAutomationOverride
import com.reamix.remote.data.model.InputsSnapshot
import com.reamix.remote.data.model.InstalledFxItem
import com.reamix.remote.data.model.InstalledFxPage
import com.reamix.remote.data.model.MarkersRegionsSnapshot
import com.reamix.remote.data.model.MidiInputDevice
import com.reamix.remote.data.model.PlayState
import com.reamix.remote.data.model.PluginNameSanitizer
import com.reamix.remote.data.model.ReaEqBandAck
import com.reamix.remote.data.model.ReaEqBandConfig
import com.reamix.remote.data.model.ReaEqBandDetail
import com.reamix.remote.data.model.ReaEqInfo
import com.reamix.remote.data.model.ReaperMarker
import com.reamix.remote.data.model.ReaperPollSnapshot
import com.reamix.remote.data.model.ReaperRecordMode
import com.reamix.remote.data.model.ReaperRegion
import com.reamix.remote.data.model.ReaperTrack
import com.reamix.remote.data.model.RtaData
import com.reamix.remote.data.model.RtaTapPosition
import com.reamix.remote.data.model.TimelineData
import com.reamix.remote.data.model.TimelineMediaItem
import com.reamix.remote.data.model.TimelineMediaType
import com.reamix.remote.data.model.TimelineMidiNote
import com.reamix.remote.data.model.TimelinePeakSlice
import com.reamix.remote.data.model.TimelinePeaksSnapshot
import com.reamix.remote.data.model.TimelineTrackLane
import com.reamix.remote.data.model.TimelineWaveformDecoder
import com.reamix.remote.data.model.TrackAutomationMode
import com.reamix.remote.data.model.TrackFlags
import com.reamix.remote.data.model.TrackFxItem
import com.reamix.remote.data.model.TrackSend
import com.reamix.remote.data.model.TransportState
import com.reamix.remote.data.model.UniversalEqBandDetail
import com.reamix.remote.data.model.UniversalEqInfo

/**
 * Defensive parser for REAPER's built-in WebRC tab-separated text responses,
 * including TRACK, TRANSPORT, SEND, MARKER_LIST, REGION_LIST, and EXTSTATE payloads.
 */
object ReaperResponseParser {

    /**
     * Parses the combined response from `/_/NTRACK;TRACK;TRANSPORT` (and optional `CMDSTATE`).
     */
    fun parsePollResponse(body: String): ReaperPollSnapshot {
        if (body.isBlank()) return ReaperPollSnapshot()

        var trackCount: Int? = null
        val tracks = mutableListOf<ReaperTrack>()
        var transport: TransportState? = null
        var metronomeState: Boolean? = null

        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEach

            val fields = line.split('\t')
            when (fields.firstOrNull()?.uppercase()) {
                "NTRACK" -> {
                    trackCount = fields.getOrNull(1)?.trim()?.toIntOrNull()
                }
                "TRACK" -> {
                    parseTrackFields(fields)?.let { tracks.add(it) }
                }
                "TRANSPORT" -> {
                    parseTransportFields(fields)?.let { transport = it }
                }
                "CMDSTATE" -> {
                    val cmdId = fields.getOrNull(1)?.trim()?.toIntOrNull()
                    val stateVal = fields.getOrNull(2)?.trim()?.toIntOrNull()
                    if (cmdId == 40364 && stateVal != null) {
                        metronomeState = stateVal != 0
                    }
                }
            }
        }

        val finalTransport = if (transport != null && metronomeState != null) {
            transport!!.copy(isMetronomeEnabled = metronomeState!!)
        } else {
            transport
        }

        return ReaperPollSnapshot(
            trackCount = trackCount,
            tracks = tracks,
            transport = finalTransport,
            metronomeState = metronomeState
        )
    }

    /**
     * Parses a single `TRACK\t...` line.
     */
    fun parseTrackLine(line: String): ReaperTrack? {
        val fields = line.trimEnd('\r').split('\t')
        if (fields.firstOrNull()?.equals("TRACK", ignoreCase = true) != true) return null
        return parseTrackFields(fields)
    }

    private fun parseTrackFields(fields: List<String>): ReaperTrack? {
        val index = fields.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        if (index < 0) return null

        val rawName = fields.getOrNull(2)?.trim().orEmpty()
        val displayName = when {
            index == 0 -> if (rawName.isEmpty() || rawName.equals("MASTER", ignoreCase = true)) "MASTER" else rawName
            rawName.isEmpty() -> "Track $index"
            else -> rawName
        }

        val flagsRaw = fields.getOrNull(3)?.trim()?.toIntOrNull() ?: 0
        val volume = fields.getOrNull(4)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f } ?: 1.0f
        val pan = fields.getOrNull(5)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0.0f
        val meterPeak = fields.getOrNull(6)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: -1500f
        val meterPos = fields.getOrNull(7)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: -1500f
        val sendCount = fields.getOrNull(10)?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val colorArgb = parseTrackColor(fields.getOrNull(13))

        return ReaperTrack(
            index = index,
            name = displayName,
            flags = TrackFlags.fromBitmask(flagsRaw),
            volume = volume,
            pan = pan,
            meterPeakTenthsDb = meterPeak,
            meterPosTenthsDb = meterPos,
            sendCount = sendCount,
            colorArgb = colorArgb
        )
    }

    /**
     * Parses a single `TRANSPORT\t...` line.
     *
     * Expected indices:
     * - [1] playstate (0 = Stopped, 1 = Playing, 2 = Paused, 5 = Recording, 6 = Record Paused)
     * - [2] position_seconds (Double) — strictly used to compute MM:SS.mmm / HH:MM:SS.mmm
     * - [3] repeat state (0 = off, 1 = on)
     * - [4] position_string (ignored for wall-clock time because it follows REAPER ruler unit)
     * - [5] position_string_beats (Bars.Beats readout)
     */
    fun parseTransportLine(line: String): TransportState? {
        val fields = line.trimEnd('\r').split('\t')
        if (fields.firstOrNull()?.equals("TRANSPORT", ignoreCase = true) != true) return null
        return parseTransportFields(fields)
    }

    private fun parseTransportFields(fields: List<String>): TransportState? {
        if (fields.size < 2) return null
        val playStateCode = fields.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        val positionSeconds = fields.getOrNull(2)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        val repeatEnabled = (fields.getOrNull(3)?.trim()?.toIntOrNull() ?: 0) != 0
        // Always compute wall-clock Time strictly from field [2] (positionSeconds), never field [4]
        val formattedTime = AudioMath.formatTransportTime(positionSeconds)
        val formattedBarsBeats = fields.getOrNull(5)?.trim().orEmpty().ifEmpty { "1.1.00" }

        return TransportState(
            playState = PlayState.fromCode(playStateCode),
            positionSeconds = positionSeconds,
            isRepeatEnabled = repeatEnabled,
            formattedTime = formattedTime,
            formattedBarsBeats = formattedBarsBeats
        )
    }

    /**
     * Parses one or more `SEND\t<trackidx>\t<sendidx>\t<flags>\t<vol>\t<pan>\t<dest_track_idx>` lines
     * returned by `/_/GET/TRACK/{index}/SEND/{sendIndex}`.
     */
    fun parseSendResponse(
        body: String,
        trackNamesByIndex: Map<Int, String> = emptyMap()
    ): List<TrackSend> {
        if (body.isBlank()) return emptyList()
        val sends = mutableListOf<TrackSend>()

        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEach
            val fields = line.split('\t')
            if (fields.firstOrNull()?.equals("SEND", ignoreCase = true) != true) return@forEach

            val trackIdx = fields.getOrNull(1)?.trim()?.toIntOrNull() ?: return@forEach
            val sendIdx = fields.getOrNull(2)?.trim()?.toIntOrNull() ?: return@forEach
            val flags = fields.getOrNull(3)?.trim()?.toIntOrNull() ?: 0
            val volume = fields.getOrNull(4)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f } ?: 1.0f
            val pan = fields.getOrNull(5)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0.0f
            val destIdx = fields.getOrNull(6)?.trim()?.toIntOrNull() ?: -1

            val destName = when {
                destIdx < 0 -> "Hardware Out"
                destIdx == 0 -> "MASTER"
                else -> trackNamesByIndex[destIdx] ?: "Track $destIdx"
            }

            sends.add(
                TrackSend(
                    trackIndex = trackIdx,
                    sendIndex = sendIdx,
                    flags = flags,
                    volume = volume,
                    pan = pan,
                    destTrackIndex = destIdx,
                    destTrackName = destName
                )
            )
        }

        return sends.sortedBy { it.sendIndex }
    }

    /**
     * Parses `/_/MARKER;REGION` responses containing `MARKER_LIST`..`MARKER_LIST_END`
     * and `REGION_LIST`..`REGION_LIST_END` blocks:
     * - `MARKER\t<name>\t<id>\t<positionSeconds>[\t<color>]`
     * - `REGION\t<name>\t<id>\t<startSeconds>\t<endSeconds>[\t<color>]`
     */
    fun parseMarkersAndRegions(body: String): MarkersRegionsSnapshot {
        if (body.isBlank()) return MarkersRegionsSnapshot()

        val markers = mutableListOf<ReaperMarker>()
        val regions = mutableListOf<ReaperRegion>()

        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEach
            val fields = line.split('\t')
            when (fields.firstOrNull()?.uppercase()) {
                "MARKER" -> {
                    val rawName = fields.getOrNull(1)?.trim().orEmpty()
                    val id = fields.getOrNull(2)?.trim()?.toIntOrNull() ?: return@forEach
                    val pos = fields.getOrNull(3)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@forEach
                    val colorArgb = parseTrackColor(fields.getOrNull(4))
                    val displayName = rawName.ifEmpty { "Marker #$id" }
                    markers.add(
                        ReaperMarker(
                            id = id,
                            name = displayName,
                            positionSeconds = pos.coerceAtLeast(0.0),
                            colorArgb = colorArgb
                        )
                    )
                }
                "REGION" -> {
                    val rawName = fields.getOrNull(1)?.trim().orEmpty()
                    val id = fields.getOrNull(2)?.trim()?.toIntOrNull() ?: return@forEach
                    val start = fields.getOrNull(3)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@forEach
                    val end = fields.getOrNull(4)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@forEach
                    val colorArgb = parseTrackColor(fields.getOrNull(5))
                    val displayName = rawName.ifEmpty { "Region #$id" }
                    val safeStart = start.coerceAtLeast(0.0)
                    val safeEnd = end.coerceAtLeast(safeStart)
                    regions.add(
                        ReaperRegion(
                            id = id,
                            name = displayName,
                            startSeconds = safeStart,
                            endSeconds = safeEnd,
                            colorArgb = colorArgb
                        )
                    )
                }
            }
        }

        return MarkersRegionsSnapshot(
            markers = markers.sortedBy { it.positionSeconds },
            regions = regions.sortedBy { it.startSeconds }
        )
    }

    /**
     * Extracts the value field from a REAPER WebRC `EXTSTATE\t<section>\t<key>\t<value>` response.
     */
    fun parseExtStateValue(body: String, section: String, key: String): String? {
        if (body.isBlank()) return null
        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEach
            val fields = line.split('\t')
            if (fields.size >= 4 &&
                fields[0].equals("EXTSTATE", ignoreCase = true) &&
                fields[1].equals(section, ignoreCase = true) &&
                fields[2].equals(key, ignoreCase = true)
            ) {
                return fields.drop(3).joinToString("\t")
            }
        }
        return null
    }

    /**
     * Parses `EXTSTATE\tReaMix\tstate\t...` in either:
     * - JSON format (v2.3+): `{"status":"online","v":"2.3","bpm":120.00,"ts_num":4,"ts_den":4,"hb":123456}`
     * - Legacy semicolon format: `status=online;bpm=120.00;ts_num=4;ts_den=4;hb=123456`
     */
    fun parseBridgeState(body: String): BridgeState {
        val rawValue = parseExtStateValue(body, "ReaMix", "state")?.trim() ?: return BridgeState(isOnline = false)
        if (rawValue.isEmpty()) return BridgeState(isOnline = false)

        if (rawValue.startsWith("{")) {
            val root = SimpleJsonParser.parseObject(rawValue) ?: return BridgeState(isOnline = false)
            val isOnline = (root["status"] as? String).equals("online", ignoreCase = true)
            val version = (root["v"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val bpm = (root["bpm"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
            val tsNum = (root["ts_num"] as? Number)?.toInt()?.takeIf { it > 0 }
            val tsDen = (root["ts_den"] as? Number)?.toInt()?.takeIf { it > 0 }
            val hb = (root["hb"] as? Number)?.toLong()
            val gao = (root["gao"] as? Number)?.toInt()?.let { GlobalAutomationOverride.fromCode(it) }
                ?: GlobalAutomationOverride.OFF
            val amMap = linkedMapOf<Int, TrackAutomationMode>()
            val rawAm = root["am"] as? List<*>
            rawAm?.forEachIndexed { idx, entry ->
                val code = (entry as? Number)?.toInt() ?: 0
                amMap[idx] = TrackAutomationMode.fromCode(code)
            }
            val tcMap = linkedMapOf<Int, Long?>()
            val rawTc = root["tc"] as? List<*>
            rawTc?.forEachIndexed { idx, entry ->
                val hex = (entry as? String)?.trim().orEmpty()
                tcMap[idx] = if (hex.isEmpty()) null else parseTrackColor(hex)
            }
            val met = root["met"] as? Boolean
            val preRoll = (root["pre"] as? Boolean) ?: false
            val recMode = ReaperRecordMode.fromCode((root["rm"] as? Number)?.toInt())
            val takeNum = ((root["tk"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            return BridgeState(
                isOnline = isOnline,
                version = version,
                bpm = bpm,
                timeSigNum = tsNum,
                timeSigDen = tsDen,
                heartbeat = hb,
                globalAutomationOverride = gao,
                trackAutomationModes = amMap,
                trackColors = tcMap,
                isMetronomeOn = met,
                isPreRollRecOn = preRoll,
                recordMode = recMode,
                sessionTakeNumber = takeNum
            )
        }

        val pairs = mutableMapOf<String, String>()
        rawValue.split(';').forEach { entry ->
            val eqIdx = entry.indexOf('=')
            if (eqIdx > 0) {
                val k = entry.substring(0, eqIdx).trim().lowercase()
                val v = entry.substring(eqIdx + 1).trim()
                pairs[k] = v
            }
        }

        val isOnline = pairs["status"].equals("online", ignoreCase = true)
        val version = pairs["v"]?.takeIf { it.isNotEmpty() }
        val bpm = pairs["bpm"]?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        val tsNum = pairs["ts_num"]?.toIntOrNull()?.takeIf { it > 0 }
        val tsDen = pairs["ts_den"]?.toIntOrNull()?.takeIf { it > 0 }
        val hb = pairs["hb"]?.toLongOrNull()

        return BridgeState(
            isOnline = isOnline,
            version = version,
            bpm = bpm,
            timeSigNum = tsNum,
            timeSigDen = tsDen,
            heartbeat = hb
        )
    }

    /**
     * Parses `EXTSTATE\tReaMix\tfx_list\t<json>` (v2.10 with stable `"i"` and `"guid"`)
     * OR legacy `<trackIndex>|<count>|<idx>~<0/1>~<name>;...`.
     * Always excludes hidden `ReaMix_RTA` helper instances.
     */
    fun parseBridgeFxList(body: String): Pair<Int, List<TrackFxItem>>? {
        val rawValue = parseExtStateValue(body, "ReaMix", "fx_list")
            ?: body.trim().takeIf { it.startsWith("{") }
            ?: return null
        if (rawValue.isBlank()) return null

        val trimmed = rawValue.trim()
        if (trimmed.startsWith("{")) {
            val root = SimpleJsonParser.parseObject(trimmed) ?: return null
            val trackIdx = (root["t"] as? Number)?.toInt() ?: return null
            val rawItems = root["items"] as? List<*> ?: emptyList<Any?>()
            val fxItems = mutableListOf<TrackFxItem>()
            rawItems.forEachIndexed { pos, entry ->
                val obj = entry as? Map<*, *> ?: return@forEachIndexed
                val idx = (obj["i"] as? Number)?.toInt() ?: pos
                val enabled = (obj["en"] as? Boolean) ?: true
                val name = (obj["n"] as? String)?.trim().orEmpty().ifEmpty { "FX #${idx + 1}" }
                val guid = (obj["guid"] as? String)?.trim().orEmpty()
                if (!isHiddenRtaFxName(name)) {
                    fxItems.add(TrackFxItem(index = idx, name = name, isEnabled = enabled, guid = guid))
                }
            }
            return trackIdx to fxItems.sortedBy { it.index }
        }

        val firstPipe = rawValue.indexOf('|')
        if (firstPipe <= 0) return null
        val secondPipe = rawValue.indexOf('|', firstPipe + 1)
        if (secondPipe <= firstPipe) return null

        val trackIdx = rawValue.substring(0, firstPipe).trim().toIntOrNull() ?: return null
        val itemsStr = rawValue.substring(secondPipe + 1)
        if (itemsStr.isBlank()) return trackIdx to emptyList()

        val fxItems = mutableListOf<TrackFxItem>()
        itemsStr.split(';').forEach { entry ->
            if (entry.isBlank()) return@forEach
            val parts = entry.split('~', limit = 4)
            if (parts.size >= 3) {
                val idx = parts[0].trim().toIntOrNull() ?: return@forEach
                val enabled = parts[1].trim() != "0"
                val name = parts[2].trim().ifEmpty { "FX #${idx + 1}" }
                val guid = if (parts.size >= 4) parts[3].trim() else ""
                if (!isHiddenRtaFxName(name)) {
                    fxItems.add(TrackFxItem(index = idx, name = name, isEnabled = enabled, guid = guid))
                }
            }
        }

        return trackIdx to fxItems.sortedBy { it.index }
    }

    fun isHiddenRtaFxName(fxName: String): Boolean {
        val low = fxName.lowercase()
        return low.contains("reamix_rta") || low.contains("reamix rta")
    }

    /**
     * Parses REAPER's hex RGB color field (`0` or blank -> null).
     * Handles formats like `ff5500`, `#ff5500`, `0xff5500`, and `1ff5500` (with REAPER custom flag bit).
     */
    fun parseTrackColor(raw: String?): Long? {
        val cleaned = raw?.trim()
            ?.removePrefix("#")
            ?.removePrefix("0x")
            ?.removePrefix("0X")
            .orEmpty()
        if (cleaned.isEmpty() || cleaned == "0") return null

        val parsed = cleaned.toLongOrNull(16) ?: return null
        if (parsed == 0L) return null
        val rgb = parsed and 0x00FFFFFFL
        return 0xFF000000L or rgb
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\ttimeline_data\t<json>` (or raw JSON).
     */
    fun parseTimelineData(extStateBodyOrJson: String): TimelineData? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "timeline_data")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val len = ((root["len"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
        val ls = ((root["ls"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
        val le = ((root["le"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
        val truncated = (root["tr"] as? Boolean) ?: false

        val rawTracks = root["tracks"] as? List<*> ?: emptyList<Any?>()
        val tracks = rawTracks.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val idx = (obj["i"] as? Number)?.toInt() ?: return@mapNotNull null
            val name = (obj["n"] as? String)?.ifBlank { "Track $idx" } ?: "Track $idx"
            val colorArgb = parseTrackColor(obj["c"] as? String)
            val rawItems = obj["items"] as? List<*> ?: emptyList<Any?>()
            val items = rawItems.mapNotNull { itemEntry ->
                val iObj = itemEntry as? Map<*, *> ?: return@mapNotNull null
                val pos = ((iObj["p"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtLeast(0.0)
                val dur = ((iObj["l"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtLeast(0.0)
                val muted = (iObj["m"] as? Boolean) ?: false
                val itemColor = parseTrackColor(iObj["c"] as? String)
                val itemName = (iObj["n"] as? String).orEmpty()
                val mediaType = when ((iObj["mt"] as? String)?.trim()?.lowercase()) {
                    "a", "audio" -> TimelineMediaType.AUDIO
                    "m", "midi" -> TimelineMediaType.MIDI
                    else -> TimelineMediaType.UNKNOWN
                }
                val itemId = (iObj["id"] as? String).orEmpty()
                val wfStr = (iObj["wf"] as? String).orEmpty()
                val wfAmps = if (wfStr.isNotEmpty()) {
                    TimelineWaveformDecoder.decodeBase36Waveform(wfStr)
                } else {
                    TimelineWaveformDecoder.EMPTY_WAVEFORM
                }
                val chCount = ((iObj["ch"] as? Number)?.toInt() ?: 1).coerceIn(1, 2)
                val gainDb = (iObj["gainDb"] as? Number)?.toDouble()?.takeIf { it.isFinite() }
                val ws = ((iObj["ws"] as? Number)?.toDouble() ?: pos).coerceAtLeast(0.0)
                val we = ((iObj["we"] as? Number)?.toDouble() ?: (pos + dur)).coerceAtLeast(ws)
                val wfLStr = (iObj["wfL"] as? String).orEmpty()
                val wfRStr = (iObj["wfR"] as? String).orEmpty()
                val peaksL = if (wfLStr.length >= 2) TimelineWaveformDecoder.decodeBipolar6Bit(wfLStr) else null
                val peaksR = if (chCount >= 2 && wfRStr.length >= 2) {
                    TimelineWaveformDecoder.decodeBipolar6Bit(wfRStr)
                } else {
                    null
                }
                val pMin = ((iObj["pMin"] as? Number)?.toInt() ?: 48).coerceIn(0, 127)
                val pMax = ((iObj["pMax"] as? Number)?.toInt() ?: 72).coerceIn(0, 127)
                val rawNotes = iObj["mn"] as? List<*>
                val midiNotes = rawNotes?.mapNotNull { noteEntry ->
                    val tuple = noteEntry as? List<*> ?: return@mapNotNull null
                    if (tuple.size < 3) return@mapNotNull null
                    val sInt = (tuple[0] as? Number)?.toFloat() ?: return@mapNotNull null
                    val eInt = (tuple[1] as? Number)?.toFloat() ?: return@mapNotNull null
                    val pitch = (tuple[2] as? Number)?.toInt() ?: return@mapNotNull null
                    val sNorm = (sInt / 1000f).coerceIn(0f, 1f)
                    val eNorm = (eInt / 1000f).coerceIn(sNorm, 1f)
                    TimelineMidiNote(startNorm = sNorm, endNorm = eNorm, pitch = pitch.coerceIn(0, 127))
                }.orEmpty()
                TimelineMediaItem(
                    positionSeconds = pos,
                    lengthSeconds = dur,
                    isMuted = muted,
                    colorArgb = itemColor,
                    name = itemName,
                    mediaType = mediaType,
                    waveformB36 = wfStr,
                    waveformAmplitudes = wfAmps,
                    midiPitchMin = pMin,
                    midiPitchMax = pMax,
                    midiNotes = midiNotes,
                    itemId = itemId,
                    channelCount = chCount,
                    gainDb = gainDb,
                    peakWindowStartSeconds = ws,
                    peakWindowEndSeconds = we,
                    peaksLeft = peaksL,
                    peaksRight = peaksR
                )
            }
            TimelineTrackLane(
                trackIndex = idx,
                name = name,
                colorArgb = colorArgb,
                items = items
            )
        }

        return TimelineData(
            timestampMs = ts,
            projectLengthSeconds = len,
            loopStartSeconds = ls,
            loopEndSeconds = le,
            isTruncated = truncated,
            tracks = tracks
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\tfx_info\t<json>` (or raw JSON).
     */
    fun parseFxPluginInfo(extStateBodyOrJson: String): FxPluginInfo? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "fx_info")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null
        if (root.containsKey("error")) return null

        val trackIdx = (root["ti"] as? Number)?.toInt() ?: return null
        val fxIdx = (root["fi"] as? Number)?.toInt()
            ?: (root["i"] as? Number)?.toInt()
            ?: return null
        val fxGuid = (root["guid"] as? String)?.trim().orEmpty()
        val name = (root["n"] as? String)?.ifBlank { "FX #${fxIdx + 1}" } ?: "FX #${fxIdx + 1}"
        val enabled = (root["en"] as? Boolean) ?: true
        val preset = (root["pr"] as? String).orEmpty()
        val totalParams = ((root["pc"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val page = ((root["pg"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val pageSize = ((root["ps"] as? Number)?.toInt() ?: 32).coerceAtLeast(1)
        val ts = (root["ts"] as? Number)?.toLong() ?: 0L

        val wetObj = root["wet"] as? Map<*, *>
        val wetParam = wetObj?.let { parseFxParamMap(it) }

        val rawParams = root["params"] as? List<*> ?: emptyList<Any?>()
        val params = rawParams.mapNotNull { entry ->
            (entry as? Map<*, *>)?.let { parseFxParamMap(it) }
        }

        val rawBands = root["bands"] as? List<*> ?: emptyList<Any?>()
        val bands = rawBands.mapNotNull { entry ->
            val bObj = entry as? Map<*, *> ?: return@mapNotNull null
            val bIdx = (bObj["b"] as? Number)?.toInt() ?: return@mapNotNull null
            val tName = bObj["tn"] as? String
            val tCode = (bObj["t"] as? Number)?.toInt() ?: 8
            val bEnabled = (bObj["e"] as? Boolean) ?: true
            val resolvedType = EqFilterType.fromCanonicalName(tName) ?: EqFilterType.fromReaEqCode(tCode)
            ReaEqBandConfig(
                bandIndex = bIdx,
                filterType = resolvedType,
                isEnabled = bEnabled
            )
        }.sortedBy { it.bandIndex }

        val reaEqObj = root["reaeq"] as? Map<*, *>
        val reaEqInfo = reaEqObj?.let { parseReaEqInfoMap(it) }
        val eqObj = root["eq"] as? Map<*, *>
        val eqInfo = eqObj?.let { parseUniversalEqInfoMap(it) }
        val dynObj = root["dynamics"] as? Map<*, *>
        val dynamicsInfo = dynObj?.let { parseDynamicsInfoMap(it) }
        val seqTag = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val bridgeErr = (root["err"] as? String)?.takeIf { it.isNotBlank() }

        return FxPluginInfo(
            trackIndex = trackIdx,
            fxIndex = fxIdx,
            name = name,
            isEnabled = enabled,
            fxGuid = fxGuid,
            presetName = preset,
            totalParamCount = totalParams,
            page = page,
            pageSize = pageSize,
            parameters = params,
            wetParam = wetParam,
            reaEqBands = bands,
            reaEqInfo = reaEqInfo,
            eqInfo = eqInfo,
            dynamicsInfo = dynamicsInfo,
            timestampMs = ts,
            seqTag = seqTag,
            bridgeError = bridgeErr
        )
    }

    private fun parseUniversalEqInfoMap(map: Map<*, *>): UniversalEqInfo {
        val engine = EqEngine.fromWire(map["engine"] as? String)
        val qMode = EqQMode.fromWire(map["qMode"] as? String)
        val minFreqHz = ((map["minFreqHz"] as? Number)?.toDouble() ?: 20.0).coerceIn(10.0, 100.0)
        val maxFreqHz = ((map["maxFreqHz"] as? Number)?.toDouble() ?: 24_000.0).coerceIn(10_000.0, 40_000.0)
        val minGainDb = ((map["minGainDb"] as? Number)?.toDouble() ?: -24.0).coerceIn(-96.0, -6.0)
        val maxGainDb = ((map["maxGainDb"] as? Number)?.toDouble() ?: 24.0).coerceIn(6.0, 48.0)
        val canAddBand = (map["canAddBand"] as? Boolean) ?: false
        val canDeleteBand = (map["canDeleteBand"] as? Boolean) ?: false
        val maxBands = ((map["maxBands"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)

        val rawBands = map["bands"] as? List<*> ?: emptyList<Any?>()
        val bands = rawBands.mapIndexedNotNull { listPos, entry ->
            val b = entry as? Map<*, *> ?: return@mapIndexedNotNull null
            val idx = (b["idx"] as? Number)?.toInt() ?: listPos
            val slot = (b["slot"] as? Number)?.toInt() ?: (idx + 1)
            val enabled = (b["enabled"] as? Boolean) ?: true
            val typeName = b["typeName"] as? String
            val rawLabel = (b["rawTypeLabel"] as? String).orEmpty()
            val resolvedType = EqFilterType.fromCanonicalName(typeName)
                ?: EqFilterType.fromParamName(rawLabel)
                ?: EqFilterType.BAND

            val rawShapes = b["shapeOptions"] as? List<*> ?: emptyList<Any?>()
            val shapeOptions = rawShapes.mapNotNull { sEntry ->
                val sMap = sEntry as? Map<*, *> ?: return@mapNotNull null
                val sLabel = (sMap["label"] as? String)?.trim().orEmpty()
                if (sLabel.isEmpty()) return@mapNotNull null
                val sTypeName = sMap["typeName"] as? String
                val sType = EqFilterType.fromCanonicalName(sTypeName)
                    ?: EqFilterType.fromParamName(sLabel)
                    ?: EqFilterType.BAND
                val sNorm = ((sMap["norm"] as? Number)?.toFloat() ?: 0f).coerceIn(0f, 1f)
                EqShapeOption(
                    label = sLabel,
                    typeName = sTypeName?.takeIf { it.isNotBlank() } ?: sType.canonicalName,
                    filterType = sType,
                    norm = sNorm
                )
            }

            val freqParam = (b["freqParam"] as? Number)?.toInt() ?: return@mapIndexedNotNull null
            val gainParam = (b["gainParam"] as? Number)?.toInt()
            val qParam = (b["qParam"] as? Number)?.toInt()
            val enableParam = (b["enableParam"] as? Number)?.toInt()
            val usedParam = (b["usedParam"] as? Number)?.toInt()
            val shapeParam = (b["shapeParam"] as? Number)?.toInt()
            val freqHz = (b["freqHz"] as? Number)?.toDouble() ?: 1000.0
            val gainDb = (b["gainDb"] as? Number)?.toDouble() ?: 0.0
            val qOrBw = (b["qOrBw"] as? Number)?.toDouble() ?: if (qMode == EqQMode.Q) 1.0 else 1.0
            val freqFmt = (b["freqFmt"] as? String).orEmpty()
            val gainFmt = (b["gainFmt"] as? String).orEmpty()
            val qFmt = (b["qFmt"] as? String).orEmpty()
            val freqNorm = ((b["freqNorm"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f)
            val gainNorm = ((b["gainNorm"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f)
            val qNorm = ((b["qNorm"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f)

            UniversalEqBandDetail(
                idx = idx,
                slot = slot,
                isEnabled = enabled,
                filterType = resolvedType,
                rawTypeLabel = rawLabel.ifBlank { resolvedType.displayName },
                shapeOptions = shapeOptions,
                freqHz = freqHz,
                gainDb = gainDb,
                qOrBw = qOrBw,
                freqParamIndex = freqParam,
                gainParamIndex = gainParam,
                qParamIndex = qParam,
                enableParamIndex = enableParam,
                usedParamIndex = usedParam,
                shapeParamIndex = shapeParam,
                freqFormatted = freqFmt,
                gainFormatted = gainFmt,
                qFormatted = qFmt,
                freqNorm = freqNorm,
                gainNorm = gainNorm,
                qNorm = qNorm
            )
        }.sortedBy { it.idx }

        return UniversalEqInfo(
            engine = engine,
            qMode = qMode,
            minFreqHz = minFreqHz,
            maxFreqHz = maxFreqHz,
            minGainDb = minGainDb,
            maxGainDb = maxGainDb,
            canAddBand = canAddBand,
            canDeleteBand = canDeleteBand,
            maxBands = maxBands.coerceAtLeast(bands.size),
            bands = bands
        )
    }

    private fun parseReaEqInfoMap(map: Map<*, *>): ReaEqInfo? {
        val logScale = (map["logScale"] as? Boolean) ?: false
        val rawList = map["bands"] as? List<*> ?: emptyList<Any?>()
        val details = rawList.mapNotNull { entry ->
            val b = entry as? Map<*, *> ?: return@mapNotNull null
            val idx = (b["idx"] as? Number)?.toInt() ?: return@mapNotNull null
            val typeName = b["typeName"] as? String
            val typeCode = (b["type"] as? Number)?.toInt() ?: 8
            val resolvedType = EqFilterType.fromCanonicalName(typeName) ?: EqFilterType.fromReaEqCode(typeCode)
            val enabled = (b["enabled"] as? Boolean) ?: true
            val freqP = (b["freqParam"] as? Number)?.toInt() ?: (idx * 3)
            val gainP = (b["gainParam"] as? Number)?.toInt() ?: (idx * 3 + 1)
            val bwP = (b["bwParam"] as? Number)?.toInt() ?: (idx * 3 + 2)
            val freqHz = (b["freqHz"] as? Number)?.toDouble() ?: 1000.0
            val gainMin = (b["gainMinRaw"] as? Number)?.toDouble() ?: 0.0
            val gainMax = ((b["gainMaxRaw"] as? Number)?.toDouble() ?: 4.0).coerceAtLeast(1.0)
            val gainRaw = (b["gainRaw"] as? Number)?.toDouble()
            val gainDb = (b["gainDb"] as? Number)?.toDouble()
                ?: gainRaw?.let { com.reamix.remote.data.model.EqMath.reaEqRawLinearToGainDb(it) }
                ?: 0.0
            val resolvedGainRaw = gainRaw ?: com.reamix.remote.data.model.EqMath.gainDbToReaEqRawLinear(gainDb, gainMin, gainMax)
            val gainMinDb = (b["gainMinDb"] as? Number)?.toDouble() ?: -90.0
            val gainMaxDb = ((b["gainMaxDb"] as? Number)?.toDouble()
                ?: com.reamix.remote.data.model.EqMath.reaEqRawLinearToGainDb(gainMax)).coerceAtLeast(12.04)
            val bwOct = (b["bwOct"] as? Number)?.toDouble() ?: 1.0
            val freqNorm = ((b["freqNorm"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f)
            val gainNorm = ((b["gainNorm"] as? Number)?.toFloat() ?: 0.25f).coerceIn(0f, 1f)
            val bwNorm = ((b["bwNorm"] as? Number)?.toFloat() ?: 0.25f).coerceIn(0f, 1f)

            ReaEqBandDetail(
                bandIndex = idx,
                filterType = resolvedType,
                isEnabled = enabled,
                freqParamIndex = freqP,
                gainParamIndex = gainP,
                bwParamIndex = bwP,
                freqHz = freqHz,
                gainDb = gainDb,
                bwOct = bwOct,
                freqNorm = freqNorm,
                gainNorm = gainNorm,
                bwNorm = bwNorm,
                gainRaw = resolvedGainRaw,
                gainMinDb = gainMinDb,
                gainMaxDb = gainMaxDb,
                gainMinRaw = gainMin,
                gainMaxRaw = gainMax
            )
        }.sortedBy { it.bandIndex }

        val bandCount = ((map["bandCount"] as? Number)?.toInt() ?: details.size).coerceAtLeast(details.size)
        return ReaEqInfo(
            bandCount = bandCount,
            logScale = logScale,
            bands = details
        )
    }

    private fun parseFxParamMap(map: Map<*, *>): FxParameter? {
        val idx = (map["i"] as? Number)?.toInt() ?: return null
        val name = (map["n"] as? String)?.ifBlank { "Param ${idx + 1}" } ?: "Param ${idx + 1}"
        val norm = ((map["v"] as? Number)?.toFloat() ?: 0f).coerceIn(0f, 1f)
        val formatted = (map["f"] as? String).orEmpty()
        return FxParameter(
            index = idx,
            name = name,
            normalizedValue = norm,
            formattedValue = formatted
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\tfx_param_ack\t<json>` (or raw JSON).
     */
    fun parseFxParamAck(extStateBodyOrJson: String): FxParamAck? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "fx_param_ack")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val trackIdx = (root["ti"] as? Number)?.toInt() ?: return null
        val fxIdx = (root["fi"] as? Number)?.toInt() ?: return null
        val paramIdx = (root["pi"] as? Number)?.toInt() ?: return null
        val norm = ((root["v"] as? Number)?.toFloat() ?: 0f).coerceIn(0f, 1f)
        val fmt = (root["f"] as? String).orEmpty()
        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val physVal = (root["val"] as? Number)?.toDouble()?.takeIf { it.isFinite() }

        return FxParamAck(
            trackIndex = trackIdx,
            fxIndex = fxIdx,
            paramIndex = paramIdx,
            normalizedValue = norm,
            formattedValue = fmt,
            timestampMs = ts,
            seqTag = seq,
            physicalValue = physVal
        )
    }

    /**
     * Parses single-line JSON acknowledgment returned by `SET_REAEQ_BAND`.
     */
    fun parseReaEqBandAck(extStateBodyOrJson: String): ReaEqBandAck? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "fx_param_ack")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val trackIdx = (root["ti"] as? Number)?.toInt() ?: return null
        val fxIdx = (root["fi"] as? Number)?.toInt() ?: return null
        val bandIdx = (root["bi"] as? Number)?.toInt() ?: ((root["slot"] as? Number)?.toInt()?.minus(1) ?: return null)
        val slot = (root["slot"] as? Number)?.toInt() ?: (bandIdx + 1)
        val freqHz = (root["freqHz"] as? Number)?.toDouble() ?: return null
        val gainDb = (root["gainDb"] as? Number)?.toDouble() ?: 0.0
        val qOrBw = (root["qOrBw"] as? Number)?.toDouble()
            ?: (root["bwOct"] as? Number)?.toDouble() ?: 1.0
        val bwOct = (root["bwOct"] as? Number)?.toDouble() ?: qOrBw
        val ff = (root["ff"] as? String).orEmpty()
        val gf = (root["gf"] as? String).orEmpty()
        val bf = (root["bf"] as? String)?.ifBlank { null } ?: (root["qf"] as? String).orEmpty()
        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val typeName = (root["typeName"] as? String)?.takeIf { it.isNotBlank() }
        val rawTypeLabel = (root["rawTypeLabel"] as? String)?.takeIf { it.isNotBlank() }
        val isEnabled = root["enabled"] as? Boolean

        val gainRaw = (root["gainRaw"] as? Number)?.toDouble()
            ?: com.reamix.remote.data.model.EqMath.gainDbToReaEqRawLinear(gainDb)

        return ReaEqBandAck(
            trackIndex = trackIdx,
            fxIndex = fxIdx,
            bandIndex = bandIdx,
            freqHz = freqHz,
            gainDb = gainDb,
            bwOct = bwOct,
            freqFormatted = ff,
            gainFormatted = gf,
            bwFormatted = bf,
            timestampMs = ts,
            seqTag = seq,
            gainRaw = gainRaw,
            slot = slot,
            qOrBw = qOrBw,
            typeName = typeName,
            rawTypeLabel = rawTypeLabel,
            isEnabled = isEnabled
        )
    }

    /**
     * Parses single-line JSON command result from `EXTSTATE\tReaMix\tcmd_result\t<json>`.
     */
    fun parseBridgeCmdResult(extStateBodyOrJson: String): BridgeCmdResult? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "cmd_result")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val ok = (root["ok"] as? Boolean) ?: false
        val err = (root["err"] as? String).orEmpty()
        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val addedFxIndex = (root["fxIdx"] as? Number)?.toInt()
        val addedFxName = (root["name"] as? String)
            ?.takeIf { it.isNotBlank() }
            ?.let { PluginNameSanitizer.sanitizePluginDisplayName(it).ifBlank { it.trim() } }
        val addedSlot = (root["slot"] as? Number)?.toInt()
        val confirmedEnabled = root["enabled"] as? Boolean
        val fxGuid = (root["guid"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val takeNum = (root["takeNum"] as? Number)?.toInt()
        val executedCmdId = (root["cmd"] as? Number)?.toInt()
        val toggleState = (root["toggle"] as? Number)?.toInt()

        return BridgeCmdResult(
            seqTag = seq,
            ok = ok,
            errorMessage = err,
            timestampMs = ts,
            addedFxIndex = addedFxIndex,
            addedFxName = addedFxName,
            addedSlot = addedSlot,
            confirmedEnabled = confirmedEnabled,
            fxGuid = fxGuid,
            takeNumber = takeNum,
            executedCommandId = executedCmdId,
            toggleState = toggleState
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\tinstalled_fx\t<json>` (or raw JSON)
     * exported by `LIST_INSTALLED_FX`.
     */
    fun parseInstalledFxPage(extStateBodyOrJson: String): InstalledFxPage? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "installed_fx")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val total = ((root["total"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val catalogTotal = ((root["catalogTotal"] as? Number)?.toInt() ?: total).coerceAtLeast(total)
        val page = ((root["page"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
        val hasMore = (root["hasMore"] as? Boolean) ?: false

        val rawFormats = root["formats"] as? List<*> ?: emptyList<Any?>()
        val formats = rawFormats.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }

        val rawItems = root["items"] as? List<*> ?: emptyList<Any?>()
        val items = rawItems.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val ident = (obj["id"] as? String)?.trim().orEmpty()
            val rawName = (obj["n"] as? String)?.trim().orEmpty()
            if (ident.isEmpty() && rawName.isEmpty()) return@mapNotNull null
            val rawFormat = ((obj["t"] as? String) ?: (obj["f"] as? String))?.trim().orEmpty()
            val rawVendor = (obj["v"] as? String)?.trim().orEmpty()
            val cleaned = PluginNameSanitizer.parsePluginMeta(
                raw = rawName.ifEmpty { ident },
                explicitVendor = rawVendor,
                explicitFormat = rawFormat.ifEmpty { null }
            )
            val safeName = cleaned.displayName.ifEmpty { PluginNameSanitizer.sanitizePluginDisplayName(ident) }
            if (safeName.isEmpty()) return@mapNotNull null
            InstalledFxItem(
                id = ident.ifEmpty { rawName },
                name = safeName,
                vendor = cleaned.vendor,
                format = cleaned.format ?: rawFormat.ifEmpty { "FX" }
            )
        }

        return InstalledFxPage(
            seqTag = seq,
            timestampMs = ts,
            total = total,
            catalogTotal = catalogTotal,
            page = page,
            hasMore = hasMore,
            formats = formats,
            items = items
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\tinputs_data\t<json>` (or raw JSON)
     * exported by `GET_INPUTS` / `SET_TRACK_INPUT`.
     */
    fun parseInputsData(extStateBodyOrJson: String): InputsSnapshot? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "inputs_data")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L

        val rawAudio = root["audio"] as? List<*> ?: emptyList<Any?>()
        val audioInputs = rawAudio.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val idx = (obj["i"] as? Number)?.toInt() ?: return@mapNotNull null
            if (idx < 0) return@mapNotNull null
            val name = (obj["n"] as? String)?.ifBlank { "Input ${idx + 1}" } ?: "Input ${idx + 1}"
            AudioInputChannel(index = idx, name = name)
        }.sortedBy { it.index }

        val rawMidi = root["midi"] as? List<*> ?: emptyList<Any?>()
        val midiInputs = rawMidi.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val devId = (obj["id"] as? Number)?.toInt() ?: return@mapNotNull null
            if (devId < 0) return@mapNotNull null
            val name = (obj["n"] as? String)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            MidiInputDevice(deviceId = devId, name = name)
        }.sortedBy { it.deviceId }

        val trackMap = linkedMapOf<Int, Int>()
        when (val rawTracks = root["tracks"]) {
            is Map<*, *> -> {
                rawTracks.forEach { (k, v) ->
                    val tIdx = k?.toString()?.toIntOrNull() ?: return@forEach
                    val bitmask = (v as? Number)?.toInt() ?: return@forEach
                    trackMap[tIdx] = bitmask
                }
            }
            is List<*> -> {
                rawTracks.forEach { entry ->
                    val obj = entry as? Map<*, *> ?: return@forEach
                    val tIdx = (obj["t"] as? Number)?.toInt() ?: return@forEach
                    val bitmask = (obj["v"] as? Number)?.toInt() ?: return@forEach
                    trackMap[tIdx] = bitmask
                }
            }
        }

        return InputsSnapshot(
            timestampMs = ts,
            seqTag = seq,
            audioInputs = audioInputs,
            midiInputs = midiInputs,
            trackInputsByIndex = trackMap
        )
    }

    private fun parseDynamicsInfoMap(map: Map<*, *>): DynamicsInfo? {
        val kind = DynamicsKind.fromWire(map["kind"] as? String) ?: return null
        val hasNativeGr = (map["hasNativeGr"] as? Boolean) ?: false
        val grDb = ((map["grDb"] as? Number)?.toDouble() ?: 0.0).coerceIn(-60.0, 0.0)
        val rawParams = map["params"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
        val parsedParams = linkedMapOf<String, DynamicsParam>()
        rawParams.forEach { (k, v) ->
            val key = k?.toString()?.trim() ?: return@forEach
            val pObj = v as? Map<*, *> ?: return@forEach
            val pIdx = (pObj["i"] as? Number)?.toInt() ?: return@forEach
            val pName = (pObj["n"] as? String)?.ifBlank { key } ?: key
            val norm = ((pObj["v"] as? Number)?.toFloat() ?: 0f).coerceIn(0f, 1f)
            val fmt = (pObj["f"] as? String).orEmpty()
            val physVal = (pObj["val"] as? Number)?.toDouble() ?: 0.0
            val minVal = (pObj["min"] as? Number)?.toDouble() ?: 0.0
            val maxVal = (pObj["max"] as? Number)?.toDouble() ?: 1.0
            val unit = (pObj["u"] as? String)?.trim().orEmpty().ifEmpty { "norm" }
            parsedParams[key] = DynamicsParam(
                key = key,
                paramIndex = pIdx,
                name = pName,
                normalizedValue = norm,
                formattedValue = fmt,
                physicalValue = physVal,
                minValue = minVal,
                maxValue = maxVal,
                unit = unit
            )
        }
        return DynamicsInfo(
            kind = kind,
            hasNativeGr = hasNativeGr,
            gainReductionDb = grDb,
            params = parsedParams
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\trta_data\t<json>` (or raw JSON)
     * published by `ReaMix_Bridge.lua` v2.10 + `ReaMix_RTA.jsfx` v2.10.
     */
    fun parseRtaData(extStateBodyOrJson: String): RtaData? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "rta_data")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val trackIdx = (root["t"] as? Number)?.toInt() ?: 0
        val pos = RtaTapPosition.fromWire(root["pos"] as? String)
        val fMin = ((root["fMin"] as? Number)?.toDouble() ?: 20.0).coerceIn(5.0, 200.0)
        val fMax = ((root["fMax"] as? Number)?.toDouble() ?: 20_000.0).coerceIn(fMin + 100.0, 48_000.0)
        val sr = ((root["sr"] as? Number)?.toInt() ?: 48_000).coerceIn(8_000, 384_000)
        val rawBins = root["bins"] as? List<*>
        val bins = FloatArray(64) { -96f }
        if (rawBins != null && rawBins.isNotEmpty()) {
            val count = minOf(64, rawBins.size)
            for (i in 0 until count) {
                val v = (rawBins[i] as? Number)?.toFloat() ?: -96f
                bins[i] = v.coerceIn(-96f, 6f)
            }
        }
        val pk = ((root["pk"] as? Number)?.toFloat() ?: -96f).coerceIn(-96f, 6f)
        val rms = ((root["rms"] as? Number)?.toFloat() ?: -96f).coerceIn(-96f, 6f)
        val gr = ((root["gr"] as? Number)?.toFloat() ?: 0f).coerceIn(-60f, 0f)
        val hb = (root["hb"] as? Number)?.toLong() ?: 0L

        return RtaData(
            timestampMs = ts,
            trackIndex = trackIdx,
            position = pos,
            binsDb = bins,
            peakDb = pk,
            rmsDb = rms,
            gainReductionDb = gr,
            heartbeat = hb,
            freqMinHz = fMin,
            freqMaxHz = fMax,
            sampleRate = sr
        )
    }

    /**
     * Parses viewport-adaptive high-resolution bipolar timeline peak slices from
     * `EXTSTATE\tReaMix\ttimeline_peaks\t<json>` (or raw JSON).
     */
    fun parseTimelinePeaks(extStateBodyOrJson: String): TimelinePeaksSnapshot? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "timeline_peaks")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val ts = (root["ts"] as? Number)?.toLong() ?: 0L
        val seq = (root["seq"] as? String)?.toLongOrNull()
            ?: (root["seq"] as? Number)?.toLong() ?: 0L
        val vs = ((root["vs"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
        val ve = ((root["ve"] as? Number)?.toDouble() ?: vs).coerceAtLeast(vs)
        val rawSlices = root["slices"] as? List<*> ?: emptyList<Any?>()
        val slices = rawSlices.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val tIdx = (obj["t"] as? Number)?.toInt() ?: return@mapNotNull null
            val itemId = (obj["id"] as? String).orEmpty()
            val pos = ((obj["p"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtLeast(0.0)
            val len = ((obj["l"] as? Number)?.toDouble() ?: return@mapNotNull null).coerceAtLeast(0.0)
            val ch = ((obj["ch"] as? Number)?.toInt() ?: 1).coerceIn(1, 2)
            val ws = ((obj["ws"] as? Number)?.toDouble() ?: pos).coerceAtLeast(0.0)
            val we = ((obj["we"] as? Number)?.toDouble() ?: (pos + len)).coerceAtLeast(ws)
            val gainDb = (obj["gainDb"] as? Number)?.toDouble()?.takeIf { it.isFinite() }
            val wfLStr = (obj["wfL"] as? String).orEmpty()
            if (wfLStr.length < 2) return@mapNotNull null
            val peaksL = TimelineWaveformDecoder.decodeBipolar6Bit(wfLStr)
            val wfRStr = (obj["wfR"] as? String).orEmpty()
            val peaksR = if (ch >= 2 && wfRStr.length >= 2) {
                TimelineWaveformDecoder.decodeBipolar6Bit(wfRStr)
            } else {
                null
            }
            TimelinePeakSlice(
                trackIndex = tIdx,
                itemId = itemId,
                positionSeconds = pos,
                lengthSeconds = len,
                channelCount = ch,
                windowStartSeconds = ws,
                windowEndSeconds = we,
                gainDb = gainDb,
                peaksLeft = peaksL,
                peaksRight = peaksR
            )
        }
        return TimelinePeaksSnapshot(
            timestampMs = ts,
            seqTag = seq,
            viewStartSeconds = vs,
            viewEndSeconds = ve,
            slices = slices
        )
    }

    /**
     * Parses single-line JSON from `EXTSTATE\tReaMix\tmarkers_data\t<json>` (or raw JSON)
     * exported by `GET_MARKERS` / `ADD_MARKER` / `ADD_REGION` / `EDIT_MARKER` / `DELETE_MARKER`.
     */
    fun parseBridgeMarkers(extStateBodyOrJson: String): MarkersRegionsSnapshot? {
        val rawJson = parseExtStateValue(extStateBodyOrJson, "ReaMix", "markers_data")
            ?: extStateBodyOrJson.trim()
        if (!rawJson.startsWith("{")) return null
        val root = SimpleJsonParser.parseObject(rawJson) ?: return null

        val rawItems = root["items"] as? List<*> ?: emptyList<Any?>()
        val markers = mutableListOf<ReaperMarker>()
        val regions = mutableListOf<ReaperRegion>()

        rawItems.forEach { entry ->
            val obj = entry as? Map<*, *> ?: return@forEach
            val enumIdx = (obj["ei"] as? Number)?.toInt() ?: -1
            val id = (obj["id"] as? Number)?.toInt() ?: 0
            val isRegion = (obj["r"] as? Boolean) ?: false
            val start = ((obj["s"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0)
            val end = ((obj["e"] as? Number)?.toDouble() ?: start).coerceAtLeast(start)
            val rawName = (obj["n"] as? String)?.trim().orEmpty()
            val colorArgb = parseTrackColor(obj["c"] as? String)
            if (isRegion) {
                regions.add(
                    ReaperRegion(
                        id = id,
                        name = rawName.ifEmpty { "Region #$id" },
                        startSeconds = start,
                        endSeconds = end,
                        colorArgb = colorArgb,
                        enumIndex = enumIdx
                    )
                )
            } else {
                markers.add(
                    ReaperMarker(
                        id = id,
                        name = rawName.ifEmpty { "Marker #$id" },
                        positionSeconds = start,
                        colorArgb = colorArgb,
                        enumIndex = enumIdx
                    )
                )
            }
        }

        return MarkersRegionsSnapshot(
            markers = markers.sortedBy { it.positionSeconds },
            regions = regions.sortedBy { it.startSeconds }
        )
    }
}
