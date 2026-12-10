package com.reamix.remote.data.model

import com.reamix.remote.data.network.UsbNetworkDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqMathTest {

    @Test
    fun frequencyAndGainAxes_roundTripAccuratelyAcross20To24000HzAndBothScales() {
        val testFreqs = listOf(20.0, 100.0, 440.0, 1000.0, 5000.0, 20000.0, 24000.0)
        for (f in testFreqs) {
            val nx = EqMath.freqToNormalizedX(f)
            val back = EqMath.normalizedXToFreq(nx)
            assertEquals("Freq round-trip failed for $f Hz", f, back, f * 0.005)
        }

        // Default ±12 dB scale and extended ±24 dB scale
        for (scale in listOf(12.0, 24.0)) {
            assertEquals(0.5f, EqMath.gainDbToNormalizedY(0.0, scale), 0.0001f)
            assertEquals(0.0f, EqMath.gainDbToNormalizedY(scale, scale), 0.0001f)
            assertEquals(1.0f, EqMath.gainDbToNormalizedY(-scale, scale), 0.0001f)
            val back = EqMath.normalizedYToGainDb(EqMath.gainDbToNormalizedY(-6.1, scale), scale)
            assertEquals(-6.1, back, 0.02)
        }
    }

    @Test
    fun reaEqConversions_gainLinearFreqLogAndNonLogAndBandwidth() {
        // Linear amplitude Gain (dB <-> raw linear)
        assertEquals(0.0, EqMath.gainDbToReaEqRawLinear(-90.0), 0.0001)
        assertEquals(1.0, EqMath.gainDbToReaEqRawLinear(0.0), 0.0001)
        assertEquals(0.49545, EqMath.gainDbToReaEqRawLinear(-6.1), 0.001)
        assertEquals(2.0, EqMath.gainDbToReaEqRawLinear(6.0206), 0.002)
        assertEquals(4.0, EqMath.gainDbToReaEqRawLinear(12.0412), 0.002)
        assertEquals(-6.1, EqMath.reaEqRawLinearToGainDb(EqMath.gainDbToReaEqRawLinear(-6.1)), 0.01)

        // Frequency conversion round-trip with logScale = true AND logScale = false
        val freqs = listOf(20.0, 80.0, 100.0, 500.0, 1000.0, 4500.0, 16000.0, 24000.0)
        for (logScale in listOf(true, false)) {
            for (hz in freqs) {
                val norm = EqMath.reaEqFreqHzToNorm(hz, logScale)
                val backHz = EqMath.reaEqNormToFreqHz(norm, logScale)
                assertEquals("ReaEQ freq round-trip failed (log=$logScale, hz=$hz)", hz, backHz, hz * 0.005 + 0.2)
            }
        }

        // Octave bandwidth math
        for (oct in listOf(0.05, 0.5, 0.8, 1.0, 2.0, 4.0)) {
            val norm = EqMath.octavesToReaEqNorm(oct)
            assertEquals(oct, EqMath.reaEqNormToOctaves(norm), 0.005)
        }
        assertEquals(1.414, EqMath.octavesToQ(1.0), 0.02)
    }

    @Test
    fun biquadFilterResponse_lowShelfAtMinus6Point1DbDisabledAndHpLpSlopes() {
        // Low Shelf at -6.1 dB, 100 Hz, 0.80 oct
        val lowShelf = MappedEqBand(
            bandIndex = 0,
            freqParamIndex = 0,
            gainParamIndex = 1,
            bwParamIndex = 2,
            filterType = EqFilterType.LOW_SHELF,
            isEnabled = true,
            freqHz = 100.0,
            gainDb = -6.1,
            bandwidthOctaves = 0.80,
            freqNormalized = 0.25f,
            gainNormalized = 0.124f,
            bwNormalized = 0.20f,
            freqFormatted = "100.0 Hz",
            gainFormatted = "-6.1 dB",
            bwFormatted = "0.80 oct",
            isReaEq = true,
            colorArgb = 0xFF00E5FFL
        )
        // Deep passband (20 Hz) should approach -6.1 dB; midpoint (100 Hz) ≈ -3.05 dB; high stopband (10 kHz) ≈ 0.0 dB
        assertEquals(-6.1, EqMath.evaluateBandResponseDb(lowShelf, 15.0), 0.35)
        assertEquals(-3.05, EqMath.evaluateBandResponseDb(lowShelf, 100.0), 0.25)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(lowShelf, 10000.0), 0.1)

        // Disabled band must be excluded completely (0.0 dB everywhere)
        val disabled = lowShelf.copy(isEnabled = false)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(disabled, 20.0), 0.0001)
        assertEquals(0.0, EqMath.computeCombinedResponseDb(listOf(disabled), 20.0), 0.0001)

        // Peak boost at 1 kHz (+6.0 dB)
        val peak = lowShelf.copy(filterType = EqFilterType.BAND, freqHz = 1000.0, gainDb = 6.0, bandwidthOctaves = 1.0)
        assertEquals(6.0, EqMath.evaluateBandResponseDb(peak, 1000.0), 0.25)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(peak, 20.0), 0.25)

        // High-Pass at 200 Hz attenuates 30 Hz and passes 4000 Hz; supportsGain = false
        val hpf = peak.copy(filterType = EqFilterType.HIGH_PASS, freqHz = 200.0, gainDb = 0.0, bandwidthOctaves = 1.4)
        assertFalse(hpf.supportsGain)
        assertTrue("HPF should attenuate sub-bass", EqMath.evaluateBandResponseDb(hpf, 30.0) < -18.0)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(hpf, 4000.0), 0.3)

        // Low-Pass at 1000 Hz passes 100 Hz and attenuates 10 kHz
        val lpf = peak.copy(filterType = EqFilterType.LOW_PASS, freqHz = 1000.0, gainDb = 0.0, bandwidthOctaves = 1.4)
        assertFalse(lpf.supportsGain)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(lpf, 100.0), 0.3)
        assertTrue("LPF should attenuate treble", EqMath.evaluateBandResponseDb(lpf, 10000.0) < -18.0)

        // Combined curve sampling produces exact point count
        val samples = EqMath.sampleCombinedCurve(listOf(lowShelf, peak, disabled), pointCount = 160)
        assertEquals(160, samples.size)
        assertEquals(0f, samples.first().first, 0.0001f)
        assertEquals(1f, samples.last().first, 0.0001f)
    }

    @Test
    fun eqBandLockTracker_preventsPollOverwritesAndRejectsStaleSequenceIds() {
        val tracker = EqBandLockTracker(cooldownMs = 500L)

        // Dragging locks the band against all incoming server updates
        tracker.onDragStart(0)
        tracker.onEditDispatched(0, seqId = 105L, nowMs = 1000L)
        assertTrue(tracker.isBandLocked(0, 1050L))
        assertFalse(tracker.shouldAcceptServerUpdate(0, incomingSeq = 105L, nowMs = 1050L))
        assertTrue(tracker.shouldAcceptServerUpdate(1, incomingSeq = 105L, nowMs = 1050L)) // other band unlocked

        // On drag end, band remains locked for 500ms cooldown
        tracker.onDragEnd(0, seqId = 108L, nowMs = 1200L)
        assertTrue(tracker.isBandLocked(0, 1699L))
        assertFalse(tracker.shouldAcceptServerUpdate(0, incomingSeq = 108L, nowMs = 1699L))

        // After 500ms cooldown expires, stale seq (< 108) is STILL rejected; fresh seq (>= 108) is accepted
        assertFalse(tracker.isBandLocked(0, 1700L))
        assertFalse(tracker.shouldAcceptServerUpdate(0, incomingSeq = 107L, nowMs = 1700L))
        assertTrue(tracker.shouldAcceptServerUpdate(0, incomingSeq = 108L, nowMs = 1700L))
        assertTrue(tracker.shouldAcceptServerUpdate(0, incomingSeq = 120L, nowMs = 1700L))
    }

    @Test
    fun eqBandMapper_prefersCalibratedReaEqInfoAndMapsGenericEq() {
        val calibratedReaEq = FxPluginInfo(
            trackIndex = 1,
            fxIndex = 0,
            name = "VST: ReaEQ (Cockos)",
            reaEqInfo = ReaEqInfo(
                bandCount = 2,
                logScale = false,
                bands = listOf(
                    ReaEqBandDetail(0, EqFilterType.LOW_SHELF, true, 0, 1, 2, 100.0, -6.1, 0.80, 0.2f, 0.124f, 0.2f, 0.0, 4.0),
                    ReaEqBandDetail(1, EqFilterType.HIGH_PASS, false, 3, 4, 5, 80.0, 0.0, 1.40, 0.15f, 0.25f, 0.35f, 0.0, 4.0)
                )
            )
        )

        val bands = EqBandMapper.extractBands(calibratedReaEq)
        assertEquals(2, bands.size)
        assertEquals(EqFilterType.LOW_SHELF, bands[0].filterType)
        assertTrue(bands[0].isEnabled)
        assertEquals(100.0, bands[0].freqHz, 0.01)
        assertEquals(-6.1, bands[0].gainDb, 0.01)
        assertEquals(0.80, bands[0].bandwidthOctaves, 0.01)
        assertFalse(bands[0].logScale)

        assertEquals(EqFilterType.HIGH_PASS, bands[1].filterType)
        assertFalse(bands[1].isEnabled)
        assertFalse(bands[1].supportsGain)

        // Generic 3rd-party EQ detection
        val genericEq = FxPluginInfo(
            trackIndex = 1,
            fxIndex = 1,
            name = "VST3: FabFilter Pro-Q 3",
            parameters = listOf(
                FxParameter(0, "Band 1 Frequency", 0.4f, "500.0 Hz"),
                FxParameter(1, "Band 1 Gain", 0.6f, "+4.8 dB"),
                FxParameter(2, "Band 1 Q", 0.5f, "1.40"),
                FxParameter(3, "Band 2 Frequency", 0.7f, "4.00 kHz"),
                FxParameter(4, "Band 2 Gain", 0.4f, "-4.8 dB"),
                FxParameter(5, "Band 2 Q", 0.3f, "0.90")
            )
        )
        val genericBands = EqBandMapper.extractBands(genericEq)
        assertEquals(2, genericBands.size)
        assertFalse(genericBands[0].isReaEq)
        assertEquals(500.0, genericBands[0].freqHz, 0.5)
        assertEquals(4.8, genericBands[0].gainDb, 0.1)
    }

    @Test
    fun usbModeProfileRoutingAndInterfaceDiscoveryHelpers() {
        val base = ConnectionProfile(
            label = "Studio",
            host = "192.168.1.50",
            port = 8080,
            username = "mix",
            password = "secret"
        )

        // Wi-Fi preserves host
        assertEquals("192.168.1.50", base.resolveForMode(ConnectionMode.WIFI, "192.168.42.1").cleanHost)
        // USB ADB Reverse routes to 127.0.0.1 preserving port & credentials
        val adbResolved = base.resolveForMode(ConnectionMode.USB_ADB, "192.168.42.1")
        assertEquals("127.0.0.1", adbResolved.cleanHost)
        assertEquals(8080, adbResolved.port)
        assertEquals("mix", adbResolved.username)
        // USB Tethering uses discovered peer IP
        val tetherResolved = base.resolveForMode(ConnectionMode.USB_TETHER, "192.168.42.100")
        assertEquals("192.168.42.100", tetherResolved.cleanHost)

        // USB interface name filtering
        assertTrue(UsbNetworkDiscovery.isUsbInterfaceName("rndis0"))
        assertTrue(UsbNetworkDiscovery.isUsbInterfaceName("usb0"))
        assertTrue(UsbNetworkDiscovery.isUsbInterfaceName("ncm0"))
        assertTrue(UsbNetworkDiscovery.isUsbInterfaceName("eth0"))
        assertFalse(UsbNetworkDiscovery.isUsbInterfaceName("wlan0"))
        assertFalse(UsbNetworkDiscovery.isUsbInterfaceName("rmnet_data0"))

        // Peer IP derivation prioritizes .1 and excludes device's own IP
        val peers = UsbNetworkDiscovery.deriveCandidatePeerIps("192.168.42.129")
        assertTrue(peers.isNotEmpty())
        assertEquals("192.168.42.1", peers.first())
        assertFalse(peers.contains("192.168.42.129"))
        assertTrue(peers.contains("192.168.42.100"))
        assertTrue(UsbNetworkDiscovery.deriveCandidatePeerIps("invalid").isEmpty())
    }

    @Test
    fun reaperV7BandType8AndFreqBand_mapToPeakingBandWithFlatZeroDbResponse() {
        // BANDTYPE = 8 in REAPER v7 MUST map to BAND (PK), NOT Band Pass!
        val fromCode = EqFilterType.fromReaEqCode(8)
        assertEquals(EqFilterType.BAND, fromCode)
        assertEquals("PK", fromCode.shortLabel)
        assertEquals("band", fromCode.canonicalName)
        assertTrue(fromCode.supportsGain)

        // Param name "Freq-Band" / "Freq-Band (alt)" maps to BAND
        assertEquals(EqFilterType.BAND, EqFilterType.fromParamName("Freq-Band"))
        assertEquals(EqFilterType.BAND, EqFilterType.fromParamName("2-Freq (Band)"))
        assertEquals(EqFilterType.LOW_SHELF, EqFilterType.fromParamName("Freq-Low Shelf"))
        assertEquals(EqFilterType.PARALLEL_BAND_PASS, EqFilterType.fromParamName("Freq-Parallel Band Pass"))
        assertEquals(EqFilterType.PARALLEL_BAND_PASS, EqFilterType.fromReaEqCode(11))

        // Standard BAND with gainDb = 0.0 must be completely flat 0.0 dB across 20 Hz..20 kHz (never a Band Pass dome!)
        val flatBand = MappedEqBand(
            bandIndex = 1,
            freqParamIndex = 3,
            gainParamIndex = 4,
            bwParamIndex = 5,
            filterType = fromCode,
            isEnabled = true,
            freqHz = 1000.0,
            gainDb = 0.0,
            bandwidthOctaves = 1.0,
            freqNormalized = 0.5f,
            gainNormalized = 0.25f,
            bwNormalized = 0.25f,
            freqFormatted = "1.00 kHz",
            gainFormatted = "0.0 dB",
            bwFormatted = "1.00 oct",
            isReaEq = true,
            colorArgb = 0xFFFFB300L
        )
        for (testHz in listOf(20.0, 100.0, 500.0, 1000.0, 5000.0, 20000.0)) {
            assertEquals("Expected flat 0 dB at $testHz Hz", 0.0, EqMath.evaluateBandResponseDb(flatBand, testHz), 0.001)
        }
    }

    @Test
    fun rawLinearGain_consistentAcrossLabelNodeYAndCurve() {
        val dbPlus12 = EqMath.reaEqRawLinearToGainDb(3.98107)
        val dbZero = EqMath.reaEqRawLinearToGainDb(1.0)
        val dbMinus6 = EqMath.reaEqRawLinearToGainDb(0.5)

        assertEquals(12.0, dbPlus12, 0.02)
        assertEquals(0.0, dbZero, 0.001)
        assertEquals(-6.02, dbMinus6, 0.02)

        assertEquals("+12.0 dB", EqMath.formatGainDb(dbPlus12))
        assertEquals("0.0 dB", EqMath.formatGainDb(dbZero))
        assertEquals("-6.0 dB", EqMath.formatGainDb(dbMinus6))

        // On ±12 dB graph scale, +12.0 dB sits at the top edge (Y = 0.0), 0 dB at center (Y = 0.5)
        assertEquals(0.0f, EqMath.gainDbToNormalizedY(dbPlus12, 12.0), 0.005f)
        assertEquals(0.5f, EqMath.gainDbToNormalizedY(dbZero, 12.0), 0.001f)

        // Low Shelf at 61.5 Hz, +12.0 dB, 0.80 oct matches REAPER desktop response
        val boostShelf = MappedEqBand(
            bandIndex = 0,
            freqParamIndex = 0,
            gainParamIndex = 1,
            bwParamIndex = 2,
            filterType = EqFilterType.LOW_SHELF,
            isEnabled = true,
            freqHz = 61.5,
            gainDb = dbPlus12,
            bandwidthOctaves = 0.80,
            freqNormalized = 0.1f,
            gainNormalized = 1.0f,
            bwNormalized = 0.2f,
            freqFormatted = "61.5 Hz",
            gainFormatted = EqMath.formatGainDb(dbPlus12),
            bwFormatted = "0.80 oct",
            isReaEq = true,
            gainRaw = 3.98107,
            colorArgb = 0xFF00E5FFL
        )
        // Deep passband approaches +12.0 dB (with minor resonant shelf lift around 15 Hz at narrow 0.80 oct BW)
        assertEquals(12.0, EqMath.evaluateBandResponseDb(boostShelf, 3.0), 0.15)
        assertEquals(12.0, EqMath.evaluateBandResponseDb(boostShelf, 15.0), 0.85)
        assertEquals(6.0, EqMath.evaluateBandResponseDb(boostShelf, 61.5), 0.3)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(boostShelf, 10000.0), 0.15)
    }

    @Test
    fun reaEqBinaryBandRecord_packsAndUnpacksExact33ByteLittleEndianStruct() {
        val original = ReaEqBinaryBandRecord(
            bandTypeInt = 8,
            enabled = true,
            freqHz = 61.5,
            gainRaw = 3.98107,
            bwOct = 0.80,
            logFlag = 1
        )
        val packed = original.pack()
        assertEquals(33, packed.size)

        val unpacked = ReaEqBinaryBandRecord.unpack(packed)
        assertEquals(8, unpacked.bandTypeInt)
        assertTrue(unpacked.enabled)
        assertEquals(61.5, unpacked.freqHz, 0.000001)
        assertEquals(3.98107, unpacked.gainRaw, 0.000001)
        assertEquals(0.80, unpacked.bwOct, 0.000001)
        assertEquals(1, unpacked.logFlag)
    }

    @Test
    fun reaEqNormalizedGain_fourTimesLinearMappingAndReverse() {
        // ReaEQ VST2 4.0x normalization: 0.25 -> 0.0 dB, 1.0 -> +12.04 dB, 0.125 -> -6.02 dB
        assertEquals(0.0, EqMath.reaEqNormToGainDb(0.25f), 0.001)
        assertEquals(12.0412, EqMath.reaEqNormToGainDb(1.0f), 0.01)
        assertEquals(-6.0206, EqMath.reaEqNormToGainDb(0.125f), 0.01)
        assertEquals(-90.0, EqMath.reaEqNormToGainDb(0.0f), 0.001)

        // Reverse dB -> normalized [0..1]
        assertEquals(0.25f, EqMath.gainDbToReaEqNorm(0.0), 0.0005f)
        assertEquals(1.0f, EqMath.gainDbToReaEqNorm(12.0412), 0.001f)
        assertEquals(0.125f, EqMath.gainDbToReaEqNorm(-6.0206), 0.001f)
        assertEquals(0.0f, EqMath.gainDbToReaEqNorm(-90.0), 0.0001f)
    }

    @Test
    fun reaEqVstChunkEditor_addAndDeleteBandPreserveHeaderAndFooterBytes() {
        val versionHeader = byteArrayOf(0x21, 0x00, 0x00, 0x00)
        val band0 = ReaEqBinaryBandRecord(0, true, 100.0, 1.0, 2.0, 1)
        val band1 = ReaEqBinaryBandRecord(8, true, 1000.0, 2.0, 1.0, 1)
        val footer = byteArrayOf(
            0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0xF0.toByte(), 0x3F, 0x01, 0x00, 0x00, 0x00, 0x7A, 0x5B, 0x01
        )

        val initialCount = java.nio.ByteBuffer.allocate(4)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(2)
            .array()
        val initialChunk = versionHeader + initialCount + band0.pack() + band1.pack() + footer

        // 1. Add Band -> bandCount = 3, header + footer preserved byte-for-byte
        val band2 = ReaEqBinaryBandRecord(1, true, 8000.0, 1.0, 1.0, 1)
        val afterAdd = ReaEqVstChunkEditor.addBand(initialChunk, band2)
        assertEquals(initialChunk.size + 33, afterAdd.size)
        assertEquals(3, ReaEqVstChunkEditor.readBandCount(afterAdd))
        assertTrue(versionHeader.contentEquals(afterAdd.copyOfRange(0, 4)))
        assertTrue(footer.contentEquals(ReaEqVstChunkEditor.readFooter(afterAdd)))
        val bandsAfterAdd = ReaEqVstChunkEditor.readBands(afterAdd)
        assertEquals(3, bandsAfterAdd.size)
        assertEquals(100.0, bandsAfterAdd[0].freqHz, 0.0001)
        assertEquals(1000.0, bandsAfterAdd[1].freqHz, 0.0001)
        assertEquals(8000.0, bandsAfterAdd[2].freqHz, 0.0001)
        assertEquals(1, bandsAfterAdd[2].bandTypeInt)

        // 2. Delete middle Band (index 1) -> bandCount = 2, remaining [band0, band2], header + footer intact
        val afterDelete = ReaEqVstChunkEditor.deleteBand(afterAdd, 1)
        assertEquals(initialChunk.size, afterDelete.size)
        assertEquals(2, ReaEqVstChunkEditor.readBandCount(afterDelete))
        assertTrue(versionHeader.contentEquals(afterDelete.copyOfRange(0, 4)))
        assertTrue(footer.contentEquals(ReaEqVstChunkEditor.readFooter(afterDelete)))
        val bandsAfterDelete = ReaEqVstChunkEditor.readBands(afterDelete)
        assertEquals(2, bandsAfterDelete.size)
        assertEquals(100.0, bandsAfterDelete[0].freqHz, 0.0001)
        assertEquals(8000.0, bandsAfterDelete[1].freqHz, 0.0001)
    }

    @Test
    fun monotonicShelfFilters_zeroResonantUndershootFlatZeroDbAndDisabledExcluded() {
        fun makeBand(
            idx: Int,
            type: EqFilterType,
            freqHz: Double,
            gainDb: Double,
            bwOct: Double = 1.0,
            enabled: Boolean = true
        ) = MappedEqBand(
            bandIndex = idx,
            freqParamIndex = idx * 3,
            gainParamIndex = idx * 3 + 1,
            bwParamIndex = idx * 3 + 2,
            filterType = type,
            isEnabled = enabled,
            freqHz = freqHz,
            gainDb = gainDb,
            bandwidthOctaves = bwOct,
            freqNormalized = 0.5f,
            gainNormalized = 0.5f,
            bwNormalized = 0.25f,
            freqFormatted = EqMath.formatFreqHz(freqHz),
            gainFormatted = EqMath.formatGainDb(gainDb),
            bwFormatted = EqMath.formatBandwidthOct(bwOct),
            isReaEq = true,
            colorArgb = EqMath.BAND_COLORS[idx % EqMath.BAND_COLORS.size]
        )

        // 1. Low Shelf (63 Hz, +3.0 dB, 1.00 oct): smooth monotonic curve strictly in [0.0, +3.0] dB
        val lowShelf = makeBand(0, EqFilterType.LOW_SHELF, 63.0, 3.0, 1.0)
        assertEquals(3.0, EqMath.evaluateBandResponseDb(lowShelf, 20.0), 0.35)
        assertEquals(1.5, EqMath.evaluateBandResponseDb(lowShelf, 63.0), 0.15)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(lowShelf, 500.0), 0.15)

        val lowShelfSamples = EqMath.sampleCombinedCurve(listOf(lowShelf), pointCount = 200)
        val minLowDb = lowShelfSamples.minOf { it.second }
        val maxLowDb = lowShelfSamples.maxOf { it.second }
        assertTrue("Low Shelf must not dip below 0 dB (min=$minLowDb)", minLowDb >= -0.05)
        assertTrue("Low Shelf must not overshoot +3 dB (max=$maxLowDb)", maxLowDb <= 3.05)
        assertTrue("Low Shelf must not dip at 100 Hz", EqMath.evaluateBandResponseDb(lowShelf, 100.0) >= 0.0)

        // 2. High Shelf (5000 Hz, +3.0 dB, 1.00 oct): zero undershoot below 0 dB
        val highShelf = makeBand(3, EqFilterType.HIGH_SHELF, 5000.0, 3.0, 1.0)
        assertEquals(0.0, EqMath.evaluateBandResponseDb(highShelf, 100.0), 0.1)
        assertEquals(1.5, EqMath.evaluateBandResponseDb(highShelf, 5000.0), 0.2)
        val highShelfSamples = EqMath.sampleCombinedCurve(listOf(highShelf), pointCount = 200)
        val minHighDb = highShelfSamples.minOf { it.second }
        val maxHighDb = highShelfSamples.maxOf { it.second }
        assertTrue("High Shelf must not dip below 0 dB (min=$minHighDb)", minHighDb >= -0.05)
        assertTrue("High Shelf must not overshoot +3 dB (max=$maxHighDb)", maxHighDb <= 3.05)

        // 3. Flat 0.0 dB bands (2 PK, 3 PK, 4 HS) produce flat 0.0 dB across the entire spectrum
        val flatBands = listOf(
            makeBand(1, EqFilterType.BAND, 400.0, 0.0, 1.0),
            makeBand(2, EqFilterType.BAND, 2000.0, 0.0, 1.0),
            makeBand(3, EqFilterType.HIGH_SHELF, 8000.0, 0.0, 1.0)
        )
        for ((_, db) in EqMath.sampleCombinedCurve(flatBands, pointCount = 120)) {
            assertEquals(0.0, db, 0.001)
        }

        // 4. Disabled bands contribute 0.0 dB everywhere
        val disabledBands = listOf(
            makeBand(0, EqFilterType.LOW_SHELF, 63.0, 12.0, 1.0, enabled = false),
            makeBand(1, EqFilterType.HIGH_PASS, 200.0, 0.0, 1.0, enabled = false)
        )
        for ((_, db) in EqMath.sampleCombinedCurve(disabledBands, pointCount = 120)) {
            assertEquals(0.0, db, 0.0001)
        }
    }

    @Test
    fun reaEqAutoScaledGainAndBandwidth_roundTripsForBothMaxVal1AndMaxVal4() {
        val testGainsDb = listOf(0.0, 3.0, 12.0, -6.0, -12.0)
        val testBwsOct = listOf(0.80, 1.00, 4.00)

        for (maxVal in listOf(1.0, 4.0)) {
            val unityRaw = maxVal / 4.0

            // Exact known anchor points
            assertEquals(0.0, EqMath.reaEqParamRawToGainDb(unityRaw, maxVal), 0.001)
            assertEquals(12.0412, EqMath.reaEqParamRawToGainDb(maxVal, maxVal), 0.01)
            assertEquals(-6.0206, EqMath.reaEqParamRawToGainDb(unityRaw * 0.5, maxVal), 0.01)
            assertEquals(unityRaw, EqMath.reaEqGainDbToParamRaw(0.0, 0.0, maxVal), 0.0001)
            assertEquals(-90.0, EqMath.reaEqParamRawToGainDb(0.0, maxVal), 0.001)
            assertEquals(0.0, EqMath.reaEqGainDbToParamRaw(-90.0, 0.0, maxVal), 0.0001)

            // Round-trip every target Gain dB value
            for (targetDb in testGainsDb) {
                val raw = EqMath.reaEqGainDbToParamRaw(targetDb, 0.0, maxVal)
                val roundTrippedDb = EqMath.reaEqParamRawToGainDb(raw, maxVal)
                assertEquals(
                    "Gain round-trip failed for $targetDb dB (maxVal=$maxVal)",
                    targetDb,
                    roundTrippedDb,
                    0.01
                )
            }

            // Round-trip every target Bandwidth octave value
            for (targetOct in testBwsOct) {
                val rawB = EqMath.reaEqBwOctToParamRaw(targetOct, 0.0, maxVal)
                val roundTrippedOct = EqMath.reaEqParamRawToBwOct(rawB, maxVal)
                assertEquals(
                    "Bandwidth round-trip failed for $targetOct oct (maxVal=$maxVal)",
                    targetOct,
                    roundTrippedOct,
                    0.001
                )
            }
        }

        // Verify specific live REAPER v7.85 maxG = 1.0 raw values
        assertEquals(0.25, EqMath.reaEqGainDbToParamRaw(0.0, 0.0, 1.0), 0.0005)
        assertEquals(0.9953, EqMath.reaEqGainDbToParamRaw(12.0, 0.0, 1.0), 0.001)
        assertEquals(0.0628, EqMath.reaEqGainDbToParamRaw(-12.0, 0.0, 1.0), 0.001)
        assertEquals(0.25, EqMath.reaEqBwOctToParamRaw(1.0, 0.0, 1.0), 0.0005)
        assertEquals(0.20, EqMath.reaEqBwOctToParamRaw(0.80, 0.0, 1.0), 0.0005)
        assertEquals(1.00, EqMath.reaEqBwOctToParamRaw(4.00, 0.0, 1.0), 0.0005)
    }
}
