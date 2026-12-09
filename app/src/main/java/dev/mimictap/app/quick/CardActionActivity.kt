package dev.mimictap.app.quick

import android.app.Activity
import android.os.Bundle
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
import kotlinx.coroutines.launch

/**
 * Translucent, excluded-from-recents Activity invoked by pinned home screen shortcuts
 * to toggle a specific card or restore System Default without opening the main UI.
 */
class CardActionActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val actionType = intent.getStringExtra(EXTRA_ACTION) ?: ACTION_TOGGLE_CARD
        val cardId = intent.getStringExtra(EXTRA_CARD_ID)

        val engine = NciEngine.getInstance(applicationContext)
        val repo = CardRepository(applicationContext)

        scope.launch {
            val toastText = when (actionType) {
                ACTION_RESTORE_DEFAULT -> {
                    when (val res = engine.restoreOriginalConfig()) {
                        is NciOperationResult.Success -> res.message
                        is NciOperationResult.Failure -> res.reason
                    }
                }
                else -> {
                    val card = cardId?.let { repo.getCardById(it) }
                    if (card == null) {
                        getString(R.string.shortcut_card_not_found)
                    } else if (engine.snapshotStore.getActiveCardId() == card.id) {
                        when (val res = engine.restoreOriginalConfig()) {
                            is NciOperationResult.Success -> res.message
                            is NciOperationResult.Failure -> res.reason
                        }
                    } else {
                        val parsed = UidValidator.parse(card.uidHex)
                        if (parsed is UidValidationResult.Valid) {
                            when (val res = engine.applyUid(parsed.bytes, card.muteTypeF, card.id)) {
                                is NciOperationResult.Success -> getString(R.string.shortcut_switched_to, card.name)
                                is NciOperationResult.Failure -> res.reason
                            }
                        } else {
                            getString(R.string.shortcut_invalid_uid)
                        }
                    }
                }
            }
            Toast.makeText(applicationContext, toastText, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_ACTION = "extra_action"
        const val EXTRA_CARD_ID = "extra_card_id"
        const val ACTION_TOGGLE_CARD = "toggle_card"
        const val ACTION_RESTORE_DEFAULT = "restore_default"
    }
}
