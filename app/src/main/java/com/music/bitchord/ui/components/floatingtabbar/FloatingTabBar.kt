/*
 * FloatingTabBar v1.0.1 by Elyes Mansour
 * https://github.com/elyesmansour/compose-floating-tab-bar
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Adapted from EchoMusicApp/Echo-Music (GPL-3.0).
 */

package com.music.bitchord.ui.components.floatingtabbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.GlassLobes
import com.music.bitchord.ui.components.GlassSpring
import com.music.bitchord.ui.components.LocalGlassExport
import com.music.bitchord.ui.components.SmoothUnionShape
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.glassPress
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.rememberGlassPressState
import com.music.bitchord.ui.components.rememberGlassPressVisual
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private val DefaultTabBarContentModifier: @Composable (Shape, GlassLobes?, Float) -> Modifier = { _, _, _ -> Modifier }

internal val LocalFoldFraction = compositionLocalOf { 0f }

private val FoldSpring = spring<Float>(stiffness = 400f, dampingRatio = 1f)

internal fun accessoryFoldRect(start: Rect, end: Rect, q: Float): Rect {
    val expandedIsStart = start.top < end.top
    val t = if (expandedIsStart) q else 1f - q
    val wide = 1f - (1f - t) * (1f - t)
    val rise = smoothstep(((t - 0.5f) / 0.5f).coerceIn(0f, 1f))
    val expanded = if (expandedIsStart) start else end
    val inline = if (expandedIsStart) end else start
    val left = expanded.left + (inline.left - expanded.left) * wide
    val top = expanded.top + (inline.top - expanded.top) * rise
    val width = expanded.width + (inline.width - expanded.width) * wide
    val height = expanded.height + (inline.height - expanded.height) * wide
    return Rect(left, top, left + width, top + height)
}

internal fun foldCurve(q: Float): Float = 1f - (1f - q.coerceIn(0f, 1f)).pow(5.5f)

internal fun mixRect(from: Rect, to: Rect, t: Float): Rect = Rect(
    from.left + (to.left - from.left) * t,
    from.top + (to.top - from.top) * t,
    from.right + (to.right - from.right) * t,
    from.bottom + (to.bottom - from.bottom) * t,
)

internal fun navFoldRect(start: Rect, end: Rect, q: Float): Rect {
    val expandedIsStart = start.top < end.top
    val t = if (expandedIsStart) q else 1f - q
    val expanded = if (expandedIsStart) start else end
    val inline = if (expandedIsStart) end else start
    val p = foldCurve(t)
    val left = expanded.left + (inline.left - expanded.left) * p
    val top = expanded.top + (inline.top - expanded.top) * p
    val width = expanded.width + (inline.width - expanded.width) * p
    val height = expanded.height + (inline.height - expanded.height) * p
    return Rect(left, top, left + width, top + height)
}

private fun smoothstep(x: Float) = x * x * (3f - 2f * x)

private fun Rect.mirrorX(width: Float): Rect = Rect(width - right, top, width - left, bottom)

private fun shiftRect(rect: Rect, dx: Float, dy: Float): Rect =
    Rect(rect.left + dx, rect.top + dy, rect.right + dx, rect.bottom + dy)

