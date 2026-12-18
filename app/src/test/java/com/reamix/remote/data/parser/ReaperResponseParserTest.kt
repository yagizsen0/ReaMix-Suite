package com.reamix.remote.data.parser

import com.reamix.remote.data.model.PlayState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaperResponseParserTest {

    @Test
    fun parseFullPollResponse_parsesNtrackTracksAndTransport() {
        val rawResponse = listOf(
            "NTRACK\t3",
            "TRACK\t0\tMASTER\t0\t1.000000\t0.000000\t-125\t-130\t512\t512\t0\t0\t0\t0",
            "TRACK\t1\tLead Vox [Main]\t70\t0.750000\t-0.250000\t-60\t-75\t512\t512\t2\t0\t0\tff3366",
            "TRACK\t2\t\t24\t0.500000\t0.500000\t-1500\t-1500\t512\t512\t1\t0\t0\t0",
            "TRANSPORT\t1\t42.500000\t1\t0:42.500\t22.2.50"
        ).joinToString("\r\n")

        val snapshot = ReaperResponseParser.parsePollResponse(rawResponse)

        assertEquals(3, snapshot.trackCount)
        assertEquals(3, snapshot.tracks.size)

        val master = snapshot.tracks[0]
        assertEquals(0, master.index)
        assertEquals("MASTER", master.name)
        assertTrue(master.isMaster)
        assertEquals(1.0f, master.volume, 0.0001f)
        assertEquals(-12.5f, master.meterPeakDb, 0.01f)
        assertNull(master.colorArgb)

        val vox = snapshot.tracks[1]
        assertEquals(1, vox.index)
        assertEquals("Lead Vox [Main]", vox.name)
        assertTrue(vox.flags.isSelected)
        assertTrue(vox.flags.hasFx)
        assertTrue(vox.flags.isRecArmed)
        assertFalse(vox.flags.isMuted)
        assertEquals(0.75f, vox.volume, 0.0001f)
        assertEquals(-0.25f, vox.pan, 0.0001f)
        assertEquals(-6.0f, vox.meterPeakDb, 0.01f)
        assertEquals(2, vox.sendCount)
        assertEquals(0xFFFF3366L, vox.colorArgb)

        val unnamed = snapshot.tracks[2]
        assertEquals("Track 2", unnamed.name)
        assertTrue(unnamed.flags.isMuted)
        assertTrue(unnamed.flags.isSoloed)

        val transport = snapshot.transport
        assertNotNull(transport)
        assertEquals(PlayState.PLAYING, transport!!.playState)
        assertEquals(42.5, transport.positionSeconds, 0.0001)
        assertTrue(transport.isRepeatEnabled)
        assertEquals("00:42.500", transport.formattedTime)
        assertEquals("22.2.50", transport.formattedBarsBeats)
    }

    @Test
    fun parseTrackLine_handlesSpecialCharactersAndUnicodeInName() {
        val line = "TRACK\t5\tGtr \"L/R\" — Café #1 & Synth (日本語)\t4\t1.25\t0.1\t-30\t-40\t0\t0\t3\t0\t0\t0x100aaff"
        val track = ReaperResponseParser.parseTrackLine(line)

        assertNotNull(track)
        assertEquals(5, track!!.index)
        assertEquals("Gtr \"L/R\" — Café #1 & Synth (日本語)", track.name)
        assertTrue(track.flags.hasFx)
        assertEquals(3, track.sendCount)
        assertEquals(0xFF00AAFFL, track.colorArgb)
    }

    @Test
    fun parseTrackLine_handlesMissingAndMalformedFieldsSafely() {
        val shortLine = "TRACK\t7\tBass"
        val track = ReaperResponseParser.parseTrackLine(shortLine)

        assertNotNull(track)
        assertEquals(7, track!!.index)
        assertEquals("Bass", track.name)
        assertEquals(0, track.flags.raw)
        assertEquals(1.0f, track.volume, 0.0001f)
        assertEquals(0.0f, track.pan, 0.0001f)
        assertEquals(-1500f, track.meterPeakTenthsDb, 0.01f)
        assertEquals(0, track.sendCount)
        assertNull(track.colorArgb)

        val malformedLine = "TRACK\t3\tDrums\tNaN\tinvalid\t5.0\tbad\tbad\t\t\t-4\t\t\tzzzzzz"
        val recovered = ReaperResponseParser.parseTrackLine(malformedLine)
        assertNotNull(recovered)
        assertEquals(1.0f, recovered!!.volume, 0.0001f)
        assertEquals(1.0f, recovered.pan, 0.0001f) // coerced into [-1, 1]
        assertEquals(0, recovered.sendCount) // coerced >= 0
        assertNull(recovered.colorArgb)
    }

    @Test
    fun parseTrackLine_emptyMasterNameFallsBackToMaster() {
        val track = ReaperResponseParser.parseTrackLine("TRACK\t0\t\t0\t1.0\t0.0")
        assertNotNull(track)
        assertEquals("MASTER", track!!.name)
    }

    @Test
    fun parseTransportLine_handlesAllPlayStatesAndMissingFields() {
        assertEquals(PlayState.STOPPED, ReaperResponseParser.parseTransportLine("TRANSPORT\t0\t0\t0\t0:00.000\t1.1.00")!!.playState)
        assertEquals(PlayState.PLAYING, ReaperResponseParser.parseTransportLine("TRANSPORT\t1\t10.2\t0\t0:10.200\t5.1.00")!!.playState)
        assertEquals(PlayState.PAUSED, ReaperResponseParser.parseTransportLine("TRANSPORT\t2\t10.2\t1\t0:10.200\t5.1.00")!!.playState)
        assertEquals(PlayState.RECORDING, ReaperResponseParser.parseTransportLine("TRANSPORT\t5\t10.2\t0\t0:10.200\t5.1.00")!!.playState)
        assertEquals(PlayState.RECORD_PAUSED, ReaperResponseParser.parseTransportLine("TRANSPORT\t6\t10.2\t0\t0:10.200\t5.1.00")!!.playState)

        val minimal = ReaperResponseParser.parseTransportLine("TRANSPORT\t1\t65.5")
        assertNotNull(minimal)
        assertEquals(PlayState.PLAYING, minimal!!.playState)
        assertFalse(minimal.isRepeatEnabled)
        assertEquals("01:05.500", minimal.formattedTime)
        assertEquals("1.1.00", minimal.formattedBarsBeats)

        // Verify field [4] (ruler-dependent position_string like bars.beats) is NEVER used for wall-clock Time
        val rulerBars = ReaperResponseParser.parseTransportLine("TRANSPORT\t1\t3661.125\t0\t1201.3.00\t1201.3.00")
        assertNotNull(rulerBars)
        assertEquals("01:01:01.125", rulerBars!!.formattedTime)
        assertEquals("1201.3.00", rulerBars.formattedBarsBeats)

        assertNull(ReaperResponseParser.parseTransportLine("TRANSPORT\tbad"))
    }

    @Test
    fun parseSendResponse_resolvesTargetNamesAndMuteFlags() {
        val body = listOf(
            "SEND\t1\t0\t0\t0.500000\t0.000000\t4",
            "SEND\t1\t1\t8\t1.000000\t-0.500000\t5",
            "SEND\t1\t2\t0\t0.250000\t0.000000\t-1"
        ).joinToString("\n")

        val sends = ReaperResponseParser.parseSendResponse(
            body = body,
            trackNamesByIndex = mapOf(4 to "Plate Reverb", 5 to "Tape Delay")
        )

        assertEquals(3, sends.size)
        assertEquals("Plate Reverb", sends[0].destTrackName)
        assertFalse(sends[0].isMuted)
        assertEquals(0.5f, sends[0].volume, 0.0001f)

        assertEquals("Tape Delay", sends[1].destTrackName)
        assertTrue(sends[1].isMuted)

        assertEquals("Hardware Out", sends[2].destTrackName)
    }

    @Test
    fun parseTrackColor_handlesZeroAndHexVariants() {
        assertNull(ReaperResponseParser.parseTrackColor(null))
        assertNull(ReaperResponseParser.parseTrackColor(""))
        assertNull(ReaperResponseParser.parseTrackColor("0"))
        assertEquals(0xFF112233L, ReaperResponseParser.parseTrackColor("112233"))
        assertEquals(0xFF112233L, ReaperResponseParser.parseTrackColor("#112233"))
        assertEquals(0xFF112233L, ReaperResponseParser.parseTrackColor("0x112233"))
        assertEquals(0xFF112233L, ReaperResponseParser.parseTrackColor("1112233"))
    }

    @Test
    fun parseMarkersAndRegions_handlesEmptyNamesOptionalColorsAndMultipleItems() {
        val body = listOf(
            "MARKER_LIST",
            "MARKER\tChorus 1\t2\t65.500\t0x1ff5500",
            "MARKER\t\t1\t5.042",
            "MARKER\tBridge\t3\t134.385\t0",
            "MARKER_LIST_END",
            "REGION_LIST",
            "REGION\tIntro\t1\t0.000\t16.000\t0x00cc88",
            "REGION\t\t2\t16.000\t48.500",
            "REGION_LIST_END"
        ).joinToString("\r\n")

        val parsed = ReaperResponseParser.parseMarkersAndRegions(body)

        assertEquals(3, parsed.markers.size)
        // Sorted by positionSeconds
        assertEquals(1, parsed.markers[0].id)
        assertEquals("Marker #1", parsed.markers[0].name)
        assertEquals(5.042, parsed.markers[0].positionSeconds, 0.0001)
        assertNull(parsed.markers[0].colorArgb)

        assertEquals(2, parsed.markers[1].id)
        assertEquals("Chorus 1", parsed.markers[1].name)
        assertEquals(0xFFFF5500L, parsed.markers[1].colorArgb)

        assertEquals(3, parsed.markers[2].id)
        assertEquals("Bridge", parsed.markers[2].name)
        assertNull(parsed.markers[2].colorArgb)

        assertEquals(2, parsed.regions.size)
        assertEquals("Intro", parsed.regions[0].name)
        assertEquals(0.0, parsed.regions[0].startSeconds, 0.0001)
        assertEquals(16.0, parsed.regions[0].endSeconds, 0.0001)
        assertEquals(0xFF00CC88L, parsed.regions[0].colorArgb)

        assertEquals("Region #2", parsed.regions[1].name)
        assertEquals(16.0, parsed.regions[1].startSeconds, 0.0001)
        assertEquals(48.5, parsed.regions[1].endSeconds, 0.0001)
        assertNull(parsed.regions[1].colorArgb)
    }

    @Test
    fun parseBridgeStateAndFxList_parsesExtStateResponsesCleanly() {
        val stateBody = "EXTSTATE\tReaMix\tstate\tstatus=online;bpm=124.50;ts_num=3;ts_den=4;hb=987654"
        val bridgeState = ReaperResponseParser.parseBridgeState(stateBody)
        assertTrue(bridgeState.isOnline)
        assertNull(bridgeState.version)
        assertTrue(bridgeState.isOutdated) // Missing "v" triggers outdated bridge warning
        assertEquals(124.5, bridgeState.bpm!!, 0.001)
        assertEquals(3, bridgeState.timeSigNum)
        assertEquals(4, bridgeState.timeSigDen)
        assertEquals(987654L, bridgeState.heartbeat)

        // v2.11 JSON state format passes minimum version check
        val jsonStateV211 = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.11","bpm":120.00,"ts_num":4,"ts_den":4,"gao":-1,"am":[0,1,2],"tc":["","#FF0000","#00FF00"],"met":true,"pre":true,"rm":1,"tk":3,"hb":555000}"""
        val v211State = ReaperResponseParser.parseBridgeState(jsonStateV211)
        assertTrue(v211State.isOnline)
        assertEquals("2.11", v211State.version)
        assertFalse(v211State.isOutdated)
        assertEquals(120.0, v211State.bpm!!, 0.001)
        assertEquals(3, v211State.trackAutomationModes.size)
        assertEquals(3, v211State.trackColors.size)
        assertEquals(true, v211State.isMetronomeOn)
        assertTrue(v211State.isPreRollRecOn)
        assertEquals(3, v211State.sessionTakeNumber)

        // Older v2.10 JSON state triggers outdated warning
        val jsonStateV210 = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.10","bpm":120.00,"ts_num":4,"ts_den":4,"hb":555001}"""
        val v210State = ReaperResponseParser.parseBridgeState(jsonStateV210)
        assertTrue(v210State.isOnline)
        assertEquals("2.10", v210State.version)
        assertTrue(v210State.isOutdated)

        val offlineBody = "EXTSTATE\tReaMix\tstate\tstatus=offline"
        assertFalse(ReaperResponseParser.parseBridgeState(offlineBody).isOnline)
        assertFalse(ReaperResponseParser.parseBridgeState("").isOnline)

        val fxBody = "EXTSTATE\tReaMix\tfx_list\t2|3|0~1~VST: ReaEQ (Cockos);1~0~VST3: Pro-Q 3;2~1~JS: Saturation"
        val fxPair = ReaperResponseParser.parseBridgeFxList(fxBody)
        assertNotNull(fxPair)
        assertEquals(2, fxPair!!.first)
        assertEquals(3, fxPair.second.size)
        assertEquals("VST: ReaEQ (Cockos)", fxPair.second[0].name)
        assertTrue(fxPair.second[0].isEnabled)
        assertEquals("VST3: Pro-Q 3", fxPair.second[1].name)
        assertFalse(fxPair.second[1].isEnabled)
        assertEquals("JS: Saturation", fxPair.second[2].name)
        assertTrue(fxPair.second[2].isEnabled)

        val emptyFxBody = "EXTSTATE\tReaMix\tfx_list\t5|0|"
        val emptyFx = ReaperResponseParser.parseBridgeFxList(emptyFxBody)
        assertNotNull(emptyFx)
        assertEquals(5, emptyFx!!.first)
        assertTrue(emptyFx.second.isEmpty())
    }
}
