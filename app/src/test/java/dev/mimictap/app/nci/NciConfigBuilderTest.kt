package dev.mimictap.app.nci

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NciConfigBuilderTest {

    @Test
    fun buildApplyUidParams_withoutTypeFMute_writes6CoreTypeAParamsIncludingRatsTb1() {
        val uid = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val params = NciConfigBuilder.buildApplyUidParams(uid = uid, muteTypeF = false)

        assertEquals(6, params.size)
        assertEquals(
            listOf(0x85, 0x30, 0x31, 0x32, 0x33, 0x58),
            params.map { it.id },
        )
        assertArrayEquals(byteArrayOf(0x20), params.first { it.id == 0x32 }.value)
        assertArrayEquals(uid, params.first { it.id == 0x33 }.value)
        assertArrayEquals(byteArrayOf(0x40), params.first { it.id == 0x58 }.value)
    }

    @Test
    fun buildApplyUidParams_withTypeFMute_appendsTypeFParamsSeparately() {
        val uid = byteArrayOf(0x04, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val params = NciConfigBuilder.buildApplyUidParams(uid = uid, muteTypeF = true)

        assertEquals(8, params.size)
        assertEquals(
            listOf(0x85, 0x30, 0x31, 0x32, 0x33, 0x58, 0x50, 0x53),
            params.map { it.id },
        )
        assertArrayEquals(byteArrayOf(0x00), params.first { it.id == 0x50 }.value)
        assertArrayEquals(byteArrayOf(0x00, 0x00), params.first { it.id == 0x53 }.value)
        assertArrayEquals(byteArrayOf(0x40), params.first { it.id == 0x58 }.value)
    }

    @Test
    fun buildNativeRandomResetParams_returnsControlToNfccAndClearsStaticUid() {
        val params = NciConfigBuilder.buildNativeRandomResetParams()
        assertEquals(listOf(0x85, 0x33, 0x58, 0x59), params.map { it.id })
        assertArrayEquals(byteArrayOf(0x01), params.first { it.id == 0x85 }.value)
        assertEquals(0, params.first { it.id == 0x33 }.value.size)
        assertArrayEquals(byteArrayOf(0x00), params.first { it.id == 0x58 }.value)
        assertEquals(0, params.first { it.id == 0x59 }.value.size)
    }

    @Test
    fun isSnapshotComplete_requiresAll6CoreTypeAParams() {
        val complete = listOf(
            NciParam(0x30, byteArrayOf(0x04)),
            NciParam(0x31, byteArrayOf(0x00)),
            NciParam(0x32, byteArrayOf(0x20)),
            NciParam(0x33, byteArrayOf(0x08, 0x01, 0x02, 0x03)),
            NciParam(0x58, byteArrayOf(0x00)),
            NciParam(0x85, byteArrayOf(0x01)),
        )
        assertTrue(NciConfigBuilder.isSnapshotComplete(complete))
        assertFalse(NciConfigBuilder.isSnapshotComplete(complete.filterNot { it.id == 0x58 }))
        assertFalse(NciConfigBuilder.isSnapshotComplete(complete.dropLast(1)))
    }

    @Test
    fun verifyAppliedTypeAProfile_distinguishesExactProfileFromPartialClobber() {
        val uid = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val exactReadback = listOf(
            NciParam(0x30, byteArrayOf(0x04)),
            NciParam(0x31, byteArrayOf(0x00)),
            NciParam(0x32, byteArrayOf(0x20)),
            NciParam(0x33, uid),
            NciParam(0x58, byteArrayOf(0x40)),
        )
        val exact = NciConfigBuilder.verifyAppliedTypeAProfile(uid, exactReadback)
        assertTrue(exact.uidMatches)
        assertTrue(exact.exactProfile)

        // Stack clobbered 0x58 back to 0x00 while keeping UID
        val clobberedReadback = exactReadback.map {
            if (it.id == 0x58) NciParam(0x58, byteArrayOf(0x00)) else it
        }
        val partial = NciConfigBuilder.verifyAppliedTypeAProfile(uid, clobberedReadback)
        assertTrue(partial.uidMatches)
        assertFalse(partial.exactProfile)
    }

    @Test
    fun paramsMatchExact_checksByteForByteEquality() {
        val snap = listOf(
            NciParam(0x85, byteArrayOf(0x01)),
            NciParam(0x30, byteArrayOf(0x04)),
            NciParam(0x31, byteArrayOf(0x00)),
            NciParam(0x32, byteArrayOf(0x20)),
            NciParam(0x33, byteArrayOf(0x08, 0x01, 0x02, 0x03)),
            NciParam(0x58, byteArrayOf(0x00)),
        )
        assertTrue(NciConfigBuilder.paramsMatchExact(snap, snap))

        val modified = snap.map {
            if (it.id == 0x85) NciParam(0x85, byteArrayOf(0x00)) else it
        }
        assertFalse(NciConfigBuilder.paramsMatchExact(snap, modified))
    }

    @Test
    fun isRandomDefaultUid_detects08Prefix4ByteUids() {
        assertTrue(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0x08, 0x12, 0x34, 0x56)))
        assertFalse(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())))
        assertFalse(NciConfigBuilder.isRandomDefaultUid(byteArrayOf(0x08, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66)))
    }

    @Test
    fun oemTypeAProfile_prefersStandardAtqaWithCtsFallbackOnNonGoogle() {
        assertEquals(OemTypeAProfile.GOOGLE_T4T, OemTypeAProfile.forManufacturer("Google"))
        assertEquals(OemTypeAProfile.GOOGLE_T4T, OemTypeAProfile.forManufacturer("google"))
        assertEquals(OemTypeAProfile.GOOGLE_T4T, OemTypeAProfile.forManufacturer("Xiaomi"))
        assertEquals(
            listOf(OemTypeAProfile.GOOGLE_T4T),
            OemTypeAProfile.candidatesForManufacturer("Google"),
        )
        assertEquals(
            listOf(OemTypeAProfile.GOOGLE_T4T, OemTypeAProfile.CTS_TYPE_4A),
            OemTypeAProfile.candidatesForManufacturer("Xiaomi"),
        )
        assertEquals(0x04.toByte(), OemTypeAProfile.GOOGLE_T4T.laBitFrameSdd)
        assertEquals(0x00.toByte(), OemTypeAProfile.GOOGLE_T4T.laPlatformConfig)
        assertEquals(0x06.toByte(), OemTypeAProfile.CTS_TYPE_4A.laBitFrameSdd)
        assertEquals(0x0C.toByte(), OemTypeAProfile.CTS_TYPE_4A.laPlatformConfig)
    }

    @Test
    fun autoBackendPriority_prefersOemApiWithRawNciFallback() {
        val bothCaps = NfcApiCapabilities(
            hasNfcOemExtension = true,
            hasPauseResumePolling = true,
            hasSendVendorNciMessage = true,
            hasVendorNciCallback = true,
            hasOemEmulateTypeATag = true,
        )
        val rawOnlyCaps = bothCaps.copy(hasOemEmulateTypeATag = false)

        // Auto (0): prefers OEM API when present, falls back to Raw NCI if it fails
        assertTrue(NciConfigBuilder.shouldTryOemFirst(0, bothCaps))
        assertTrue(NciConfigBuilder.shouldFallbackToRawNci(0, bothCaps))
        // Auto (0) on Xiaomi/non-OEM devices: skips OEM API and goes directly to Raw NCI
        assertFalse(NciConfigBuilder.shouldTryOemFirst(0, rawOnlyCaps))
        // Forced Raw NCI (1): never tries OEM API
        assertFalse(NciConfigBuilder.shouldTryOemFirst(1, bothCaps))
        assertFalse(NciConfigBuilder.shouldFallbackToRawNci(1, bothCaps))
        // Forced OEM API (2): tries OEM API and does not silently fall back
        assertTrue(NciConfigBuilder.shouldTryOemFirst(2, bothCaps))
        assertFalse(NciConfigBuilder.shouldFallbackToRawNci(2, bothCaps))

        // Restore respects lastActiveBackend even after user changes backendMode
        assertTrue(NciConfigBuilder.shouldTryOemFirstForRestore(backendMode = 1, lastActiveBackend = 2, caps = bothCaps))
        assertFalse(NciConfigBuilder.shouldTryOemFirstForRestore(backendMode = 2, lastActiveBackend = 1, caps = bothCaps))
        assertTrue(NciConfigBuilder.shouldTryOemFirstForRestore(backendMode = 0, lastActiveBackend = 0, caps = bothCaps))
        assertFalse(NciConfigBuilder.shouldTryOemFirstForRestore(backendMode = 1, lastActiveBackend = 0, caps = bothCaps))
    }

    @Test
    fun verifyRestoredOriginalConfig_acceptsExactAndRotatedRandomUidAndRejectsStatic() {
        val snap = listOf(
            NciParam(0x85, byteArrayOf(0x01)),
            NciParam(0x30, byteArrayOf(0x04)),
            NciParam(0x31, byteArrayOf(0x00)),
            NciParam(0x32, byteArrayOf(0x20)),
            NciParam(0x33, byteArrayOf(0x08, 0x01, 0x02, 0x03)),
            NciParam(0x58, byteArrayOf(0x00)),
        )
        assertTrue(NciConfigBuilder.verifyRestoredOriginalConfig(snap, snap))

        // Controller rotated random 08:xx:xx:xx UID after NFCC_CONFIG_CONTROL=0x01
        val rotatedRandom = snap.map {
            if (it.id == 0x33) NciParam(0x33, byteArrayOf(0x08, 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())) else it
        }
        assertTrue(NciConfigBuilder.verifyRestoredOriginalConfig(snap, rotatedRandom))

        // Controller still stuck on custom static UID
        val stillStatic = snap.map {
            if (it.id == 0x33) NciParam(0x33, byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())) else it
        }
        assertFalse(NciConfigBuilder.verifyRestoredOriginalConfig(snap, stillStatic))

        // NFCC_CONFIG_CONTROL still 0x00
        val wrongControl = snap.map {
            if (it.id == 0x85) NciParam(0x85, byteArrayOf(0x00)) else it
        }
        assertFalse(NciConfigBuilder.verifyRestoredOriginalConfig(snap, wrongControl))
    }
}
