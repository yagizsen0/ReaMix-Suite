package com.reamix.remote.data.model

import com.reamix.remote.data.parser.ReaperResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PluginSanitizerColorImmersiveTest {

    // --- 1. Plugin Display Name Sanitization ---

    @Test
    fun sanitizePluginDisplayName_stripsWindowsAndPosixPathsExtensionsAndPrefixes() {
        val winVst3 = PluginNameSanitizer.parsePluginMeta(
            "C:\\Program Files\\Common Files\\VST3\\FabFilter\\FabFilter Pro-Q 4.vst3"
        )
        assertEquals("FabFilter Pro-Q 4", winVst3.displayName)
        assertEquals("VST3", winVst3.format)

        val prefixedWithVendor = PluginNameSanitizer.parsePluginMeta("VST3: Pro-Q 4 (FabFilter)")
        assertEquals("Pro-Q 4", prefixedWithVendor.displayName)
        assertEquals("FabFilter", prefixedWithVendor.vendor)
        assertEquals("VST3", prefixedWithVendor.format)

        val jsfxPath = PluginNameSanitizer.parsePluginMeta("JS: utility/volume_pan")
        assertEquals("volume_pan", jsfxPath.displayName)
        assertEquals("JS", jsfxPath.format)

        val macClap = PluginNameSanitizer.parsePluginMeta(
            "/Library/Audio/Plug-Ins/CLAP/ValhallaVintageVerb.clap"
        )
        assertEquals("ValhallaVintageVerb", macClap.displayName)
        assertEquals("CLAP", macClap.format)

        // Preserves spaced " / " in display names and strips non-vendor tags like (x64), (2 in, 2 out)
        val spacedSlashAndTags = PluginNameSanitizer.parsePluginMeta(
            "VST: EQ / Filter (x64) (2 in, 2 out)"
        )
        assertEquals("EQ / Filter", spacedSlashAndTags.displayName)
        assertEquals("", spacedSlashAndTags.vendor)
        assertEquals("VST", spacedSlashAndTags.format)
    }

    @Test
    fun parseInstalledFxPage_defensivelySanitizesPathLeaks() {
        val raw = """EXTSTATE	ReaMix	installed_fx	{"seq":"10","ts":1000,"total":2,"catalogTotal":2,"page":0,"hasMore":false,"formats":["VST3","JS"],"items":[{"id":"C:\\Program Files\\Common Files\\VST3\\FabFilter\\FabFilter Pro-Q 4.vst3","n":"C:\\Program Files\\Common Files\\VST3\\FabFilter\\FabFilter Pro-Q 4.vst3","v":"","t":"VST3"},{"id":"JS:utility/volume_pan","n":"JS: utility/volume_pan","v":"JSFX","t":"JS"}]}"""
        val page = ReaperResponseParser.parseInstalledFxPage(raw)
        assertNotNull(page)
        page!!
        assertEquals(2, page.items.size)
        assertEquals("FabFilter Pro-Q 4", page.items[0].name)
        assertFalse(page.items[0].name.contains("\\"))
        assertFalse(page.items[0].name.contains(".vst3"))
        assertEquals("volume_pan", page.items[1].name)
        assertFalse(page.items[1].name.contains("/"))
    }

    // --- 2. Track Color Parsing, Bridge Sync & Random Color Generator ---

    @Test
    fun parseBridgeTrackColorsAndWebRcFallback_matchExactRgbChannels() {
        val bridgeRaw = """EXTSTATE	ReaMix	state	{"status":"online","v":"2.8","bpm":120.00,"ts_num":4,"ts_den":4,"gao":-1,"am":[0,0,0,0],"tc":["","#FF0000","#00FF00","#0000FF"],"hb":12345}"""
        val state = ReaperResponseParser.parseBridgeState(bridgeRaw)
        assertTrue(state.trackColors.containsKey(0))
        assertNull(state.trackColors[0])
        assertEquals(0xFFFF0000L, state.trackColors[1])
        assertEquals(0xFF00FF00L, state.trackColors[2])
        assertEquals(0xFF0000FFL, state.trackColors[3])

        // WebRC TRACK[13] hex fallback (01RRGGBB RGB order, never BGR)
        assertEquals(0xFFFF0000L, ReaperResponseParser.parseTrackColor("1ff0000"))
        assertEquals(0xFF00FF00L, ReaperResponseParser.parseTrackColor("100ff00"))
        assertEquals(0xFF0000FFL, ReaperResponseParser.parseTrackColor("10000ff"))
        assertNull(ReaperResponseParser.parseTrackColor("0"))
        assertNull(ReaperResponseParser.parseTrackColor(""))

        // Command builder supports hex, RANDOM, and DEFAULT
        assertEquals("50|COLOR|2|#FF3366", BridgeCommandBuilder.setTrackColor(50L, 2, "#ff3366"))
        assertEquals("51|COLOR|2|RANDOM", BridgeCommandBuilder.setTrackColor(51L, 2, "RANDOM"))
        assertEquals("52|COLOR|2|DEFAULT", BridgeCommandBuilder.setTrackColor(52L, 2, "DEFAULT"))
    }

    @Test
    fun vividRandomColorGenerator_returnsValidDistinctHexColor() {
        val hexRegex = Regex("^#[0-9A-F]{6}$")
        val prevRed = 0xFFFF0000L
        val rng = Random(42)
        repeat(15) {
            val hex = StudioColorGenerator.generateVividRandomColorHex(prevRed, rng)
            assertTrue("Expected #RRGGBB format, got $hex", hexRegex.matches(hex))
            val argb = ReaperResponseParser.parseTrackColor(hex)
            assertNotNull(argb)
            assertNotEquals(prevRed, argb)
        }
    }

    // --- 3. Fullscreen Immersive Mode Preference Default ---

    @Test
    fun appSettings_defaultsFullscreenImmersiveToTrue() {
        val defaults = AppSettings()
        assertTrue(defaults.fullscreenImmersive)
    }
}
