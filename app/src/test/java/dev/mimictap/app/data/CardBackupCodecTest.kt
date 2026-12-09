package dev.mimictap.app.data

import dev.mimictap.app.model.CardFacePreset
import dev.mimictap.app.model.CardFaceStyle
import dev.mimictap.app.model.NfcCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardBackupCodecTest {

    @Test
    fun csvRoundTrip_preservesCardFieldsAndSupportsSimple2ColCsv() {
        val original = listOf(
            NfcCard(
                name = "Home, Main Door",
                uidHex = "DE:AD:BE:EF",
                muteTypeF = true,
                face = CardFaceStyle(preset = CardFacePreset.EMERALD_TRANSIT, badgeLabel = "Home"),
            ),
            NfcCard(
                name = "Office Badge",
                uidHex = "04:11:22:33:44:55:66",
                muteTypeF = false,
                face = CardFaceStyle(preset = CardFacePreset.ROYAL_INDIGO, badgeLabel = "Office"),
            ),
        )

        val csv = CardBackupCodec.encodeCsv(original)
        val decoded = CardBackupCodec.decodeCsv(csv)
        assertEquals(2, decoded.size)
        assertEquals("Home, Main Door", decoded[0].name)
        assertEquals("DE:AD:BE:EF", decoded[0].uidHex)
        assertTrue(decoded[0].muteTypeF)
        assertEquals(CardFacePreset.EMERALD_TRANSIT, decoded[0].face.preset)
        assertEquals("Home", decoded[0].face.badgeLabel)

        val simpleCsv = "name,uid\nGym,11223344\n"
        val simpleDecoded = CardBackupCodec.decodeCsv(simpleCsv)
        assertEquals(1, simpleDecoded.size)
        assertEquals("Gym", simpleDecoded[0].name)
        assertEquals("11:22:33:44", simpleDecoded[0].uidHex)
    }

    @Test
    fun jsonRoundTrip_andMergeReplaceBehavior() {
        val existing = listOf(
            NfcCard(name = "Existing", uidHex = "AA:BB:CC:DD"),
        )
        val imported = listOf(
            NfcCard(name = "Duplicate UID", uidHex = "AA:BB:CC:DD"),
            NfcCard(name = "New Card", uidHex = "11:22:33:44", muteTypeF = true),
        )

        val json = CardBackupCodec.encodeJson(imported)
        val parsed = CardBackupCodec.decodeAuto(json)
        assertEquals(2, parsed.size)

        val merged = CardBackupCodec.applyRestore(existing, parsed, RestoreMode.MERGE)
        assertEquals(2, merged.size)
        assertEquals("Existing", merged[0].name)
        assertEquals("New Card", merged[1].name)

        val replaced = CardBackupCodec.applyRestore(existing, parsed, RestoreMode.REPLACE)
        assertEquals(2, replaced.size)
        assertEquals("Duplicate UID", replaced[0].name)
    }
}
