package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackInputTest {

    @Test
    fun recInputBitmask_encodesAndDecodesExactReaperSpecVectors() {
        // -1 <-> None
        assertEquals(TrackInput.None, TrackInput.fromBitmask(-1))
        assertEquals(-1, TrackInput.None.toBitmask())
        assertEquals("No Input", TrackInput.None.toCompactChipLabel())

        // 0 <-> Audio Mono Ch 0, 3 <-> Audio Mono Ch 3
        assertEquals(TrackInput.AudioMono(0), TrackInput.fromBitmask(0))
        assertEquals(0, TrackInput.AudioMono(0).toBitmask())
        assertEquals("IN 1", TrackInput.AudioMono(0).toCompactChipLabel())

        assertEquals(TrackInput.AudioMono(3), TrackInput.fromBitmask(3))
        assertEquals(3, TrackInput.AudioMono(3).toBitmask())
        assertEquals("IN 4", TrackInput.AudioMono(3).toCompactChipLabel())

        // 1024 <-> Audio Stereo Pair 0/1, 1026 <-> Audio Stereo Pair 2/3
        assertEquals(TrackInput.AudioStereo(0), TrackInput.fromBitmask(1024))
        assertEquals(1024, TrackInput.AudioStereo(0).toBitmask())
        assertEquals("IN 1/2", TrackInput.AudioStereo(0).toCompactChipLabel())

        assertEquals(TrackInput.AudioStereo(2), TrackInput.fromBitmask(1026))
        assertEquals(1026, TrackInput.AudioStereo(2).toBitmask())
        assertEquals("IN 3/4", TrackInput.AudioStereo(2).toCompactChipLabel())

        // 6112 <-> MIDI All MIDI Inputs (63), All Channels (0)
        assertEquals(TrackInput.Midi(63, 0), TrackInput.fromBitmask(6112))
        assertEquals(6112, TrackInput.Midi(63, 0).toBitmask())
        assertEquals("MIDI: All", TrackInput.Midi(63, 0).toCompactChipLabel())

        // 6081 <-> MIDI Virtual MIDI Keyboard (62), Channel 1
        assertEquals(TrackInput.Midi(62, 1), TrackInput.fromBitmask(6081))
        assertEquals(6081, TrackInput.Midi(62, 1).toBitmask())
        assertEquals("MIDI: Ch1", TrackInput.Midi(62, 1).toCompactChipLabel())

        // 4170 <-> MIDI Device 2, Channel 10 (4096 | (2 << 5) | 10)
        assertEquals(TrackInput.Midi(2, 10), TrackInput.fromBitmask(4170))
        assertEquals(4170, TrackInput.Midi(2, 10).toBitmask())
        assertEquals("MIDI: Ch10", TrackInput.Midi(2, 10).toCompactChipLabel())
    }

    @Test
    fun parseInputsData_parsesAudioMidiTracksAndSpecialCharacters() {
        val json = """{"ts":778899,"seq":"19","audio":[{"i":0,"n":"Mic \"1\" / Line"},{"i":1,"n":"Inst\\Hi-Z 2"},{"i":2,"n":"Line 3"},{"i":3,"n":"Line 4"}],"midi":[{"id":0,"n":"Oxygen Pro Mini\tUSB"},{"id":2,"n":"Arturia \"KeyLab\""}],"tracks":{"1":0,"2":1024,"3":6112,"4":4170,"5":-1}}"""
        val extState = "EXTSTATE\tReaMix\tinputs_data\t$json"

        val snap = ReaperResponseParser.parseInputsData(extState)
        assertNotNull(snap)
        assertEquals(778899L, snap!!.timestampMs)
        assertEquals(19L, snap.seqTag)
        assertEquals(4, snap.audioInputs.size)
        assertEquals("Mic \"1\" / Line", snap.audioInputs[0].name)
        assertEquals("Inst\\Hi-Z 2", snap.audioInputs[1].name)

        assertEquals(2, snap.midiInputs.size)
        assertEquals(0, snap.midiInputs[0].deviceId)
        assertEquals("Oxygen Pro Mini\tUSB", snap.midiInputs[0].name)
        assertEquals(2, snap.midiInputs[1].deviceId)
        assertEquals("Arturia \"KeyLab\"", snap.midiInputs[1].name)

        // Decoded track inputs & full human-readable formatting
        assertEquals(TrackInput.AudioMono(0), snap.getTrackInput(1))
        assertEquals("Mono: Mic \"1\" / Line", snap.getTrackInput(1)!!.toFullDisplayName(snap))

        assertEquals(TrackInput.AudioStereo(0), snap.getTrackInput(2))
        assertEquals("Stereo: Mic \"1\" / Line / Inst\\Hi-Z 2", snap.getTrackInput(2)!!.toFullDisplayName(snap))

        assertEquals(TrackInput.Midi(63, 0), snap.getTrackInput(3))
        assertEquals("MIDI: All MIDI Inputs (All Ch)", snap.getTrackInput(3)!!.toFullDisplayName(snap))

        assertEquals(TrackInput.Midi(2, 10), snap.getTrackInput(4))
        assertEquals("MIDI: Arturia \"KeyLab\" (Ch 10)", snap.getTrackInput(4)!!.toFullDisplayName(snap))

        assertEquals(TrackInput.None, snap.getTrackInput(5))
        assertEquals("None", snap.getTrackInput(5)!!.toFullDisplayName(snap))
    }

    @Test
    fun parseInputsData_handlesEmptyMidiListAndArrayTracksSafely() {
        val json = """{"ts":100,"seq":"2","audio":[{"i":0,"n":""}],"midi":[],"tracks":[{"t":1,"v":6081}]}"""
        val snap = ReaperResponseParser.parseInputsData(json)
        assertNotNull(snap)
        assertEquals(1, snap!!.audioInputs.size)
        assertEquals("Input 1", snap.audioInputs[0].name)
        assertTrue(snap.midiInputs.isEmpty())
        assertEquals(TrackInput.Midi(62, 1), snap.getTrackInput(1))
        assertEquals("MIDI: Virtual MIDI Keyboard (Ch 1)", snap.getTrackInput(1)!!.toFullDisplayName(snap))

        assertNull(ReaperResponseParser.parseInputsData("not json"))

        // Bridge command serialization
        assertEquals("42|GET_INPUTS", BridgeCommandBuilder.getInputs(42L))
        assertEquals("43|SET_TRACK_INPUT|2|6112", BridgeCommandBuilder.setTrackInput(43L, 2, 6112))
        assertEquals("44|SET_TRACK_INPUT|2|-1", BridgeCommandBuilder.setTrackInput(44L, 2, -1))
    }
}