@Composable
fun FloatingTabBar(
    selectedTabKey: Any?,
    scrollConnection: FloatingTabBarScrollConnection,
    modifier: Modifier = Modifier,
    tabBarContentModifier: @Composable (Shape, GlassLobes?, Float) -> Modifier = DefaultTabBarContentModifier,
    accessory: (@Composable (Modifier) -> Unit)? = null,
    colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
    shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
    sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
    elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
    contentKey: Any? = null,
    content: FloatingTabBarScope.() -> Unit
) {
    val scope = remember(contentKey) { FloatingTabBarScopeImpl().apply { content() } }
    val standaloneTab = scope.standaloneTab
    val hasStandalone = standaloneTab != null
    val pillTabs = remember(scope) {
        if (standaloneTab != null) scope.tabs.toList() + standaloneTab else scope.tabs.toList()
    }
    val selectedPillIndex = pillTabs.indexOfFirst { it.key == selectedTabKey }
    val searchIndex = if (hasStandalone) pillTabs.lastIndex else -1
    val inlineTab = if (scope.tabs.isEmpty()) {
        null
    } else {
        scope.tabs[minOf(selectedPillIndex.coerceAtLeast(0), scope.tabs.lastIndex)]
    }

    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val fold by animateFloatAsState(
        targetValue = if (scrollConnection.isInline) 1f else 0f,
        animationSpec = if (reduceAnimation) snap() else FoldSpring,
        label = "fold",
    )
    val glassPill = isGlassSupported() && !reduceDynamicBlur

    val haptics = rememberHaptics()
    val coroutineScope = rememberCoroutineScope()
    val pill = remember { GlassPillMotion(coroutineScope, selectedPillIndex.coerceAtLeast(0)) }
    pill.reduceMotion = reduceAnimation
    val searchPress = rememberGlassPressState()
    val searchVisual = rememberGlassPressVisual(searchPress)
    val navPress = rememberGlassPressState()

    var lastSelectedPillIndex by remember { mutableIntStateOf(selectedPillIndex) }
    LaunchedEffect(selectedPillIndex) {
        if (selectedPillIndex >= 0) {
            if (lastSelectedPillIndex < 0) pill.snapTo(selectedPillIndex)
            else pill.animateTo(selectedPillIndex)
        }
        lastSelectedPillIndex = selectedPillIndex
    }

    val iconScales = remember(pillTabs.size) {
        List(pillTabs.size) { index -> Animatable(if (index == selectedPillIndex) 1.08f else 1f) }
    }
    LaunchedEffect(selectedPillIndex, pillTabs.size, reduceAnimation) {
        iconScales.forEachIndexed { index, scale ->
            launch {
                val target = if (index == selectedPillIndex) 1.08f else 1f
                if (reduceAnimation) scale.snapTo(target) else scale.animateTo(target, GlassSpring)
            }
        }
    }

    val barGlass = rememberLayerBackdrop()
    val tabRow = rememberLayerBackdrop()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl

    val currentFold = rememberUpdatedState(fold)
    val currentPillTabs = rememberUpdatedState(pillTabs)
    val currentSelectedPillIndex = rememberUpdatedState(selectedPillIndex)
    val currentNormalTabCount = rememberUpdatedState(scope.tabs.size)
    val currentIsRtl = rememberUpdatedState(isRtl)
    val currentExpand = rememberUpdatedState { scrollConnection.expand() }

    CompositionLocalProvider(LocalFoldFraction provides fold) {
        BoxWithConstraints(modifier = modifier) {
            val barWidth = constraints.maxWidth.toFloat()
            val navHeightPx = with(density) { 62.dp.toPx() }
            val accessoryHeightPx = with(density) { 48.dp.toPx() }
            val inlineSizePx = with(density) { 48.dp.toPx() }
            val componentSpacingPx = with(density) { sizes.componentSpacing.toPx() }
            val inlineSpacingPx = with(density) { sizes.inlineComponentSpacing.toPx() }
            val hasAccessory = accessory != null
            val expandedHeightPx = if (hasAccessory) {
                navHeightPx + componentSpacingPx + accessoryHeightPx
            } else {
                navHeightPx
            }
            val navTopPx = expandedHeightPx - navHeightPx

            val contentPadding = sizes.tabBarContentPadding
            val insetLeftPx = with(density) { contentPadding.calculateLeftPadding(LayoutDirection.Ltr).toPx() }
            val insetRightPx = with(density) { contentPadding.calculateRightPadding(LayoutDirection.Ltr).toPx() }
            val insetTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
            val insetBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }
            val rowHeightPx = (navHeightPx - insetTopPx - insetBottomPx).coerceAtLeast(0f)
            val tabCount = pillTabs.size
            val tabWidthPx = if (tabCount > 0) {
                ((barWidth - insetLeftPx - insetRightPx) / tabCount).coerceAtLeast(0f)
            } else {
                0f
            }

            val expandedNavBase = Rect(0f, navTopPx, barWidth, expandedHeightPx)
            val expandedSearchBase = if (hasStandalone) {
                Rect(
                    barWidth - tabWidthPx - insetLeftPx - insetRightPx,
                    navTopPx,
                    barWidth,
                    expandedHeightPx,
                )
            } else {
                expandedNavBase
            }
            val fixedRowBase = Rect(
                insetLeftPx,
                navTopPx + insetTopPx,
                barWidth - insetRightPx,
                navTopPx + insetTopPx + rowHeightPx,
            )
            val expandedAccessoryBase = if (hasAccessory) Rect(0f, 0f, barWidth, accessoryHeightPx) else null

            val inlinePadStartPx = with(density) {
                sizes.inlineBarPadding.calculateLeftPadding(LayoutDirection.Ltr).toPx()
            }
            val inlinePadEndPx = with(density) {
                sizes.inlineBarPadding.calculateRightPadding(LayoutDirection.Ltr).toPx()
            }
            val inlinePadBottomPx = with(density) {
                sizes.inlineBarPadding.calculateBottomPadding().toPx()
            }
            val inlineTopPx = expandedHeightPx - inlinePadBottomPx - inlineSizePx
            val inlineNavBase = Rect(
                inlinePadStartPx,
                inlineTopPx,
                inlinePadStartPx + inlineSizePx,
                inlineTopPx + inlineSizePx,
            )
            val inlineSearchBase = if (hasStandalone) {
                Rect(
                    barWidth - inlinePadEndPx - inlineSizePx,
                    inlineTopPx,
                    barWidth - inlinePadEndPx,
                    inlineTopPx + inlineSizePx,
                )
            } else {
                inlineNavBase
            }
            val inlineAccessoryBase = if (hasAccessory) {
                val left = inlinePadStartPx + inlineSizePx + inlineSpacingPx
                val right = if (hasStandalone) {
                    barWidth - inlinePadEndPx - inlineSizePx - inlineSpacingPx
                } else {
                    barWidth - inlinePadEndPx
                }
                Rect(left, inlineTopPx, maxOf(left, right), inlineTopPx + inlineSizePx)
            } else {
                null
            }

            val expandedNav = expandedNavBase
            val expandedSearch = if (isRtl) expandedSearchBase.mirrorX(barWidth) else expandedSearchBase
            val fixedRow = if (isRtl) fixedRowBase.mirrorX(barWidth) else fixedRowBase
            val inlineNav = if (isRtl) inlineNavBase.mirrorX(barWidth) else inlineNavBase
            val inlineSearch = if (isRtl) inlineSearchBase.mirrorX(barWidth) else inlineSearchBase
            val expandedAccessory = expandedAccessoryBase
            val inlineAccessory = inlineAccessoryBase?.let { if (isRtl) it.mirrorX(barWidth) else it }

            val navRect = navFoldRect(expandedNav, inlineNav, fold)
            val searchRect = navFoldRect(expandedSearch, inlineSearch, fold)
            val accRect = if (expandedAccessory != null && inlineAccessory != null) {
                accessoryFoldRect(expandedAccessory, inlineAccessory, fold)
            } else {
                null
            }
            val minTop = minOf(
                navRect.top,
                searchRect.top,
                accRect?.top ?: Float.POSITIVE_INFINITY,
            ).coerceIn(0f, expandedHeightPx)
            val rootHeightPx = (expandedHeightPx - minTop).coerceAtLeast(0f)
            val rootHeightDp = with(density) { rootHeightPx.toDp() }

            fun rootRect(rect: Rect): Rect = Rect(rect.left, rect.top - minTop, rect.right, rect.bottom - minTop)

            pill.stepDp = if (density.density > 0f) tabWidthPx / density.density else 0f

            val restSize = Size(tabWidthPx, rowHeightPx)
            val growPx = with(density) { PILL_GROW_HEIGHT.toPx() }
            val liftedHeightPx = rowHeightPx + insetTopPx + insetBottomPx + growPx
            val liftedSize = if (rowHeightPx > 0f) {
                Size(liftedHeightPx * tabWidthPx / rowHeightPx, liftedHeightPx)
            } else {
                restSize
            }
            val pillOn = selectedPillIndex in pillTabs.indices && tabWidthPx > 0f
            val pillFade = (1f - fold).coerceIn(0f, 1f)
            val pillMorphing = fold > 0.001f
            val foldedCurve = foldCurve(fold)
            val searchSelected = searchIndex >= 0 && selectedPillIndex == searchIndex
            val pillMorphTarget = if (searchSelected) searchRect else inlineNav
            val pillMorphCurve = if (searchSelected) minOf(1f, foldedCurve * 4f) else foldedCurve
            val pillRect: () -> Rect = {
                val live = pill.liveSize(restSize, liftedSize)
                val centerXBase = insetLeftPx + (pill.position + 0.5f) * tabWidthPx
                val centerX = if (isRtl) barWidth - centerXBase else centerXBase
                val centerY = navTopPx + insetTopPx + rowHeightPx / 2f
                val atRest = Rect(
                    centerX - live.width / 2f,
                    centerY - live.height / 2f,
                    centerX + live.width / 2f,
                    centerY + live.height / 2f,
                )
                if (pillMorphing) mixRect(atRest, pillMorphTarget, pillMorphCurve) else atRest
            }

            val twoDpPx = with(density) { 2.dp.toPx() }
            val mergeHalfPx = with(density) { 44.dp.toPx() }
            val mergeBlendPx = mergeHalfPx * (fold / 0.1f).coerceIn(0f, 1f)
            val mergeSearch = hasStandalone && fold > 0.002f && searchRect.width > 1f
            val searchGlassWidth = searchRect.width * searchVisual.scale
            val searchGlassHeight = searchRect.height * searchVisual.scale
            val searchGlassRect = Rect(
                searchRect.center.x - searchGlassWidth / 2f + searchVisual.pull.x,
                searchRect.center.y - searchGlassHeight / 2f + searchVisual.pull.y,
                searchRect.center.x + searchGlassWidth / 2f + searchVisual.pull.x,
                searchRect.center.y + searchGlassHeight / 2f + searchVisual.pull.y,
            )
            val glassBase = if (mergeSearch) {
                Rect(
                    minOf(navRect.left, searchGlassRect.left),
                    minOf(navRect.top, searchGlassRect.top),
                    maxOf(navRect.right, searchGlassRect.right),
                    maxOf(navRect.bottom, searchGlassRect.bottom),
                )
            } else {
                navRect
            }
            val glassMarginPx = if (mergeSearch) mergeBlendPx * 0.25f + twoDpPx else 0f
            val glassBox = Rect(
                glassBase.left - glassMarginPx,
                glassBase.top - glassMarginPx,
                glassBase.right + glassMarginPx,
                glassBase.bottom + glassMarginPx,
            )
            val primaryLocal = shiftRect(navRect, -glassBox.left, -glassBox.top)
            val secondaryLocal = if (mergeSearch) {
                shiftRect(searchGlassRect, -glassBox.left, -glassBox.top)
            } else {
                primaryLocal
            }
            val primaryRadius = minOf(primaryLocal.width, primaryLocal.height) / 2f
            val secondaryRadius = if (mergeSearch) {
                minOf(secondaryLocal.width, secondaryLocal.height) / 2f
            } else {
                primaryRadius
            }
            val glassLobes = GlassLobes(
                primary = primaryLocal,
                secondary = secondaryLocal,
                primaryRadius = primaryRadius,
                secondaryRadius = secondaryRadius,
                blend = if (mergeSearch) mergeBlendPx else 0f,
            )
            val glassShape = remember(glassLobes) { SmoothUnionShape(glassLobes) }
            val glassElevation = lerp(elevations.expandedElevation, elevations.inlineElevation, fold.coerceIn(0f, 1f))
            val pillShape = remember { RoundedCornerShape(percent = 50) }
            val expandedTopPadding = sizes.tabExpandedContentPadding.calculateTopPadding()
            val expandedTopPx = with(density) { expandedTopPadding.toPx() }
            val iconHalfPx = with(density) { 14.dp.toPx() }
            val iconSizePx = with(density) { 28.dp.toPx() }
            val fixedRowRelative = Rect(
                fixedRow.left - navRect.left,
                fixedRow.top - navRect.top,
                fixedRow.right - navRect.left,
                fixedRow.bottom - navRect.top,
            )

            val currentStepPx = rememberUpdatedState(tabWidthPx)
            val currentInsetStart = rememberUpdatedState(insetLeftPx)
            val currentBarWidth = rememberUpdatedState(barWidth)
            val currentNavLeft = rememberUpdatedState(navRect.left)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rootHeightDp)
            ) {
                if (accessory != null && accRect != null) {
                    val accessoryShape = shapes.accessoryShape
                    val accessoryElevation = lerp(
                        elevations.expandedElevation,
                        elevations.inlineElevation,
                        fold.coerceIn(0f, 1f),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .placeRect { rootRect(accRect) }
                    ) {
                        accessory(
                            Modifier
                                .fillMaxSize()
                                .shadow(shape = accessoryShape, elevation = accessoryElevation)
                                .background(color = colors.accessoryBackgroundColor, shape = accessoryShape)
                                .clip(accessoryShape)
                        )
                    }
                }

                CompositionLocalProvider(LocalGlassExport provides barGlass) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .placeRect { rootRect(glassBox) }
                            .shadow(shape = glassShape, elevation = glassElevation)
                            .background(color = colors.backgroundColor, shape = glassShape)
                            .clip(glassShape)
                            .then(
                                tabBarContentModifier(
                                    glassShape,
                                    glassLobes,
                                    if (mergeSearch) 1f + searchVisual.highlight else 1f,
                                ),
                            )
                    )
                }

                if (pillOn && pillFade > 0f && (!glassPill || pill.isFlat)) {
                    FlatSelectionPill(
                        color = colors.indicatorColor,
                        rect = { rootRect(pillRect()) },
                        modifier = Modifier.matchParentSize(),
                        fade = pillFade,
                    )
                }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .placeRect { rootRect(navRect) }
                        .graphicsLayer {
                            alpha = 1f - fold
                            clip = true
                            shape = pillShape
                            renderEffect = if (fold > 0.002f) {
                                BlurEffect(fold * 6f * density.density, fold * 6f * density.density)
                            } else {
                                null
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .placeRect { fixedRowRelative }
                            .layerBackdrop(tabRow)
                    ) {
                        pillTabs.forEachIndexed { index, tab ->
                            val isSelected = tab.key == selectedTabKey
                            val isStandalone = standaloneTab != null && tab.key == standaloneTab.key
                            val cellAlpha = if (isSelected) 1f else 0.65f
                            val searchGlyphMorph = fold > 0.002f
                            val glyphHidden = searchGlyphMorph && (isStandalone || (isSelected && !isStandalone))
                            val labelHidden = searchGlyphMorph && isStandalone
                            val iconScale = iconScales.getOrNull(index)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(top = expandedTopPadding)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Tab
                                        selected = isSelected
                                        onClick {
                                            tab.onClick()
                                            true
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .graphicsLayer {
                                            alpha = if (glyphHidden) 0f else cellAlpha
                                            scaleX = iconScale?.value ?: 1f
                                            scaleY = iconScale?.value ?: 1f
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    tab.icon()
                                }
                                Box(
                                    modifier = Modifier.graphicsLayer { alpha = if (labelHidden) 0f else cellAlpha }
                                ) {
                                    tab.title()
                                }
                            }
                        }
                    }
                }

                if (pillOn && pillFade > 0f && glassPill && !pill.isFlat) {
                    GlassSelectionPill(
                        motion = pill,
                        fillColor = colors.indicatorColor,
                        barGlass = barGlass,
                        tabRow = tabRow,
                        rect = { rootRect(pillRect()) },
                        modifier = Modifier.matchParentSize(),
                        fade = pillFade,
                    )
                }

                if (standaloneTab != null) {
                    val searchGlyphMorph = fold > 0.002f
                    val searchAlpha = if (searchSelected) 1f else 0.65f
                    val searchScaleAnim = iconScales.getOrNull(searchIndex)
                    val searchCenterXBase = insetLeftPx + (searchIndex + 0.5f) * tabWidthPx
                    val searchCenterX = if (isRtl) barWidth - searchCenterXBase else searchCenterXBase
                    val searchCenterY = fixedRow.top + expandedTopPx + iconHalfPx
                    val searchIconRect: () -> Rect = {
                        val scale = searchScaleAnim?.value ?: 1f
                        val size = iconSizePx * scale
                        val from = Rect(
                            searchCenterX - size / 2f,
                            searchCenterY - size / 2f,
                            searchCenterX + size / 2f,
                            searchCenterY + size / 2f,
                        )
                        mixRect(from, searchRect, foldedCurve)
                    }
                    val searchCellRect = Rect(
                        searchCenterX - tabWidthPx / 2f,
                        fixedRow.top,
                        searchCenterX + tabWidthPx / 2f,
                        fixedRow.bottom,
                    )
                    val searchInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .placeRect { rootRect(searchRect) }
                            .clip(pillShape)
                            .glassPress(searchPress, enabled = fold > 0.5f)
                            .clickable(
                                enabled = fold > 0.5f,
                                interactionSource = searchInteraction,
                                indication = standaloneTab.indication?.invoke(),
                                onClick = {
                                    if (scrollConnection.isInline) scrollConnection.expand()
                                    standaloneTab.onClick()
                                }
                            )
                    )
                    if (searchGlyphMorph) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .placeRect { rootRect(searchIconRect()) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .graphicsLayer {
                                        val scale = searchScaleAnim?.value ?: 1f
                                        val s = (scale + ((26f / 28f) - scale) * foldedCurve) * searchVisual.scale
                                        scaleX = s
                                        scaleY = s
                                        translationX = searchVisual.pull.x
                                        translationY = searchVisual.pull.y
                                        alpha = searchAlpha
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                standaloneTab.icon()
                            }
                        }
                        val fk = (fold / 0.2f).coerceIn(0f, 1f)
                        val labelAlpha = searchAlpha * (1f - fk)
                        if (labelAlpha > 0.001f) {
                            val labelBlurPx = fk * 5f * density.density
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .placeRect { rootRect(searchCellRect) }
                                    .graphicsLayer {
                                        alpha = labelAlpha
                                        if (labelBlurPx > 0.001f) {
                                            renderEffect = BlurEffect(labelBlurPx, labelBlurPx)
                                        } else {
                                            renderEffect = null
                                        }
                                    },
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = expandedTopPadding),
                                ) {
                                    Box(Modifier.size(28.dp))
                                    standaloneTab.title()
                                }
                            }
                        }
                    }
                }

                val morphingRegular = selectedPillIndex in scope.tabs.indices && fold > 0.002f && inlineTab != null
                val searchInlineSelected = searchIndex >= 0 && selectedPillIndex == searchIndex
                if (inlineTab != null && (morphingRegular || searchInlineSelected)) {
                    if (morphingRegular) {
                        val selectedIndex = selectedPillIndex
                        val scaleAnim = iconScales.getOrNull(selectedIndex)
                        val fromCenterXBase = insetLeftPx + (selectedIndex + 0.5f) * tabWidthPx
                        val fromCenterX = if (isRtl) barWidth - fromCenterXBase else fromCenterXBase
                        val fromCenterY = fixedRow.top + expandedTopPx + iconHalfPx
                        val morphTab = inlineTab
                        val morphRect: () -> Rect = {
                            val scale = scaleAnim?.value ?: 1f
                            val size = iconSizePx * scale
                            val from = Rect(
                                fromCenterX - size / 2f,
                                fromCenterY - size / 2f,
                                fromCenterX + size / 2f,
                                fromCenterY + size / 2f,
                            )
                            mixRect(from, inlineNav, foldedCurve)
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .placeRect { rootRect(morphRect()) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .graphicsLayer {
                                        val scale = scaleAnim?.value ?: 1f
                                        val s = scale + (1f - scale) * foldedCurve
                                        scaleX = s
                                        scaleY = s
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                morphTab.icon()
                            }
                        }
                    } else {
                        val morphTab = inlineTab
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .placeRect { rootRect(inlineNav) }
                                .graphicsLayer { alpha = fold.coerceIn(0f, 1f) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier.size(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                morphTab.icon()
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .placeRect { rootRect(navRect) }
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .glassPress(navPress)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (currentFold.value > 0.5f) {
                                        down.consume()
                                        var released = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            change.consume()
                                            if (!change.pressed) {
                                                released = true
                                                break
                                            }
                                        }
                                        if (released) currentExpand.value()
                                        return@awaitEachGesture
                                    }
                                    val step = currentStepPx.value
                                    val tabsAtStart = currentPillTabs.value
                                    if (tabsAtStart.isEmpty() || step <= 0f) return@awaitEachGesture
                                    val startSelected = currentSelectedPillIndex.value
                                        .coerceIn(0, tabsAtStart.lastIndex)
                                    val rootX = currentNavLeft.value + down.position.x
                                    val xBase = if (currentIsRtl.value) currentBarWidth.value - rootX else rootX
                                    val pressedIndex = floor((xBase - currentInsetStart.value) / step)
                                        .toInt()
                                        .coerceIn(0, tabsAtStart.lastIndex)
                                    if (pressedIndex == startSelected && startSelected < currentNormalTabCount.value) {
                                        pill.hold(true)
                                    }
                                    val pointerId = down.id
                                    val direction = if (currentIsRtl.value) -1f else 1f
                                    var dragStarted = false
                                    var totalDrag = 0f
                                    var lastHaptic = startSelected
                                    var active = true
                                    try {
                                        while (active) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                            if (change == null) {
                                                if (dragStarted) pill.release(startSelected)
                                                active = false
                                                break
                                            }
                                            if (!change.pressed) {
                                                if (dragStarted) {
                                                    val absolute = (startSelected + totalDrag / step)
                                                        .coerceIn(0f, currentPillTabs.value.lastIndex.toFloat())
                                                    val newIndex = absolute.roundToInt()
                                                    pill.release(newIndex)
                                                    if (newIndex != startSelected) {
                                                        currentPillTabs.value.getOrNull(newIndex)?.onClick()
                                                    }
                                                } else {
                                                    val rootX = currentNavLeft.value + down.position.x
                                                    val xBase = if (currentIsRtl.value) {
                                                        currentBarWidth.value - rootX
                                                    } else {
                                                        rootX
                                                    }
                                                    val index = floor((xBase - currentInsetStart.value) / step)
                                                        .toInt()
                                                        .coerceIn(0, currentPillTabs.value.lastIndex)
                                                    currentPillTabs.value.getOrNull(index)?.onClick()
                                                }
                                                change.consume()
                                                active = false
                                                break
                                            }
                                            if (!dragStarted) {
                                                val moved = change.position - down.position
                                                if (moved.getDistance() < viewConfiguration.touchSlop) continue
                                                if (abs(moved.x) <= abs(moved.y)) {
                                                    active = false
                                                    break
                                                }
                                                change.consume()
                                                dragStarted = true
                                                pill.startDrag()
                                                totalDrag = moved.x * direction
                                                val absolute = (startSelected + totalDrag / step)
                                                    .coerceIn(0f, currentPillTabs.value.lastIndex.toFloat())
                                                pill.dragTo(absolute)
                                                val approximate = absolute.roundToInt()
                                                if (approximate != lastHaptic) {
                                                    haptics.play(Haptic.Tick)
                                                    lastHaptic = approximate
                                                }
                                            } else {
                                                val delta = change.positionChange().x
                                                change.consume()
                                                totalDrag += delta * direction
                                                val absolute = (startSelected + totalDrag / step)
                                                    .coerceIn(0f, currentPillTabs.value.lastIndex.toFloat())
                                                pill.dragTo(absolute)
                                                val approximate = absolute.roundToInt()
                                                if (approximate != lastHaptic) {
                                                    haptics.play(Haptic.Tick)
                                                    lastHaptic = approximate
                                                }
                                            }
                                        }
                                    } finally {
                                        pill.hold(false)
                                        if (dragStarted && active) pill.release(startSelected)
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}

class FloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    private val scrollThresholdPx: Float
) : NestedScrollConnection {
    var isInline by mutableStateOf(initialIsInline)
        private set

    private var accumulatedScroll = 0f

    fun expand() {
        isInline = false
        accumulatedScroll = 0f
    }

    fun inline() {
        isInline = true
        accumulatedScroll = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val scrollDelta = available.y
        if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
            accumulatedScroll = 0f
        }
        accumulatedScroll += scrollDelta
        if (accumulatedScroll <= -scrollThresholdPx && !isInline) {
            isInline = true
            accumulatedScroll = 0f
        } else if (accumulatedScroll >= scrollThresholdPx && isInline) {
            isInline = false
            accumulatedScroll = 0f
        }
        return Offset.Zero
    }
}

@Composable
fun rememberFloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    scrollThreshold: Dp = 50.dp
): FloatingTabBarScrollConnection = with(LocalDensity.current) {
    val scrollThresholdPx = scrollThreshold.toPx()
    remember(scrollThresholdPx, initialIsInline) {
        FloatingTabBarScrollConnection(initialIsInline, scrollThresholdPx)
    }
}

