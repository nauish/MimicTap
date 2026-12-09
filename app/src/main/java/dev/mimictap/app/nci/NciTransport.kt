package dev.mimictap.app.nci

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executor

data class DiagnosticProbeReport(
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val hasNfcHardware: Boolean,
    val isNfcEnabled: Boolean,
    val hasWriteSecureSettings: Boolean,
    val capabilities: NfcApiCapabilities,
    val response: CoreGetConfigResponse? = null,
    val latencyMs: Long? = null,
    val error: String? = null,
) {
    fun toPlainText(): String = buildString {
        appendLine("MimicTap Read-Only NCI Diagnostic Report")
        appendLine("Device: $deviceModel (Android $androidVersion, SDK $sdkInt)")
        appendLine("NFC Hardware: $hasNfcHardware | Enabled: $isNfcEnabled")
        appendLine("WRITE_SECURE_SETTINGS: $hasWriteSecureSettings")
        appendLine("APIs: oemExt=${capabilities.hasNfcOemExtension}, pauseResume=${capabilities.hasPauseResumePolling}, sendVendorNci=${capabilities.hasSendVendorNciMessage}, callback=${capabilities.hasVendorNciCallback}, pixelEmulate=${capabilities.hasPixelEmulateTypeATag}")
        if (response != null) {
            appendLine("CORE_GET_CONFIG: ${NciConstants.statusName(response.status)} (${latencyMs ?: 0} ms)")
            for (param in response.params) {
                appendLine("  ${param.idHex} (${NciConstants.paramName(param.id)}): ${param.valueHex}")
            }
        }
        if (error != null) {
            appendLine("Error: $error")
        }
    }
}

/**
 * Pure NCI session operations interface so higher-level workflows can be unit-tested on the JVM.
 */
interface NciSessionOps {
    suspend fun coreGetConfig(
        paramIds: List<Int>,
        timeoutMs: Long = 3_000L,
    ): Result<CoreGetConfigResponse>

    suspend fun coreSetConfig(
        params: List<NciParam>,
        timeoutMs: Long = 3_000L,
    ): Result<CoreSetConfigResponse>

    /**
     * Tries a single combined CORE_GET_CONFIG; if the controller rejects it or omits
     * parameters (e.g., an unsupported Type-F ID on a non-FeliCa device), falls back
     * to querying each missing parameter individually.
     */
    suspend fun coreGetConfigWithFallback(
        paramIds: List<Int>,
        timeoutMs: Long = 3_000L,
    ): Result<CoreGetConfigResponse> {
        val collected = LinkedHashMap<Int, NciParam>()
        val missing = ArrayList(paramIds)
        var lastRawPayload = ByteArray(0)
        var lastError: Throwable? = null

        val combined = coreGetConfig(paramIds, timeoutMs)
        combined.fold(
            onSuccess = { rsp ->
                lastRawPayload = rsp.rawPayload
                if (rsp.isOk) {
                    for (param in rsp.params) {
                        collected[param.id and 0xFF] = param
                        missing.remove(param.id and 0xFF)
                    }
                    if (missing.isEmpty()) {
                        return Result.success(rsp)
                    }
                } else {
                    lastError = IllegalStateException(
                        "Combined CORE_GET_CONFIG returned ${NciConstants.statusName(rsp.status)}"
                    )
                }
            },
            onFailure = { err ->
                lastError = err
                if (err is NciTransportFatalException) {
                    return Result.failure(err)
                }
            },
        )

        for (id in ArrayList(missing)) {
            val single = coreGetConfig(listOf(id), timeoutMs)
            single.fold(
                onSuccess = { rsp ->
                    if (rsp.isOk) {
                        lastRawPayload = rsp.rawPayload
                        rsp.params.firstOrNull { (it.id and 0xFF) == (id and 0xFF) }?.let { param ->
                            collected[id and 0xFF] = param
                            missing.remove(id)
                        }
                    }
                },
                onFailure = { err ->
                    lastError = err
                    if (err is NciTransportFatalException) {
                        return if (collected.isNotEmpty()) {
                            Result.success(
                                CoreGetConfigResponse(
                                    status = NciConstants.STATUS_OK,
                                    params = collected.values.toList(),
                                    rawPayload = lastRawPayload,
                                )
                            )
                        } else {
                            Result.failure(err)
                        }
                    }
                },
            )
        }

        return if (collected.isNotEmpty()) {
            Result.success(
                CoreGetConfigResponse(
                    status = NciConstants.STATUS_OK,
                    params = collected.values.toList(),
                    rawPayload = lastRawPayload,
                )
            )
        } else {
            Result.failure(lastError ?: IllegalStateException("No NCI parameters could be read"))
        }
    }
}

