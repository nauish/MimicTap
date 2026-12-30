package dev.mimictap.app.nci

import android.nfc.NfcAdapter
import android.os.Build
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor

data class NfcApiCapabilities(
    val hasNfcOemExtension: Boolean,
    val hasPauseResumePolling: Boolean,
    val hasSendVendorNciMessage: Boolean,
    val hasVendorNciCallback: Boolean,
    val hasOemEmulateTypeATag: Boolean,
) {
    val supportsRawNci: Boolean
        get() = hasSendVendorNciMessage && hasVendorNciCallback
}

data class OemTypeAProfile(
    val name: String,
    val laBitFrameSdd: Byte,
    val laPlatformConfig: Byte,
    val laSelInfo: Byte = 0x20,
    val liARatsTb1: Byte = 0x40,
) {
    companion object {
        val GOOGLE_T4T = OemTypeAProfile("google-t4t", laBitFrameSdd = 0x04, laPlatformConfig = 0x00)
        val CTS_TYPE_4A = OemTypeAProfile("cts-type-4a", laBitFrameSdd = 0x06, laPlatformConfig = 0x0C)

        fun candidatesForManufacturer(manufacturer: String?): List<OemTypeAProfile> =
            if ("google".equals(manufacturer, ignoreCase = true)) {
                listOf(GOOGLE_T4T)
            } else {
                listOf(GOOGLE_T4T, CTS_TYPE_4A)
            }

        fun forManufacturer(manufacturer: String?): OemTypeAProfile =
            candidatesForManufacturer(manufacturer).first()
    }
}

/**
 * Reflection bridge for Android 15/16 hidden/system NFC NCI and OEM Extension APIs.
 * Caches resolved Classes and Methods to avoid repeated reflection overhead.
 */
object NfcReflector {

    private const val CALLBACK_CLASS_NAME = "android.nfc.NfcAdapter\$NfcVendorNciCallback"
    private const val OEM_EXT_CLASS_NAME = "android.nfc.NfcOemExtension"

    private val EMULATE_TYPE_A_PARAM_TYPES: Array<Class<*>> = arrayOf(
        Boolean::class.javaPrimitiveType!!,
        Byte::class.javaPrimitiveType!!,
        Byte::class.javaPrimitiveType!!,
        Byte::class.javaPrimitiveType!!,
        ByteArray::class.java,
        Byte::class.javaPrimitiveType!!,
        ByteArray::class.java,
    )

    private data class MethodKey(
        val clazz: Class<*>,
        val name: String,
        val paramTypes: List<Class<*>>,
    )

    private val methodCache = ConcurrentHashMap<MethodKey, Method>()

    @Volatile
    private var cachedCallbackClass: Class<*>? = null

    @Volatile
    private var callbackClassLookedUp: Boolean = false

    @Volatile
    private var cachedCapabilities: NfcApiCapabilities? = null

    fun inspectCapabilities(adapter: NfcAdapter?): NfcApiCapabilities {
        cachedCapabilities?.let { if (adapter != null && adapter.isEnabled) return it }

        val adapterClass = adapter?.javaClass ?: NfcAdapter::class.java
        val callbackClass = getCallbackClassOrNull()

        val hasSendVendor = findMethodOrNull(
            adapterClass,
            "sendVendorNciMessage",
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            ByteArray::class.java,
        ) != null

        val hasRegisterCallback = callbackClass != null &&
            findMethodOrNull(adapterClass, "registerNfcVendorNciCallback", Executor::class.java, callbackClass) != null &&
            findMethodOrNull(adapterClass, "unregisterNfcVendorNciCallback", callbackClass) != null

        val oemExt = adapter?.let { runCatching { getOemExtension(it) }.getOrNull() }
        val oemClass = oemExt?.javaClass ?: runCatching { Class.forName(OEM_EXT_CLASS_NAME) }.getOrNull()

        val hasOemPauseResume = oemClass != null &&
            findPausePollingMethod(oemClass) != null &&
            findMethodOrNull(oemClass, "resumePolling") != null

        val hasHiddenAdapterPauseResume =
            findMethodOrNull(adapterClass, "pausePolling", Int::class.javaPrimitiveType!!) != null &&
                findMethodOrNull(adapterClass, "resumePolling") != null

        val hasOemEmulate = oemClass != null &&
            findMethodOrNull(oemClass, "emulateNfcTechnologyATag", *EMULATE_TYPE_A_PARAM_TYPES) != null

        val caps = NfcApiCapabilities(
            hasNfcOemExtension = oemExt != null || oemClass != null,
            hasPauseResumePolling = hasOemPauseResume || hasHiddenAdapterPauseResume,
            hasSendVendorNciMessage = hasSendVendor,
            hasVendorNciCallback = hasRegisterCallback,
            hasOemEmulateTypeATag = hasOemEmulate,
        )
        // Only cache positive/stable capabilities when NFC is enabled and OEM extension (if present) resolved cleanly,
        // so transient failures during NFC service restart are never latched for the process lifetime.
        val oemResolvedCleanly = !caps.hasNfcOemExtension || oemExt != null
        if (adapter != null && adapter.isEnabled && oemResolvedCleanly && (caps.supportsRawNci || caps.hasOemEmulateTypeATag)) {
            cachedCapabilities = caps
        }
        return caps
    }

