package dev.mimictap.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

internal val GlassBlurRadius = 20.dp

// The blur hides the lost detail, and the content is drawn again at a quarter of its pixels
private const val GlassBlurScale = 0.5f

/**
 * How much a glass surface hides of the content under it, by what stands on it.
 * Ported from Morphe Manager.
 *
 * @param frostedTint How much of its color the surface keeps over what it blurs.
 * @param liquidTint The same on clear liquid glass, which only tints this little to stay clear.
 * @param overControls Whether the glass lies over the text rather than under it, which it then leaves
 *   as sharp and as bright as it is.
 */
enum class GlassDensity(
    internal val frostedTint: Float,
    internal val liquidTint: Float,
    internal val overControls: Boolean = false,
) {
    /** A bar or a button, of icons and labels. */
    CONTROL(0.55f, 0.17f),

    /** A control that is picked or stands out, which its color has to show. */
    ACCENT(0.55f, 0.42f),

    /** A header or a panel, of text and controls. */
    PANEL(0.55f, 0.4f),

    /** Small text that opens over the content, such as a menu. */
    OVERLAY(0.7f, 0.5f),

    /** A message, whose color is the inverse of the page's and has to stand out from it. */
    MESSAGE(0.85f, 0.7f),

    /** A lens held over controls. */
    LENS(0.55f, 0f, overControls = true),
}

/** An edge of the screen a surface stands at. */
enum class ScreenEdge { TOP, BOTTOM }

/**
 * Content marked with [backdropSource] for the glass floating over it to blur, see [glassFill].
 * Recorded only while there is such glass. Without a [layer] nothing blurs and the glass is solid.
 *
 * @param behind What shows around and through this content, for content that floats itself.
 */
@Stable
class GlassBackdrop internal constructor(
    internal val layer: GraphicsLayer?,
    internal val behind: GlassBackdrop?,
) {
    internal var glassCount by mutableIntStateOf(0)
    internal var isRecorded by mutableStateOf(false)

    // The same object after every move, so each one set has to count as a change
    internal var coordinates by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
}

@Composable
fun rememberGlassBackdrop(behind: GlassBackdrop? = null): GlassBackdrop {
    val style = LocalGlassStyle.current.supportedOn()
    val layer = if (style != GlassStyle.SOLID) rememberGraphicsLayer() else null
    return remember(layer, behind) { GlassBackdrop(layer, behind) }
}

/**
 * What the headers, bars, panels and buttons floating over a screen blur,
 * handed down from the content they float over. Null where nothing is, which leaves them solid.
 */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/** Marks the content that glass on [backdrop] floats over and blurs. */
fun Modifier.backdropSource(backdrop: GlassBackdrop): Modifier {
    val layer = backdrop.layer ?: return this
    return onGloballyPositioned { backdrop.coordinates = it }
        // Redrawn on its own, not each time something beside it is
        .graphicsLayer()
        .drawWithContent {
            val record = backdrop.glassCount > 0
            if (record) {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else {
                drawContent()
            }
            backdrop.isRecorded = record
        }
}

/**
 * Fills a floating surface with what scrolls under it, blurred or bent as the glass style has it,
 * under its [glass] tint, thin enough to hint at what passes beneath. Where there is no [backdrop],
 * the platform cannot draw glass or the style is solid, the fill hides the content.
 *
 * @param docked The edge of the screen the surface runs up to, over its whole width.
 * @param litEdge Whether light catches on the edge of liquid glass, in place of its [glassBorder].
 */
@Composable
fun Modifier.glassFill(
    glass: Color,
    shape: Shape,
    backdrop: GlassBackdrop? = LocalGlassBackdrop.current,
    density: GlassDensity = GlassDensity.CONTROL,
    docked: ScreenEdge? = null,
    litEdge: Boolean = true,
    press: (() -> Float)? = null,
): Modifier {
    val page = MaterialTheme.colorScheme.surface
    val tint = glass.compositeOver(page)
    if (backdrop?.layer == null) return background(tint, shape)
    if (isLiquidGlass(backdrop)) return liquidGlassFill(tint, shape, backdrop, density, docked, litEdge, press)

    KeepRecorded(backdrop)
    val radius = with(LocalDensity.current) { GlassBlurRadius.toPx() } * GlassBlurScale
    val blur = rememberGraphicsLayer()
    val effect = remember(radius) { BlurEffect(radius, radius) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }

    return onGloballyPositioned { coordinates = it }
        .clip(shape)
        .drawBehind {
            blur.renderEffect = effect
            blur.record(
                size = IntSize(
                    width = ceil(size.width * GlassBlurScale).toInt().coerceAtLeast(1),
                    height = ceil(size.height * GlassBlurScale).toInt().coerceAtLeast(1),
                ),
            ) {
                drawRect(page)
                scale(GlassBlurScale, pivot = Offset.Zero) { drawBackdrop(backdrop, coordinates) }
            }
            scale(1 / GlassBlurScale, pivot = Offset.Zero) { drawLayer(blur) }
            drawRect(tint, alpha = density.frostedTint)
        }
}

/** Has [backdrop] recorded for as long as the glass calling this is on screen. */
@Composable
internal fun KeepRecorded(backdrop: GlassBackdrop) = DisposableEffect(backdrop) {
    backdrop.glassCount++
    onDispose { backdrop.glassCount-- }
}

/** Draws what [backdrop] holds where the glass at [glass] covers it. */
internal fun DrawScope.drawBackdrop(backdrop: GlassBackdrop, glass: LayoutCoordinates?) {
    backdrop.behind?.let { drawBackdrop(it, glass) }
    val content = backdrop.layer ?: return
    val origin = glass?.originOf(backdrop.coordinates) ?: return
    if (backdrop.isRecorded) translate(origin.x, origin.y) { drawLayer(content) }
}

/** Where [other] starts in these coordinates, across windows too, or null while either is gone. */
private fun LayoutCoordinates.originOf(other: LayoutCoordinates?): Offset? = when {
    other == null || !other.isAttached || !isAttached -> null
    findRootCoordinates() == other.findRootCoordinates() -> localPositionOf(other, Offset.Zero)
    else -> other.positionOnScreen() - positionOnScreen()
}
