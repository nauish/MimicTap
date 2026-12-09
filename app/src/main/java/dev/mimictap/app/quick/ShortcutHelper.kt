package dev.mimictap.app.quick

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import dev.mimictap.app.R
import dev.mimictap.app.model.NfcCard

object ShortcutHelper {

    fun pinCardShortcut(context: Context, card: NfcCard): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false

        val info = buildCardShortcutInfo(context, card, idPrefix = "mimictap_pin_")
        return manager.requestPinShortcut(info, null)
    }

    /**
     * Publishes dynamic launcher shortcuts (shown when long-pressing the app icon):
     * top saved cards + Restore System Default.
     */
    fun syncDynamicShortcuts(context: Context, cards: List<NfcCard>) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val maxShortcuts = manager.maxShortcutCountPerActivity.coerceIn(1, 4)
        val shortcuts = mutableListOf<ShortcutInfo>()

        // Reserve 1 slot for Restore Default when there are cards, so users can always revert from launcher.
        val cardLimit = if (cards.isEmpty()) 0 else (maxShortcuts - 1).coerceAtLeast(1)
        cards.sortedBy { it.sortOrder }
            .take(cardLimit)
            .forEachIndexed { index, card ->
                shortcuts.add(
                    buildCardShortcutInfo(context, card, idPrefix = "mimictap_dyn_", rank = index)
                )
            }

        if (shortcuts.size < maxShortcuts) {
            val restoreIntent = Intent(context, CardActionActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra(CardActionActivity.EXTRA_ACTION, CardActionActivity.ACTION_RESTORE_DEFAULT)
            }
            shortcuts.add(
                ShortcutInfo.Builder(context, "mimictap_dyn_restore_default")
                    .setShortLabel(context.getString(R.string.reset_default))
                    .setLongLabel(context.getString(R.string.system_default_name))
                    .setIcon(Icon.createWithResource(context, R.drawable.ic_qs_nfc))
                    .setIntent(restoreIntent)
                    .setRank(shortcuts.size)
                    .build()
            )
        }

        runCatching { manager.dynamicShortcuts = shortcuts }
    }

    private fun buildCardShortcutInfo(
        context: Context,
        card: NfcCard,
        idPrefix: String,
        rank: Int = 0,
    ): ShortcutInfo {
        val intent = Intent(context, CardActionActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(CardActionActivity.EXTRA_ACTION, CardActionActivity.ACTION_TOGGLE_CARD)
            putExtra(CardActionActivity.EXTRA_CARD_ID, card.id)
        }

        return ShortcutInfo.Builder(context, "$idPrefix${card.id}")
            .setShortLabel(card.name.take(18))
            .setLongLabel(context.getString(R.string.shortcut_toggle_label, card.name))
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .setRank(rank)
            .build()
    }
}