interface FloatingTabBarScope {
    fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current }
    )

    fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current },
        title: @Composable () -> Unit = {},
    )
}

private class FloatingTabBarScopeImpl : FloatingTabBarScope {
    val tabs = mutableStateListOf<FloatingTabBarTab>()
    var standaloneTab: FloatingTabBarTab? by mutableStateOf(null)
        private set

    override fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?
    ) {
        tabs.add(
            FloatingTabBarTab(
                key = key,
                title = title,
                icon = icon,
                onClick = onClick,
                indication = indication
            )
        )
    }

    override fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?,
        title: @Composable () -> Unit,
    ) {
        standaloneTab = FloatingTabBarTab(
            key = key,
            title = title,
            icon = icon,
            onClick = onClick,
            indication = indication
        )
    }
}

private data class FloatingTabBarTab(
    val key: Any,
    val title: @Composable () -> Unit,
    val icon: @Composable () -> Unit,
    val onClick: () -> Unit,
    val indication: (@Composable () -> Indication)?
)

@Immutable
data class FloatingTabBarColors(
    val backgroundColor: Color,
    val accessoryBackgroundColor: Color,
    val indicatorColor: Color,
)

@Immutable
data class FloatingTabBarShapes(
    val tabBarShape: Shape,
    val tabShape: Shape,
    val standaloneTabShape: Shape,
    val accessoryShape: Shape,
)

