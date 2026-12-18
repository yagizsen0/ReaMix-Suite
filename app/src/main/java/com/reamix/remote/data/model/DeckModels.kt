package com.reamix.remote.data.model

import com.reamix.remote.data.parser.SimpleJsonParser
import java.util.Locale

/**
 * REAPER project Record Mode (`40252` Normal, `40076` Time-Selection Auto-Punch, `40253` Auto-Punch Selected Items).
 */
enum class ReaperRecordMode(
    val code: Int,
    val shortLabel: String,
    val displayName: String,
    val reaperActionId: String
) {
    NORMAL(0, "NORMAL", "Normal", "40252"),
    TIME_PUNCH(1, "TIME PUNCH", "Time Selection Auto-Punch", "40076"),
    ITEM_PUNCH(2, "ITEM PUNCH", "Auto-Punch Selected Items", "40253");

    fun next(): ReaperRecordMode = when (this) {
        NORMAL -> TIME_PUNCH
        TIME_PUNCH -> ITEM_PUNCH
        ITEM_PUNCH -> NORMAL
    }

    companion object {
        fun fromCode(code: Int?): ReaperRecordMode =
            entries.firstOrNull { it.code == code } ?: NORMAL
    }
}

/**
 * Switchable pages inside the Analog Studio Stream Deck & Solo Recording Booth (`Deck` mode).
 */
enum class DeckPage(val label: String) {
    REC_BOOTH("REC BOOTH"),
    SESSION("SESSION"),
    CUSTOM("CUSTOM")
}

/**
 * Illuminated hardware LED accent colors for Custom Deck pads.
 */
enum class DeckPadColor(
    val wire: String,
    val label: String,
    val argb: Long
) {
    CRIMSON("crimson", "Crimson", 0xFFFF1744L),
    EMERALD("emerald", "Emerald", 0xFF00E676L),
    AMBER("amber", "Amber", 0xFFFFB300L),
    CYAN("cyan", "Cyan", 0xFF29B6F6L),
    PURPLE("purple", "Purple", 0xFFAB47BCL),
    SILVER("silver", "Silver", 0xFFC5C9D2L);

    companion object {
        fun fromWire(value: String?): DeckPadColor =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) } ?: CYAN
    }
}

/**
 * Curated studio vector icon keys persisted for Custom Deck pads.
 */
enum class DeckPadIcon(
    val wire: String,
    val label: String
) {
    MIC("mic", "Mic"),
    PLAY("play", "Play"),
    STOP("stop", "Stop"),
    SCISSORS("scissors", "Split"),
    SAVE("save", "Save"),
    STAR("star", "Star"),
    BOLT("bolt", "Action"),
    LOOP("loop", "Loop"),
    LAYERS("layers", "Takes"),
    FLAG("flag", "Marker"),
    SLIDERS("sliders", "Mixer"),
    SPEAKER("speaker", "Audio"),
    TUNE("tune", "FX"),
    UNDO("undo", "Undo"),
    GRID("grid", "Grid"),
    ZOOM("zoom", "Zoom"),
    METRONOME("metronome", "Click"),
    RENDER("render", "Render");

    companion object {
        fun fromWire(value: String?): DeckPadIcon =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) } ?: BOLT
    }
}

/**
 * Single user-editable pad on the `CUSTOM` Deck page (12 slots persisted in Jetpack DataStore).
 */
data class CustomDeckPad(
    val slotIndex: Int,
    val label: String,
    val actionId: String,
    val icon: DeckPadIcon = DeckPadIcon.BOLT,
    val color: DeckPadColor = DeckPadColor.CYAN,
    val confirmBeforeTrigger: Boolean = false
) {
    val isAssigned: Boolean get() = actionId.trim().isNotEmpty()
}

/**
 * Searchable preset REAPER action entry for the Pad Editor Dialog.
 */
data class PresetReaperAction(
    val title: String,
    val shortLabel: String,
    val actionId: String,
    val category: String,
    val icon: DeckPadIcon,
    val color: DeckPadColor,
    val destructive: Boolean = false
)

