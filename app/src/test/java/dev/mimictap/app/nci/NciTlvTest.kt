package dev.mimictap.app.nci

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NciTlvTest {

    @Test
    fun encodeCoreGetConfig_encodesCountAndIds() {
        val encoded = NciTlv.encodeCoreGetConfig(
            listOf(
                NciConstants.PARAM_LA_BIT_FRAME_SDD,
                NciConstants.PARAM_LA_NFCID1,
                NciConstants.PARAM_NFCC_CONFIG_CONTROL,
            )
        )
        assertArrayEquals(
            byteArrayOf(0x03, 0x30, 0x33, 0x85.toByte()),
            encoded,
        )
    }

    @Test
    fun decodeCoreGetConfigResponse_parsesMultipleParams() {
        // Status=0x00, Count=2
        // Param 0x32 (len 1): 0x20
        // Param 0x33 (len 4): 08 11 22 33
        val raw = byteArrayOf(
            0x00, 0x02,
            0x32, 0x01, 0x20,
            0x33, 0x04, 0x08, 0x11, 0x22, 0x33,
        )
        val rsp = NciTlv.decodeCoreGetConfigResponse(raw)
        assertTrue(rsp.isOk)
        assertEquals(2, rsp.params.size)
        assertEquals(0x32, rsp.params[0].id)
        assertArrayEquals(byteArrayOf(0x20), rsp.params[0].value)
        assertEquals(0x33, rsp.params[1].id)
        assertArrayEquals(byteArrayOf(0x08, 0x11, 0x22, 0x33), rsp.params[1].value)
    }

    @Test(expected = IllegalArgumentException::class)
    fun decodeCoreGetConfigResponse_rejectsTruncatedPayload() {
        val truncated = byteArrayOf(
            0x00, 0x01,
            0x33, 0x04, 0x08, 0x11, // missing 2 bytes
        )
        NciTlv.decodeCoreGetConfigResponse(truncated)
    }

    @Test
    fun encodeCoreSetConfig_encodesTlvCorrectly() {
        val params = listOf(
            NciParam(NciConstants.PARAM_NFCC_CONFIG_CONTROL, byteArrayOf(0x00)),
            NciParam(NciConstants.PARAM_LA_NFCID1, byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())),
        )
        val encoded = NciTlv.encodeCoreSetConfig(params)
        assertArrayEquals(
            byteArrayOf(
                0x02,
                0x85.toByte(), 0x01, 0x00,
                0x33, 0x04, 0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(),
            ),
            encoded,
        )
    }

    @Test
    fun decodeCoreSetConfigResponse_parsesOkAndInvalidParams() {
        val okRsp = NciTlv.decodeCoreSetConfigResponse(byteArrayOf(0x00, 0x00))
        assertTrue(okRsp.isOk)
        assertTrue(okRsp.invalidParamIds.isEmpty())

        val errRsp = NciTlv.decodeCoreSetConfigResponse(byteArrayOf(0x09, 0x02, 0x53, 0x58))
        assertFalse(errRsp.isOk)
        assertEquals(NciConstants.STATUS_INVALID_PARAM, errRsp.status)
        assertEquals(listOf(0x53, 0x58), errRsp.invalidParamIds)
    }

    @Test
    fun decodeResponses_handlesSingleByteVendorErrorStatus() {
        val setErr = NciTlv.decodeCoreSetConfigResponse(byteArrayOf(NciConstants.STATUS_FAILED.toByte()))
        assertFalse(setErr.isOk)
        assertEquals(NciConstants.STATUS_FAILED, setErr.status)
        assertTrue(setErr.invalidParamIds.isEmpty())

        val getErr = NciTlv.decodeCoreGetConfigResponse(byteArrayOf(NciConstants.STATUS_REJECTED.toByte()))
        assertFalse(getErr.isOk)
        assertEquals(NciConstants.STATUS_REJECTED, getErr.status)
        assertTrue(getErr.params.isEmpty())
    }
}