@Immutable
data class FloatingTabBarElevations(
    val inlineElevation: Dp,
    val expandedElevation: Dp,
)

@Immutable
data class FloatingTabBarSizes(
    val tabBarContentPadding: PaddingValues,
    val tabInlineContentPadding: PaddingValues,
    val tabExpandedContentPadding: PaddingValues,
    val componentSpacing: Dp,
    val tabSpacing: Dp,
    val inlineComponentSpacing: Dp = componentSpacing,
    val inlineBarPadding: PaddingValues = PaddingValues(),
)

object FloatingTabBarDefaults {
    @Composable
    fun colors(
        backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        accessoryBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        indicatorColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
    ): FloatingTabBarColors = FloatingTabBarColors(
        backgroundColor = backgroundColor,
        accessoryBackgroundColor = accessoryBackgroundColor,
        indicatorColor = indicatorColor,
    )

    @Composable
    fun shapes(
        tabBarShape: Shape = RoundedCornerShape(100),
        tabShape: Shape = RoundedCornerShape(100),
        standaloneTabShape: Shape = CircleShape,
        accessoryShape: Shape = RoundedCornerShape(100),
    ): FloatingTabBarShapes = FloatingTabBarShapes(
        tabBarShape = tabBarShape,
        tabShape = tabShape,
        standaloneTabShape = standaloneTabShape,
        accessoryShape = accessoryShape,
    )

    @Composable
    fun sizes(
        tabBarContentPadding: PaddingValues = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
        tabInlineContentPadding: PaddingValues = PaddingValues(10.dp),
        tabExpandedContentPadding: PaddingValues = PaddingValues(vertical = 6.dp, horizontal = 20.dp),
        componentSpacing: Dp = 8.dp,
        tabSpacing: Dp = 0.dp,
        inlineComponentSpacing: Dp = componentSpacing,
        inlineBarPadding: PaddingValues = PaddingValues(),
    ): FloatingTabBarSizes = FloatingTabBarSizes(
        tabBarContentPadding = tabBarContentPadding,
        tabInlineContentPadding = tabInlineContentPadding,
        tabExpandedContentPadding = tabExpandedContentPadding,
        componentSpacing = componentSpacing,
        tabSpacing = tabSpacing,
        inlineComponentSpacing = inlineComponentSpacing,
        inlineBarPadding = inlineBarPadding,
    )

    @Composable
    fun elevations(
        inlineElevation: Dp = 6.dp,
        expandedElevation: Dp = 12.dp,
    ): FloatingTabBarElevations = FloatingTabBarElevations(
        inlineElevation = inlineElevation,
        expandedElevation = expandedElevation,
    )
}
