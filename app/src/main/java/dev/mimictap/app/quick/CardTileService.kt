package dev.mimictap.app.quick

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.mimictap.app.R
import dev.mimictap.app.data.CardRepository
import dev.mimictap.app.nci.NciEngine
import dev.mimictap.app.nci.NciOperationResult
import dev.mimictap.app.nci.UidValidationResult
import dev.mimictap.app.nci.UidValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Settings Tile to toggle the last-used / first saved card on,
 * or restore System Default (Random UID) with a single tap.
 */
class CardTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { executeToggle() }
        } else {
            executeToggle()
        }
    }

    private fun executeToggle() {
        val appContext = applicationContext
        val engine = NciEngine.getInstance(appContext)
        val repo = CardRepository(appContext)
        val activeId = engine.snapshotStore.getActiveCardId()

        // Run on process-level scope so closing the QS shade mid-transaction never cancels
        // an in-flight pausePolling -> CORE_SET_CONFIG -> resumePolling -> verify sequence.
        NciEngine.backgroundScope.launch {
            val toastText = if (activeId != null) {
                when (val res = engine.restoreOriginalConfig()) {
                    is NciOperationResult.Success -> res.message
                    is NciOperationResult.Failure -> res.reason
                }
            } else {
                val target = engine.snapshotStore.getLastUsedCardId()?.let { repo.getCardById(it) }
                    ?: repo.loadCards().firstOrNull()
                if (target == null) {
                    appContext.getString(R.string.tile_no_saved_cards)
                } else {
                    val parsed = UidValidator.parse(target.uidHex)
                    if (parsed is UidValidationResult.Valid) {
                        when (val res = engine.applyUid(parsed.bytes, target.muteTypeF, target.id)) {
                            is NciOperationResult.Success -> appContext.getString(R.string.tile_active_toast, target.name)
                            is NciOperationResult.Failure -> res.reason
                        }
                    } else {
                        appContext.getString(R.string.shortcut_invalid_uid)
                    }
                }
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, toastText, Toast.LENGTH_SHORT).show()
                runCatching { refreshTileState() }
                requestRefresh(appContext)
            }
        }
    }

    private fun refreshTileState() {
        val tile = qsTile ?: return
        val engine = NciEngine.getInstance(applicationContext)
        val repo = CardRepository(applicationContext)
        val adapter = engine.transport.getAdapter()

        if (adapter == null || !adapter.isEnabled) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = getString(R.string.app_name)
            tile.subtitle = getString(R.string.tile_nfc_off)
            tile.updateTile()
            return
        }

        val activeId = engine.snapshotStore.getActiveCardId()
        val activeCard = activeId?.let { repo.getCardById(it) }
        if (activeCard != null) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = activeCard.name
            tile.subtitle = getString(R.string.tile_active_sub)
        } else {
            val quickCard = engine.snapshotStore.getLastUsedCardId()?.let { repo.getCardById(it) }
                ?: repo.loadCards().firstOrNull()
            tile.state = Tile.STATE_INACTIVE
            tile.label = quickCard?.name ?: getString(R.string.app_name)
            tile.subtitle = if (quickCard != null) getString(R.string.tile_default_sub) else getString(R.string.tile_no_cards)
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, CardTileService::class.java),
                )
            }
        }
    }
}
