package dev.mimictap.app.nci

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NciWorkflowCoordinatorTest {

    private class FakeNciSession(
        initialParams: Map<Int, ByteArray> = defaultSnapshotMap(),
        private val rejectCombinedGet: Boolean = false,
        private val unsupportedGetIds: Set<Int> = emptySet(),
        private val rejectSetIds: Set<Int> = emptySet(),
        private val fatalOnGet: Boolean = false,
        private val onGetHook: ((callIndex: Int, ids: List<Int>, store: MutableMap<Int, ByteArray>) -> Unit)? = null,
    ) : NciSessionOps {
        val store = LinkedHashMap<Int, ByteArray>().apply {
            initialParams.forEach { (k, v) -> put(k, v.copyOf()) }
        }
        val getCalls = mutableListOf<List<Int>>()
        val setCalls = mutableListOf<List<NciParam>>()

        override suspend fun coreGetConfig(paramIds: List<Int>, timeoutMs: Long): Result<CoreGetConfigResponse> {
            val idx = getCalls.size
            getCalls.add(paramIds)
            if (fatalOnGet) {
                return Result.failure(NciTransportFatalException("simulated timeout"))
            }
            onGetHook?.invoke(idx, paramIds, store)
            if (rejectCombinedGet && paramIds.size > 1) {
                return Result.success(
                    CoreGetConfigResponse(
                        status = NciConstants.STATUS_INVALID_PARAM,
                        params = emptyList(),
                        rawPayload = byteArrayOf(NciConstants.STATUS_INVALID_PARAM.toByte(), 0x00),
                    )
                )
            }
            if (paramIds.any { it in unsupportedGetIds }) {
                return Result.success(
                    CoreGetConfigResponse(
                        status = NciConstants.STATUS_INVALID_PARAM,
                        params = emptyList(),
                        rawPayload = byteArrayOf(NciConstants.STATUS_INVALID_PARAM.toByte(), 0x00),
                    )
                )
            }
            val found = paramIds.mapNotNull { id ->
                store[id]?.let { NciParam(id, it.copyOf()) }
            }
            return Result.success(
                CoreGetConfigResponse(
                    status = NciConstants.STATUS_OK,
                    params = found,
                    rawPayload = byteArrayOf(0x00, found.size.toByte()),
                )
            )
        }

        override suspend fun coreSetConfig(params: List<NciParam>, timeoutMs: Long): Result<CoreSetConfigResponse> {
            setCalls.add(params)
            val invalid = params.map { it.id }.filter { it in rejectSetIds }
            if (invalid.isNotEmpty()) {
                return Result.success(
                    CoreSetConfigResponse(
                        status = NciConstants.STATUS_INVALID_PARAM,
                        invalidParamIds = invalid,
                        rawPayload = byteArrayOf(NciConstants.STATUS_INVALID_PARAM.toByte(), invalid.size.toByte()),
                    )
                )
            }
            for (p in params) {
                store[p.id] = p.value.copyOf()
            }
            return Result.success(
                CoreSetConfigResponse(
                    status = NciConstants.STATUS_OK,
                    invalidParamIds = emptyList(),
                    rawPayload = byteArrayOf(0x00, 0x00),
                )
            )
        }
    }

    @Test
    fun coreGetConfigWithFallback_fallsBackToIndividualGetsWhenCombinedRejected() = runBlocking {
        val session = FakeNciSession(
            rejectCombinedGet = true,
            unsupportedGetIds = setOf(NciConstants.PARAM_LF_T3T_FLAGS2),
        )
        val rsp = session.coreGetConfigWithFallback(
            listOf(
                NciConstants.PARAM_LA_NFCID1,
                NciConstants.PARAM_LF_T3T_FLAGS2,
                NciConstants.PARAM_NFCC_CONFIG_CONTROL,
            )
        ).getOrThrow()

        assertTrue(rsp.isOk)
        assertEquals(
            listOf(NciConstants.PARAM_LA_NFCID1, NciConstants.PARAM_NFCC_CONFIG_CONTROL),
            rsp.params.map { it.id },
        )
        // 1 combined + 3 individual
        assertEquals(4, session.getCalls.size)
    }

    @Test
    fun coreGetConfigWithFallback_shortCircuitsOnFatalTransportError() = runBlocking {
        val session = FakeNciSession(fatalOnGet = true)
        val res = session.coreGetConfigWithFallback(NciConstants.DEFAULT_PROBE_PARAM_IDS)
        assertTrue(res.isFailure)
        assertEquals(1, session.getCalls.size)
    }

    @Test
    fun applyRawUid_happyPath_verifiesExactProfileWithoutReapply() = runBlocking {
        val session = FakeNciSession()
        val targetUid = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val delays = mutableListOf<Long>()

        val outcome = NciWorkflowCoordinator.applyRawUid(
            session = session,
            uid = targetUid,
            muteTypeF = false,
            rollbackSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            onSaveTypeFOriginals = {},
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = { delays.add(it) },
        )

        assertTrue(outcome is RawApplyOutcome.Success)
        outcome as RawApplyOutcome.Success
        assertArrayEquals(targetUid, outcome.verifiedUid)
        assertTrue(outcome.exactProfile)
        assertFalse(outcome.reappliedAfterResume)
        assertEquals(listOf(NciWorkflowCoordinator.POST_RESUME_SETTLE_MS), delays)
        assertEquals(1, session.setCalls.size)
    }

    @Test
    fun applyRawUid_triggersPostResumeReapplyWhenStackClobbersRatsTb1() = runBlocking {
        val targetUid = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        var clobberedOnce = false
        val session = FakeNciSession(
            onGetHook = { _, _, store ->
                if (!clobberedOnce) {
                    clobberedOnce = true
                    // Simulate NFC stack resetting 0x58 back to 0x00 during resumePolling()
                    store[NciConstants.PARAM_LI_A_RATS_TB1] = byteArrayOf(0x00)
                }
            }
        )
        val delays = mutableListOf<Long>()

        val outcome = NciWorkflowCoordinator.applyRawUid(
            session = session,
            uid = targetUid,
            muteTypeF = false,
            rollbackSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            onSaveTypeFOriginals = {},
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = { delays.add(it) },
        )

        assertTrue(outcome is RawApplyOutcome.Success)
        outcome as RawApplyOutcome.Success
        assertTrue(outcome.exactProfile)
        assertTrue(outcome.reappliedAfterResume)
        assertEquals(
            listOf(
                NciWorkflowCoordinator.POST_RESUME_SETTLE_MS,
                NciWorkflowCoordinator.POST_REAPPLY_SETTLE_MS,
            ),
            delays,
        )
        assertEquals(2, session.setCalls.size)
    }

    @Test
    fun applyRawUid_nonFatalTypeFMuteSucceedsEvenIfOneTypeFParamRejected() = runBlocking {
        val session = FakeNciSession(
            rejectSetIds = setOf(NciConstants.PARAM_LF_T3T_FLAGS2),
        )
        val targetUid = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte())
        var savedTypeF: List<NciParam> = emptyList()
        var typeFMuted = false

        val outcome = NciWorkflowCoordinator.applyRawUid(
            session = session,
            uid = targetUid,
            muteTypeF = true,
            rollbackSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            onSaveTypeFOriginals = { savedTypeF = it; typeFMuted = true },
            getTypeFOriginals = { savedTypeF },
            isTypeFMuted = { typeFMuted },
            onClearTypeFOriginals = { savedTypeF = emptyList(); typeFMuted = false },
            delayFn = {},
        )

        assertTrue(outcome is RawApplyOutcome.Success)
        assertTrue(typeFMuted)
        assertEquals(2, savedTypeF.size)
        // 0x50 was silenced even though 0x53 was rejected
        assertArrayEquals(byteArrayOf(0x00), session.store[NciConstants.PARAM_LF_PROTOCOL])
        // 0x53 kept its original value
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xFF.toByte()), session.store[NciConstants.PARAM_LF_T3T_FLAGS2])
    }

    @Test
    fun applyRawUid_rollsBackOriginalSnapshotWhenControllerNeverRetainsUid() = runBlocking {
        val targetUid = byteArrayOf(0x12, 0x34, 0x56, 0x78)
        val originalUid = byteArrayOf(0x08, 0x01, 0x02, 0x03)
        val session = FakeNciSession(
            onGetHook = { _, _, store ->
                // Controller always reverts LA_NFCID1 back to random UID on readback
                store[NciConstants.PARAM_LA_NFCID1] = originalUid.copyOf()
            }
        )

        val outcome = NciWorkflowCoordinator.applyRawUid(
            session = session,
            uid = targetUid,
            muteTypeF = false,
            rollbackSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            onSaveTypeFOriginals = {},
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = {},
        )

        assertTrue(outcome is RawApplyOutcome.Failure)
        outcome as RawApplyOutcome.Failure
        assertTrue(outcome.error is RawApplyError.ReadbackMismatch)
        assertTrue(outcome.rolledBack)
        // Last SET_CONFIG restored original NFCC_CONFIG_CONTROL=0x01
        assertArrayEquals(byteArrayOf(0x01), session.store[NciConstants.PARAM_NFCC_CONFIG_CONTROL])
    }

    @Test
    fun restoreRawOriginal_skipsWriteWhenHardwareAlreadyMatchesSnapshot() = runBlocking {
        val session = FakeNciSession()
        var pauseCalled = false
        val delays = mutableListOf<Long>()

        val outcome = NciWorkflowCoordinator.restoreRawOriginal(
            session = session,
            originalSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> pauseCalled = true; block(); true },
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = { delays.add(it) },
        )

        assertTrue(outcome is RawRestoreOutcome.Success)
        outcome as RawRestoreOutcome.Success
        assertTrue(outcome.skippedWrite)
        assertFalse(pauseCalled)
        assertTrue(session.setCalls.isEmpty())
        assertTrue(delays.isEmpty())
    }

    @Test
    fun restoreRawOriginal_writesAndVerifiesRotatedRandomUid() = runBlocking {
        val activeMap = defaultSnapshotMap().toMutableMap().apply {
            put(NciConstants.PARAM_NFCC_CONFIG_CONTROL, byteArrayOf(0x00))
            put(NciConstants.PARAM_LA_NFCID1, byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte()))
            put(NciConstants.PARAM_LI_A_RATS_TB1, byteArrayOf(0x40))
        }
        val rotatedUid = byteArrayOf(0x08, 0x99.toByte(), 0x88.toByte(), 0x77.toByte())
        val session = FakeNciSession(
            initialParams = activeMap,
            onGetHook = { callIdx, _, store ->
                // On post-restore verification readback, simulate ST54L generating a fresh random 08:xx:xx:xx UID
                if (callIdx >= 1) {
                    store[NciConstants.PARAM_LA_NFCID1] = rotatedUid.copyOf()
                }
            }
        )
        val delays = mutableListOf<Long>()

        val outcome = NciWorkflowCoordinator.restoreRawOriginal(
            session = session,
            originalSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = { delays.add(it) },
        )

        assertTrue(outcome is RawRestoreOutcome.Success)
        outcome as RawRestoreOutcome.Success
        assertFalse(outcome.skippedWrite)
        assertArrayEquals(rotatedUid, outcome.verifiedUid)
        assertEquals(listOf(NciWorkflowCoordinator.POST_RESTORE_SETTLE_MS), delays)
        assertEquals(1, session.setCalls.size)
    }

    @Test
    fun restoreRawOriginal_failsWithVerifyMismatchWhenControllerKeepsStaticUid() = runBlocking {
        val staticUid = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val activeMap = defaultSnapshotMap().toMutableMap().apply {
            put(NciConstants.PARAM_NFCC_CONFIG_CONTROL, byteArrayOf(0x00))
            put(NciConstants.PARAM_LA_NFCID1, staticUid)
            put(NciConstants.PARAM_LI_A_RATS_TB1, byteArrayOf(0x40))
        }
        val session = FakeNciSession(
            initialParams = activeMap,
            onGetHook = { _, _, store ->
                // Simulate controller ignoring restore and keeping the static UID
                store[NciConstants.PARAM_LA_NFCID1] = staticUid.copyOf()
            }
        )

        val outcome = NciWorkflowCoordinator.restoreRawOriginal(
            session = session,
            originalSnapshot = defaultSnapshotParams(),
            withPausedPolling = { block -> block(); true },
            getTypeFOriginals = { emptyList() },
            isTypeFMuted = { false },
            onClearTypeFOriginals = {},
            delayFn = {},
        )

        assertTrue(outcome is RawRestoreOutcome.Failure)
        outcome as RawRestoreOutcome.Failure
        assertTrue(outcome.error is RawRestoreError.VerifyMismatch)
        assertEquals("DE:AD:BE:EF", (outcome.error as RawRestoreError.VerifyMismatch).actualUidHex)
    }

    companion object {
        private fun defaultSnapshotMap(): Map<Int, ByteArray> = mapOf(
            NciConstants.PARAM_NFCC_CONFIG_CONTROL to byteArrayOf(0x01),
            NciConstants.PARAM_LA_BIT_FRAME_SDD to byteArrayOf(0x04),
            NciConstants.PARAM_LA_PLATFORM_CONFIG to byteArrayOf(0x00),
            NciConstants.PARAM_LA_SEL_INFO to byteArrayOf(0x20),
            NciConstants.PARAM_LA_NFCID1 to byteArrayOf(0x08, 0x01, 0x02, 0x03),
            NciConstants.PARAM_LI_A_RATS_TB1 to byteArrayOf(0x00),
            NciConstants.PARAM_LF_PROTOCOL to byteArrayOf(0x02),
            NciConstants.PARAM_LF_T3T_FLAGS2 to byteArrayOf(0xFF.toByte(), 0xFF.toByte()),
        )

        private fun defaultSnapshotParams(): List<NciParam> =
            defaultSnapshotMap().entries.map { (id, v) -> NciParam(id, v.copyOf()) }
    }
}
