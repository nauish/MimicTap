package dev.mimictap.app.quick

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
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
 * Translucent, excluded-from-recents Activity invoked by pinned/dynamic home screen shortcuts
 * to toggle a specific card or restore System Default without opening the main UI.
 */
class CardActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appContext = applicationContext
        val engine = NciEngine.getInstance(appContext)
        val expectedToken = engine.snapshotStore.getOrCreateLaunchToken()
        val providedToken = intent?.getStringExtra(EXTRA_LAUNCH_TOKEN)
        if (providedToken != expectedToken) {
            Toast.makeText(appContext, getString(R.string.shortcut_unauthorized), Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            Toast.makeText(appContext, getString(R.string.shortcut_unlock_required), Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val actionType = intent.getStringExtra(EXTRA_ACTION) ?: ACTION_TOGGLE_CARD
        val cardId = intent.getStringExtra(EXTRA_CARD_ID)
        val repo = CardRepository(appContext)

        // Dispatch on process-level scope so finishing the translucent Activity never cancels
        // an in-flight NCI transaction.
        NciEngine.backgroundScope.launch {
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
                        appContext.getString(R.string.shortcut_card_not_found)
                    } else if (engine.snapshotStore.getActiveCardId() == card.id) {
                        when (val res = engine.restoreOriginalConfig()) {
                            is NciOperationResult.Success -> res.message
                            is NciOperationResult.Failure -> res.reason
                        }
                    } else {
                        val parsed = UidValidator.parse(card.uidHex)
                        if (parsed is UidValidationResult.Valid) {
                            when (val res = engine.applyUid(parsed.bytes, card.muteTypeF, card.id)) {
                                is NciOperationResult.Success -> appContext.getString(R.string.shortcut_switched_to, card.name)
                                is NciOperationResult.Failure -> res.reason
                            }
                        } else {
                            appContext.getString(R.string.shortcut_invalid_uid)
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, toastText, Toast.LENGTH_SHORT).show()
                CardTileService.requestRefresh(appContext)
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_ACTION = "extra_action"
        const val EXTRA_CARD_ID = "extra_card_id"
        const val EXTRA_LAUNCH_TOKEN = "launch_token"
        const val ACTION_TOGGLE_CARD = "toggle_card"
        const val ACTION_RESTORE_DEFAULT = "restore_default"
    }
}
