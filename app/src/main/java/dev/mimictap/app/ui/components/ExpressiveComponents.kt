package dev.mimictap.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.mimictap.app.ui.theme.GlassTokens
import dev.mimictap.app.ui.theme.LocalLiquidGlass
import dev.mimictap.app.ui.theme.glassFill
import dev.mimictap.app.ui.theme.glassRimBorder

data class FloatingNavItem<T>(
    val id: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val FloatingBarHeight = 60.dp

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
    val isGlass = LocalLiquidGlass.current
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = if (isGlass) 0.dp else 4.dp,
                        shadowElevation = if (isGlass) 0.dp else 8.dp,
                        modifier = Modifier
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
                                .fillMaxHeight()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items.forEach { item ->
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
                                val bgColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        if (isGlass) glassSelectedContainer
                                        else MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "navItemBg",
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        if (isGlass) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "navItemFg",
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(CircleShape)
                                        .background(bgColor)
                                        .then(
                                            if (isGlass && isSelected) {
                                                Modifier.border(1.dp, glassSelectedBorder, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(
                                            interactionSource = interactionSource,
                                            indication = ripple(bounded = true),
                                            onClick = { onItemSelected(item.id) },
                                        )
                                        .padding(horizontal = if (isSelected) 16.dp else 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AnimatedVisibility(
                                        visible = isSelected,
                                        enter = expandHorizontally(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            )
                                        ) + fadeIn(),
                                        exit = shrinkHorizontally() + fadeOut(),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = item.selectedIcon,
                                                contentDescription = null,
                                                tint = contentColor,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                        }
                                    }
                                    Text(
                                        text = item.label,
                                        color = contentColor,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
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

    val isGlass = LocalLiquidGlass.current
    val glassTint = GlassTokens.floatingBarTint()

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
                        .glassFill(glassTint, CircleShape)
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
    val isGlass = LocalLiquidGlass.current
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
    val isGlass = LocalLiquidGlass.current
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
    val isGlass = LocalLiquidGlass.current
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
                            .glassFill(glassTint, snackShape)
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
