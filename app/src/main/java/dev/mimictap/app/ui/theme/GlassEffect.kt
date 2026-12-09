package dev.mimictap.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Whether Liquid Glass (real-time frosted backdrop blur + specular borders) is active. */
val LocalLiquidGlass = staticCompositionLocalOf { false }

/** Resolved dark-theme state so glass alphas stay consistent with the user's dark mode override. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * Shared [HazeState] marking the scrolling content behind floating chrome (top bar, bottom pill).
 * Provided only to floating chrome, never inside the content marked as [hazeSource].
 */
val LocalBackdropHaze = staticCompositionLocalOf<HazeState?> { null }

fun glassBlurStyle(
    tint: Color,
    background: Color,
    tintAlpha: Float = 0.55f,
): HazeBlurStyle {
    val solid = tint.compositeOver(background)
    return HazeBlurStyle {
        backgroundColor(background)
        colorEffects(listOf(HazeColorEffect.tint(solid.copy(alpha = tintAlpha))))
        fallbackColorEffect(HazeColorEffect.tint(solid))
    }
}

/**
 * Applies live backdrop blur under [tint] when Liquid Glass is enabled and a [haze] source is
 * provided; otherwise paints a solid composited fallback.
 */
@Composable
fun Modifier.glassFill(
    tint: Color,
    shape: Shape,
    haze: HazeState? = LocalBackdropHaze.current,
    tintAlpha: Float = 0.55f,
): Modifier {
    val screen = MaterialTheme.colorScheme.background
    if (!LocalLiquidGlass.current || haze == null) {
        return background(tint.compositeOver(screen), shape)
    }
    val style = remember(tint, screen, tintAlpha) {
        glassBlurStyle(tint = tint, background = screen, tintAlpha = tintAlpha)
    }
    return clip(shape).hazeBlur(HazeInput.Sources(haze), style)
}

/**
 * Draws a subtle diagonal specular glass rim around [shape] when Liquid Glass is active.
 */
@Composable
fun Modifier.glassRimBorder(
    shape: Shape,
    width: Dp = 1.dp,
): Modifier {
    if (!LocalLiquidGlass.current) return this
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
