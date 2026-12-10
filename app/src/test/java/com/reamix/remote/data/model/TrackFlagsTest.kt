package com.reamix.remote.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackFlagsTest {

    @Test
    fun fromBitmask_decodesEveryIndividualFlagAccurately() {
        assertTrue(TrackFlags.fromBitmask(1).isFolder)
        assertTrue(TrackFlags.fromBitmask(2).isSelected)
        assertTrue(TrackFlags.fromBitmask(4).hasFx)
        assertTrue(TrackFlags.fromBitmask(8).isMuted)
        assertTrue(TrackFlags.fromBitmask(16).isSoloed)
        assertTrue(TrackFlags.fromBitmask(32).isSoloInPlace)
        assertTrue(TrackFlags.fromBitmask(64).isRecArmed)
        assertTrue(TrackFlags.fromBitmask(128).isRecMonitorOn)
        assertTrue(TrackFlags.fromBitmask(256).isRecMonitorAuto)

        val zero = TrackFlags.fromBitmask(0)
        assertFalse(zero.isFolder)
        assertFalse(zero.isSelected)
        assertFalse(zero.hasFx)
        assertFalse(zero.isMuted)
        assertFalse(zero.isSoloed)
        assertFalse(zero.isSoloInPlace)
        assertFalse(zero.isAnySoloed)
        assertFalse(zero.isRecArmed)
        assertFalse(zero.isRecMonitorOn)
        assertFalse(zero.isRecMonitorAuto)
    }

    @Test
    fun fromBitmask_decodesCombinedBitmasksAndMutations() {
        // Selected (2) + Has FX (4) + Solo-in-place (32) + Rec Armed (64) + Rec Monitor Auto (256) = 358
        val combined = TrackFlags.fromBitmask(2 + 4 + 32 + 64 + 256)
        assertFalse(combined.isFolder)
        assertTrue(combined.isSelected)
        assertTrue(combined.hasFx)
        assertFalse(combined.isMuted)
        assertFalse(combined.isSoloed)
        assertTrue(combined.isSoloInPlace)
        assertTrue(combined.isAnySoloed)
        assertTrue(combined.isRecArmed)
        assertFalse(combined.isRecMonitorOn)
        assertTrue(combined.isRecMonitorAuto)

        val muted = combined.toggleBit(TrackFlags.FLAG_MUTED)
        assertTrue(muted.isMuted)
        assertTrue(muted.isSelected)

        val disarmed = muted.withBit(TrackFlags.FLAG_REC_ARMED, false)
        assertFalse(disarmed.isRecArmed)
        assertTrue(disarmed.isMuted)
    }
}
