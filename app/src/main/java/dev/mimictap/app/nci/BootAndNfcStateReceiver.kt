package dev.mimictap.app.nci

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import dev.mimictap.app.quick.CardTileService

/**
 * Clears stale active-card state on device reboot or when NFC is turned off,
 * since the NFCC resets its volatile configuration when power-cycled, and
 * prompts Quick Settings Tile refresh on NFC adapter state transitions.
 */
class BootAndNfcStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = NciSnapshotStore(context.applicationContext)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                store.setActiveCardId(null)
                store.setPendingRestore(false)
                store.setLastActiveBackend(0)
                store.clearTypeFOriginals()
                CardTileService.requestRefresh(context)
            }
            NfcAdapter.ACTION_ADAPTER_STATE_CHANGED -> {
                val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
                if (state == NfcAdapter.STATE_OFF || state == NfcAdapter.STATE_TURNING_OFF) {
                    store.setActiveCardId(null)
                    store.setPendingRestore(false)
                    store.setLastActiveBackend(0)
                    store.clearTypeFOriginals()
                }
                if (state == NfcAdapter.STATE_OFF || state == NfcAdapter.STATE_ON) {
                    CardTileService.requestRefresh(context)
                }
            }
        }
    }
}
