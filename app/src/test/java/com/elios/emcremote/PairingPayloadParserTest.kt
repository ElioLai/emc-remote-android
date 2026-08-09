package com.elios.emcremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingPayloadParserTest {
    @Test fun parsesAndDecodesValidPayload() {
        val result = PairingPayloadParser.parse("emc-remote://pair?host=lab-pc.local&port=8786&token=ab%2Bcd%3D%3D&v=1")
        assertTrue(result is PairingParseResult.Valid)
        val payload = (result as PairingParseResult.Valid).payload
        assertEquals("lab-pc.local", payload.host)
        assertEquals(8786, payload.port)
        assertEquals("ab+cd==", payload.token)
    }

    @Test fun rejectsOtherSchemeAndInjectedParameters() {
        assertTrue(PairingPayloadParser.parse("https://pair?host=192.168.1.2&port=8786&token=x&v=1") is PairingParseResult.Invalid)
        assertTrue(PairingPayloadParser.parse("emc-remote://pair?host=192.168.1.2&port=8786&token=x&v=1&gpib=GPIB0") is PairingParseResult.Invalid)
    }
}
