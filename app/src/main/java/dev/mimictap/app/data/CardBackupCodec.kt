package dev.mimictap.app.data

import dev.mimictap.app.model.CardFacePreset
import dev.mimictap.app.model.CardFaceStyle
import dev.mimictap.app.model.NfcCard
import dev.mimictap.app.nci.UidValidationResult
import dev.mimictap.app.nci.UidValidator
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class RestoreMode {
    MERGE,
    REPLACE,
}

/**
 * Pure CSV & JSON codec for backing up and restoring saved cards.
 * CSV format: name,uid,muteTypeF,preset,badgeLabel
 * Also accepts simple 2-column CSV (name,uid) for interoperability.
 */
object CardBackupCodec {

    fun encodeJson(cards: List<NfcCard>): String {
        val arr = JSONArray()
        cards.sortedBy { it.sortOrder }.forEachIndexed { index, card ->
            val obj = JSONObject()
                .put("id", card.id)
                .put("name", card.name)
                .put("uidHex", card.uidHex)
                .put("muteTypeF", card.muteTypeF)
                .put("preset", card.face.preset.name)
                .put("badgeLabel", card.face.badgeLabel)
                .put("sortOrder", index)
                .put("createdAtMillis", card.createdAtMillis)
            if (card.face.customImagePath != null) {
                obj.put("customImagePath", card.face.customImagePath)
            }
            arr.put(obj)
        }
        return JSONObject()
            .put("version", 1)
            .put("cards", arr)
            .toString(2)
    }

    fun decodeJson(raw: String, preserveImagePaths: Boolean = true): List<NfcCard> {
        val root = JSONObject(raw)
        val arr = root.getJSONArray("cards")
        val out = mutableListOf<NfcCard>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val uidResult = UidValidator.parse(obj.optString("uidHex", ""))
            if (uidResult !is UidValidationResult.Valid) continue
            val name = obj.optString("name", "Card").ifBlank { "Card" }
            val preset = CardFacePreset.fromNameOrDefault(obj.optString("preset", ""))
            val badge = obj.optString("badgeLabel", "NFC-A").ifBlank { "NFC-A" }
            val imagePath = if (preserveImagePaths) {
                obj.optString("customImagePath", "").ifBlank { null }
            } else {
                null
            }
            out.add(
                NfcCard(
                    id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                    name = name,
                    uidHex = uidResult.formatted,
                    muteTypeF = obj.optBoolean("muteTypeF", false),
                    face = CardFaceStyle(
                        preset = preset,
                        customImagePath = imagePath,
                        badgeLabel = badge,
                    ),
                    sortOrder = obj.optInt("sortOrder", i),
                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                )
            )
        }
        return out.sortedBy { it.sortOrder }
    }

    fun encodeCsv(cards: List<NfcCard>): String = buildString {
        appendLine("name,uid,muteTypeF,preset,badgeLabel")
        cards.sortedBy { it.sortOrder }.forEach { card ->
            appendLine(
                listOf(
                    escapeCsv(card.name),
                    escapeCsv(card.uidHex),
                    card.muteTypeF.toString(),
                    card.face.preset.name,
                    escapeCsv(card.face.badgeLabel),
                ).joinToString(",")
            )
        }
    }

    fun decodeCsv(raw: String): List<NfcCard> {
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val cards = mutableListOf<NfcCard>()
        lines.forEachIndexed { idx, line ->
            val cols = parseCsvLine(line)
            if (cols.size < 2) return@forEachIndexed
            // Skip header row if detected
            if (idx == 0 && cols[0].equals("name", ignoreCase = true) &&
                cols[1].contains("uid", ignoreCase = true)
            ) {
                return@forEachIndexed
            }
            val uidParsed = UidValidator.parse(cols[1])
            if (uidParsed !is UidValidationResult.Valid) return@forEachIndexed

            val name = cols[0].ifBlank { "Card" }
            val muteTypeF = cols.getOrNull(2)?.equals("true", ignoreCase = true) == true
            val preset = CardFacePreset.fromNameOrDefault(cols.getOrNull(3))
            val badge = cols.getOrNull(4)?.ifBlank { null } ?: "NFC-A"
            cards.add(
                NfcCard(
                    name = name,
                    uidHex = uidParsed.formatted,
                    muteTypeF = muteTypeF,
                    face = CardFaceStyle(preset = preset, badgeLabel = badge),
                    sortOrder = cards.size,
                )
            )
        }
        return cards
    }

    fun decodeAuto(raw: String): List<NfcCard> {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("{")) {
            decodeJson(trimmed, preserveImagePaths = false)
        } else {
            decodeCsv(trimmed)
        }
    }

    fun applyRestore(
        existing: List<NfcCard>,
        imported: List<NfcCard>,
        mode: RestoreMode,
    ): List<NfcCard> {
        val combined = when (mode) {
            RestoreMode.REPLACE -> imported
            RestoreMode.MERGE -> {
                val existingUids = existing.map { it.uidHex.uppercase() }.toSet()
                val newOnes = imported.filter { it.uidHex.uppercase() !in existingUids }
                existing + newOnes
            }
        }
        return combined.mapIndexed { index, card -> card.copy(sortOrder = index) }
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        current.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }
}
