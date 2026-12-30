package dev.mimictap.app.nci

enum class RfFieldZone {
    TOO_WEAK,
    SWEET_SPOT,
    OVER_SATURATED,
}

enum class RfPulseOutcome {
    SUCCESS_SELECTED,
    ABORTED_AFTER_SDD,
    ABORTED_EARLY,
    FIELD_ONLY,
}

data class StRfPulseEvent(
    val agcRawHex: String?,
    val fieldLevel: Int?,
    val zone: RfFieldZone?,
    val outcome: RfPulseOutcome,
    val sawWupa: Boolean,
    val sawSddReq: Boolean,
    val uidHex: String?,
    val timestampMs: Long,
)

/**
 * Pure parser for STMicroelectronics ST21NFC / ST54L proprietary RF firmware trace
 * notifications (`gid=0x0F, oid=0x02`, payload prefixed with `31 20 00`).
 *
 * Extracts listen-mode external RF field strength (`0x18` AGC high nibble, levels 1..7),
 * Type-A anticollision/select completion (`0x0c`), and RF abort events (`0x40`).
 */
object StRfTraceParser {
    private const val ST_PROP_GID = 0x0F
    private const val ST_PROP_FW_NTF_OID = 0x02

    private const val TAG_ATQA_TX = 0x04
    private const val TAG_LISTEN_UID = 0x06
    private const val TAG_SELECT_OK = 0x0C
    private const val TAG_AGC_FIELD = 0x18
    private const val TAG_RX_WUPA = 0x19
    private const val TAG_RX_FRAME = 0x24
    private const val TAG_RF_ABORT = 0x40

    fun classifyFieldLevel(level: Int): RfFieldZone = when {
        level <= 1 -> RfFieldZone.TOO_WEAK
        level in 2..3 -> RfFieldZone.SWEET_SPOT
        else -> RfFieldZone.OVER_SATURATED
    }

    fun parseNotification(
        gid: Int,
        oid: Int,
        payload: ByteArray,
        nowMs: Long = System.currentTimeMillis(),
    ): StRfPulseEvent? {
        if ((gid and 0x0F) != ST_PROP_GID || (oid and 0x3F) != ST_PROP_FW_NTF_OID) return null
        if (payload.size < 5) return null
        if ((payload[0].toInt() and 0xFF) != 0x31 ||
            (payload[1].toInt() and 0xFF) != 0x20 ||
            (payload[2].toInt() and 0xFF) != 0x00
        ) {
            return null
        }

        var agcRawHex: String? = null
        var fieldLevel: Int? = null
        var sawAtqa = false
        var sawWupa = false
        var sawSddReq = false
        var sawSelectOk = false
        var sawAbort = false
        var uidHex: String? = null

        var pos = 3
        while (pos + 2 <= payload.size) {
            val tag = payload[pos].toInt() and 0xFF
            val len = payload[pos + 1].toInt() and 0xFF
            pos += 2
            if (pos + len > payload.size) break
            // Each ST trace TLV ends with a 4-byte internal timestamp.
            val bodyLen = (len - 4).coerceAtLeast(0)
            when (tag) {
                TAG_ATQA_TX -> sawAtqa = true
                TAG_RX_WUPA -> sawWupa = true
                TAG_SELECT_OK -> sawSelectOk = true
                TAG_RF_ABORT -> sawAbort = true
                TAG_AGC_FIELD -> {
                    if (bodyLen >= 2) {
                        val b0 = payload[pos].toInt() and 0xFF
                        val b1 = payload[pos + 1].toInt() and 0xFF
                        agcRawHex = "%02X%02X".format(b0, b1)
                        fieldLevel = (b0 ushr 4) and 0x0F
                    }
                }
                TAG_RX_FRAME -> {
                    // e.g. 02 00 02 93 20 (ISO 14443-A SDD_REQ)
                    for (i in 0 until bodyLen - 1) {
                        if ((payload[pos + i].toInt() and 0xFF) == 0x93 &&
                            (payload[pos + i + 1].toInt() and 0xFF) == 0x20
                        ) {
                            sawSddReq = true
                            break
                        }
                    }
                }
                TAG_LISTEN_UID -> {
                    if (bodyLen >= 4) {
                        uidHex = (0 until 4).joinToString(":") {
                            "%02X".format(payload[pos + it].toInt() and 0xFF)
                        }
                    }
                }
            }
            pos += len
        }

        // Ignore the phone's own active polling loop frames (no listen-mode RF tags present).
        if (!sawAtqa && !sawSelectOk && !sawAbort && fieldLevel == null) {
            return null
        }

        val outcome = when {
            sawSelectOk -> RfPulseOutcome.SUCCESS_SELECTED
            sawAbort && sawSddReq -> RfPulseOutcome.ABORTED_AFTER_SDD
            sawAbort -> RfPulseOutcome.ABORTED_EARLY
            else -> RfPulseOutcome.FIELD_ONLY
        }

        return StRfPulseEvent(
            agcRawHex = agcRawHex,
            fieldLevel = fieldLevel,
            zone = fieldLevel?.let { classifyFieldLevel(it) },
            outcome = outcome,
            sawWupa = sawWupa,
            sawSddReq = sawSddReq,
            uidHex = uidHex,
            timestampMs = nowMs,
        )
    }
}
