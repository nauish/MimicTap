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

        val intent = Intent(context, CardActionActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(CardActionActivity.EXTRA_ACTION, CardActionActivity.ACTION_TOGGLE_CARD)
            putExtra(CardActionActivity.EXTRA_CARD_ID, card.id)
        }

        val info = ShortcutInfo.Builder(context, "mimictap_card_${card.id}")
            .setShortLabel(card.name.take(18))
            .setLongLabel(context.getString(R.string.shortcut_toggle_label, card.name))
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()

        return manager.requestPinShortcut(info, null)
    }
}
