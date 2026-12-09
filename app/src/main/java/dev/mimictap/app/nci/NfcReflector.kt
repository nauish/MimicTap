package dev.mimictap.app.nci

import android.nfc.NfcAdapter
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.Executor

data class NfcApiCapabilities(
    val hasNfcOemExtension: Boolean,
    val hasPauseResumePolling: Boolean,
    val hasSendVendorNciMessage: Boolean,
    val hasVendorNciCallback: Boolean,
    val hasPixelEmulateTypeATag: Boolean,
) {
    val supportsRawNci: Boolean
        get() = hasSendVendorNciMessage && hasVendorNciCallback
}

/**
 * Reflection bridge for Android 15/16 hidden/system NFC NCI and OEM Extension APIs.
 */
object NfcReflector {

    private const val CALLBACK_CLASS_NAME = "android.nfc.NfcAdapter\$NfcVendorNciCallback"

    fun inspectCapabilities(adapter: NfcAdapter?): NfcApiCapabilities {
        val adapterClass = NfcAdapter::class.java
        val callbackClass = runCatching { Class.forName(CALLBACK_CLASS_NAME) }.getOrNull()

        val hasSendVendor = runCatching {
            adapterClass.getMethod(
                "sendVendorNciMessage",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                ByteArray::class.java,
            )
        }.isSuccess

        val hasRegisterCallback = callbackClass != null && runCatching {
            adapterClass.getMethod("registerNfcVendorNciCallback", Executor::class.java, callbackClass)
            adapterClass.getMethod("unregisterNfcVendorNciCallback", callbackClass)
        }.isSuccess

        val oemExt = adapter?.let { runCatching { getOemExtension(it) }.getOrNull() }
        val oemClass = oemExt?.javaClass
            ?: runCatching { Class.forName("android.nfc.NfcOemExtension") }.getOrNull()

        val hasPauseResume = oemClass != null &&
            findPausePollingMethod(oemClass) != null &&
            runCatching { oemClass.getMethod("resumePolling") }.isSuccess

        val hasPixelEmulate = oemClass != null &&
            oemClass.methods.any { it.name == "emulateNfcTechnologyATag" }

        return NfcApiCapabilities(
            hasNfcOemExtension = oemExt != null || oemClass != null,
            hasPauseResumePolling = hasPauseResume,
            hasSendVendorNciMessage = hasSendVendor,
            hasVendorNciCallback = hasRegisterCallback,
            hasPixelEmulateTypeATag = hasPixelEmulate,
        )
    }

    fun registerVendorNciCallback(
        adapter: NfcAdapter,
        executor: Executor,
        onResponse: (gid: Int, oid: Int, payload: ByteArray) -> Unit,
        onNotification: (gid: Int, oid: Int, payload: ByteArray) -> Unit = { _, _, _ -> },
    ): AutoCloseable {
        val callbackInterface = Class.forName(CALLBACK_CLASS_NAME)
        val proxy = Proxy.newProxyInstance(
            callbackInterface.classLoader,
            arrayOf(callbackInterface),
        ) { _, method, args ->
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
                "hashCode" -> System.identityHashCode(this)
                "equals" -> false
                else -> null
            }
        }

        val registerMethod = NfcAdapter::class.java.getMethod(
            "registerNfcVendorNciCallback",
            Executor::class.java,
            callbackInterface,
        )
        val unregisterMethod = NfcAdapter::class.java.getMethod(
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
        val method = NfcAdapter::class.java.getMethod(
            "sendVendorNciMessage",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            ByteArray::class.java,
        )
        return (invokeUnwrapping { method.invoke(adapter, mt, gid, oid, payload) } as? Int) ?: -1
    }

    fun pausePolling(adapter: NfcAdapter, timeoutMs: Long = 5_000L) {
        val oem = getOemExtension(adapter)
        val method = findPausePollingMethod(oem.javaClass)
            ?: throw NoSuchMethodException("NfcOemExtension.pausePolling not found")
        val arg: Any = if (method.parameterTypes[0] == Int::class.javaPrimitiveType) {
            timeoutMs.toInt()
        } else {
            timeoutMs
        }
        invokeUnwrapping { method.invoke(oem, arg) }
    }

    fun resumePolling(adapter: NfcAdapter) {
        val oem = getOemExtension(adapter)
        val method = oem.javaClass.getMethod("resumePolling")
        invokeUnwrapping { method.invoke(oem) }
    }

    /**
     * Pixel-specific Android 15/16 OEM API fallback (`NfcOemExtension.emulateNfcTechnologyATag`).
     * Passing null restores default UID behavior on supported Pixel builds.
     */
    fun emulatePixelTypeATag(adapter: NfcAdapter, uid: ByteArray?): Boolean {
        val oem = getOemExtension(adapter)
        val method = oem.javaClass.methods.firstOrNull {
            it.name == "emulateNfcTechnologyATag" &&
                it.parameterCount == 1 &&
                it.parameterTypes[0] == ByteArray::class.java
        } ?: throw NoSuchMethodException("NfcOemExtension.emulateNfcTechnologyATag(byte[]) not found")
        val res = invokeUnwrapping { method.invoke(oem, uid) }
        return (res as? Boolean) ?: true
    }

    private fun getOemExtension(adapter: NfcAdapter): Any {
        val method = NfcAdapter::class.java.getMethod("getNfcOemExtension")
        return invokeUnwrapping { method.invoke(adapter) }
            ?: throw IllegalStateException("getNfcOemExtension() returned null")
    }

    private fun findPausePollingMethod(oemClass: Class<*>): Method? {
        return runCatching { oemClass.getMethod("pausePolling", Long::class.javaPrimitiveType) }.getOrNull()
            ?: runCatching { oemClass.getMethod("pausePolling", Int::class.javaPrimitiveType) }.getOrNull()
    }

    private inline fun <T> invokeUnwrapping(block: () -> T): T {
        return try {
            block()
        } catch (e: InvocationTargetException) {
            throw (e.targetException ?: e)
        }
    }
}