/**
 * Marks a transport-level failure (framework rejection or timeout) where retrying
 * remaining individual GET_CONFIG calls would only waste time.
 */
class NciTransportFatalException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/**
 * Reusable NCI session that registers a single NfcVendorNciCallback for the duration
 * of a multi-command transaction (snapshot -> set -> Type-F -> verify) and uses a
 * zero-thread inline Executor.
 */
class NciSession(
    private val adapter: NfcAdapter,
) : NciSessionOps, AutoCloseable {

    private val sendMutex = Mutex()

    @Volatile
    private var expectedGid: Int = -1

    @Volatile
    private var expectedOid: Int = -1

    @Volatile
    private var pendingDeferred: CompletableDeferred<ByteArray>? = null

    private val callbackHandle: AutoCloseable = NfcReflector.registerVendorNciCallback(
        adapter = adapter,
        executor = DIRECT_EXECUTOR,
        onResponse = { rspGid, rspOid, rspPayload ->
            val deferred = pendingDeferred
            if (deferred != null &&
                (rspGid and 0x0F) == (expectedGid and 0x0F) &&
                (rspOid and 0x3F) == (expectedOid and 0x3F)
            ) {
                deferred.complete(rspPayload.copyOf())
            }
        },
    )

    override suspend fun coreGetConfig(
        paramIds: List<Int>,
        timeoutMs: Long,
    ): Result<CoreGetConfigResponse> {
        val payload = NciTlv.encodeCoreGetConfig(paramIds)
        return sendAndAwait(
            gid = NciConstants.GID_CORE,
            oid = NciConstants.OID_CORE_GET_CONFIG,
            payload = payload,
            timeoutMs = timeoutMs,
        ).mapCatching { rspPayload ->
            NciTlv.decodeCoreGetConfigResponse(rspPayload)
        }
    }

    override suspend fun coreSetConfig(
        params: List<NciParam>,
        timeoutMs: Long,
    ): Result<CoreSetConfigResponse> {
        val payload = NciTlv.encodeCoreSetConfig(params)
        return sendAndAwait(
            gid = NciConstants.GID_CORE,
            oid = NciConstants.OID_CORE_SET_CONFIG,
            payload = payload,
            timeoutMs = timeoutMs,
        ).mapCatching { rspPayload ->
            NciTlv.decodeCoreSetConfigResponse(rspPayload)
        }
    }

    private suspend fun sendAndAwait(
        gid: Int,
        oid: Int,
        payload: ByteArray,
        timeoutMs: Long,
    ): Result<ByteArray> = sendMutex.withLock {
        val deferred = CompletableDeferred<ByteArray>()
        expectedGid = gid and 0x0F
        expectedOid = oid and 0x3F
        pendingDeferred = deferred
        return@withLock try {
            val sendStatus = NfcReflector.sendVendorNciMessage(
                adapter = adapter,
                mt = NciConstants.MT_COMMAND,
                gid = gid,
                oid = oid,
                payload = payload,
            )
            if (sendStatus != 0) {
                Result.failure(
                    NciTransportFatalException("sendVendorNciMessage returned non-zero status: $sendStatus")
                )
            } else {
                val responseBytes = withTimeout(timeoutMs) { deferred.await() }
                Result.success(responseBytes)
            }
        } catch (t: kotlinx.coroutines.TimeoutCancellationException) {
            Result.failure(NciTransportFatalException("Timeout waiting for NFCC response (${timeoutMs}ms)", t))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            pendingDeferred = null
            expectedGid = -1
            expectedOid = -1
        }
    }

    override fun close() {
        pendingDeferred?.cancel()
        pendingDeferred = null
        callbackHandle.close()
    }

    companion object {
        private val DIRECT_EXECUTOR = Executor { runnable -> runnable.run() }
    }
}

/**
 * Coroutine-based NCI 2.0 transport built over NfcReflector and NciTlv.
 */
class NciTransport(private val context: Context) {

