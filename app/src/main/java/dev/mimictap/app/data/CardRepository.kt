package dev.mimictap.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dev.mimictap.app.model.NfcCard
import dev.mimictap.app.quick.ShortcutHelper
import java.io.File
import java.io.FileOutputStream

/**
 * Offline local repository for saved NFC cards and custom card-face images.
 */
class CardRepository(private val context: Context) {

    private val cardsFile = File(context.filesDir, "cards.json")
    private val facesDir = File(context.filesDir, "card_faces").apply { mkdirs() }

    fun loadCards(): List<NfcCard> {
        if (!cardsFile.exists()) return emptyList()
        return runCatching {
            CardBackupCodec.decodeJson(cardsFile.readText(), preserveImagePaths = true)
        }.getOrDefault(emptyList())
    }

    fun saveCards(cards: List<NfcCard>) {
        val normalized = cards.mapIndexed { index, card -> card.copy(sortOrder = index) }
        cardsFile.writeText(CardBackupCodec.encodeJson(normalized))
        ShortcutHelper.syncDynamicShortcuts(context, normalized)
    }

    fun upsertCard(card: NfcCard): List<NfcCard> {
        val current = loadCards().toMutableList()
        val idx = current.indexOfFirst { it.id == card.id }
        if (idx >= 0) {
            current[idx] = card.copy(sortOrder = idx)
        } else {
            current.add(card.copy(sortOrder = current.size))
        }
        saveCards(current)
        return current
    }

    fun deleteCard(cardId: String): List<NfcCard> {
        val current = loadCards()
        val target = current.firstOrNull { it.id == cardId }
        target?.face?.customImagePath?.let { path ->
            runCatching { File(path).delete() }
        }
        val remaining = current.filterNot { it.id == cardId }
            .mapIndexed { index, card -> card.copy(sortOrder = index) }
        saveCards(remaining)
        return remaining
    }

    fun moveCard(fromIndex: Int, toIndex: Int): List<NfcCard> {
        val current = loadCards().toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices) return current
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        saveCards(current)
        return current.mapIndexed { index, card -> card.copy(sortOrder = index) }
    }

    fun getCardById(cardId: String): NfcCard? = loadCards().firstOrNull { it.id == cardId }

    fun restoreFromText(raw: String, mode: RestoreMode): Result<List<NfcCard>> {
        return runCatching {
            val imported = CardBackupCodec.decodeAuto(raw)
            require(imported.isNotEmpty()) { "No valid cards found in backup file." }
            val updated = CardBackupCodec.applyRestore(loadCards(), imported, mode)
            saveCards(updated)
            updated
        }
    }

    /**
     * Copies and downscales a user-picked image URI into app-private storage
     * so custom card faces remain fast and available offline without URI permission expiry.
     */
    fun importCardFaceImage(cardId: String, sourceUri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("Unable to open image")

        val maxDim = 960
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Unable to decode image")

        val destFile = File(facesDir, "face_${cardId}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(destFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        bitmap.recycle()
        destFile.absolutePath
    }
}
