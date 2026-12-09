package dev.mimictap.app.nci

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UidValidatorTest {

    @Test
    fun parse_accepts4Byte7ByteAnd10ByteUids() {
        val uid4 = UidValidator.parse("de:ad:be:ef")
        assertTrue(uid4 is UidValidationResult.Valid)
        uid4 as UidValidationResult.Valid
        assertEquals("DE:AD:BE:EF", uid4.formatted)
        assertArrayEquals(byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte()), uid4.bytes)

        val uid7 = UidValidator.parse("04 11 22 33 44 55 66")
        assertTrue(uid7 is UidValidationResult.Valid)
        assertEquals(7, (uid7 as UidValidationResult.Valid).bytes.size)

        val uid10 = UidValidator.parse("04112233445566778899")
        assertTrue(uid10 is UidValidationResult.Valid)
        assertEquals(10, (uid10 as UidValidationResult.Valid).bytes.size)
    }

    @Test
    fun parse_rejectsInvalidLengthsAndCharacters() {
        assertTrue(UidValidator.parse("") is UidValidationResult.Invalid)
        assertTrue(UidValidator.parse("112233") is UidValidationResult.Invalid) // 3 bytes
        assertTrue(UidValidator.parse("1122334455") is UidValidationResult.Invalid) // 5 bytes
        assertTrue(UidValidator.parse("1122334455667788") is UidValidationResult.Invalid) // 8 bytes
        assertTrue(UidValidator.parse("1122334") is UidValidationResult.Invalid) // odd hex length
        assertTrue(UidValidator.parse("GG:HH:II:JJ") is UidValidationResult.Invalid) // non-hex
    }
}