object PresetReaperActions {
    val ALL: List<PresetReaperAction> = listOf(
        // Project & File
        PresetReaperAction("Save Project", "SAVE PROJ", "40026", "Project", DeckPadIcon.SAVE, DeckPadColor.EMERALD),
        PresetReaperAction("Render Project Dialog", "RENDER", "40015", "Project", DeckPadIcon.RENDER, DeckPadColor.PURPLE),
        PresetReaperAction("Undo", "UNDO", "40029", "Edit", DeckPadIcon.UNDO, DeckPadColor.SILVER),
        PresetReaperAction("Redo", "REDO", "40030", "Edit", DeckPadIcon.UNDO, DeckPadColor.SILVER),
        // Recording & Takes
        PresetReaperAction("Transport: Record", "RECORD", "1013", "Record", DeckPadIcon.MIC, DeckPadColor.CRIMSON),
        PresetReaperAction("Stop & Save All Recorded Media", "STOP SAVE", "40667", "Record", DeckPadIcon.SAVE, DeckPadColor.EMERALD),
        PresetReaperAction("Stop & Delete All Recorded Media", "DISCARD", "40668", "Record", DeckPadIcon.STOP, DeckPadColor.CRIMSON, destructive = true),
        PresetReaperAction("Toggle Pre-Roll Before Recording", "PRE-ROLL", "41819", "Record", DeckPadIcon.METRONOME, DeckPadColor.CYAN),
        PresetReaperAction("Record Mode: Normal", "REC NORM", "40252", "Record", DeckPadIcon.MIC, DeckPadColor.SILVER),
        PresetReaperAction("Record Mode: Time Selection Auto-Punch", "TIME PUNCH", "40076", "Record", DeckPadIcon.MIC, DeckPadColor.AMBER),
        PresetReaperAction("Record Mode: Auto-Punch Selected Items", "ITEM PUNCH", "40253", "Record", DeckPadIcon.MIC, DeckPadColor.AMBER),
        PresetReaperAction("Take: Switch Items to Next Take", "NEXT TAKE", "40125", "Takes", DeckPadIcon.LAYERS, DeckPadColor.CYAN),
        PresetReaperAction("Take: Switch Items to Previous Take", "PREV TAKE", "40126", "Takes", DeckPadIcon.LAYERS, DeckPadColor.CYAN),
        PresetReaperAction("Take: Delete Active Take", "DEL TAKE", "40129", "Takes", DeckPadIcon.LAYERS, DeckPadColor.CRIMSON, destructive = true),
        PresetReaperAction("Take: Crop to Active Take", "CROP TAKE", "40131", "Takes", DeckPadIcon.LAYERS, DeckPadColor.EMERALD, destructive = true),
        PresetReaperAction("Take: Explode Takes to New Tracks", "EXPLODE", "40224", "Takes", DeckPadIcon.LAYERS, DeckPadColor.PURPLE),
        // Editing & Grid
        PresetReaperAction("Split Items at Edit or Play Cursor", "SPLIT CLIP", "40012", "Edit", DeckPadIcon.SCISSORS, DeckPadColor.AMBER),
        PresetReaperAction("Toggle Grid Lines", "GRID LINES", "40145", "Edit", DeckPadIcon.GRID, DeckPadColor.CYAN),
        PresetReaperAction("Toggle Snapping", "SNAP", "1157", "Edit", DeckPadIcon.BOLT, DeckPadColor.CYAN),
        PresetReaperAction("Set Time Selection to Selected Items", "SEL LOOP", "40290", "Edit", DeckPadIcon.LOOP, DeckPadColor.CYAN),
        PresetReaperAction("Clear Time Selection / Loop", "CLR LOOP", "40635", "Edit", DeckPadIcon.LOOP, DeckPadColor.SILVER),
        // Transport & Navigation
        PresetReaperAction("Transport: Play / Stop", "PLAY/STOP", "40044", "Transport", DeckPadIcon.PLAY, DeckPadColor.EMERALD),
        PresetReaperAction("Toggle Repeat / Loop", "LOOP", "1068", "Transport", DeckPadIcon.LOOP, DeckPadColor.CYAN),
        PresetReaperAction("Toggle Metronome", "CLICK", "40364", "Transport", DeckPadIcon.METRONOME, DeckPadColor.AMBER),
        PresetReaperAction("Go to Start of Project", "START", "40042", "Transport", DeckPadIcon.FLAG, DeckPadColor.SILVER),
        PresetReaperAction("Go to Previous Marker", "PREV MRK", "40172", "Markers", DeckPadIcon.FLAG, DeckPadColor.AMBER),
        PresetReaperAction("Go to Next Marker", "NEXT MRK", "40173", "Markers", DeckPadIcon.FLAG, DeckPadColor.AMBER),
        PresetReaperAction("Zoom Out Project", "ZOOM ALL", "40295", "View", DeckPadIcon.ZOOM, DeckPadColor.SILVER),
        // Mixing & Tracks
        PresetReaperAction("Un-Solo All Tracks", "UNSOLO ALL", "40340", "Mixer", DeckPadIcon.SPEAKER, DeckPadColor.AMBER),
        PresetReaperAction("Un-Mute All Tracks", "UNMUTE ALL", "40339", "Mixer", DeckPadIcon.SPEAKER, DeckPadColor.CRIMSON),
        PresetReaperAction("Toggle Bypass All FX (All Tracks)", "FX BYPASS", "40344", "Mixer", DeckPadIcon.TUNE, DeckPadColor.CRIMSON),
        PresetReaperAction("Insert New Track", "ADD TRACK", "40001", "Mixer", DeckPadIcon.SLIDERS, DeckPadColor.CYAN)
    )
}