    fun registerVendorNciCallback(
        adapter: NfcAdapter,
        executor: Executor,
        onResponse: (gid: Int, oid: Int, payload: ByteArray) -> Unit,
        onNotification: (gid: Int, oid: Int, payload: ByteArray) -> Unit = { _, _, _ -> },
    ): AutoCloseable {
        val callbackInterface = getCallbackClassOrNull()
            ?: throw ClassNotFoundException(CALLBACK_CLASS_NAME)
        val proxy = Proxy.newProxyInstance(
            callbackInterface.classLoader,
            arrayOf(callbackInterface),
        ) { proxyObj, method, args ->
            when (method.name) {
                "onVendorNciResponse" -> {
                    val gid = (args?.getOrNull(0) as? Int) ?: 0
                    val oid = (args?.getOrNull(1) as? Int) ?: 0
                    val payload = (args?.getOrNull(2) as? ByteArray) ?: ByteArray(0)
                    onResponse(gid, oid, payload)
                    null
                }
                "onVendorNciNotification" -> {
                    val gid = (args?.getOrNull(0) as? Int) ?: 0
                    val oid = (args?.getOrNull(1) as? Int) ?: 0
                    val payload = (args?.getOrNull(2) as? ByteArray) ?: ByteArray(0)
                    onNotification(gid, oid, payload)
                    null
                }
                "toString" -> "MimicTapNfcVendorNciCallback"
                "hashCode" -> System.identityHashCode(proxyObj)
                "equals" -> args != null && args.size == 1 && proxyObj === args[0]
                else -> null
            }
        }

        val registerMethod = requireMethod(
            adapter.javaClass,
            "registerNfcVendorNciCallback",
            Executor::class.java,
            callbackInterface,
        )
        val unregisterMethod = requireMethod(
            adapter.javaClass,
            "unregisterNfcVendorNciCallback",
            callbackInterface,
        )

        invokeUnwrapping { registerMethod.invoke(adapter, executor, proxy) }

        return AutoCloseable {
            runCatching {
                invokeUnwrapping { unregisterMethod.invoke(adapter, proxy) }
            }
        }
    }

    fun sendVendorNciMessage(
        adapter: NfcAdapter,
        mt: Int,
        gid: Int,
        oid: Int,
        payload: ByteArray,
    ): Int {
        val method = requireMethod(
            adapter.javaClass,
            "sendVendorNciMessage",
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            Int::class.javaPrimitiveType!!,
            ByteArray::class.java,
        )
        return (invokeUnwrapping { method.invoke(adapter, mt, gid, oid, payload) } as? Int) ?: -1
    }

    /**
     * Pauses NFC polling via NfcOemExtension.pausePolling(long/int), falling back to
     * hidden NfcAdapter.pausePolling(int) if OEM extension is unavailable.
     * Returns an AutoCloseable that resumes polling on close.
     */
    fun pausePolling(adapter: NfcAdapter, timeoutMs: Long = 40_000L): AutoCloseable {
        val oem = runCatching { getOemExtension(adapter) }.getOrNull()
        if (oem != null) {
            val pauseMethod = findPausePollingMethod(oem.javaClass)
            val resumeMethod = findMethodOrNull(oem.javaClass, "resumePolling")
            if (pauseMethod != null && resumeMethod != null) {
                val arg: Any = if (pauseMethod.parameterTypes[0] == Int::class.javaPrimitiveType) {
                    timeoutMs.toInt()
                } else {
                    timeoutMs
                }
                val result = invokeUnwrapping { pauseMethod.invoke(oem, arg) }
                verifyPollingReturn(result, "pause")
                return AutoCloseable {
                    val resumeRes = invokeUnwrapping { resumeMethod.invoke(oem) }
                    verifyPollingReturn(resumeRes, "resume")
                }
            }
        }

        val hiddenPause = findMethodOrNull(adapter.javaClass, "pausePolling", Int::class.javaPrimitiveType!!)
        val hiddenResume = findMethodOrNull(adapter.javaClass, "resumePolling")
        if (hiddenPause != null && hiddenResume != null) {
            val result = invokeUnwrapping { hiddenPause.invoke(adapter, timeoutMs.toInt()) }
            verifyPollingReturn(result, "pause")
            return AutoCloseable {
                val resumeRes = invokeUnwrapping { hiddenResume.invoke(adapter) }
                verifyPollingReturn(resumeRes, "resume")
            }
        }

        throw NoSuchMethodException("Neither NfcOemExtension.pausePolling nor NfcAdapter.pausePolling was found")
    }

