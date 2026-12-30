package dev.mimictap.app.ui.theme

import android.os.Build
import androidx.annotation.StringRes
import dev.mimictap.app.R
import kotlin.math.roundToInt

/** Liquid glass is clear until blur is asked for. */
const val GLASS_BLUR_DEFAULT = 0

/** Percent of the blur of frosted glass at which liquid glass blurs as much. */
const val GLASS_BLUR_MAX = 100

const val GLASS_BLUR_STEP = 5

/** Snaps a percentage onto the nearest one that can be picked. */
fun Float.toGlassBlur(): Int =
    (this / GLASS_BLUR_STEP).roundToInt().coerceIn(0, GLASS_BLUR_MAX / GLASS_BLUR_STEP) * GLASS_BLUR_STEP

/**
 * How headers, bars and panels treat what scrolls under them, plainest first.
 * Ported from Morphe Manager.
 *
 * @param minSdk The first Android version that can draw the style.
 */
enum class GlassStyle(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    private val minSdk: Int,
) {
    SOLID(
        R.string.settings_glass_solid,
        R.string.settings_glass_solid_desc,
        minSdk = 0,
    ),

    // Android 12 has blur effects too, but keeps drawing an old one while the content under it scrolls
    FROSTED(
        R.string.settings_glass_frosted,
        R.string.settings_glass_frosted_desc,
        minSdk = Build.VERSION_CODES.S_V2,
    ),

    // Drawn by an AGSL shader
    LIQUID(
        R.string.settings_glass_liquid,
        R.string.settings_glass_liquid_desc,
        minSdk = Build.VERSION_CODES.TIRAMISU,
    );

    /** This style, or the richest plainer one Android [sdk] can draw. */
    fun supportedOn(sdk: Int = Build.VERSION.SDK_INT): GlassStyle =
        entries.last { it <= this && it.minSdk <= sdk }

    companion object {
        /** The styles Android [sdk] can draw. */
        fun availableOn(sdk: Int = Build.VERSION.SDK_INT): List<GlassStyle> =
            entries.filter { it.minSdk <= sdk }

        fun fromStorage(name: String?): GlassStyle? =
            entries.firstOrNull { it.name == name }
    }
}
