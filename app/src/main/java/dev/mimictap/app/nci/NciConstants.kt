package dev.mimictap.app.nci

/**
 * NCI 2.0 constants and formatting / UID validation utilities.
 */
object NciConstants {
    // Message Types (MT)
    const val MT_DATA = 0
    const val MT_COMMAND = 1
    const val MT_RESPONSE = 2
    const val MT_NOTIFICATION = 3

    // Group IDs (GID)
    const val GID_CORE = 0x00

    // Core Opcode IDs (OID)
    const val OID_CORE_SET_CONFIG = 0x02
    const val OID_CORE_GET_CONFIG = 0x03

    // NCI Status Codes
    const val STATUS_OK = 0x00
    const val STATUS_REJECTED = 0x01
    const val STATUS_FAILED = 0x03
    const val STATUS_NOT_INITIALIZED = 0x04
    const val STATUS_SYNTAX_ERROR = 0x05
    const val STATUS_SEMANTIC_ERROR = 0x06
    const val STATUS_INVALID_PARAM = 0x09
    const val STATUS_MESSAGE_SIZE_EXCEEDED = 0x0A

    // Parameter IDs relevant to ISO 14443-A UID emulation & Type-F muting
    const val PARAM_LA_BIT_FRAME_SDD = 0x30
    const val PARAM_LA_PLATFORM_CONFIG = 0x31
    const val PARAM_LA_SEL_INFO = 0x32
    const val PARAM_LA_NFCID1 = 0x33
    const val PARAM_LF_PROTOCOL = 0x50
    const val PARAM_LF_T3T_FLAGS2 = 0x53
    const val PARAM_LF_T3T_RD_ALLOWED = 0x55
    const val PARAM_LI_A_RATS_TB1 = 0x58
    const val PARAM_LI_A_HIST_BY = 0x59
    const val PARAM_NFCC_CONFIG_CONTROL = 0x85

    val CORE_TYPE_A_PARAM_IDS: List<Int> = listOf(
        PARAM_NFCC_CONFIG_CONTROL,
        PARAM_LA_BIT_FRAME_SDD,
        PARAM_LA_PLATFORM_CONFIG,
        PARAM_LA_SEL_INFO,
        PARAM_LA_NFCID1,
        PARAM_LI_A_RATS_TB1,
    )

    val VERIFY_TYPE_A_PARAM_IDS: List<Int> = listOf(
        PARAM_LA_BIT_FRAME_SDD,
        PARAM_LA_PLATFORM_CONFIG,
        PARAM_LA_SEL_INFO,
        PARAM_LA_NFCID1,
        PARAM_LI_A_RATS_TB1,
    )

    val TYPE_F_MUTE_PARAM_IDS: List<Int> = listOf(
        PARAM_LF_PROTOCOL,
        PARAM_LF_T3T_FLAGS2,
    )

    val DEFAULT_PROBE_PARAM_IDS: List<Int> = listOf(
        PARAM_LA_BIT_FRAME_SDD,
        PARAM_LA_PLATFORM_CONFIG,
        PARAM_LA_SEL_INFO,
        PARAM_LA_NFCID1,
        PARAM_LF_PROTOCOL,
        PARAM_LF_T3T_FLAGS2,
        PARAM_LF_T3T_RD_ALLOWED,
        PARAM_LI_A_RATS_TB1,
        PARAM_LI_A_HIST_BY,
        PARAM_NFCC_CONFIG_CONTROL,
    )

    fun paramName(id: Int): String = when (id and 0xFF) {
        PARAM_LA_BIT_FRAME_SDD -> "LA_BIT_FRAME_SDD"
        PARAM_LA_PLATFORM_CONFIG -> "LA_PLATFORM_CONFIG"
        PARAM_LA_SEL_INFO -> "LA_SEL_INFO"
        PARAM_LA_NFCID1 -> "LA_NFCID1"
        PARAM_LF_PROTOCOL -> "LF_PROTOCOL"
        PARAM_LF_T3T_FLAGS2 -> "LF_T3T_FLAGS2"
        PARAM_LF_T3T_RD_ALLOWED -> "LF_T3T_RD_ALLOWED"
        PARAM_LI_A_RATS_TB1 -> "LI_A_RATS_TB1"
        PARAM_LI_A_HIST_BY -> "LI_A_HIST_BY"
        PARAM_NFCC_CONFIG_CONTROL -> "NFCC_CONFIG_CONTROL"
        else -> "PARAM_0x${(id and 0xFF).toString(16).uppercase().padStart(2, '0')}"
    }

    fun statusName(status: Int): String = when (status and 0xFF) {
        STATUS_OK -> "STATUS_OK (0x00)"
        STATUS_REJECTED -> "STATUS_REJECTED (0x01)"
        STATUS_FAILED -> "STATUS_FAILED (0x03)"
        STATUS_NOT_INITIALIZED -> "STATUS_NOT_INITIALIZED (0x04)"
        STATUS_SYNTAX_ERROR -> "STATUS_SYNTAX_ERROR (0x05)"
        STATUS_SEMANTIC_ERROR -> "STATUS_SEMANTIC_ERROR (0x06)"
        STATUS_INVALID_PARAM -> "STATUS_INVALID_PARAM (0x09)"
        STATUS_MESSAGE_SIZE_EXCEEDED -> "STATUS_MESSAGE_SIZE_EXCEEDED (0x0A)"
        else -> "STATUS_0x${(status and 0xFF).toString(16).uppercase().padStart(2, '0')}"
    }

    fun ByteArray.toHexString(separator: String = ":"): String =
        joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }
}

sealed interface UidValidationResult {
    data class Valid(val bytes: ByteArray, val formatted: String) : UidValidationResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Valid) return false
            return bytes.contentEquals(other.bytes) && formatted == other.formatted
        }

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + formatted.hashCode()
    }

    data class Invalid(val reason: String) : UidValidationResult
}

/**
 * Validates and parses ISO 14443-A UIDs (4, 7, or 10 bytes).
 */
object UidValidator {
    val ALLOWED_LENGTHS = setOf(4, 7, 10)

    fun parse(rawInput: String): UidValidationResult {
        val cleaned = rawInput
            .trim()
            .replace(":", "")
            .replace("-", "")
            .replace(" ", "")
            .uppercase()

        if (cleaned.isEmpty()) {
            return UidValidationResult.Invalid("UID cannot be empty")
        }
        if (cleaned.any { it !in '0'..'9' && it !in 'A'..'F' }) {
            return UidValidationResult.Invalid("UID must contain only hexadecimal characters (0-9, A-F)")
        }
        if (cleaned.length % 2 != 0) {
            return UidValidationResult.Invalid("UID must have an even number of hex digits")
        }

        val byteCount = cleaned.length / 2
        if (byteCount !in ALLOWED_LENGTHS) {
            return UidValidationResult.Invalid(
                "Unsupported UID length: $byteCount bytes (must be 4, 7, or 10 bytes)"
            )
        }

        val bytes = ByteArray(byteCount) { index ->
            cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        val formatted = bytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
        return UidValidationResult.Valid(bytes = bytes, formatted = formatted)
    }
}