    fun resumePolling(adapter: NfcAdapter) {
        val oem = runCatching { getOemExtension(adapter) }.getOrNull()
        if (oem != null) {
            val resumeMethod = findMethodOrNull(oem.javaClass, "resumePolling")
            if (resumeMethod != null) {
                val res = invokeUnwrapping { resumeMethod.invoke(oem) }
                verifyPollingReturn(res, "resume")
                return
            }
        }
        val hiddenResume = requireMethod(adapter.javaClass, "resumePolling")
        val res = invokeUnwrapping { hiddenResume.invoke(adapter) }
        verifyPollingReturn(res, "resume")
    }

    /**
     * Android 15/16 OEM API (`NfcOemExtension.emulateNfcTechnologyATag`).
     * Signature: int emulateNfcTechnologyATag(boolean enabled, byte laBitFrameSdd,
     *   byte laPlatformConfig, byte laSelInfo, byte[] uid, byte liARatsTb1, byte[] histBy)
     * Passing uid = null disables emulation and restores default UID behavior.
     */
    fun emulateOemTypeATag(
        adapter: NfcAdapter,
        uid: ByteArray?,
        profile: OemTypeAProfile? = null,
    ): Boolean {
        val oem = getOemExtension(adapter)
        val method = requireMethod(oem.javaClass, "emulateNfcTechnologyATag", *EMULATE_TYPE_A_PARAM_TYPES)
        val enabled = uid != null
        val uidArg = uid?.copyOf() ?: ByteArray(4)
        val candidates = when {
            profile != null -> listOf(profile)
            !enabled -> listOf(OemTypeAProfile.forManufacturer(Build.MANUFACTURER))
            else -> OemTypeAProfile.candidatesForManufacturer(Build.MANUFACTURER)
        }
        var lastError: Throwable? = null
        for ((index, candidate) in candidates.withIndex()) {
            val res = invokeUnwrapping {
                method.invoke(
                    oem,
                    enabled,
                    candidate.laBitFrameSdd,
                    candidate.laPlatformConfig,
                    candidate.laSelInfo,
                    uidArg,
                    candidate.liARatsTb1,
                    null,
                )
            }
            when (res) {
                is Int -> {
                    val statusCode: Int = res
                    when (statusCode) {
                        0 -> return true
                        1 -> throw IllegalStateException("NFC is disabled (OEM status 1)")
                        2 -> {
                            lastError = IllegalStateException(
                                "NFC controller rejected Type-A emulation for ${candidate.name} (OEM status 2)"
                            )
                            if (index < candidates.lastIndex) continue
                            throw lastError
                        }
                        else -> throw IllegalStateException("Unknown NFC OEM status: $statusCode")
                    }
                }
                is Boolean -> return res
                null -> throw IllegalStateException("Unexpected emulateNfcTechnologyATag return: null")
                else -> throw IllegalStateException("Unexpected emulateNfcTechnologyATag return: $res")
            }
        }
        throw (lastError ?: IllegalStateException("No OEM Type-A profiles available"))
    }

    private fun verifyPollingReturn(result: Any?, action: String) {
        if (result is Int && result != 1 && result != 2) {
            throw IllegalStateException("Could not $action NFC polling (status=$result)")
        }
    }

    private fun getOemExtension(adapter: NfcAdapter): Any {
        val method = requireMethod(adapter.javaClass, "getNfcOemExtension")
        return invokeUnwrapping { method.invoke(adapter) }
            ?: throw IllegalStateException("getNfcOemExtension() returned null")
    }

    private fun getCallbackClassOrNull(): Class<*>? {
        if (!callbackClassLookedUp) {
            cachedCallbackClass = runCatching { Class.forName(CALLBACK_CLASS_NAME) }.getOrNull()
            callbackClassLookedUp = true
        }
        return cachedCallbackClass
    }

    private fun findPausePollingMethod(oemClass: Class<*>): Method? =
        findMethodOrNull(oemClass, "pausePolling", Long::class.javaPrimitiveType!!)
            ?: findMethodOrNull(oemClass, "pausePolling", Int::class.javaPrimitiveType!!)

    private fun requireMethod(clazz: Class<*>, name: String, vararg paramTypes: Class<*>): Method =
        findMethodOrNull(clazz, name, *paramTypes)
            ?: throw NoSuchMethodException("${clazz.name}.$name(${paramTypes.joinToString { it.simpleName }})")

    private fun findMethodOrNull(clazz: Class<*>, name: String, vararg paramTypes: Class<*>): Method? {
        val key = MethodKey(clazz, name, paramTypes.toList())
        methodCache[key]?.let { return it }
        val resolved = runCatching { clazz.getMethod(name, *paramTypes) }.getOrNull()
            ?: runCatching {
                clazz.getDeclaredMethod(name, *paramTypes).apply {
                    runCatching { isAccessible = true }
                }
            }.getOrNull()
        if (resolved != null) {
            methodCache[key] = resolved
        }
        return resolved
    }

    private inline fun <T> invokeUnwrapping(block: () -> T): T {
        return try {
            block()
        } catch (e: InvocationTargetException) {
            throw (e.targetException ?: e)
        }
    }
}
