package dev.mimictap.app.model

import androidx.compose.ui.graphics.Color

enum class CardFacePreset(
    val displayName: String,
    val startColor: Color,
    val endColor: Color,
    val accentColor: Color,
) {
    OCEAN_SLATE(
        displayName = "Ocean Slate",
        startColor = Color(0xFF1A365D),
        endColor = Color(0xFF2B6CB0),
        accentColor = Color(0xFF90CDF4),
    ),
    EMERALD_TRANSIT(
        displayName = "Emerald Transit",
        startColor = Color(0xFF0F4C3A),
        endColor = Color(0xFF1B8A6B),
        accentColor = Color(0xFF81E6D9),
    ),
    SUNSET_CORAL(
        displayName = "Sunset Coral",
        startColor = Color(0xFF7B2D26),
        endColor = Color(0xFFD96B43),
        accentColor = Color(0xFFFBD38D),
    ),
    MIDNIGHT_CARBON(
        displayName = "Midnight Carbon",
        startColor = Color(0xFF171923),
        endColor = Color(0xFF2D3748),
        accentColor = Color(0xFFA0AEC0),
    ),
    ROYAL_INDIGO(
        displayName = "Royal Indigo",
        startColor = Color(0xFF2A1B5E),
        endColor = Color(0xFF5A4FCF),
        accentColor = Color(0xFFD6BCFA),
    ),
    ROSE_QUARTZ(
        displayName = "Rose Quartz",
        startColor = Color(0xFF702459),
        endColor = Color(0xFFD53F8C),
        accentColor = Color(0xFFFBB6CE),
    ),
    FOREST_GOLD(
        displayName = "Forest Gold",
        startColor = Color(0xFF224B29),
        endColor = Color(0xFF746B1E),
        accentColor = Color(0xFFFAF089),
    ),
    CRIMSON_EXPRESS(
        displayName = "Crimson Express",
        startColor = Color(0xFF63171B),
        endColor = Color(0xFFC53030),
        accentColor = Color(0xFFFEB2B2),
    );

    companion object {
        fun fromNameOrDefault(name: String?): CardFacePreset =
            entries.firstOrNull { it.name == name } ?: OCEAN_SLATE
    }
}

/**
 * Defines the visual appearance (卡面) of a saved NFC card.
 * Supports built-in gradient presets, optional custom local image file path,
 * and a customizable short badge label.
 */
data class CardFaceStyle(
    val preset: CardFacePreset = CardFacePreset.OCEAN_SLATE,
    val customImagePath: String? = null,
    val badgeLabel: String = "NFC-A",
) {
    companion object {
        val SUGGESTED_BADGES = listOf(
            "NFC-A",
            "Home",
            "Office",
            "Elevator",
            "Transit",
            "Parking",
            "Gym",
        )
    }
}
