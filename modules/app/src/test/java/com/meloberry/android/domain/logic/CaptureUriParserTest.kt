package com.meloberry.android.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureUriParserTest {
    private val validFp = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun parsesHttpCaptureQrWithTlsUpgradeParams() {
        val raw = "http://192.168.1.42:51234/capture/AbCdEf1234567890?tls=51235&fp=$validFp"
        val parsed = CaptureUriParser.parse(raw)
        assertNotNull(parsed)
        assertEquals("192.168.1.42", parsed!!.host)
        assertEquals(51235, parsed.tlsPort)
        assertEquals("AbCdEf1234567890", parsed.ticketId)
        assertEquals(validFp, parsed.certFingerprintSha256)
    }

    @Test
    fun parsesMeloberrySchemeCaptureUri() {
        val raw = "meloberry://capture?host=10.0.0.5&tls=52000&ticket=Ticket_123456&fp=$validFp"
        val parsed = CaptureUriParser.parse(raw)
        assertNotNull(parsed)
        assertEquals("10.0.0.5", parsed!!.host)
        assertEquals(52000, parsed.tlsPort)
        assertEquals("Ticket_123456", parsed.ticketId)
    }

    @Test
    fun rejectsMissingFingerprintOrInvalidTicket() {
        assertNull(CaptureUriParser.parse("http://192.168.1.42:51234/capture/AbCdEf1234567890?tls=51235"))
        assertNull(CaptureUriParser.parse("http://192.168.1.42:51234/capture/bad?tls=51235&fp=$validFp"))
        assertNull(CaptureUriParser.parse("meloberry://pair?host=192.168.1.42&port=47832&pin=123456&fp=$validFp"))
    }
}
