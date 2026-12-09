package dev.mimictap.app.nci

import dev.mimictap.app.nci.NciConstants.toHexString

data class NciParam(
    val id: Int,
    val value: ByteArray,
) {
    init {
        require(id in 0..0xFF) { "NCI parameter ID must fit in 1 byte: $id" }
        require(value.size <= 0xFF) { "NCI parameter value length must fit in 1 byte: ${value.size}" }
    }

    val idHex: String get() = "0x%02X".format(id and 0xFF)
    val valueHex: String get() = value.toHexString(" ")

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NciParam) return false
        return id == other.id && value.contentEquals(other.value)
    }

    override fun hashCode(): Int = 31 * id + value.contentHashCode()
}

data class CoreGetConfigResponse(
    val status: Int,
    val params: List<NciParam>,
    val rawPayload: ByteArray,
) {
    val isOk: Boolean get() = status == NciConstants.STATUS_OK

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CoreGetConfigResponse) return false
        return status == other.status &&
            params == other.params &&
            rawPayload.contentEquals(other.rawPayload)
    }

    override fun hashCode(): Int {
        var result = status
        result = 31 * result + params.hashCode()
        result = 31 * result + rawPayload.contentHashCode()
        return result
    }
}

data class CoreSetConfigResponse(
    val status: Int,
    val invalidParamIds: List<Int>,
    val rawPayload: ByteArray,
) {
    val isOk: Boolean get() = status == NciConstants.STATUS_OK && invalidParamIds.isEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CoreSetConfigResponse) return false
        return status == other.status &&
            invalidParamIds == other.invalidParamIds &&
            rawPayload.contentEquals(other.rawPayload)
    }

    override fun hashCode(): Int {
        var result = status
        result = 31 * result + invalidParamIds.hashCode()
        result = 31 * result + rawPayload.contentHashCode()
        return result
    }
}

/**
 * Encodes and decodes NCI 2.0 CORE_GET_CONFIG / CORE_SET_CONFIG TLV payloads.
 */
object NciTlv {

    /**
     * CORE_GET_CONFIG_CMD payload:
     * [Number of Parameter IDs (1 byte), ParamID_0, ParamID_1, ...]
     */
    fun encodeCoreGetConfig(paramIds: List<Int>): ByteArray {
        require(paramIds.size <= 0xFF) { "Too many parameter IDs: ${paramIds.size}" }
        val out = ByteArray(1 + paramIds.size)
        out[0] = paramIds.size.toByte()
        paramIds.forEachIndexed { index, id ->
            require(id in 0..0xFF) { "Invalid NCI param ID: $id" }
            out[index + 1] = id.toByte()
        }
        return out
    }

    /**
     * CORE_GET_CONFIG_RSP payload:
     * [Status (1 byte), Number of Parameters (1 byte), (ID, Len, Value[Len])...]
     */
    fun decodeCoreGetConfigResponse(payload: ByteArray): CoreGetConfigResponse {
        require(payload.isNotEmpty()) {
            "CORE_GET_CONFIG_RSP payload is empty"
        }
        val status = payload[0].toInt() and 0xFF
        if (payload.size == 1 && status != NciConstants.STATUS_OK) {
            return CoreGetConfigResponse(
                status = status,
                params = emptyList(),
                rawPayload = payload.copyOf(),
            )
        }
        require(payload.size >= 2) {
            "CORE_GET_CONFIG_RSP payload too short: ${payload.size} bytes"
        }
        val count = payload[1].toInt() and 0xFF
        val params = ArrayList<NciParam>(count)

        var offset = 2
        repeat(count) { i ->
            require(offset + 2 <= payload.size) {
                "Truncated TLV header at param #$i (offset=$offset, size=${payload.size})"
            }
            val id = payload[offset].toInt() and 0xFF
            val len = payload[offset + 1].toInt() and 0xFF
            offset += 2
            require(offset + len <= payload.size) {
                "Truncated TLV value for param 0x%02X (need $len bytes, remaining=${payload.size - offset})".format(id)
            }
            val value = payload.copyOfRange(offset, offset + len)
            offset += len
            params.add(NciParam(id = id, value = value))
        }

        return CoreGetConfigResponse(
            status = status,
            params = params,
            rawPayload = payload.copyOf(),
        )
    }

    /**
     * CORE_SET_CONFIG_CMD payload:
     * [Number of Parameters (1 byte), (ID, Len, Value[Len])...]
     */
    fun encodeCoreSetConfig(params: List<NciParam>): ByteArray {
        require(params.size <= 0xFF) { "Too many parameters: ${params.size}" }
        val totalSize = 1 + params.sumOf { 2 + it.value.size }
        val out = ByteArray(totalSize)
        out[0] = params.size.toByte()

        var offset = 1
        for (param in params) {
            out[offset++] = param.id.toByte()
            out[offset++] = param.value.size.toByte()
            param.value.copyInto(out, destinationOffset = offset)
            offset += param.value.size
        }
        return out
    }

    /**
     * CORE_SET_CONFIG_RSP payload:
     * [Status (1 byte), Number of Invalid Parameters (1 byte), InvalidParamID_0, ...]
     */
    fun decodeCoreSetConfigResponse(payload: ByteArray): CoreSetConfigResponse {
        require(payload.isNotEmpty()) {
            "CORE_SET_CONFIG_RSP payload is empty"
        }
        val status = payload[0].toInt() and 0xFF
        if (payload.size == 1 && status != NciConstants.STATUS_OK) {
            return CoreSetConfigResponse(
                status = status,
                invalidParamIds = emptyList(),
                rawPayload = payload.copyOf(),
            )
        }
        require(payload.size >= 2) {
            "CORE_SET_CONFIG_RSP payload too short: ${payload.size} bytes"
        }
        val count = payload[1].toInt() and 0xFF
        require(2 + count <= payload.size) {
            "Truncated CORE_SET_CONFIG_RSP invalid param list (expected $count, remaining=${payload.size - 2})"
        }
        val invalidIds = List(count) { i -> payload[2 + i].toInt() and 0xFF }
        return CoreSetConfigResponse(
            status = status,
            invalidParamIds = invalidIds,
            rawPayload = payload.copyOf(),
        )
    }
}
