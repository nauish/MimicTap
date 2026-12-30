package dev.mimictap.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BlurOff
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.mimictap.app.R
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mimictap.app.ui.theme.GLASS_BLUR_MAX
import dev.mimictap.app.ui.theme.GlassBackdrop
import dev.mimictap.app.ui.theme.GlassDensity
import dev.mimictap.app.ui.theme.GlassStyle
import dev.mimictap.app.ui.theme.GlassTokens
import dev.mimictap.app.ui.theme.LocalGlassBackdrop
import dev.mimictap.app.ui.theme.backdropSource
import dev.mimictap.app.ui.theme.glassFill
import dev.mimictap.app.ui.theme.glassRimBorder
import dev.mimictap.app.ui.theme.isGlassEnabled
import dev.mimictap.app.ui.theme.isLiquidGlass
import dev.mimictap.app.ui.theme.rememberGlassBackdrop
import dev.mimictap.app.ui.theme.rememberGlassPress
import dev.mimictap.app.ui.theme.toGlassBlur
import kotlin.math.roundToInt

data class FloatingNavItem<T>(
    val id: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val FloatingBarHeight = 64.dp
private val PillActionHeight = 52.dp
private val LensGrowth = 24.dp
private val PillInset = 6.dp
private val PillSlotMaxWidth = 88.dp

/**
 * Google Photos–style Material 3 Expressive floating bottom bar:
 * - Tonal pill navigation bar (active tab shows icon + label inside a pill; inactive tabs show clean labels)
 * - Same-height detached circular Search and Add (+) buttons aligned inline to the right
 * - Smoothly morphs into a thumb-level floating Search pill when search is active
 */
@Composable
fun <T> ExpressiveFloatingBar(
    items: List<FloatingNavItem<T>>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    searchActive: Boolean,
    searchQuery: String,
    searchPlaceholder: String,
    searchContentDescription: String,
    closeContentDescription: String,
    onSearchToggle: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGlass = isGlassEnabled()
    val glassBarTint = GlassTokens.floatingBarTint()
    val glassSelectedContainer = GlassTokens.selectedPillContainer()
    val glassSelectedBorder = GlassTokens.selectedPillBorder()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = searchActive,
            transitionSpec = {
                (fadeIn(animationSpec = tween(160)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(160)))
                    .togetherWith(fadeOut(animationSpec = tween(100)))
                    .using(SizeTransform(clip = false))
            },
            label = "bottomBarMode",
        ) { isSearching ->
            if (isSearching) {
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(60L)
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = if (isGlass) 0.dp else 4.dp,
                        shadowElevation = if (isGlass) 0.dp else 8.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(FloatingBarHeight)
                            .then(
                                if (isGlass) {
                                    Modifier
                                        .glassFill(glassBarTint, CircleShape)
                                        .glassRimBorder(CircleShape)
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = searchPlaceholder,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester),
                                )
                            }
                        }
                    }

                    DetachedCircleButton(
                        icon = Icons.Default.Close,
                        contentDescription = closeContentDescription,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onSearchToggle,
                    )
                }
            } else {
                val selectedIndex = items.indexOfFirst { it.id == selectedItem }
                val drag = rememberIndicatorDrag(selectedIndex)
                val liquid = isLiquidGlass()
                // Records the bar with its tabs on it so the lifted drag lens refracts the tabs directly.
                val barBackdrop = rememberGlassBackdrop(behind = LocalGlassBackdrop.current)

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .widthIn(max = PillInset * 2 + PillSlotMaxWidth * items.size)
                            .fillMaxWidth()
                            .height(FloatingBarHeight),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = if (isGlass) 0.dp else 4.dp,
                            shadowElevation = if (isGlass) 0.dp else 8.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (liquid) Modifier.backdropSource(barBackdrop) else Modifier)
                                .then(
                                    if (isGlass) {
                                        Modifier
                                            .glassFill(glassBarTint, CircleShape)
                                            .glassRimBorder(CircleShape)
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = PillInset),
                                contentAlignment = Alignment.Center,
                            ) {
                                val motion = drag.motion(selectedIndex)
                                if (motion != null) {
                                    val density = LocalDensity.current
                                    val indicatorColor = if (isGlass) {
                                        glassSelectedContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(AbsoluteAlignment.CenterLeft)
                                            .absoluteOffset { IntOffset(motion.left, 0) }
                                            .width(with(density) { motion.width.toDp() })
                                            .height(PillActionHeight)
                                            .then(
                                                if (liquid) {
                                                    Modifier
                                                        .graphicsLayer { alpha = 1f - lensAlpha(motion.lift) }
                                                        .glassFill(
                                                            glass = indicatorColor,
                                                            shape = CircleShape,
                                                            density = GlassDensity.ACCENT,
                                                            litEdge = true,
                                                        )
                                                } else {
                                                    Modifier
                                                        .background(indicatorColor, CircleShape)
                                                        .then(
                                                            if (isGlass) {
                                                                Modifier.border(1.dp, glassSelectedBorder, CircleShape)
                                                            } else {
                                                                Modifier
                                                            }
                                                        )
                                                }
                                            ),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    items.forEachIndexed { index, item ->
                                        val isSelected = item.id == selectedItem
                                        val interactionSource = remember { MutableInteractionSource() }
                                        val isPressed by interactionSource.collectIsPressedAsState()

                                        val scale by animateFloatAsState(
                                            targetValue = if (isPressed) 0.94f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                            label = "navItemScale",
                                        )
                                        val contentColor by animateColorAsState(
                                            targetValue = if (isSelected) {
                                                if (isGlass) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSecondaryContainer
                                            } else if (liquid) {
                                                // Clear glass takes the brightness beneath it, where muted text is lost.
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "navItemFg",
                                        )

                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(PillActionHeight)
                                                .onPlaced { coordinates ->
                                                    val left = coordinates.positionInParent().x.roundToInt()
                                                    drag.slots[index] = left until left + coordinates.size.width
                                                }
                                                .drawsIndicator(drag, index) { targetIndex ->
                                                    items.getOrNull(targetIndex)?.let { onItemSelected(it.id) }
                                                }
                                                .graphicsLayer {
                                                    scaleX = scale
                                                    scaleY = scale
                                                }
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = interactionSource,
                                                    indication = ripple(bounded = true),
                                                    onClick = { onItemSelected(item.id) },
                                                ),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = null,
                                                tint = contentColor,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Text(
                                                text = item.label,
                                                color = contentColor,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Drawn beside the bar rather than inside it so the bar never clips the lifted lens.
                        if (liquid) {
                            IndicatorLens(
                                drag = drag,
                                selected = selectedIndex,
                                bar = barBackdrop,
                                tint = glassBarTint,
                                modifier = Modifier.align(AbsoluteAlignment.CenterLeft),
                            )
                        }
                    }

                    DetachedCircleButton(
                        icon = Icons.Default.Search,
                        contentDescription = searchContentDescription,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onSearchToggle,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetachedCircleButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "circleBtnScale",
    )

    val isGlass = isGlassEnabled()
    val glassTint = GlassTokens.floatingBarTint()
    val glassPress = rememberGlassPress(interactionSource)

    Surface(
        shape = CircleShape,
        color = if (isGlass) Color.Transparent else containerColor,
        tonalElevation = if (isGlass) 0.dp else 4.dp,
        shadowElevation = if (isGlass) 0.dp else 8.dp,
        modifier = Modifier
            .size(FloatingBarHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isGlass) {
                    Modifier
                        .glassFill(glassTint, CircleShape, press = glassPress)
                        .glassRimBorder(CircleShape)
                } else {
                    Modifier.clip(CircleShape)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick,
            ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

enum class SegmentPosition {
    Single,
    First,
    Middle,
    Last,
}

fun segmentPosition(index: Int, size: Int): SegmentPosition = when {
    size <= 1 -> SegmentPosition.Single
    index == 0 -> SegmentPosition.First
    index == size - 1 -> SegmentPosition.Last
    else -> SegmentPosition.Middle
}

private fun SegmentPosition.toShape() = RoundedCornerShape(
    topStart = if (this == SegmentPosition.Single || this == SegmentPosition.First) 16.dp else 4.dp,
    topEnd = if (this == SegmentPosition.Single || this == SegmentPosition.First) 16.dp else 4.dp,
    bottomStart = if (this == SegmentPosition.Single || this == SegmentPosition.Last) 16.dp else 4.dp,
    bottomEnd = if (this == SegmentPosition.Single || this == SegmentPosition.Last) 16.dp else 4.dp,
)

@Composable
fun ExpressiveSectionGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp),
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedActionRow(
    title: String,
    position: SegmentPosition,
    subtitle: String? = null,
    trailingText: String? = null,
    showArrow: Boolean = true,
    onClick: () -> Unit,
) {
    val rowShape = position.toShape()
    val isGlass = isGlassEnabled()
    val glassBorder = if (isGlass) BorderStroke(1.dp, GlassTokens.listRowBorderColor()) else null
    SegmentedListItem(
        selected = false,
        onClick = onClick,
        modifier = if (glassBorder != null) Modifier.border(glassBorder, rowShape) else Modifier,
        shapes = ListItemDefaults.shapes(shape = rowShape, selectedShape = rowShape),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        supportingContent = subtitle?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingText != null) {
                    Text(
                        text = trailingText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                    if (showArrow) Spacer(Modifier.width(4.dp))
                }
                if (showArrow) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedSwitchRow(
    title: String,
    checked: Boolean,
    position: SegmentPosition,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val rowShape = position.toShape()
    val isGlass = isGlassEnabled()
    val glassBorder = if (isGlass) BorderStroke(1.dp, GlassTokens.listRowBorderColor()) else null
    SegmentedListItem(
        selected = false,
        onClick = { onCheckedChange(!checked) },
        modifier = if (glassBorder != null) Modifier.border(glassBorder, rowShape) else Modifier,
        shapes = ListItemDefaults.shapes(shape = rowShape, selectedShape = rowShape),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        supportingContent = subtitle?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
        content = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

/**
 * Material 3 Expressive floating pill Snackbar that adapts to Liquid Glass mode when enabled.
 */
@Composable
fun ExpressiveSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val isGlass = isGlassEnabled()
    val glassTint = GlassTokens.floatingBarTint()
    val snackShape = RoundedCornerShape(24.dp)

    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    ) { data ->
        val contentColor = if (isGlass) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.inverseOnSurface
        }
        val actionColor = if (isGlass) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.inversePrimary
        }

        Surface(
            shape = snackShape,
            color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.inverseSurface,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = if (isGlass) 0.dp else 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isGlass) {
                        Modifier
                            .glassFill(glassTint, snackShape, density = GlassDensity.MESSAGE)
                            .glassRimBorder(snackShape)
                    } else {
                        Modifier
                    }
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    modifier = Modifier.weight(1f),
                )
                data.visuals.actionLabel?.let { label ->
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { data.performAction() }) {
                        Text(
                            text = label,
                            color = actionColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Glass style selector row (Solid / Frosted / Liquid) styled to match MimicTap's segmented settings
 * while mirroring Morphe Manager's GlassStyleSelector.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedGlassStyleRow(
    styles: List<GlassStyle>,
    selected: GlassStyle,
    position: SegmentPosition,
    onSelected: (GlassStyle) -> Unit,
) {
    val rowShape = position.toShape()
    val isGlass = isGlassEnabled()
    val glassBorder = if (isGlass) BorderStroke(1.dp, GlassTokens.listRowBorderColor()) else null

    Surface(
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = glassBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_glass_style),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                styles.forEachIndexed { index, style ->
                    val icon = when (style) {
                        GlassStyle.SOLID -> Icons.Default.BlurOff
                        GlassStyle.FROSTED -> Icons.Default.BlurOn
                        GlassStyle.LIQUID -> Icons.Default.WaterDrop
                    }
                    ToggleButton(
                        checked = style == selected,
                        onCheckedChange = { if (it) onSelected(style) },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            styles.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(ToggleButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
                        Text(
                            text = stringResource(style.titleRes),
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                text = stringResource(selected.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Liquid glass blur intensity slider row (0%..100%, step 5%), applied when the user releases the thumb.
 */
@Composable
fun SegmentedBlurSliderRow(
    blur: Int,
    position: SegmentPosition,
    onBlurPicked: (Int) -> Unit,
) {
    val rowShape = position.toShape()
    val isGlass = isGlassEnabled()
    val glassBorder = if (isGlass) BorderStroke(1.dp, GlassTokens.listRowBorderColor()) else null
    var sliderValue by remember(blur) { mutableFloatStateOf(blur.toFloat()) }

    Surface(
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = glassBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_glass_blur),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${sliderValue.toGlassBlur()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it.toGlassBlur().toFloat() },
                valueRange = 0f..GLASS_BLUR_MAX.toFloat(),
                onValueChangeFinished = { onBlurPicked(sliderValue.toGlassBlur()) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Lifted magnifying glass bubble drawn over [ExpressiveFloatingBar] while dragging a tab in
 * Liquid Glass mode. Bends the tab icons and labels underneath along its curved rim.
 */
@Composable
private fun IndicatorLens(
    drag: IndicatorDrag,
    selected: Int,
    bar: GlassBackdrop,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val motion = drag.motion(selected) ?: return
    if (motion.lift <= 0f) return
    val growth = LensGrowth * motion.lift
    val width = with(LocalDensity.current) { motion.width.toDp() }

    Box(
        modifier = modifier
            .absoluteOffset { IntOffset(motion.left + (PillInset - growth / 2).roundToPx(), 0) }
            .requiredSize(width = width + growth, height = PillActionHeight + growth)
            .graphicsLayer { alpha = lensAlpha(motion.lift) }
            .glassFill(
                glass = tint,
                shape = CircleShape,
                backdrop = bar,
                density = GlassDensity.LENS,
                litEdge = true,
            ),
    )
}

/** The lens takes over from the resting indicator while both are still close to the same size. */
private fun lensAlpha(lift: Float): Float = (lift * 4f).coerceIn(0f, 1f)
