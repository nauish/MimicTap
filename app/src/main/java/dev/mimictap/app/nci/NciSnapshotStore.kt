package dev.mimictap.app.nci

import android.content.Context
import dev.mimictap.app.ui.theme.GLASS_BLUR_DEFAULT
import dev.mimictap.app.ui.theme.GLASS_BLUR_MAX
import dev.mimictap.app.ui.theme.GlassStyle
import dev.mimictap.app.ui.theme.toGlassBlur
import org.json.JSONArray
import org.json.JSONObject

data class NciConfigSnapshot(
    val params: List<NciParam>,
    val capturedAtMillis: Long,
)

/**
 * Persists the original NFCC parameter snapshot and active emulation state locally.
 */
class NciSnapshotStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOriginalSnapshot(): NciConfigSnapshot? {
        val raw = prefs.getString(KEY_ORIGINAL_SNAPSHOT, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val capturedAt = root.optLong("capturedAt", 0L)
            val arr = root.getJSONArray("params")
            val params = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getInt("id")
                    val hex = obj.getString("hex")
                    add(NciParam(id = id, value = hexToBytes(hex)))
                }
            }
            if (params.isEmpty()) null else NciConfigSnapshot(params, capturedAt)
        }.getOrNull()
    }

    fun saveOriginalSnapshot(snapshot: NciConfigSnapshot): Boolean {
        val arr = JSONArray()
        for (param in snapshot.params) {
            arr.put(
                JSONObject()
                    .put("id", param.id)
                    .put("hex", param.value.joinToString("") { "%02X".format(it.toInt() and 0xFF) })
            )
        }
        val root = JSONObject()
            .put("capturedAt", snapshot.capturedAtMillis)
            .put("params", arr)
        return prefs.edit().putString(KEY_ORIGINAL_SNAPSHOT, root.toString()).commit()
    }

    fun clearOriginalSnapshot() {
        prefs.edit().remove(KEY_ORIGINAL_SNAPSHOT).commit()
    }

    fun getTypeFOriginals(): List<NciParam> {
        val raw = prefs.getString(KEY_TYPE_F_ORIGINALS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(NciParam(id = obj.getInt("id"), value = hexToBytes(obj.getString("hex"))))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isTypeFMuted(): Boolean = prefs.getBoolean(KEY_TYPE_F_MUTED, false)

    fun saveTypeFOriginals(params: List<NciParam>): Boolean {
        val arr = JSONArray()
        for (param in params) {
            arr.put(
                JSONObject()
                    .put("id", param.id)
                    .put("hex", param.value.joinToString("") { "%02X".format(it.toInt() and 0xFF) })
            )
        }
        return prefs.edit()
            .putString(KEY_TYPE_F_ORIGINALS, arr.toString())
            .putBoolean(KEY_TYPE_F_MUTED, true)
            .commit()
    }

    fun clearTypeFOriginals() {
        prefs.edit()
            .remove(KEY_TYPE_F_ORIGINALS)
            .remove(KEY_TYPE_F_MUTED)
            .commit()
    }

    fun isPendingRestore(): Boolean = prefs.getBoolean(KEY_PENDING_RESTORE, false)

    fun setPendingRestore(pending: Boolean): Boolean =
        prefs.edit().putBoolean(KEY_PENDING_RESTORE, pending).commit()

    fun getActiveCardId(): String? = prefs.getString(KEY_ACTIVE_CARD_ID, null)

    fun setActiveCardId(cardId: String?) {
        prefs.edit().apply {
            if (cardId == null) remove(KEY_ACTIVE_CARD_ID) else putString(KEY_ACTIVE_CARD_ID, cardId)
        }.apply()
    }

    fun getLastUsedCardId(): String? = prefs.getString(KEY_LAST_USED_CARD_ID, null)

    fun setLastUsedCardId(cardId: String?) {
        prefs.edit().apply {
            if (cardId == null) remove(KEY_LAST_USED_CARD_ID) else putString(KEY_LAST_USED_CARD_ID, cardId)
        }.apply()
    }

    fun getAutoRestoreSeconds(): Int = prefs.getInt(KEY_AUTO_RESTORE_SEC, 0)

    fun setAutoRestoreSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_AUTO_RESTORE_SEC, seconds.coerceAtLeast(0)).apply()
    }

    fun getDarkModePreference(): Int = prefs.getInt(KEY_DARK_MODE, 0) // 0=system, 1=on, 2=off

    fun setDarkModePreference(mode: Int) {
        prefs.edit().putInt(KEY_DARK_MODE, mode).apply()
    }

    fun isCompactMode(): Boolean = prefs.getBoolean(KEY_COMPACT_MODE, false)

    fun setCompactMode(compact: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT_MODE, compact).apply()
    }

    // 0 = Auto (Android NFC OEM API preferred, Raw NCI fallback), 1 = Raw NCI, 2 = Android NFC OEM API
    fun getBackendMode(): Int = prefs.getInt(KEY_BACKEND_MODE, 0)

    fun setBackendMode(mode: Int) {
        prefs.edit().putInt(KEY_BACKEND_MODE, mode).apply()
    }

    // Tracks which backend actually applied the current active UID (0 = none, 1 = Raw NCI, 2 = OEM API)
    fun getLastActiveBackend(): Int = prefs.getInt(KEY_LAST_ACTIVE_BACKEND, 0)

    fun setLastActiveBackend(backend: Int) {
        prefs.edit().putInt(KEY_LAST_ACTIVE_BACKEND, backend).commit()
    }

    fun isAppLockEnabled(): Boolean = prefs.getBoolean(KEY_APP_LOCK, false)

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
    }

    fun isLiquidGlassEnabled(): Boolean = getGlassStyle() != GlassStyle.SOLID

    fun setLiquidGlassEnabled(enabled: Boolean) {
        setGlassStyle(if (enabled) GlassStyle.LIQUID else GlassStyle.SOLID)
    }

    fun getGlassStyle(): GlassStyle {
        val stored = prefs.getString(KEY_GLASS_STYLE, null)
        GlassStyle.fromStorage(stored)?.let { return it }
        // Migrate legacy boolean toggle seamlessly
        return if (prefs.getBoolean(KEY_LIQUID_GLASS, true)) {
            GlassStyle.LIQUID
        } else {
            GlassStyle.SOLID
        }
    }

    fun setGlassStyle(style: GlassStyle) {
        prefs.edit()
            .putString(KEY_GLASS_STYLE, style.name)
            .putBoolean(KEY_LIQUID_GLASS, style != GlassStyle.SOLID)
            .apply()
    }

    fun getGlassBlur(): Int = prefs.getInt(KEY_GLASS_BLUR, GLASS_BLUR_DEFAULT)
        .coerceIn(0, GLASS_BLUR_MAX)

    fun setGlassBlur(blur: Int) {
        prefs.edit().putInt(KEY_GLASS_BLUR, blur.toFloat().toGlassBlur()).apply()
    }

    fun isReapplyOnBootEnabled(): Boolean = prefs.getBoolean(KEY_REAPPLY_ON_BOOT, false)

    fun setReapplyOnBootEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REAPPLY_ON_BOOT, enabled).apply()
    }

    fun isForegroundPassiveOnlyEnabled(): Boolean =
        prefs.getBoolean(KEY_FOREGROUND_PASSIVE_ONLY, false)

    fun setForegroundPassiveOnlyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FOREGROUND_PASSIVE_ONLY, enabled).apply()
    }

    /**
     * Card ID that should be automatically re-applied after reboot or NFC off/on cycle.
     * Set when a card is activated and cleared only when the user explicitly restores default.
     */
    fun getResumeCardId(): String? = prefs.getString(KEY_RESUME_CARD_ID, null)

    fun setResumeCardId(cardId: String?) {
        prefs.edit().apply {
            if (cardId == null) remove(KEY_RESUME_CARD_ID) else putString(KEY_RESUME_CARD_ID, cardId)
        }.apply()
    }

    /**
     * Returns a stable, app-private random token embedded into launcher shortcuts so
     * exported CardActionActivity rejects unauthorized third-party intents.
     */
    fun getOrCreateLaunchToken(): String {
        prefs.getString(KEY_LAUNCH_TOKEN, null)?.let { return it }
        val token = java.util.UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LAUNCH_TOKEN, token).commit()
        return token
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        private const val PREFS_NAME = "mimictap_nci_state"
        private const val KEY_ORIGINAL_SNAPSHOT = "original_snapshot_v1"
        private const val KEY_ACTIVE_CARD_ID = "active_card_id"
        private const val KEY_LAST_USED_CARD_ID = "last_used_card_id"
        private const val KEY_AUTO_RESTORE_SEC = "auto_restore_sec"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_COMPACT_MODE = "compact_mode"
        private const val KEY_BACKEND_MODE = "backend_mode"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
        private const val KEY_GLASS_STYLE = "glass_style"
        private const val KEY_GLASS_BLUR = "glass_blur"
        private const val KEY_REAPPLY_ON_BOOT = "reapply_on_boot"
        private const val KEY_FOREGROUND_PASSIVE_ONLY = "foreground_passive_only"
        private const val KEY_RESUME_CARD_ID = "resume_card_id"
        private const val KEY_TYPE_F_ORIGINALS = "type_f_originals_v1"
        private const val KEY_TYPE_F_MUTED = "type_f_muted"
        private const val KEY_PENDING_RESTORE = "pending_restore"
        private const val KEY_LAST_ACTIVE_BACKEND = "last_active_backend"
        private const val KEY_LAUNCH_TOKEN = "quick_launch_token"
    }
}
