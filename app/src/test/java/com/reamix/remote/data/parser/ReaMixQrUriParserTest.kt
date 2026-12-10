package com.reamix.remote.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReaMixQrUriParserTest {

    @Test
    fun parse_validUriWithOptionalCredentialsAndSpecialChars() {
        val uri = "reamix://connect?host=192.168.1.42&port=8080&user=mix%20user&pass=p%40ss%26w%3D1%2B2&usbPort=8085"
        val cfg = ReaMixQrUriParser.parse(uri)
        assertNotNull(cfg)
        assertEquals("192.168.1.42", cfg!!.host)
        assertEquals(8080, cfg.port)
        assertEquals("mix user", cfg.username)
        assertEquals("p@ss&w=1+2", cfg.password)
        assertEquals(8085, cfg.usbPort)
    }

    @Test
    fun parse_validUriWithoutCredentialsOrUsbPort() {
        val uri = "reamix://connect?host=10.0.0.15&port=9000&user=&pass="
        val cfg = ReaMixQrUriParser.parse(uri)
        assertNotNull(cfg)
        assertEquals("10.0.0.15", cfg!!.host)
        assertEquals(9000, cfg.port)
        assertEquals("", cfg.username)
        assertEquals("", cfg.password)
        assertEquals(9000, cfg.usbPort)

        // Default port 8080 when omitted
        val minimal = ReaMixQrUriParser.parse("REAMIX://CONNECT?host=studio-pc.local")
        assertNotNull(minimal)
        assertEquals("studio-pc.local", minimal!!.host)
        assertEquals(8080, minimal.port)
    }

    @Test
    fun parse_rejectsMalformedOrUnsupportedQrCodes() {
        assertNull(ReaMixQrUriParser.parse(null))
        assertNull(ReaMixQrUriParser.parse(""))
        assertNull(ReaMixQrUriParser.parse("https://example.com/connect?host=192.168.1.1&port=8080"))
        assertNull(ReaMixQrUriParser.parse("reamix://other?host=192.168.1.1&port=8080"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=&port=8080"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=192.168.1.1&port=0"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=192.168.1.1&port=70000"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=192.168.1.1&port=abc"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=192.168.1.1&port=8080&usbPort=99999"))
        assertNull(ReaMixQrUriParser.parse("reamix://connect?host=192.168.1.1&user=%ZZ"))
    }
}