/**
 * Pure Kotlin JSON codec for persisting the 12 Custom Deck pads in Jetpack DataStore.
 * Uses zero Android-only JSON classes so JVM unit tests verify exact round-trips cleanly.
 */
object CustomDeckPadCodec {
    const val CUSTOM_PAD_COUNT = 12

    fun defaultPads(): List<CustomDeckPad> = listOf(
        CustomDeckPad(0, "SAVE PROJ", "40026", DeckPadIcon.SAVE, DeckPadColor.EMERALD, false),
        CustomDeckPad(1, "SPLIT CLIP", "40012", DeckPadIcon.SCISSORS, DeckPadColor.AMBER, false),
        CustomDeckPad(2, "GRID LINES", "40145", DeckPadIcon.GRID, DeckPadColor.CYAN, false),
        CustomDeckPad(3, "SNAP", "1157", DeckPadIcon.BOLT, DeckPadColor.CYAN, false),
        CustomDeckPad(4, "RENDER", "40015", DeckPadIcon.RENDER, DeckPadColor.PURPLE, false),
        CustomDeckPad(5, "ZOOM ALL", "40295", DeckPadIcon.ZOOM, DeckPadColor.SILVER, false),
        CustomDeckPad(6, "CROP TAKE", "40131", DeckPadIcon.LAYERS, DeckPadColor.EMERALD, true),
        CustomDeckPad(7, "FX BYPASS", "40344", DeckPadIcon.TUNE, DeckPadColor.CRIMSON, false),
        CustomDeckPad(8, "", "", DeckPadIcon.STAR, DeckPadColor.SILVER, false),
        CustomDeckPad(9, "", "", DeckPadIcon.STAR, DeckPadColor.SILVER, false),
        CustomDeckPad(10, "", "", DeckPadIcon.STAR, DeckPadColor.SILVER, false),
        CustomDeckPad(11, "", "", DeckPadIcon.STAR, DeckPadColor.SILVER, false)
    )

    fun encode(pads: List<CustomDeckPad>): String {
        val normalized = normalizeSlots(pads)
        val sb = StringBuilder()
        sb.append("{\"v\":1,\"pads\":[")
        normalized.forEachIndexed { idx, pad ->
            if (idx > 0) sb.append(',')
            sb.append("{\"s\":").append(pad.slotIndex)
            sb.append(",\"l\":\"").append(escapeJson(pad.label)).append('"')
            sb.append(",\"a\":\"").append(escapeJson(pad.actionId)).append('"')
            sb.append(",\"i\":\"").append(pad.icon.wire).append('"')
            sb.append(",\"c\":\"").append(pad.color.wire).append('"')
            sb.append(",\"cf\":").append(if (pad.confirmBeforeTrigger) "true" else "false")
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(rawJson: String?): List<CustomDeckPad> {
        val trimmed = rawJson?.trim().orEmpty()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return defaultPads()
        val root = SimpleJsonParser.parseObject(trimmed) ?: return defaultPads()
        val rawList = root["pads"] as? List<*> ?: return defaultPads()
        if (rawList.isEmpty()) return defaultPads()

        val defaults = defaultPads().toMutableList()
        var parsedAny = false
        rawList.forEachIndexed { idx, entry ->
            val obj = entry as? Map<*, *> ?: return@forEachIndexed
            val slot = ((obj["s"] as? Number)?.toInt() ?: idx).coerceIn(0, CUSTOM_PAD_COUNT - 1)
            val label = (obj["l"] as? String)?.trim().orEmpty()
            val actionId = (obj["a"] as? String)?.trim().orEmpty()
            val icon = DeckPadIcon.fromWire(obj["i"] as? String)
            val color = DeckPadColor.fromWire(obj["c"] as? String)
            val confirm = (obj["cf"] as? Boolean) ?: false
            defaults[slot] = CustomDeckPad(
                slotIndex = slot,
                label = label,
                actionId = actionId,
                icon = icon,
                color = color,
                confirmBeforeTrigger = confirm
            )
            parsedAny = true
        }
        return if (parsedAny) defaults else defaultPads()
    }

    private fun normalizeSlots(pads: List<CustomDeckPad>): List<CustomDeckPad> {
        val base = defaultPads().toMutableList()
        pads.forEach { pad ->
            if (pad.slotIndex in 0 until CUSTOM_PAD_COUNT) {
                base[pad.slotIndex] = pad
            }
        }
        return base
    }

    private fun escapeJson(value: String): String = buildString(value.length + 4) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
