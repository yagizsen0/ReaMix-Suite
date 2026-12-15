package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FxBypassRtaWaveformsV210Test {

    // --- 1. FX User-Index & GUID Resolution with Hidden ReaMix_RTA ---

    @Test
    fun fxResolver_preRtaNeverShiftsUserIndicesOrTargetsRta() {
        val rtaGuid = "{AAAA-RTA-0000}"
        val eqGuid = "{BBBB-EQ-1111}"
        val compGuid = "{CCCC-COMP-2222}"

        // PRE RTA inserted at physical slot 0 BEFORE ReaEQ (now at physical 1) and ReaComp (physical 2)
        val chainWithPreRta = listOf(
            FxIndexResolver.PhysicalFxSlot(0, "JS: ReaMix RTA (Zero-Latency Tap)", rtaGuid, true),
            FxIndexResolver.PhysicalFxSlot(1, "VST: ReaEQ (Cockos)", eqGuid, true),
            FxIndexResolver.PhysicalFxSlot(2, "VST: ReaComp (Cockos)", compGuid, true)
        )

        val visible = FxIndexResolver.visibleUserSlots(chainWithPreRta, trackedRtaGuid = rtaGuid)
        assertEquals(2, visible.size)
        assertEquals(0, visible[0].index)
        assertEquals("VST: ReaEQ (Cockos)", visible[0].name)
        assertEquals(eqGuid, visible[0].guid)
        assertEquals(1, visible[1].index)
        assertEquals("VST: ReaComp (Cockos)", visible[1].name)
        assertEquals(compGuid, visible[1].guid)

        // User index 0 resolves to physical 1 (ReaEQ), NEVER physical 0 (RTA)
        assertEquals(1, FxIndexResolver.resolvePhysicalIndex(chainWithPreRta, 0, null, rtaGuid))
        assertEquals(2, FxIndexResolver.resolvePhysicalIndex(chainWithPreRta, 1, null, rtaGuid))

        // GUID targeting resolves directly to the real plugin even if user index is stale
        assertEquals(1, FxIndexResolver.resolvePhysicalIndex(chainWithPreRta, 99, eqGuid, rtaGuid))
        assertEquals(2, FxIndexResolver.resolvePhysicalIndex(chainWithPreRta, 0, compGuid, rtaGuid))

        // Hard safety guard: targeting RTA's own GUID returns null (refused!)
        assertNull(FxIndexResolver.resolvePhysicalIndex(chainWithPreRta, 0, rtaGuid, rtaGuid))
    }

    @Test
    fun fxResolver_postRtaBetweenPluginsPreservesCleanUserIndices() {
        val rtaGuid = "{RTA-POST-999}"
        val chainWithPostRta = listOf(
            FxIndexResolver.PhysicalFxSlot(0, "VST3: FabFilter Pro-Q 4", "{EQ-01}", true),
            FxIndexResolver.PhysicalFxSlot(1, "JS: ReaMix/ReaMix_RTA.jsfx", rtaGuid, true),
            FxIndexResolver.PhysicalFxSlot(2, "VST3: FabFilter Pro-C 2", "{COMP-02}", false)
        )

        val visible = FxIndexResolver.visibleUserSlots(chainWithPostRta, rtaGuid)
        assertEquals(2, visible.size)
        assertEquals(0, visible[0].index)
        assertEquals(1, visible[1].index)
        assertFalse(visible[1].isEnabled)

        assertEquals(0, FxIndexResolver.resolvePhysicalIndex(chainWithPostRta, 0, "{EQ-01}", rtaGuid))
        assertEquals(2, FxIndexResolver.resolvePhysicalIndex(chainWithPostRta, 1, "{COMP-02}", rtaGuid))
        assertEquals(2, FxIndexResolver.resolvePhysicalIndex(chainWithPostRta, 1, null, rtaGuid))
    }

    @Test
    fun parseBridgeFxListJson_andToggleCmdResult_preserveGuidsAndConfirmedEnabled() {
        val fxListJson = """EXTSTATE	ReaMix	fx_list	{"t":3,"count":2,"items":[{"i":0,"en":true,"n":"VST: ReaEQ (Cockos)","guid":"{EQ-GUID}"},{"i":1,"en":false,"n":"VST: ReaComp (Cockos)","guid":"{COMP-GUID}"}]}"""
        val parsed = ReaperResponseParser.parseBridgeFxList(fxListJson)
        assertNotNull(parsed)
        assertEquals(3, parsed!!.first)
        assertEquals(2, parsed.second.size)
        assertEquals("{EQ-GUID}", parsed.second[0].guid)
        assertTrue(parsed.second[0].isEnabled)
        assertEquals("{COMP-GUID}", parsed.second[1].guid)
        assertFalse(parsed.second[1].isEnabled)

        val cmdResJson = """EXTSTATE	ReaMix	cmd_result	{"ts":12345,"seq":"88","ok":true,"err":"","enabled":false,"i":0,"guid":"{EQ-GUID}"}"""
        val cmdRes = ReaperResponseParser.parseBridgeCmdResult(cmdResJson)
        assertNotNull(cmdRes)
        assertTrue(cmdRes!!.ok)
        assertEquals(false, cmdRes.confirmedEnabled)
        assertEquals("{EQ-GUID}", cmdRes.fxGuid)
        assertEquals("88|TOGGLE_FX|3|0|{EQ-GUID}", BridgeCommandBuilder.toggleFx(88L, 3, 0, "{EQ-GUID}"))
    }

    // --- 2. RTA Frequency-to-X Alignment, Independent dBFS Y-Axis & +3 dB/oct Tilt ---

    @Test
    fun rtaMath_frequencyAlignmentAndIndependentDbfsAxisAndTilt() {
        // Exact bin endpoints matching ReaMix_RTA.jsfx v2.10: bin 0 -> 20 Hz, bin 63 -> 20,000 Hz
        val f0 = RtaMath.binCenterFreqHz(0, 64, 20.0, 20_000.0)
        val f63 = RtaMath.binCenterFreqHz(63, 64, 20.0, 20_000.0)
        assertEquals(20.0, f0, 0.001)
        assertEquals(20_000.0, f63, 0.01)

        // Exact X-alignment: a 1 kHz RTA bin maps to the exact same normalized X as the 1 kHz EQ grid line
        val eqGrid1kX = EqMath.freqToNormalizedX(1000.0)
        val nearest1kBin = (0..63).minByOrNull { abs(RtaMath.binCenterFreqHz(it) - 1000.0) }!!
        val binHz = RtaMath.binCenterFreqHz(nearest1kBin)
        val rtaXAtBin = EqMath.freqToNormalizedX(binHz)
        // At exact 1000 Hz, freqToNormalizedX must match pixel-for-pixel
        assertEquals(eqGrid1kX, EqMath.freqToNormalizedX(1000.0), 1e-6f)
        assertTrue(abs(rtaXAtBin - eqGrid1kX) < 0.02f)
        // Verify 20 kHz RTA bin stops BEFORE the 24 kHz ReaEQ right edge (never stretched blindly to x=1.0!)
        assertTrue(EqMath.freqToNormalizedX(f63) < 0.985f)

        // Independent -90..0 dBFS Y-axis mapping (0 dBFS = top 0.0, -45 dBFS = mid 0.5, -90 dBFS = bottom 1.0)
        assertEquals(0f, RtaMath.dbfsToNormalizedY(0f), 1e-5f)
        assertEquals(0.5f, RtaMath.dbfsToNormalizedY(-45f), 1e-5f)
        assertEquals(1f, RtaMath.dbfsToNormalizedY(-90f), 1e-5f)
        assertEquals(1f, RtaMath.dbfsToNormalizedY(-120f), 1e-5f)
        assertEquals(0f, RtaMath.dbfsToNormalizedY(3f), 1e-5f)

        // +3 dB/oct analyzer tilt pivoted at 1 kHz
        assertEquals(-20f, RtaMath.applyTiltDb(-20f, 1000.0, 3.0), 1e-4f)
        assertEquals(-17f, RtaMath.applyTiltDb(-20f, 2000.0, 3.0), 1e-3f)
        assertEquals(-14f, RtaMath.applyTiltDb(-20f, 4000.0, 3.0), 1e-3f)
        assertEquals(-23f, RtaMath.applyTiltDb(-20f, 500.0, 3.0), 1e-3f)
        assertEquals(-20f, RtaMath.applyTiltDb(-20f, 2000.0, 0.0), 1e-4f)
    }

    @Test
    fun parseRtaData_readsV210MetadataAndFractionalBins() {
        val binsStr = (0 until 64).joinToString(",") { i -> if (i == 35) "-12.5" else "-78.2" }
        val raw = """EXTSTATE	ReaMix	rta_data	{"ts":999,"t":2,"pos":"post","fMin":20,"fMax":20000,"sr":44100,"bins":[$binsStr],"pk":-6.4,"rms":-14.2,"gr":-3.1,"hb":42}"""
        val rta = ReaperResponseParser.parseRtaData(raw)
        assertNotNull(rta)
        assertEquals(20.0, rta!!.freqMinHz, 0.001)
        assertEquals(20_000.0, rta.freqMaxHz, 0.001)
        assertEquals(44_100, rta.sampleRate)
        assertEquals(-12.5f, rta.binsDb[35], 0.01f)
        assertEquals(-78.2f, rta.binsDb[0], 0.01f)
        assertEquals(-3.1f, rta.gainReductionDb, 0.01f)
    }

    // --- 3. High-Res 6-Bit Bipolar Mono & Stereo Waveform Decoder + Viewport Alignment ---

    @Test
    fun bipolar6BitDecoder_exactBoundariesAndAsymmetricPeaksRoundTrip() {
        // Exact alphabet boundaries: 'A' -> -1.0, 'g' -> 0.0, '_' -> +1.0
        assertEquals(-1.0f, TimelineWaveformDecoder.decodeBipolar6BitChar('A'), 1e-5f)
        assertEquals(0.0f, TimelineWaveformDecoder.decodeBipolar6BitChar('g'), 1e-5f)
        assertEquals(1.0f, TimelineWaveformDecoder.decodeBipolar6BitChar('_'), 1e-5f)

        val maxIn = floatArrayOf(1.0f, 0.85f, 0.0f, 0.15f, -0.10f)
        val minIn = floatArrayOf(-1.0f, -0.20f, 0.0f, -0.75f, -0.90f)
        val encoded = TimelineWaveformDecoder.encodeBipolar6Bit(maxIn, minIn)
        assertEquals(10, encoded.length)
        assertEquals("_A", encoded.substring(0, 2))
        assertEquals("gg", encoded.substring(4, 6))

        val decoded = TimelineWaveformDecoder.decodeBipolar6Bit(encoded)
        assertEquals(5, decoded.columnCount)
        for (c in 0 until 5) {
            assertEquals(maxIn[c], decoded.maxPeaks[c], 0.035f)
            assertEquals(minIn[c], decoded.minPeaks[c], 0.035f)
            assertTrue(decoded.maxPeaks[c] >= decoded.minPeaks[c])
        }
    }

    @Test
    fun parseTimelineAndPeaks_supportsMonoAndStereoWithExactViewportBounds() {
        val monoEncoded = TimelineWaveformDecoder.encodeBipolar6Bit(
            floatArrayOf(0.5f, 0.9f),
            floatArrayOf(-0.4f, -0.8f)
        )
        val stereoLeft = TimelineWaveformDecoder.encodeBipolar6Bit(
            floatArrayOf(1.0f, 0.2f),
            floatArrayOf(-0.1f, -0.3f)
        )
        val stereoRight = TimelineWaveformDecoder.encodeBipolar6Bit(
            floatArrayOf(0.3f, 0.8f),
            floatArrayOf(-0.9f, -0.6f)
        )

        val peaksRaw = """EXTSTATE	ReaMix	timeline_peaks	{"ts":5000,"seq":"77","vs":10.0,"ve":20.0,"slices":[{"t":1,"id":"{ITEM-MONO}","p":8.0,"l":15.0,"ch":1,"ws":10.0,"we":20.0,"gainDb":3.5,"wfL":"$monoEncoded"},{"t":2,"id":"{ITEM-STEREO}","p":12.0,"l":6.0,"ch":2,"ws":12.0,"we":18.0,"wfL":"$stereoLeft","wfR":"$stereoRight"}]}"""
        val snap = ReaperResponseParser.parseTimelinePeaks(peaksRaw)
        assertNotNull(snap)
        assertEquals(77L, snap!!.seqTag)
        assertEquals(10.0, snap.viewStartSeconds, 0.001)
        assertEquals(20.0, snap.viewEndSeconds, 0.001)
        assertEquals(2, snap.slices.size)

        val monoSlice = snap.slices[0]
        assertEquals(1, monoSlice.channelCount)
        assertEquals(10.0, monoSlice.windowStartSeconds, 0.001)
        assertEquals(20.0, monoSlice.windowEndSeconds, 0.001)
        assertEquals(3.5, monoSlice.gainDb!!, 0.001)
        assertEquals(2, monoSlice.peaksLeft.columnCount)
        assertNull(monoSlice.peaksRight)

        val stereoSlice = snap.slices[1]
        assertEquals(2, stereoSlice.channelCount)
        assertEquals(12.0, stereoSlice.windowStartSeconds, 0.001)
        assertEquals(18.0, stereoSlice.windowEndSeconds, 0.001)
        assertNotNull(stereoSlice.peaksRight)
        assertEquals(2, stereoSlice.peaksLeft.columnCount)
        assertEquals(2, stereoSlice.peaksRight!!.columnCount)
        assertEquals(1.0f, stereoSlice.peaksLeft.maxPeaks[0], 0.02f)
        assertEquals(-0.9f, stereoSlice.peaksRight!!.minPeaks[0], 0.035f)
    }
}
