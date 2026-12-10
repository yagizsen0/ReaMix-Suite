package com.reamix.remote.data.parser

import com.reamix.remote.data.model.BridgeCommandBuilder
import com.reamix.remote.data.model.EqFilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TimelineAndFxParserTest {

    @Test
    fun parseTimelineData_parsesTracksItemsLoopRangeAndEscapedNames() {
        val json = """{"ts":554433,"len":142.5,"ls":16.0,"le":32.5,"tr":false,"tracks":[{"i":1,"n":"Lead \"Vox\"","c":"#E53935","items":[{"p":4.0,"l":12.5,"m":false,"c":"","n":"Take 1\\Main.wav"},{"p":20.0,"l":8.0,"m":true,"c":"#00ACC1","n":"Muted\tClip"}]},{"i":2,"n":"Bass","c":"","items":[]}]}"""
        val extState = "EXTSTATE\tReaMix\ttimeline_data\t$json"

        val data = ReaperResponseParser.parseTimelineData(extState)
        assertNotNull(data)
        assertEquals(554433L, data!!.timestampMs)
        assertEquals(142.5, data.projectLengthSeconds, 0.001)
        assertEquals(16.0, data.loopStartSeconds, 0.001)
        assertEquals(32.5, data.loopEndSeconds, 0.001)
        assertTrue(data.hasLoopRange)
        assertFalse(data.isTruncated)
        assertEquals(2, data.tracks.size)

        val t1 = data.tracks[0]
        assertEquals(1, t1.trackIndex)
        assertEquals("Lead \"Vox\"", t1.name)
        assertEquals(0xFFE53935L, t1.colorArgb)
        assertEquals(2, t1.items.size)

        assertEquals(4.0, t1.items[0].positionSeconds, 0.001)
        assertEquals(12.5, t1.items[0].lengthSeconds, 0.001)
        assertEquals(16.5, t1.items[0].endSeconds, 0.001)
        assertFalse(t1.items[0].isMuted)
        assertEquals("Take 1\\Main.wav", t1.items[0].name)

        assertTrue(t1.items[1].isMuted)
        assertEquals(0xFF00ACC1L, t1.items[1].colorArgb)
        assertEquals("Muted\tClip", t1.items[1].name)

        assertEquals(0, data.tracks[1].items.size)
    }

    @Test
    fun parseTimelineData_handlesEmptyProjectSafely() {
        val emptyJson = """{"ts":100,"len":0.0,"ls":0.0,"le":0.0,"tr":false,"tracks":[]}"""
        val data = ReaperResponseParser.parseTimelineData(emptyJson)
        assertNotNull(data)
        assertEquals(0.0, data!!.projectLengthSeconds, 0.001)
        assertFalse(data.hasLoopRange)
        assertTrue(data.tracks.isEmpty())

        assertNull(ReaperResponseParser.parseTimelineData("not json"))
    }

    @Test
    fun parseFxPluginInfo_parsesReaEqBandsWetParamAndPagination() {
        val json = """{"ts":9001,"seq":"42","ti":2,"fi":0,"n":"VST: ReaEQ (Cockos)","en":true,"pr":"Vocal Air","pc":15,"pg":0,"ps":32,"wet":{"i":13,"n":"Wet","v":0.85,"f":"85%"},"params":[{"i":0,"n":"1-Freq (Low Shelf)","v":0.25,"f":"61.5 Hz"},{"i":1,"n":"1-Gain (Low Shelf)","v":1.00,"f":"+12.0 dB"},{"i":2,"n":"1-BW (Low Shelf)","v":0.20,"f":"0.80 oct"},{"i":3,"n":"2-Freq (Band)","v":0.55,"f":"1.24 kHz"},{"i":4,"n":"2-Gain (Band)","v":0.25,"f":"0.0 dB"},{"i":5,"n":"2-BW (Band)","v":0.30,"f":"1.20 oct"}],"bands":[{"b":0,"t":0,"tn":"low_shelf","e":true},{"b":1,"t":8,"tn":"band","e":false}],"reaeq":{"bandCount":2,"logScale":false,"bands":[{"idx":0,"type":0,"typeName":"low_shelf","enabled":true,"freqParam":0,"gainParam":1,"bwParam":2,"freqHz":61.5,"gainDb":12.0,"gainRaw":3.98107,"gainMinDb":-90.0,"gainMaxDb":12.04,"bwOct":0.80,"freqNorm":0.10,"gainNorm":1.0,"bwNorm":0.20,"gainMinRaw":0.0,"gainMaxRaw":4.0},{"idx":1,"type":8,"typeName":"band","enabled":false,"freqParam":3,"gainParam":4,"bwParam":5,"freqHz":1240.0,"gainDb":0.0,"gainRaw":1.0,"gainMinDb":-90.0,"gainMaxDb":12.04,"bwOct":1.20,"freqNorm":0.55,"gainNorm":0.25,"bwNorm":0.30,"gainMinRaw":0.0,"gainMaxRaw":4.0}]},"err":null}"""
        val extState = "EXTSTATE\tReaMix\tfx_info\t$json"

        val info = ReaperResponseParser.parseFxPluginInfo(extState)
        assertNotNull(info)
        assertEquals(2, info!!.trackIndex)
        assertEquals(0, info.fxIndex)
        assertEquals(42L, info.seqTag)
        assertEquals("VST: ReaEQ (Cockos)", info.name)
        assertTrue(info.isReaEq)
        assertTrue(info.isEnabled)
        assertEquals("Vocal Air", info.presetName)
        assertEquals(15, info.totalParamCount)
        assertNotNull(info.wetParam)
        assertEquals(13, info.wetParam!!.index)
        assertEquals(0.85f, info.wetParam!!.normalizedValue, 0.001f)
        assertEquals(6, info.parameters.size)
        assertEquals(2, info.reaEqBands.size)
        assertEquals(EqFilterType.LOW_SHELF, info.reaEqBands[0].filterType)
        assertTrue(info.reaEqBands[0].isEnabled)
        assertEquals(EqFilterType.BAND, info.reaEqBands[1].filterType)
        assertFalse(info.reaEqBands[1].isEnabled)

        // Calibrated ReaEQ v3.1 object with canonical typeName and exact gainDb from rawGain
        assertNotNull(info.reaEqInfo)
        assertEquals(2, info.reaEqInfo!!.bandCount)
        assertFalse(info.reaEqInfo!!.logScale)
        assertEquals(EqFilterType.LOW_SHELF, info.reaEqInfo!!.bands[0].filterType)
        assertEquals(12.0, info.reaEqInfo!!.bands[0].gainDb, 0.01)
        assertEquals(3.98107, info.reaEqInfo!!.bands[0].gainRaw, 0.001)
        assertEquals(0.80, info.reaEqInfo!!.bands[0].bwOct, 0.001)
        assertEquals(EqFilterType.BAND, info.reaEqInfo!!.bands[1].filterType)

        assertNull(ReaperResponseParser.parseFxPluginInfo("""{"error":"FX not found"}"""))
    }

    @Test
    fun parseFxParamAck_parsesNormalizedAndFormattedUnits() {
        val ext = """EXTSTATE	ReaMix	fx_param_ack	{"ts":123,"ti":1,"fi":2,"pi":4,"v":0.625000,"f":"1.24 kHz"}"""
        val ack = ReaperResponseParser.parseFxParamAck(ext)
        assertNotNull(ack)
        assertEquals(1, ack!!.trackIndex)
        assertEquals(2, ack.fxIndex)
        assertEquals(4, ack.paramIndex)
        assertEquals(0.625f, ack.normalizedValue, 0.0001f)
        assertEquals("1.24 kHz", ack.formattedValue)
    }

    @Test
    fun simpleJsonParser_singleLineEscapingAndUnescapingSafety() {
        val nasty = "Line1\nLine2\r\nTab\t\"Quote\"\\Backslash"
        val escaped = SimpleJsonParser.escapeSingleLine(nasty)
        assertFalse(escaped.contains('\n'))
        assertFalse(escaped.contains('\r'))
        assertFalse(escaped.contains('\t'))

        val wrappedJson = """{"text":"$escaped"}"""
        val parsed = SimpleJsonParser.parseObject(wrappedJson)
        assertNotNull(parsed)
        assertEquals(nasty, parsed!!["text"])
    }

    @Test
    fun bridgeCommandBuilder_v2CommandsSerializeCleanlyUnderNonUsLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("1|GET_TIMELINE", BridgeCommandBuilder.getTimeline(1L))
            assertEquals("2|SET_LOOP|4.2500|16.7500", BridgeCommandBuilder.setLoop(2L, 4.25, 16.75))
            assertEquals("3|CLEAR_LOOP", BridgeCommandBuilder.clearLoop(3L))
            assertEquals("4|GET_FX_INFO|2|1|0|32", BridgeCommandBuilder.getFxInfo(4L, 2, 1, 0, 32))
            assertEquals("5|SET_FX_PARAM|2|1|4|0.500000", BridgeCommandBuilder.setFxParam(5L, 2, 1, 4, 0.5f))
            assertEquals("6|SET_FX_CONFIG|2|1|BANDENABLED0|0", BridgeCommandBuilder.setFxConfig(6L, 2, 1, "BANDENABLED0", "0"))
            assertEquals("7|FX_PRESET|2|1|-1", BridgeCommandBuilder.navigateFxPreset(7L, 2, 1, -1))
            assertEquals("8|SET_REAEQ_BAND|1|0|0|100.00|-6.10|0.800", BridgeCommandBuilder.setReaEqBand(8L, 1, 0, 0, 100.0, -6.1, 0.8))
            assertEquals("9|SET_REAEQ_BAND|1|0|2|1200.00|-|-", BridgeCommandBuilder.setReaEqBand(9L, 1, 0, 2, freqHz = 1200.0))
            assertEquals("10|ADD_REAEQ_BAND|1|0|band|1000.00", BridgeCommandBuilder.addReaEqBand(10L, 1, 0, EqFilterType.BAND, 1000.0))
            assertEquals("11|DELETE_REAEQ_BAND|1|0|3", BridgeCommandBuilder.deleteReaEqBand(11L, 1, 0, 3))
            assertEquals("12|RESET_REAEQ_BAND|1|0|0", BridgeCommandBuilder.resetReaEqBand(12L, 1, 0, 0))
            assertEquals("13|SET_REAEQ_BANDTYPE|1|0|2|low_shelf", BridgeCommandBuilder.setReaEqBandType(13L, 1, 0, 2, EqFilterType.LOW_SHELF))
        } finally {
            Locale.setDefault(original)
        }

        val bandAckExt = """EXTSTATE	ReaMix	fx_param_ack	{"ts":500,"seq":"8","ti":1,"fi":0,"bi":0,"freqHz":100.0,"gainDb":-6.1,"gainRaw":0.49545,"bwOct":0.8,"ff":"100.0 Hz","gf":"-6.1 dB","bf":"0.80 oct"}"""
        val bandAck = ReaperResponseParser.parseReaEqBandAck(bandAckExt)
        assertNotNull(bandAck)
        assertEquals(8L, bandAck!!.seqTag)
        assertEquals(100.0, bandAck.freqHz, 0.01)
        assertEquals(-6.1, bandAck.gainDb, 0.01)
        assertEquals(0.49545, bandAck.gainRaw, 0.001)
        assertEquals(0.8, bandAck.bwOct, 0.01)

        val cmdErrExt = """EXTSTATE	ReaMix	cmd_result	{"seq":"11","ok":false,"err":"Cannot delete the last remaining EQ band.","ts":600}"""
        val cmdRes = ReaperResponseParser.parseBridgeCmdResult(cmdErrExt)
        assertNotNull(cmdRes)
        assertEquals(11L, cmdRes!!.seqTag)
        assertFalse(cmdRes.ok)
        assertEquals("Cannot delete the last remaining EQ band.", cmdRes.errorMessage)
    }
}
