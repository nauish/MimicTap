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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors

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
 * Coroutine-based NCI 2.0 transport built over NfcReflector and NciTlv.
 */
class NciTransport(private val context: Context) {

    private val callbackExecutor = Executors.newSingleThreadExecutor()

    fun getAdapter(): NfcAdapter? = NfcAdapter.getDefaultAdapter(context)

    fun hasWriteSecureSettings(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun coreGetConfig(
        paramIds: List<Int> = NciConstants.DEFAULT_PROBE_PARAM_IDS,
        timeoutMs: Long = 3_000L,
    ): Result<CoreGetConfigResponse> = withContext(Dispatchers.IO) {
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("NFC adapter unavailable"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("NFC is disabled"))
        }

        val payload = NciTlv.encodeCoreGetConfig(paramIds)
        sendAndAwait(
            adapter = adapter,
            gid = NciConstants.GID_CORE,
            oid = NciConstants.OID_CORE_GET_CONFIG,
            payload = payload,
            timeoutMs = timeoutMs,
        ).mapCatching { rspPayload ->
            NciTlv.decodeCoreGetConfigResponse(rspPayload)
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

        val payload = NciTlv.encodeCoreSetConfig(params)
        sendAndAwait(
            adapter = adapter,
            gid = NciConstants.GID_CORE,
            oid = NciConstants.OID_CORE_SET_CONFIG,
            payload = payload,
            timeoutMs = timeoutMs,
        ).mapCatching { rspPayload ->
            NciTlv.decodeCoreSetConfigResponse(rspPayload)
        }
    }

    /**
     * Strictly read-only diagnostic probe: checks permissions, reflected APIs,
     * and issues CORE_GET_CONFIG without writing any controller state.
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
        val result = coreGetConfig(NciConstants.DEFAULT_PROBE_PARAM_IDS)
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

    private suspend fun sendAndAwait(
        adapter: NfcAdapter,
        gid: Int,
        oid: Int,
        payload: ByteArray,
        timeoutMs: Long,
    ): Result<ByteArray> {
        val deferred = CompletableDeferred<ByteArray>()
        var handle: AutoCloseable? = null
        return try {
            handle = NfcReflector.registerVendorNciCallback(
                adapter = adapter,
                executor = callbackExecutor,
                onResponse = { rspGid, rspOid, rspPayload ->
                    if ((rspGid and 0x0F) == (gid and 0x0F) && (rspOid and 0x3F) == (oid and 0x3F)) {
                        deferred.complete(rspPayload)
                    }
                },
            )

            val sendStatus = NfcReflector.sendVendorNciMessage(
                adapter = adapter,
                mt = NciConstants.MT_COMMAND,
                gid = gid,
                oid = oid,
                payload = payload,
            )
            if (sendStatus != 0) {
                return Result.failure(
                    IllegalStateException("sendVendorNciMessage returned non-zero status: $sendStatus")
                )
            }

            val responseBytes = withTimeout(timeoutMs) { deferred.await() }
            Result.success(responseBytes)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            handle?.close()
        }
    }
}
