package dev.mimictap.app.nci

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import dev.mimictap.app.data.CardRepository
import dev.mimictap.app.quick.CardTileService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Handles device reboot and NFC adapter state transitions:
 * - Clears volatile runtime state when NFC powers off or on reboot.
 * - When "Re-apply on Boot / NFC On" is enabled and a card was active prior to
 *   reboot or NFC off, automatically re-applies that card once NFC is ready.
 */
class BootAndNfcStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val store = NciSnapshotStore(appContext)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                clearVolatileHardwareState(store)
                if (shouldAutoReapply(store)) {
                    scheduleReapply(appContext, settleDelayMs = BOOT_SETTLE_DELAY_MS)
                } else {
                    CardTileService.requestRefresh(appContext)
                }
            }
            NfcAdapter.ACTION_ADAPTER_STATE_CHANGED -> {
                val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
                when (state) {
                    NfcAdapter.STATE_OFF, NfcAdapter.STATE_TURNING_OFF -> {
                        clearVolatileHardwareState(store)
                        if (state == NfcAdapter.STATE_OFF) {
                            CardTileService.requestRefresh(appContext)
                        }
                    }
                    NfcAdapter.STATE_ON -> {
                        if (shouldAutoReapply(store)) {
                            scheduleReapply(appContext, settleDelayMs = NFC_ON_SETTLE_DELAY_MS)
                        } else {
                            CardTileService.requestRefresh(appContext)
                        }
                    }
                }
            }
        }
    }

    private fun clearVolatileHardwareState(store: NciSnapshotStore) {
        store.setActiveCardId(null)
        store.setPendingRestore(false)
        store.setLastActiveBackend(0)
        store.clearTypeFOriginals()
    }

    private fun shouldAutoReapply(store: NciSnapshotStore): Boolean =
        store.isReapplyOnBootEnabled() && !store.getResumeCardId().isNullOrBlank()

    private fun scheduleReapply(appContext: Context, settleDelayMs: Long) {
        val pendingResult = goAsync()
        NciEngine.backgroundScope.launch {
            try {
                delay(settleDelayMs)
                val engine = NciEngine.getInstance(appContext)
                val store = engine.snapshotStore
                if (!store.isReapplyOnBootEnabled()) return@launch
                val cardId = store.getResumeCardId() ?: return@launch
                // Avoid duplicate NCI writes if both BOOT_COMPLETED and STATE_ON fired together.
                if (store.getActiveCardId() == cardId) return@launch

                val adapter = engine.transport.getAdapter() ?: return@launch
                if (!adapter.isEnabled || !engine.transport.hasWriteSecureSettings()) return@launch

                val card = CardRepository(appContext).getCardById(cardId)
                if (card == null) {
                    store.setResumeCardId(null)
                    return@launch
                }
                val parsed = UidValidator.parse(card.uidHex) as? UidValidationResult.Valid ?: return@launch
                engine.applyUid(parsed.bytes, card.muteTypeF, card.id)
            } finally {
                CardTileService.requestRefresh(appContext)
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val BOOT_SETTLE_DELAY_MS = 1_500L
        private const val NFC_ON_SETTLE_DELAY_MS = 800L
    }
}
