package dev.mimictap.app.quick

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import dev.mimictap.app.R
import dev.mimictap.app.data.CardRepository
import dev.mimictap.app.nci.NciEngine
import dev.mimictap.app.nci.NciOperationResult
import dev.mimictap.app.nci.UidValidationResult
import dev.mimictap.app.nci.UidValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile to toggle the last-used / first saved card on,
 * or restore System Default (Random UID) with a single tap.
 */
class CardTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val engine = NciEngine.getInstance(applicationContext)
        val repo = CardRepository(applicationContext)
        val activeId = engine.snapshotStore.getActiveCardId()

        scope.launch {
            if (activeId != null) {
                val res = engine.restoreOriginalConfig()
                showToast(
                    when (res) {
                        is NciOperationResult.Success -> res.message
                        is NciOperationResult.Failure -> res.reason
                    }
                )
            } else {
                val target = engine.snapshotStore.getLastUsedCardId()?.let { repo.getCardById(it) }
                    ?: repo.loadCards().firstOrNull()
                if (target == null) {
                    showToast(getString(R.string.tile_no_saved_cards))
                } else {
                    val parsed = UidValidator.parse(target.uidHex)
                    if (parsed is UidValidationResult.Valid) {
                        val res = engine.applyUid(parsed.bytes, target.muteTypeF, target.id)
                        showToast(
                            when (res) {
                                is NciOperationResult.Success -> getString(R.string.tile_active_toast, target.name)
                                is NciOperationResult.Failure -> res.reason
                            }
                        )
                    }
                }
            }
            refreshTileState()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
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

    private fun showToast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
