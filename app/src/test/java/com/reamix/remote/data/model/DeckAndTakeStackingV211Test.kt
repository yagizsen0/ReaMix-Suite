package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for v2.3.0 / Bridge v2.11 features:
 * 1. Booth & Deck live state fields in `state` EXTSTATE (`met`, `pre`, `rm`, `tk`).
 * 2. Take-stacking (`STOP_REC_NEW_TAKE`, `STOP_REC_RETAKE`) and Universal Action Runner (`RUN_ACTION`)
 *    command building + `cmd_result` parsing.
 * 3. `CustomDeckPadCodec` JSON round-trip serialization, sanitization, and default fallback.
 */
class DeckAndTakeStackingV211Test {

    @Test
    fun parseBridgeState_decodesBoothStateFieldsAccurately() {
        val raw = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.11","bpm":124.00,"ts_num":4,"ts_den":4,"gao":-1,"am":[0,1],"tc":["","#33AAFF"],"met":true,"pre":true,"rm":1,"tk":4,"hb":777123}"""
        val state = ReaperResponseParser.parseBridgeState(raw)

        assertTrue(state.isOnline)
        assertEquals("2.11", state.version)
        assertFalse(state.isOutdated)
        assertEquals(true, state.isMetronomeOn)
        assertTrue(state.isPreRollRecOn)
        assertEquals(ReaperRecordMode.TIME_PUNCH, state.recordMode)
        assertEquals(4, state.sessionTakeNumber)

        val itemPunchRaw = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.11","bpm":110.00,"ts_num":4,"ts_den":4,"met":false,"pre":false,"rm":2,"tk":1,"hb":777124}"""
        val itemPunchState = ReaperResponseParser.parseBridgeState(itemPunchRaw)
        assertEquals(false, itemPunchState.isMetronomeOn)
        assertFalse(itemPunchState.isPreRollRecOn)
        assertEquals(ReaperRecordMode.ITEM_PUNCH, itemPunchState.recordMode)
        assertEquals(1, itemPunchState.sessionTakeNumber)

        val normalRaw = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.11","bpm":90.00,"rm":0,"tk":0,"hb":777125}"""
        val normalState = ReaperResponseParser.parseBridgeState(normalRaw)
        assertNull(normalState.isMetronomeOn)
        assertEquals(ReaperRecordMode.NORMAL, normalState.recordMode)
        assertEquals(1, normalState.sessionTakeNumber) // clamped >= 1
    }

    @Test
    fun recordMode_cyclesCleanlyBetweenNormalTimePunchAndItemPunch() {
        assertEquals(ReaperRecordMode.TIME_PUNCH, ReaperRecordMode.NORMAL.next())
        assertEquals(ReaperRecordMode.ITEM_PUNCH, ReaperRecordMode.TIME_PUNCH.next())
        assertEquals(ReaperRecordMode.NORMAL, ReaperRecordMode.ITEM_PUNCH.next())
        assertEquals("40252", ReaperRecordMode.NORMAL.reaperActionId)
        assertEquals("40076", ReaperRecordMode.TIME_PUNCH.reaperActionId)
        assertEquals("40253", ReaperRecordMode.ITEM_PUNCH.reaperActionId)
        assertEquals(ReaperRecordMode.NORMAL, ReaperRecordMode.fromCode(99))
    }

    @Test
    fun bridgeCommandBuilder_buildsSaveNewTakeRetakeAndRunActionSafely() {
        assertEquals("501|STOP_REC_NEW_TAKE", BridgeCommandBuilder.stopRecNewTake(501L))
        assertEquals("502|STOP_REC_RETAKE", BridgeCommandBuilder.stopRecRetake(502L))
        assertEquals("503|RUN_ACTION|40026", BridgeCommandBuilder.runAction(503L, "40026"))
        assertEquals("504|RUN_ACTION|_SWS_UNSOLOALL", BridgeCommandBuilder.runAction(504L, " _SWS_UNSOLOALL "))
        // Pipes & newlines must be sanitized to spaces to protect tab/pipe-delimited bridge transport
        val sanitized = BridgeCommandBuilder.runAction(505L, "_RS|_abc\n123\r")
        assertEquals("505|RUN_ACTION|_RS _abc 123", sanitized)
        assertFalse(sanitized.contains('\n'))
        assertFalse(sanitized.contains('\r'))
        assertEquals(2, sanitized.count { it == '|' })
    }