    fun getAdapter(): NfcAdapter? = NfcAdapter.getDefaultAdapter(context)

    fun hasWriteSecureSettings(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun <T> withSession(
        adapter: NfcAdapter,
        block: suspend (NciSession) -> T,
    ): T = withContext(Dispatchers.IO) {
        NciSession(adapter).use { session ->
            block(session)
        }
    }

    suspend fun coreGetConfig(
        paramIds: List<Int> = NciConstants.DEFAULT_PROBE_PARAM_IDS,
        timeoutMs: Long = 3_000L,
    ): Result<CoreGetConfigResponse> = withContext(Dispatchers.IO) {
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("NFC adapter unavailable"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("NFC is disabled"))
        }
        runCatching {
            NciSession(adapter).use { session ->
                session.coreGetConfig(paramIds, timeoutMs).getOrThrow()
            }
        }
    }

    suspend fun coreGetConfigWithFallback(
        paramIds: List<Int> = NciConstants.DEFAULT_PROBE_PARAM_IDS,
        timeoutMs: Long = 3_000L,
    ): Result<CoreGetConfigResponse> = withContext(Dispatchers.IO) {
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("NFC adapter unavailable"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("NFC is disabled"))
        }
        runCatching {
            NciSession(adapter).use { session ->
                session.coreGetConfigWithFallback(paramIds, timeoutMs).getOrThrow()
            }
        }
    }

    suspend fun coreSetConfig(
        params: List<NciParam>,
        timeoutMs: Long = 3_000L,
    ): Result<CoreSetConfigResponse> = withContext(Dispatchers.IO) {
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("NFC adapter unavailable"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("NFC is disabled"))
        }
        runCatching {
            NciSession(adapter).use { session ->
                session.coreSetConfig(params, timeoutMs).getOrThrow()
            }
        }
    }

    /**
     * Strictly read-only diagnostic probe: checks permissions, reflected APIs,
     * and issues CORE_GET_CONFIG (with per-parameter fallback) without writing any controller state.
     */
    suspend fun runReadOnlyDiagnosticProbe(): DiagnosticProbeReport = withContext(Dispatchers.IO) {
        val adapter = getAdapter()
        val hasHardware = adapter != null
        val isEnabled = adapter?.isEnabled == true
        val hasPerm = hasWriteSecureSettings()
        val caps = NfcReflector.inspectCapabilities(adapter)
        val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})"

        if (!hasHardware) {
            return@withContext DiagnosticProbeReport(
                deviceModel = deviceModel,
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                hasNfcHardware = false,
                isNfcEnabled = false,
                hasWriteSecureSettings = hasPerm,
                capabilities = caps,
                error = "No NFC hardware detected on this device.",
            )
        }
        if (!isEnabled) {
            return@withContext DiagnosticProbeReport(
                deviceModel = deviceModel,
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                hasNfcHardware = true,
                isNfcEnabled = false,
                hasWriteSecureSettings = hasPerm,
                capabilities = caps,
                error = "NFC is turned off. Enable NFC and run the probe again.",
            )
        }
        if (!hasPerm) {
            return@withContext DiagnosticProbeReport(
                deviceModel = deviceModel,
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                hasNfcHardware = true,
                isNfcEnabled = true,
                hasWriteSecureSettings = false,
                capabilities = caps,
                error = "WRITE_SECURE_SETTINGS is not granted yet. Run the ADB grant command first.",
            )
        }
        if (!caps.supportsRawNci) {
            return@withContext DiagnosticProbeReport(
                deviceModel = deviceModel,
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT,
                hasNfcHardware = true,
                isNfcEnabled = true,
                hasWriteSecureSettings = true,
                capabilities = caps,
                error = "Required raw NCI methods (sendVendorNciMessage / NfcVendorNciCallback) were not found.",
            )
        }

        val startMs = SystemClock.elapsedRealtime()
        val result = coreGetConfigWithFallback(NciConstants.DEFAULT_PROBE_PARAM_IDS)
        val elapsed = SystemClock.elapsedRealtime() - startMs

        DiagnosticProbeReport(
            deviceModel = deviceModel,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            hasNfcHardware = true,
            isNfcEnabled = true,
            hasWriteSecureSettings = true,
            capabilities = caps,
            response = result.getOrNull(),
            latencyMs = elapsed,
            error = result.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" },
        )
    }
}
