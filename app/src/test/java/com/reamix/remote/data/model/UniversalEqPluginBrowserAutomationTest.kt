package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UniversalEqPluginBrowserAutomationTest {

    // --- 1. Universal Third-Party EQ Parsing (FabFilter Pro-Q 4 style) ---

    @Test
    fun parseProQ4UniversalEqJson_extractsActiveSlotsShapesAndQMode() {
        val raw = """EXTSTATE	ReaMix	fx_info	{"ti":2,"fi":0,"n":"VST3: Pro-Q 4 (FabFilter)","en":true,"pr":"Vocal Polish","pc":384,"pg":0,"ps":32,"ts":1730001122,"seq":"77","params":[],"bands":[],"eq":{"engine":"generic_eq","qMode":"q","minFreqHz":10.0,"maxFreqHz":30000.0,"minGainDb":-30.0,"maxGainDb":30.0,"canAddBand":true,"canDeleteBand":true,"maxBands":24,"bands":[{"idx":0,"slot":1,"enabled":true,"typeName":"high_pass","rawTypeLabel":"Low Cut","shapeOptions":[{"label":"Bell","typeName":"band","norm":0.0},{"label":"Low Shelf","typeName":"low_shelf","norm":0.125},{"label":"Low Cut","typeName":"high_pass","norm":0.25},{"label":"High Shelf","typeName":"high_shelf","norm":0.375},{"label":"High Cut","typeName":"low_pass","norm":0.5},{"label":"Notch","typeName":"notch","norm":0.625},{"label":"Band Pass","typeName":"band_pass","norm":0.75},{"label":"Tilt Shelf","typeName":"tilt_shelf","norm":0.875}],"freqHz":85.0,"gainDb":0.0,"qOrBw":0.71,"freqParam":3,"gainParam":4,"qParam":6,"enableParam":1,"usedParam":0,"shapeParam":7,"freqFmt":"85.0 Hz","gainFmt":"0.00 dB","qFmt":"0.71","freqNorm":0.26,"gainNorm":0.5,"qNorm":0.42},{"idx":1,"slot":4,"enabled":true,"typeName":"band","rawTypeLabel":"Bell","shapeOptions":[{"label":"Bell","typeName":"band","norm":0.0},{"label":"Tilt Shelf","typeName":"tilt_shelf","norm":0.875}],"freqHz":2800.0,"gainDb":4.5,"qOrBw":1.85,"freqParam":42,"gainParam":43,"qParam":45,"enableParam":40,"usedParam":39,"shapeParam":46,"freqFmt":"2.80 kHz","gainFmt":"+4.50 dB","qFmt":"1.85","freqNorm":0.68,"gainNorm":0.575,"qNorm":0.61}]}}"""

        val fxInfo = ReaperResponseParser.parseFxPluginInfo(raw)
        assertNotNull(fxInfo)
        fxInfo!!

        assertFalse(fxInfo.isReaEq)
        assertTrue(fxInfo.hasUnifiedEq)
        val eq = fxInfo.eqInfo!!
        assertEquals(EqEngine.GENERIC_EQ, eq.engine)
        assertEquals(EqQMode.Q, eq.qMode)
        assertEquals(-30.0, eq.minGainDb, 0.01)
        assertEquals(30.0, eq.maxGainDb, 0.01)
        assertTrue(eq.canAddBand)
        assertTrue(eq.canDeleteBand)
        assertEquals(24, eq.maxBands)
        assertEquals(2, eq.bands.size)

        val mapped = EqBandMapper.extractBands(fxInfo)
        assertEquals(2, mapped.size)

        val b1 = mapped[0]
        assertEquals(1, b1.slot)
        assertEquals(EqFilterType.HIGH_PASS, b1.filterType)
        assertEquals("Low Cut", b1.rawTypeLabel)
        assertEquals(EqQMode.Q, b1.qMode)
        assertEquals(85.0, b1.freqHz, 0.01)
        assertEquals(0.71, b1.qOrBw, 0.01)
        assertEquals(8, b1.shapeOptions.size)
        assertEquals(EqFilterType.TILT_SHELF, b1.shapeOptions.last().filterType)

        val b4 = mapped[1]
        assertEquals(4, b4.slot)
        assertEquals(EqFilterType.BAND, b4.filterType)
        assertEquals("Bell", b4.rawTypeLabel)
        assertEquals(2800.0, b4.freqHz, 0.01)
        assertEquals(4.5, b4.gainDb, 0.01)
        assertEquals(1.85, b4.qOrBw, 0.01)
        assertEquals(-30.0, b4.gainMinDb, 0.01)
        assertEquals(30.0, b4.gainMaxDb, 0.01)
    }

    @Test
    fun parseEmptyProQ4UniversalEq_keepsEqViewOpenWithZeroBands() {
        val raw = """EXTSTATE	ReaMix	fx_info	{"ti":1,"fi":0,"n":"VST3: Pro-Q 4 (FabFilter)","en":true,"pr":"","pc":384,"pg":0,"ps":32,"ts":1730001199,"params":[],"bands":[],"eq":{"engine":"generic_eq","qMode":"q","minFreqHz":10.0,"maxFreqHz":30000.0,"minGainDb":-30.0,"maxGainDb":30.0,"canAddBand":true,"canDeleteBand":false,"maxBands":24,"bands":[]}}"""

        val fxInfo = ReaperResponseParser.parseFxPluginInfo(raw)
        assertNotNull(fxInfo)
        assertTrue(fxInfo!!.hasUnifiedEq)
        assertTrue(EqBandMapper.extractBands(fxInfo).isEmpty())
        assertTrue(fxInfo.eqInfo!!.canAddBand)
        assertFalse(fxInfo.eqInfo!!.canDeleteBand)
    }

    @Test
    fun parseUniversalEqBandAck_andCommandSerialization() {
        val ackRaw = """EXTSTATE	ReaMix	fx_param_ack	{"ti":2,"fi":0,"bi":1,"slot":4,"freqHz":3200.0,"gainDb":3.5,"qOrBw":2.1,"bwOct":2.1,"ff":"3.20 kHz","gf":"+3.50 dB","qf":"2.10","typeName":"band","rawTypeLabel":"Bell","enabled":true,"ts":1730002222,"seq":"91"}"""
        val ack = ReaperResponseParser.parseReaEqBandAck(ackRaw)
        assertNotNull(ack)
        ack!!
        assertEquals(2, ack.trackIndex)
        assertEquals(4, ack.slot)
        assertEquals(3200.0, ack.freqHz, 0.01)
        assertEquals(3.5, ack.gainDb, 0.01)
        assertEquals(2.1, ack.qOrBw, 0.01)
        assertEquals("2.10", ack.bwFormatted)
        assertEquals("band", ack.typeName)
        assertEquals(true, ack.isEnabled)
        assertEquals(91L, ack.seqTag)

        assertEquals(
            "42|SET_EQ_BAND|2|0|4|1500.00|3.50|1.410|-|-",
            BridgeCommandBuilder.setEqBand(42L, 2, 0, 4, freqHz = 1500.0, gainDb = 3.5, qOrBw = 1.41)
        )
        assertEquals(
            "43|ADD_EQ_BAND|2|0|band|1000.00",
            BridgeCommandBuilder.addEqBand(43L, 2, 0, EqFilterType.BAND, 1000.0)
        )
        assertEquals(
            "44|DELETE_EQ_BAND|2|0|4",
            BridgeCommandBuilder.deleteEqBand(44L, 2, 0, 4)
        )
        assertEquals(
            "45|RESET_EQ_BAND|2|0|4",
            BridgeCommandBuilder.resetEqBand(45L, 2, 0, 4)
        )
    }

    // --- 2. Q-Factor Biquad Frequency Response Math (Pro-Q 4 / Generic EQs) ---

    private fun qBand(
        type: EqFilterType,
        freqHz: Double,
        gainDb: Double,
        q: Double,
        enabled: Boolean = true
    ): MappedEqBand = MappedEqBand(
        bandIndex = 0,
        slot = 1,
        freqParamIndex = 0,
        gainParamIndex = 1,
        bwParamIndex = 2,
        filterType = type,
        isEnabled = enabled,
        freqHz = freqHz,
        gainDb = gainDb,
        bandwidthOctaves = q,
        qMode = EqQMode.Q,
        freqNormalized = 0.5f,
        gainNormalized = 0.5f,
        bwNormalized = 0.5f,
        freqFormatted = EqMath.formatFreqHz(freqHz),
        gainFormatted = EqMath.formatGainDb(gainDb),
        bwFormatted = EqMath.formatQFactor(q),
        isReaEq = false,
        colorArgb = EqMath.BAND_COLORS[0]
    )

    @Test
    fun qModeBellBiquad_matchesGainAndBandwidthPrecision() {
        val bell = qBand(EqFilterType.BAND, freqHz = 1000.0, gainDb = 6.0, q = 1.41)
        assertEquals(6.0, EqMath.evaluateBandResponseDb(bell, 1000.0), 0.1)
        assertTrue(abs(EqMath.evaluateBandResponseDb(bell, 20.0)) < 0.15)
        assertTrue(abs(EqMath.evaluateBandResponseDb(bell, 20_000.0)) < 0.25)

        // Higher Q must be narrower than lower Q at 1500 Hz
        val narrowBell = qBand(EqFilterType.BAND, freqHz = 1000.0, gainDb = 6.0, q = 6.0)
        assertTrue(
            EqMath.evaluateBandResponseDb(narrowBell, 1500.0) <
                EqMath.evaluateBandResponseDb(bell, 1500.0)
        )

        // Zero gain is flat 0 dB
        val flat = qBand(EqFilterType.BAND, freqHz = 1000.0, gainDb = 0.0, q = 1.41)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(flat, 1000.0), 0.01)

        // Disabled band returns exact 0 dB
        val disabled = bell.copy(isEnabled = false)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(disabled, 1000.0), 0.0001)
    }

    @Test
    fun qModeShelves_remainStrictlyMonotonicWithoutRinging() {
        val lowShelf = qBand(EqFilterType.LOW_SHELF, freqHz = 80.0, gainDb = 6.0, q = 0.71)
        val atCorner = EqMath.evaluateBandResponseDb(lowShelf, 80.0)
        assertEquals(3.0, atCorner, 0.35)
        assertTrue(EqMath.evaluateBandResponseDb(lowShelf, 20.0) > 5.4)

        // Verify strictly monotonic in [0.0, +6.05 dB] with zero negative undershoot
        for (i in 0..200) {
            val f = EqMath.normalizedXToFreq(i / 200f)
            val db = EqMath.evaluateBandResponseDb(lowShelf, f)
            assertTrue("Low shelf dipped below 0 dB at $f Hz: $db", db >= -0.02)
            assertTrue("Low shelf overshot +6 dB at $f Hz: $db", db <= 6.05)
        }

        val highShelf = qBand(EqFilterType.HIGH_SHELF, freqHz = 8000.0, gainDb = -4.0, q = 0.71)
        for (i in 0..200) {
            val f = EqMath.normalizedXToFreq(i / 200f)
            val db = EqMath.evaluateBandResponseDb(highShelf, f)
            assertTrue("High shelf overshot above 0 dB at $f Hz: $db", db <= 0.02)
            assertTrue("High shelf undershot below -4 dB at $f Hz: $db", db >= -4.05)
        }
    }

    @Test
    fun qModeCutsAndTiltShelf_behaveAccurately() {
        val lowCut = qBand(EqFilterType.HIGH_PASS, freqHz = 100.0, gainDb = 0.0, q = 0.707)
        assertEquals(-3.0, EqMath.evaluateBandResponseDb(lowCut, 100.0), 0.25)
        assertTrue(EqMath.evaluateBandResponseDb(lowCut, 25.0) < -20.0)
        assertTrue(abs(EqMath.evaluateBandResponseDb(lowCut, 5000.0)) < 0.1)

        val highCut = qBand(EqFilterType.LOW_PASS, freqHz = 4000.0, gainDb = 0.0, q = 0.707)
        assertEquals(-3.0, EqMath.evaluateBandResponseDb(highCut, 4000.0), 0.35)
        assertTrue(EqMath.evaluateBandResponseDb(highCut, 16_000.0) < -20.0)
        assertTrue(abs(EqMath.evaluateBandResponseDb(highCut, 200.0)) < 0.1)

        val tilt = qBand(EqFilterType.TILT_SHELF, freqHz = 1000.0, gainDb = 6.0, q = 0.71)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(tilt, 1000.0), 0.25)
        assertTrue(EqMath.evaluateBandResponseDb(tilt, 40.0) < -2.5)
        assertTrue(EqMath.evaluateBandResponseDb(tilt, 16_000.0) > 2.5)

        // Gain scale cycling & Q slider log round-trip
        assertEquals(18.0, EqMath.nextGainScale(12.0), 0.001)
        assertEquals(30.0, EqMath.nextGainScale(18.0), 0.001)
        assertEquals(12.0, EqMath.nextGainScale(30.0), 0.001)

        for (q in listOf(0.1, 0.71, 1.41, 4.0, 12.0, 18.0)) {
            val pos = EqMath.qToSliderPos(q)
            val roundTrip = EqMath.sliderPosToQ(pos)
            assertEquals(q, roundTrip, q * 0.02)
        }
    }

    // --- 3. Automatic Installed Plugin Browser Parsing & Pagination ---

    @Test
    fun parseInstalledFxPage_parsesCatalogPaginationFormatsAndAddFxAck() {
        val raw = """EXTSTATE	ReaMix	installed_fx	{"ts":1730003333,"seq":"120","total":65,"catalogTotal":142,"page":0,"hasMore":true,"formats":["VST3","VST","JS","CLAP"],"items":[{"id":"VST3: Pro-Q 4 (FabFilter)","n":"Pro-Q 4","v":"FabFilter","t":"VST3"},{"id":"VST: ReaComp (Cockos)","n":"ReaComp","v":"Cockos","t":"VST"},{"id":"JS: Saturation","n":"Saturation","v":"","t":"JS"}]}"""

        val page = ReaperResponseParser.parseInstalledFxPage(raw)
        assertNotNull(page)
        page!!

        assertEquals(120L, page.seqTag)
        assertEquals(65, page.total)
        assertEquals(142, page.catalogTotal)
        assertEquals(0, page.page)
        assertTrue(page.hasMore)
        assertEquals(listOf("VST3", "VST", "JS", "CLAP"), page.formats)
        assertEquals(3, page.items.size)

        assertEquals("VST3: Pro-Q 4 (FabFilter)", page.items[0].id)
        assertEquals("Pro-Q 4", page.items[0].name)
        assertEquals("VST3", page.items[0].format)
        assertEquals("FabFilter", page.items[0].vendor)

        // Second (final) page hasMore == false
        val page2Raw = """{"ts":1730003334,"seq":"121","total":65,"catalogTotal":142,"page":1,"hasMore":false,"formats":["VST3"],"items":[]}"""
        val page2 = ReaperResponseParser.parseInstalledFxPage(page2Raw)!!
        assertFalse(page2.hasMore)

        // Upgraded ADD_FX cmd_result with fxIdx & sanitized display name (no prefix/path/vendor)
        val addResRaw = """EXTSTATE	ReaMix	cmd_result	{"seq":125,"ok":true,"fxIdx":2,"name":"VST3: Pro-Q 4 (FabFilter)","ts":1730003340}"""
        val addRes = ReaperResponseParser.parseBridgeCmdResult(addResRaw)
        assertNotNull(addRes)
        assertTrue(addRes!!.ok)
        assertEquals(2, addRes.addedFxIndex)
        assertEquals("Pro-Q 4", addRes.addedFxName)

        // Command builder sanitization
        assertEquals(
            "130|LIST_INSTALLED_FX|Pro-Q|VST3|0|50|1",
            BridgeCommandBuilder.listInstalledFx(130L, query = "Pro-Q|\n", formatFilter = "vst3", page = 0, pageSize = 50, forceRefresh = true)
        )
    }

    // --- 4. Track & Global Automation Modes ---

    @Test
    fun parseBridgeState_decodesTrackAndGlobalAutomationModesAndCommands() {
        val raw = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.10","bpm":128.00,"ts_num":4,"ts_den":4,"gao":2,"am":[0,1,2,3,4,5],"tc":["","#FF0000"],"hb":999111}"""
        val state = ReaperResponseParser.parseBridgeState(raw)

        assertTrue(state.isOnline)
        assertFalse(state.isOutdated)
        assertEquals(GlobalAutomationOverride.TOUCH, state.globalAutomationOverride)
        assertTrue(state.globalAutomationOverride.isOverrideActive)

        assertEquals(TrackAutomationMode.TRIM_READ, state.trackAutomationModes[0])
        assertEquals(TrackAutomationMode.READ, state.trackAutomationModes[1])
        assertEquals(TrackAutomationMode.TOUCH, state.trackAutomationModes[2])
        assertEquals(TrackAutomationMode.WRITE, state.trackAutomationModes[3])
        assertEquals(TrackAutomationMode.LATCH, state.trackAutomationModes[4])
        assertEquals(TrackAutomationMode.LATCH_PREVIEW, state.trackAutomationModes[5])

        assertEquals(GlobalAutomationOverride.OFF, GlobalAutomationOverride.fromCode(-1))
        assertFalse(GlobalAutomationOverride.OFF.isOverrideActive)
        assertEquals(GlobalAutomationOverride.BYPASS_ALL, GlobalAutomationOverride.fromCode(6))
        assertEquals(TrackAutomationMode.TRIM_READ, TrackAutomationMode.fromCode(99))

        assertEquals("200|SET_AUTOMODE|3|2", BridgeCommandBuilder.setTrackAutomationMode(200L, 3, TrackAutomationMode.TOUCH))
        assertEquals("201|SET_GLOBAL_AUTOMODE|-1", BridgeCommandBuilder.setGlobalAutomationOverride(201L, GlobalAutomationOverride.OFF))
        assertEquals("202|SET_GLOBAL_AUTOMODE|6", BridgeCommandBuilder.setGlobalAutomationOverride(202L, GlobalAutomationOverride.BYPASS_ALL))
    }
}
