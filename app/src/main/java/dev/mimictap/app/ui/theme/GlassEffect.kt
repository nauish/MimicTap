package dev.mimictap.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Active glass rendering style (Solid, Frosted, or Liquid). */
val LocalGlassStyle = staticCompositionLocalOf { GlassStyle.LIQUID }

/** Liquid glass blur intensity as a percentage of frosted blur (0..100, step 5). */
val LocalGlassBlur = staticCompositionLocalOf { GLASS_BLUR_DEFAULT }

/** Resolved dark-theme state so glass alphas stay consistent with the user's dark mode override. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** Whether translucent glass rendering (Frosted or Liquid) is active. */
@Composable
fun isGlassEnabled(): Boolean = LocalGlassStyle.current.supportedOn() != GlassStyle.SOLID

/**
 * Draws a subtle diagonal specular glass rim around [shape] when Frosted glass is active.
 * On Liquid glass the AGSL shader draws its own Fresnel lit edge instead.
 */
@Composable
fun Modifier.glassRimBorder(
    shape: Shape,
    width: Dp = 1.dp,
): Modifier {
    val style = LocalGlassStyle.current.supportedOn()
    if (style != GlassStyle.FROSTED) return this
    return border(BorderStroke(width, GlassTokens.specularBorderBrush()), shape)
}

object GlassTokens {

    @Composable
    fun floatingBarTint(): Color {
        val isDark = LocalIsDarkTheme.current
        return MaterialTheme.colorScheme.surfaceVariant.copy(
            alpha = if (isDark) 0.36f else 0.62f,
        )
    }

    @Composable
    fun headerBandTint(): Color {
        val isDark = LocalIsDarkTheme.current
        return MaterialTheme.colorScheme.surface.copy(
            alpha = if (isDark) 0.45f else 0.68f,
        )
    }

    @Composable
    fun selectedPillContainer(): Color {
        val isDark = LocalIsDarkTheme.current
        return MaterialTheme.colorScheme.primaryContainer.copy(
            alpha = if (isDark) 0.55f else 0.72f,
        )
    }

    @Composable
    fun selectedPillBorder(): Color {
        val isDark = LocalIsDarkTheme.current
        return MaterialTheme.colorScheme.primary.copy(
            alpha = if (isDark) 0.55f else 0.45f,
        )
    }

    @Composable
    fun specularBorderBrush(): Brush {
        val isDark = LocalIsDarkTheme.current
        val outline = MaterialTheme.colorScheme.outline
        return if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.38f),
                    outline.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.14f),
                ),
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.85f),
                    outline.copy(alpha = 0.32f),
                    Color.White.copy(alpha = 0.45f),
                ),
            )
        }
    }

    fun cardSpecularBorderBrush(accentColor: Color): Brush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.65f),
            accentColor.copy(alpha = 0.30f),
            accentColor.copy(alpha = 0.15f),
            Color.White.copy(alpha = 0.22f),
        ),
    )

    @Composable
    fun listRowBorderColor(): Color {
        val isDark = LocalIsDarkTheme.current
        return MaterialTheme.colorScheme.outline.copy(
            alpha = if (isDark) 0.24f else 0.18f,
        )
    }
}