    @Test
    fun parseBridgeCmdResult_decodesTakeNumberAndExecutedActionFields() {
        val newTakeBody = """EXTSTATE	ReaMix	cmd_result	{"seq":"501","ok":true,"takeNum":3,"ts":1730001000}"""
        val newTakeRes = ReaperResponseParser.parseBridgeCmdResult(newTakeBody)
        assertNotNull(newTakeRes)
        assertEquals(501L, newTakeRes!!.seqTag)
        assertTrue(newTakeRes.ok)
        assertEquals(3, newTakeRes.takeNumber)
        assertNull(newTakeRes.executedCommandId)

        val runActionBody = """EXTSTATE	ReaMix	cmd_result	{"seq":"504","ok":true,"cmd":53112,"toggle":1,"ts":1730001001}"""
        val runRes = ReaperResponseParser.parseBridgeCmdResult(runActionBody)
        assertNotNull(runRes)
        assertEquals(504L, runRes!!.seqTag)
        assertTrue(runRes.ok)
        assertEquals(53112, runRes.executedCommandId)
        assertEquals(1, runRes.toggleState)

        val unknownActionBody = """EXTSTATE	ReaMix	cmd_result	{"seq":"505","ok":false,"err":"Unknown REAPER action: _SWS_NOPE","ts":1730001002}"""
        val errRes = ReaperResponseParser.parseBridgeCmdResult(unknownActionBody)
        assertNotNull(errRes)
        assertFalse(errRes!!.ok)
        assertTrue(errRes.errorMessage.contains("_SWS_NOPE"))
    }

    @Test
    fun customDeckPadCodec_roundTripsAll12SlotsAndFallsBackCleanly() {
        val defaults = CustomDeckPadCodec.defaultPads()
        assertEquals(CustomDeckPadCodec.CUSTOM_PAD_COUNT, defaults.size)
        assertTrue(defaults[0].isAssigned)
        assertFalse(defaults[CustomDeckPadCodec.CUSTOM_PAD_COUNT - 1].isAssigned)

        // Customize slots including escaped characters, SWS ID, and confirmBeforeTrigger
        val edited = defaults.toMutableList()
        edited[0] = CustomDeckPad(
            slotIndex = 0,
            label = "VOCAL \"COMP\" \\1",
            actionId = "_SWS_UNSOLOALL",
            icon = DeckPadIcon.MIC,
            color = DeckPadColor.PURPLE,
            confirmBeforeTrigger = true
        )
        edited[11] = CustomDeckPad(
            slotIndex = 11,
            label = "RENDER",
            actionId = "40015",
            icon = DeckPadIcon.STAR,
            color = DeckPadColor.AMBER,
            confirmBeforeTrigger = false
        )

        val encoded = CustomDeckPadCodec.encode(edited)
        assertFalse(encoded.contains('\n'))
        assertFalse(encoded.contains('\t'))

        val decoded = CustomDeckPadCodec.decode(encoded)
        assertEquals(CustomDeckPadCodec.CUSTOM_PAD_COUNT, decoded.size)
        assertEquals("VOCAL \"COMP\" \\1", decoded[0].label)
        assertEquals("_SWS_UNSOLOALL", decoded[0].actionId)
        assertEquals(DeckPadIcon.MIC, decoded[0].icon)
        assertEquals(DeckPadColor.PURPLE, decoded[0].color)
        assertTrue(decoded[0].confirmBeforeTrigger)

        assertEquals("RENDER", decoded[11].label)
        assertEquals("40015", decoded[11].actionId)
        assertEquals(DeckPadIcon.STAR, decoded[11].icon)
        assertEquals(DeckPadColor.AMBER, decoded[11].color)
        assertFalse(decoded[11].confirmBeforeTrigger)

        // Blank or malformed JSON falls back safely to defaults without crashing
        assertEquals(defaults, CustomDeckPadCodec.decode(null))
        assertEquals(defaults, CustomDeckPadCodec.decode(""))
        assertEquals(defaults, CustomDeckPadCodec.decode("{broken json"))
        assertEquals(defaults, CustomDeckPadCodec.decode("{\"pads\":[]}"))
    }

    @Test
    fun presetReaperActions_containsAtLeast25CuratedUniqueActions() {
        assertTrue(PresetReaperActions.ALL.size >= 25)
        assertTrue(PresetReaperActions.ALL.all { it.title.isNotBlank() && it.actionId.isNotBlank() && it.shortLabel.isNotBlank() })
    }
}
