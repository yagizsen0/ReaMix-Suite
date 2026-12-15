package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RtaDynamicsMarkersRecordingTimelineTest {

    // --- 1. RTA 64-Bin Parsing & ReaMix_RTA FX-List Hiding Filter ---

    @Test
    fun parseRtaData_parses64BinsPeakRmsGainReductionAndTapPosition() {
        val binsJson = (0 until 64).joinToString(",") { i -> (-72 + (i % 48)).toString() }
        val raw = """EXTSTATE	ReaMix	rta_data	{"ts":1730010000,"t":3,"pos":"pre","bins":[$binsJson],"pk":-6.40,"rms":-14.20,"gr":-4.80,"hb":92}"""

        val rta = ReaperResponseParser.parseRtaData(raw)
        assertNotNull(rta)
        assertEquals(3, rta!!.trackIndex)
        assertEquals(RtaTapPosition.PRE, rta.position)
        assertEquals(64, rta.binsDb.size)
        assertEquals(-72f, rta.binsDb[0], 0.01f)
        assertEquals(-25f, rta.binsDb[47], 0.01f)
        assertEquals(-6.40f, rta.peakDb, 0.01f)
        assertEquals(-14.20f, rta.rmsDb, 0.01f)
        assertEquals(-4.80f, rta.gainReductionDb, 0.01f)
        assertEquals(92L, rta.heartbeat)

        assertEquals("10|RTA_ATTACH|3|1|post", BridgeCommandBuilder.rtaAttach(10L, 3, 1, RtaTapPosition.POST))
        assertEquals("11|RTA_ATTACH|3|1|pre", BridgeCommandBuilder.rtaAttach(11L, 3, 1, RtaTapPosition.PRE))
        assertEquals("12|RTA_DETACH", BridgeCommandBuilder.rtaDetach(12L))
        assertEquals("13|RTA_PING", BridgeCommandBuilder.rtaPing(13L))
    }

    @Test
    fun parseBridgeFxList_hidesTemporaryReaMixRtaWhilePreservingRealIndices() {
        val fxBody = "EXTSTATE\tReaMix\tfx_list\t1|3|0~1~VST3: FabFilter Pro-Q 4;1~1~JS: ReaMix/ReaMix_RTA.jsfx;2~1~VST: ReaComp (Cockos);3~1~JS: ReaMix RTA (Zero-Latency Tap)"
        val parsed = ReaperResponseParser.parseBridgeFxList(fxBody)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.first)
        assertEquals(2, parsed.second.size)
        assertEquals(0, parsed.second[0].index)
        assertEquals("VST3: FabFilter Pro-Q 4", parsed.second[0].name)
        assertEquals(2, parsed.second[1].index)
        assertEquals("VST: ReaComp (Cockos)", parsed.second[1].name)
    }

    // --- 2. Core Dynamics Detection, JSON Parsing & Transfer Curve Math ---

    @Test
    fun parseFxPluginInfo_parsesCompressorGateLimiterDynamicsAndMath() {
        val compRaw = """EXTSTATE	ReaMix	fx_info	{"ts":100,"seq":"1","ti":1,"fi":0,"n":"VST: ReaComp (Cockos)","en":true,"pr":"Vocal","pc":12,"pg":0,"ps":32,"wet":null,"params":[],"bands":[],"reaeq":null,"eq":null,"dynamics":{"kind":"compressor","hasNativeGr":true,"grDb":-5.25,"params":{"threshold":{"i":0,"n":"Thresh","v":0.7,"f":"-18.0 dB","val":-18.0,"min":-60.0,"max":0.0,"u":"db"},"ratio":{"i":1,"n":"Ratio","v":0.2,"f":"4.0:1","val":4.0,"min":1.0,"max":20.0,"u":"ratio"},"attack":{"i":2,"n":"Attack","v":0.1,"f":"10.0 ms","val":10.0,"min":0.0,"max":500.0,"u":"ms"},"release":{"i":3,"n":"Release","v":0.2,"f":"100.0 ms","val":100.0,"min":1.0,"max":2500.0,"u":"ms"},"knee":{"i":4,"n":"Knee","v":0.25,"f":"6.0 dB","val":6.0,"min":0.0,"max":24.0,"u":"db"}}},"err":null}"""

        val info = ReaperResponseParser.parseFxPluginInfo(compRaw)
        assertNotNull(info)
        assertTrue(info!!.hasDynamicsVisualizer)
        assertEquals(DynamicsKind.COMPRESSOR, info.dynamicsInfo!!.kind)
        assertTrue(info.dynamicsInfo!!.hasNativeGr)
        assertEquals(-5.25, info.dynamicsInfo!!.gainReductionDb, 0.01)
        assertEquals(-18.0, info.dynamicsInfo!!.threshold!!.physicalValue, 0.01)
        assertEquals(4.0, info.dynamicsInfo!!.ratio!!.physicalValue, 0.01)

        // Hard-knee compressor transfer curve: below threshold = 1:1; above threshold = thr + (in - thr)/ratio
        assertEquals(-30.0, DynamicsMath.compressorOutputDb(-30.0, thresholdDb = -18.0, ratio = 4.0, kneeDb = 0.0), 0.001)
        assertEquals(-15.0, DynamicsMath.compressorOutputDb(-6.0, thresholdDb = -18.0, ratio = 4.0, kneeDb = 0.0), 0.001)
        // Soft-knee at threshold (-18 dB with 6 dB knee, 4:1 ratio): smooth compression below hard corner
        val softAtThr = DynamicsMath.compressorOutputDb(-18.0, thresholdDb = -18.0, ratio = 4.0, kneeDb = 6.0)
        assertTrue("Soft knee at threshold should gently compress slightly below -18 dB, got $softAtThr", softAtThr < -18.0 && softAtThr > -20.0)
        // Makeup adds linearly
        assertEquals(-11.0, DynamicsMath.compressorOutputDb(-6.0, thresholdDb = -18.0, ratio = 4.0, kneeDb = 0.0, makeupDb = 4.0), 0.001)

        // Gate & Limiter curves
        assertEquals(-10.0, DynamicsMath.gateOutputDb(-10.0, thresholdDb = -24.0), 0.001)
        assertTrue(DynamicsMath.gateOutputDb(-30.0, thresholdDb = -24.0) < -30.0)
        assertEquals(-0.3, DynamicsMath.limiterOutputDb(-2.0, thresholdDb = -6.0, ceilingDb = -0.3), 0.001)

        assertEquals(
            "44|SET_DYN_PARAM|1|0|0|-18.5000|db|-60.0000|0.0000",
            BridgeCommandBuilder.setDynamicsParam(44L, 1, 0, 0, -18.5, "db", -60.0, 0.0)
        )
    }

    // --- 3. Marker & Region CRUD Parsing & Commands ---

    @Test
    fun parseBridgeMarkers_andCrudCommandFormatting() {
        val raw = """EXTSTATE	ReaMix	markers_data	{"ts":1730020000,"seq":"55","items":[{"ei":0,"id":1,"r":false,"s":4.5000,"e":4.5000,"n":"Intro","c":"#FF5252"},{"ei":1,"id":2,"r":true,"s":16.0000,"e":32.5000,"n":"Chorus 1","c":"#00E5FF"},{"ei":2,"id":3,"r":false,"s":64.0000,"e":64.0000,"n":"","c":""}]}"""

        val snap = ReaperResponseParser.parseBridgeMarkers(raw)
        assertNotNull(snap)
        assertEquals(2, snap!!.markers.size)
        assertEquals(1, snap.regions.size)

        val m0 = snap.markers[0]
        assertEquals(0, m0.enumIndex)
        assertEquals(1, m0.id)
        assertEquals("Intro", m0.name)
        assertEquals(4.5, m0.positionSeconds, 0.001)
        assertEquals(0xFFFF5252L, m0.colorArgb)

        val m1 = snap.markers[1]
        assertEquals(2, m1.enumIndex)
        assertEquals("Marker #3", m1.name)
        assertNull(m1.colorArgb)

        val r0 = snap.regions[0]
        assertEquals(1, r0.enumIndex)
        assertEquals(2, r0.id)
        assertEquals("Chorus 1", r0.name)
        assertEquals(16.0, r0.startSeconds, 0.001)
        assertEquals(32.5, r0.endSeconds, 0.001)
        assertEquals(0xFF00E5FFL, r0.colorArgb)

        assertEquals("60|GET_MARKERS", BridgeCommandBuilder.getMarkers(60L))
        assertEquals("61|ADD_MARKER|CUR|Verse 1|#E53935", BridgeCommandBuilder.addMarker(61L, null, "Verse 1", "#e53935"))
        assertEquals("62|ADD_MARKER|12.5000|Bridge|DEFAULT", BridgeCommandBuilder.addMarker(62L, 12.5, "Bridge", "DEFAULT"))
        assertEquals("63|ADD_REGION|16.0000|32.0000|Chorus|#43A047", BridgeCommandBuilder.addRegion(63L, 16.0, 32.0, "Chorus", "#43A047"))
        assertEquals("64|EDIT_MARKER|1|1|2|16.0000|32.5000|Final Chorus|#00ACC1", BridgeCommandBuilder.editMarker(64L, 1, true, 2, 16.0, 32.5, "Final Chorus", "#00ACC1"))
        assertEquals("65|DELETE_MARKER|1", BridgeCommandBuilder.deleteMarker(65L, 1))
    }

    // --- 4. Recording Stop Mode Routing ---

    @Test
    fun recordingStopBehavior_routesActionsCorrectlyAndDefaultsToAskOnPhone() {
        assertEquals(RecordingStopBehavior.ASK_ON_PHONE, AppSettings().recordingStopBehavior)

        // While recording:
        assertEquals("1008", RecordingStopBehavior.ASK_ON_PHONE.resolveStopCommand(isRecording = true))
        assertEquals("40667", RecordingStopBehavior.AUTO_SAVE.resolveStopCommand(isRecording = true))
        assertEquals("1016", RecordingStopBehavior.REAPER_DEFAULT.resolveStopCommand(isRecording = true))

        // While NOT recording (always standard 1016 stop):
        assertEquals("1016", RecordingStopBehavior.ASK_ON_PHONE.resolveStopCommand(isRecording = false))
        assertEquals("1016", RecordingStopBehavior.AUTO_SAVE.resolveStopCommand(isRecording = false))

        assertEquals("70|STOP_REC_RETAKE", BridgeCommandBuilder.stopRecRetake(70L))
    }

    // --- 5. Timeline Base-36 Waveform Decoder & MIDI Notes Parsing ---

    @Test
    fun parseTimelineData_decodesAudioBase36WaveformsAndMidiNotes() {
        val decoded = TimelineWaveformDecoder.decodeBase36Waveform("09HZ")
        assertEquals(4, decoded.size)
        assertEquals(0f, decoded[0], 0.001f)
        assertEquals(9f / 35f, decoded[1], 0.001f)
        assertEquals(17f / 35f, decoded[2], 0.001f)
        assertEquals(1f, decoded[3], 0.001f)

        val raw = """EXTSTATE	ReaMix	timeline_data	{"ts":999,"len":60.0,"ls":0.0,"le":16.0,"tr":false,"tracks":[{"i":1,"n":"Vocals","c":"#E53935","items":[{"p":2.0,"l":8.0,"m":false,"c":"","n":"Vox_Take1.wav","mt":"a","wf":"05AFKZ"}]},{"i":2,"n":"Synth","c":"#00ACC1","items":[{"p":4.0,"l":4.0,"m":false,"c":"","n":"Lead MIDI","mt":"m","pMin":60,"pMax":72,"mn":[[0,250,60],[500,900,72]]}]}]}"""
        val tl = ReaperResponseParser.parseTimelineData(raw)
        assertNotNull(tl)
        assertEquals(2, tl!!.tracks.size)

        val audioItem = tl.tracks[0].items[0]
        assertEquals(TimelineMediaType.AUDIO, audioItem.mediaType)
        assertEquals("05AFKZ", audioItem.waveformB36)
        assertEquals(6, audioItem.waveformAmplitudes.size)
        assertEquals(0f, audioItem.waveformAmplitudes[0], 0.001f)
        assertEquals(1f, audioItem.waveformAmplitudes[5], 0.001f)

        val midiItem = tl.tracks[1].items[0]
        assertEquals(TimelineMediaType.MIDI, midiItem.mediaType)
        assertEquals(60, midiItem.midiPitchMin)
        assertEquals(72, midiItem.midiPitchMax)
        assertEquals(2, midiItem.midiNotes.size)
        assertEquals(0f, midiItem.midiNotes[0].startNorm, 0.001f)
        assertEquals(0.25f, midiItem.midiNotes[0].endNorm, 0.001f)
        assertEquals(60, midiItem.midiNotes[0].pitch)
        assertEquals(0.5f, midiItem.midiNotes[1].startNorm, 0.001f)
        assertEquals(0.9f, midiItem.midiNotes[1].endNorm, 0.001f)
        assertEquals(72, midiItem.midiNotes[1].pitch)
        assertFalse(midiItem.isMuted)
    }
}
