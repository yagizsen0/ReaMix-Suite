package com.reamix.remote.data.model

/**
 * Hardware audio input channel reported by REAPER (`GetNumAudioInputs` + `GetInputChannelName`).
 */
data class AudioInputChannel(
    val index: Int,
    val name: String
)

/**
 * Physical / OS MIDI input device reported by REAPER (`GetMaxMidiInputs` + `GetMIDIInputName`).
 */
data class MidiInputDevice(
    val deviceId: Int,
    val name: String
)

/**
 * Snapshot of available hardware audio/MIDI inputs and each track's active `I_RECINPUT` bitmask,
 * parsed from `EXTSTATE/ReaMix/inputs_data`.
 */
data class InputsSnapshot(
    val timestampMs: Long = 0L,
    val seqTag: Long = 0L,
    val audioInputs: List<AudioInputChannel> = emptyList(),
    val midiInputs: List<MidiInputDevice> = emptyList(),
    val trackInputsByIndex: Map<Int, Int> = emptyMap()
) {
    fun audioChannelName(channelIndex: Int): String =
        audioInputs.firstOrNull { it.index == channelIndex }?.name ?: "Input ${channelIndex + 1}"

    fun midiDeviceName(deviceId: Int): String = when (deviceId) {
        TrackInput.MIDI_ALL_DEVICES -> "All MIDI Inputs"
        TrackInput.MIDI_VIRTUAL_KEYBOARD -> "Virtual MIDI Keyboard"
        else -> midiInputs.firstOrNull { it.deviceId == deviceId }?.name ?: "MIDI Device ${deviceId + 1}"
    }

    fun getTrackInput(trackIndex: Int): TrackInput? =
        trackInputsByIndex[trackIndex]?.let { TrackInput.fromBitmask(it) }
}

/**
 * Decoded REAPER track recording input (`I_RECINPUT` bitmask):
 * - `-1` = None
 * - `0..1023` = Audio Mono (`channelIndex`, 0-based)
 * - `1024 + channelIndex` (`0x400 | channelIndex`) = Audio Stereo pair (`channelIndex` / `channelIndex + 1`)
 * - `4096 | (deviceId << 5) | channel` (`0x1000 | (deviceId << 5) | channel`) = MIDI Input
 *   - `channel`: `0` = All Channels, `1..16` = Channel 1..16
 *   - `deviceId`: `63` (`0x3F`) = All MIDI Inputs, `62` (`0x3E`) = Virtual MIDI Keyboard, `0..61` = hardware device
 */
sealed class TrackInput {
    abstract fun toBitmask(): Int

    data object None : TrackInput() {
        override fun toBitmask(): Int = BITMASK_NONE
    }

    data class AudioMono(val channelIndex: Int) : TrackInput() {
        override fun toBitmask(): Int = channelIndex.coerceIn(0, MAX_AUDIO_CHANNEL)
    }

    data class AudioStereo(val firstChannelIndex: Int) : TrackInput() {
        override fun toBitmask(): Int = FLAG_STEREO or firstChannelIndex.coerceIn(0, MAX_AUDIO_CHANNEL)
    }

    data class Midi(
        val deviceId: Int,
        val channel: Int
    ) : TrackInput() {
        override fun toBitmask(): Int {
            val safeDev = deviceId.coerceIn(0, MIDI_ALL_DEVICES)
            val safeCh = channel.coerceIn(0, 16)
            return FLAG_MIDI or (safeDev shl 5) or safeCh
        }
    }

    fun toCompactChipLabel(): String = when (this) {
        None -> "No Input"
        is AudioMono -> "IN ${channelIndex + 1}"
        is AudioStereo -> "IN ${firstChannelIndex + 1}/${firstChannelIndex + 2}"
        is Midi -> when {
            channel in 1..16 -> "MIDI: Ch$channel"
            deviceId == MIDI_ALL_DEVICES -> "MIDI: All"
            deviceId == MIDI_VIRTUAL_KEYBOARD -> "MIDI: VKB"
            else -> "MIDI: #${deviceId + 1}"
        }
    }

    fun toFullDisplayName(snapshot: InputsSnapshot? = null): String = when (this) {
        None -> "None"
        is AudioMono -> {
            val chName = snapshot?.audioChannelName(channelIndex) ?: "Input ${channelIndex + 1}"
            "Mono: $chName"
        }
        is AudioStereo -> {
            val left = snapshot?.audioChannelName(firstChannelIndex) ?: "Input ${firstChannelIndex + 1}"
            val right = snapshot?.audioChannelName(firstChannelIndex + 1) ?: "Input ${firstChannelIndex + 2}"
            "Stereo: $left / $right"
        }
        is Midi -> {
            val devName = snapshot?.midiDeviceName(deviceId) ?: when (deviceId) {
                MIDI_ALL_DEVICES -> "All MIDI Inputs"
                MIDI_VIRTUAL_KEYBOARD -> "Virtual MIDI Keyboard"
                else -> "MIDI Device ${deviceId + 1}"
            }
            val chLabel = if (channel in 1..16) "Ch $channel" else "All Ch"
            "MIDI: $devName ($chLabel)"
        }
    }

    companion object {
        const val BITMASK_NONE = -1
        const val FLAG_STEREO = 0x400 // 1024
        const val FLAG_MIDI = 0x1000 // 4096
        const val MAX_AUDIO_CHANNEL = 1023
        const val MIDI_VIRTUAL_KEYBOARD = 62 // 0x3E
        const val MIDI_ALL_DEVICES = 63 // 0x3F

        fun fromBitmask(raw: Int): TrackInput {
            if (raw < 0) return None
            if ((raw and FLAG_MIDI) != 0) {
                val deviceId = (raw shr 5) and 0x3F
                val rawChannel = raw and 0x1F
                val channel = if (rawChannel in 0..16) rawChannel else 0
                return Midi(deviceId = deviceId, channel = channel)
            }
            if ((raw and FLAG_STEREO) != 0) {
                return AudioStereo(firstChannelIndex = raw and MAX_AUDIO_CHANNEL)
            }
            return AudioMono(channelIndex = raw and MAX_AUDIO_CHANNEL)
        }
    }
}
