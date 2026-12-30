package dev.mimictap.app.nci

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StRfTraceParserTest {

    private fun hex(s: String): ByteArray =
        s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun parsesSuccessfulSelectPulseWithSweetSpotFieldLevel() {
        // Real ST54L capture (VS#1392): AGC=35f1 (level 3), WUPA=52, ATQA, 0x0c (selected)
        val payload = hex(
            "312000" +
                "1e0498dd6fae" +
                "2c0498dd6fd7" +
                "180635f198dd6fd8" +
                "190b0135f10000015298dd72db" +
                "0406000198dd72df" +
                "0c0498dd77f9" +
                "0d0498dd7822" +
                "110498dd782e"
        )
        val evt = StRfTraceParser.parseNotification(gid = 0x0F, oid = 0x02, payload = payload, nowMs = 1234L)
        assertNotNull(evt)
        assertEquals("35F1", evt!!.agcRawHex)
        assertEquals(3, evt.fieldLevel)
        assertEquals(RfFieldZone.SWEET_SPOT, evt.zone)
        assertEquals(RfPulseOutcome.SUCCESS_SELECTED, evt.outcome)
        assertTrue(evt.sawWupa)
        assertFalse(evt.sawSddReq)
        assertEquals(1234L, evt.timestampMs)
    }

    @Test
    fun parsesAbortedAfterSddReqPulse() {
        // Real ST54L capture (VS#1390): AGC=25d8 (level 2), WUPA=52, ATQA, 93 20, 0x40 abort
        val payload = hex(
            "312000" +
                "180625d898dbe58e" +
                "190b0125d90000015298dbe8c9" +
                "0406000198dbe8cd" +
                "2409020002932098d74546" +
                "400498d74548" +
                "0d0498d74549" +
                "110498d74555"
        )
        val evt = StRfTraceParser.parseNotification(gid = 0x0F, oid = 0x02, payload = payload)
        assertNotNull(evt)
        assertEquals(2, evt!!.fieldLevel)
        assertEquals(RfFieldZone.SWEET_SPOT, evt.zone)
        assertEquals(RfPulseOutcome.ABORTED_AFTER_SDD, evt.outcome)
        assertTrue(evt.sawSddReq)
    }

    @Test
    fun parsesOverSaturatedEarlyAbortPulse() {
        // Real ST54L capture: AGC=6658 (level 6 -> over-saturated), 0x40 early abort
        val payload = hex(
            "312000" +
                "1806665898dbe58e" +
                "190b0166580000015298dbe8c9" +
                "0406000198dbe8cd" +
                "400498d74548" +
                "0d0498d74549" +
                "110498d74555"
        )
        val evt = StRfTraceParser.parseNotification(gid = 0x0F, oid = 0x02, payload = payload)
        assertNotNull(evt)
        assertEquals(6, evt!!.fieldLevel)
        assertEquals(RfFieldZone.OVER_SATURATED, evt.zone)
        assertEquals(RfPulseOutcome.ABORTED_EARLY, evt.outcome)
    }

    @Test
    fun ignoresPhoneActivePollingLoopFrames() {
        // Real ST54L active polling frame (phone sending WUPA 52, not listening)
        val payload = hex("3120000a08010001529bd559b9")
        assertNull(StRfTraceParser.parseNotification(gid = 0x0F, oid = 0x02, payload = payload))
        assertNull(StRfTraceParser.parseNotification(gid = 0x00, oid = 0x02, payload = payload))
    }

    @Test
    fun classifiesFieldZonesCorrectly() {
        assertEquals(RfFieldZone.TOO_WEAK, StRfTraceParser.classifyFieldLevel(0))
        assertEquals(RfFieldZone.TOO_WEAK, StRfTraceParser.classifyFieldLevel(1))
        assertEquals(RfFieldZone.SWEET_SPOT, StRfTraceParser.classifyFieldLevel(2))
        assertEquals(RfFieldZone.SWEET_SPOT, StRfTraceParser.classifyFieldLevel(3))
        assertEquals(RfFieldZone.OVER_SATURATED, StRfTraceParser.classifyFieldLevel(4))
        assertEquals(RfFieldZone.OVER_SATURATED, StRfTraceParser.classifyFieldLevel(7))
    }
}
