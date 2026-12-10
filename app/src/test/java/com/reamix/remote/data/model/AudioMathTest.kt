package com.reamix.remote.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AudioMathTest {

    @Test
    fun linearToDb_matchesExpectedReferencePoints() {
        assertEquals(Float.NEGATIVE_INFINITY, AudioMath.linearToDb(0f), 0.0f)
        assertEquals(0.0f, AudioMath.linearToDb(1.0f), 0.001f)
        assertEquals(-6.0206f, AudioMath.linearToDb(0.5f), 0.01f)
        assertEquals(-12.0412f, AudioMath.linearToDb(0.25f), 0.01f)
        assertEquals(6.0206f, AudioMath.linearToDb(2.0f), 0.01f)
        assertEquals(12.0412f, AudioMath.linearToDb(4.0f), 0.01f)
    }

    @Test
    fun dbToLinear_roundTripsAccurately() {
        val testDbValues = listOf(-48f, -24f, -12f, -6f, -3f, 0f, 3f, 6f, 12f)
        for (db in testDbValues) {
            val linear = AudioMath.dbToLinear(db)
            val roundTripped = AudioMath.linearToDb(linear)
            assertEquals("Round-trip failed for $db dB", db, roundTripped, 0.01f)
        }
        assertEquals(0f, AudioMath.dbToLinear(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(0f, AudioMath.dbToLinear(-160f), 0f)
    }

    @Test
    fun faderTaper_roundTripsAndHasHighPrecisionNearZeroDb() {
        // Endpoints & unity
        assertEquals(0f, AudioMath.linearToFaderPos(0f), 0.0001f)
        assertEquals(1f, AudioMath.linearToFaderPos(4.0f), 0.0001f)
        assertEquals(0.7071f, AudioMath.linearToFaderPos(1.0f), 0.001f)

        // Round-trip across full range
        val samplePositions = listOf(0.05f, 0.2f, 0.35f, 0.5f, 0.7071f, 0.85f, 1.0f)
        for (pos in samplePositions) {
            val linear = AudioMath.faderPosToLinear(pos)
            val backToPos = AudioMath.linearToFaderPos(linear)
            assertEquals("Fader taper round-trip failed for pos=$pos", pos, backToPos, 0.001f)
        }

        // Verify -12 dB to +6 dB spans at least 30% of physical fader throw for fine mixing precision
        val posMinus12 = AudioMath.dbToFaderPos(-12f)
        val posPlus6 = AudioMath.dbToFaderPos(6f)
        assertTrue(
            "Expected -12 dB..+6 dB span >= 0.30 of fader travel, got ${posPlus6 - posMinus12}",
            (posPlus6 - posMinus12) >= 0.30f
        )
    }

    @Test
    fun formatters_alwaysUseDotDecimalRegardlessOfDefaultLocale() {
        val originalLocale = Locale.getDefault()
        try {
            // Simulate Turkish/European comma-decimal locale
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("1.000000", AudioMath.formatLinearForReaper(1.0f))
            assertEquals("0.250000", AudioMath.formatLinearForReaper(0.25f))
            assertEquals("-0.5000", AudioMath.formatPanForReaper(-0.5f))
            assertEquals("0.0 dB", AudioMath.formatDb(1.0f))
            assertEquals("-\u221E dB", AudioMath.formatDb(0.0f))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun formatPanLabel_formatsLeftCenterAndRightCorrectly() {
        assertEquals("C", AudioMath.formatPanLabel(0f))
        assertEquals("C", AudioMath.formatPanLabel(0.002f))
        assertEquals("L45", AudioMath.formatPanLabel(-0.45f))
        assertEquals("L100", AudioMath.formatPanLabel(-1.0f))
        assertEquals("R20", AudioMath.formatPanLabel(0.20f))
        assertEquals("R100", AudioMath.formatPanLabel(1.0f))
    }

    @Test
    fun meterDbToNormalized_mapsScaleCorrectly() {
        assertEquals(0f, AudioMath.meterDbToNormalized(-150f), 0.001f)
        assertEquals(0f, AudioMath.meterDbToNormalized(-60f), 0.001f)
        assertEquals(0.80f, AudioMath.meterDbToNormalized(-12f), 0.001f)
        assertEquals(0.95f, AudioMath.meterDbToNormalized(-3f), 0.001f)
        assertEquals(1.0f, AudioMath.meterDbToNormalized(0f), 0.001f)
        assertEquals(1.0f, AudioMath.meterDbToNormalized(3f), 0.001f)
    }

    @Test
    fun formatTransportTime_formatsMmSsMmmAndHhMmSsMmmAccurately() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("00:00.000", AudioMath.formatTransportTime(0.0))
            assertEquals("00:05.042", AudioMath.formatTransportTime(5.042))
            assertEquals("01:05.500", AudioMath.formatTransportTime(65.5))
            assertEquals("01:01:01.125", AudioMath.formatTransportTime(3661.125))
            assertEquals("00:00.000", AudioMath.formatTransportTime(-3.5))
            assertEquals("00:00.000", AudioMath.formatTransportTime(Double.NaN))
            assertEquals("01:00.000", AudioMath.formatTransportTime(59.9999))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun bridgeCommandBuilder_serializesAndSanitizesCommands() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("10|RENAME|3|Lead Vox", BridgeCommandBuilder.renameTrack(10L, 3, "Lead|Vox\n"))
            assertEquals("11|COLOR|2|#FF3366", BridgeCommandBuilder.setTrackColor(11L, 2, "ff3366"))
            assertEquals("12|COLOR|2|DEFAULT", BridgeCommandBuilder.setTrackColor(12L, 2, "DEFAULT"))
            assertEquals("13|COLOR|2|DEFAULT", BridgeCommandBuilder.setTrackColor(13L, 2, "invalid"))
            assertEquals("14|ADD_FX|1|ReaEQ", BridgeCommandBuilder.addFx(14L, 1, "ReaEQ"))
            assertEquals("15|TOGGLE_FX|1|0", BridgeCommandBuilder.toggleFx(15L, 1, 0))
            assertEquals("16|REMOVE_FX|1|2", BridgeCommandBuilder.removeFx(16L, 1, 2))
            assertEquals("17|LIST_FX|4", BridgeCommandBuilder.listFx(17L, 4))
            assertEquals("18|SET_TEMPO|128.50", BridgeCommandBuilder.setTempo(18L, 128.5))
            assertEquals("19|SET_TEMPO|20.00", BridgeCommandBuilder.setTempo(19L, 5.0))
            assertEquals("20|SET_TEMPO|400.00", BridgeCommandBuilder.setTempo(20L, 999.0))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
