package dev.mimictap.app.nci

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NciConfigBuilderTest {

    @Test
    fun buildApplyUidParams_withoutTypeFMute_writes5TypeAParams() {
        val uid = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val params = NciConfigBuilder.buildApplyUidParams(uid = uid, muteTypeF = false)

        assertEquals(5, params.size)
        assertEquals(
            listOf(0x85, 0x30, 0x31, 0x32, 0x33),
            params.map { it.id },
        )
        assertArrayEquals(byteArrayOf(0x20), params.first { it.id == 0x32 }.value)
        assertArrayEquals(uid, params.first { it.id == 0x33 }.value)
    }

    @Test
    fun buildApplyUidParams_withTypeFMute_appends3TypeFParams() {
        val uid = byteArrayOf(0x04, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val params = NciConfigBuilder.buildApplyUidParams(uid = uid, muteTypeF = true)

        assertEquals(8, params.size)
        assertEquals(
            listOf(0x85, 0x30, 0x31, 0x32, 0x33, 0x50, 0x53, 0x58),
            params.map { it.id },
        )
        assertArrayEquals(byteArrayOf(0x00, 0x00), params.first { it.id == 0x53 }.value)
        assertArrayEquals(byteArrayOf(0x40), params.first { it.id == 0x58 }.value)
    }

    @Test
    fun isSnapshotComplete_requiresCoreTypeAParams() {
        val complete = listOf(
            NciParam(0x30, byteArrayOf(0x04)),
            NciParam(0x31, byteArrayOf(0x00)),
            NciParam(0x32, byteArrayOf(0x20)),
            NciParam(0x33, byteArrayOf(0x08, 0x01, 0x02, 0x03)),
            NciParam(0x85, byteArrayOf(0x00)),
        )
        assertTrue(NciConfigBuilder.isSnapshotComplete(complete))
        assertFalse(NciConfigBuilder.isSnapshotComplete(complete.dropLast(1)))
    }

    @Test
    fun isRandomDefaultUid_detects08Prefix4ByteUids() {
        assertTrue(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0x08, 0x12, 0x34, 0x56)))
        assertFalse(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())))
        assertFalse(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0x08, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66)))
    }
}
