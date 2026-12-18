package com.mohitkyadav.whybvg.map

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.mohitkyadav.whybvg.R
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How much of the map's sheet shows. */
enum class SheetSize { HIDDEN, SMALL, HALF, FULL }

/**
 * The map's bottom sheet. Material's own only knows "half" and "full"; this
 * one can also shrink to [SheetSize.SMALL], so a followed vehicle stays
 * followed with more of the map in view.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class MapSheetState(density: Density) {
    internal val drag = AnchoredDraggableState(
        initialValue = SheetSize.HIDDEN,
        // like Material's sheet
        positionalThreshold = { with(density) { 56.dp.toPx() } },
        velocityThreshold = { with(density) { 125.dp.toPx() } },
        snapAnimationSpec = tween(300),
        decayAnimationSpec = exponentialDecay(),
    )
    private var full = 0f
    private var small = 0f
    private var half = 0f

    /** The size it rests at. */
    val size: SheetSize get() = drag.settledValue
    /** The size it rests at or is on its way to. */
    val target: SheetSize get() = drag.targetValue

    /** How much of the sheet is below the screen. */
    val hiddenPx: Float get() = drag.offset.let { if (it.isNaN()) full else it }

    /** From small (0) to half open (1, also beyond). */
    val openness: Float get() = if (half <= small) 1f else ((full - hiddenPx - small) / (half - small)).coerceIn(0f, 1f)

    /** Which [sizes] it can be dragged to, and how high they are. */
    internal fun setSizes(sizes: Set<SheetSize>, full: Float, small: Float, half: Float) {
        this.full = full
        // a phone on its side can be lower than half a sheet
        this.small = small.coerceAtMost(full)
        this.half = half.coerceAtMost(full)
        val anchors = DraggableAnchors {
            if (SheetSize.HIDDEN in sizes) SheetSize.HIDDEN at full
            if (SheetSize.SMALL in sizes) SheetSize.SMALL at full - this@MapSheetState.small
            if (SheetSize.HALF in sizes) SheetSize.HALF at full - this@MapSheetState.half
            if (SheetSize.FULL in sizes) SheetSize.FULL at 0f
        }
        drag.updateAnchors(anchors, if (target in sizes) target else SheetSize.HALF)
    }

    suspend fun animateTo(size: SheetSize) {
        if (drag.anchors.hasAnchorFor(size)) drag.animateTo(size)
    }

    internal suspend fun settle(velocity: Float) {
        drag.settle(velocity)
    }

    /** Scrolling up in a list opens the sheet first; scrolling down past its top lowers it. */
    internal fun scrolling(onFling: (Float) -> Unit) = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource) =
            if (available.y < 0 && source == NestedScrollSource.UserInput) Offset(0f, drag.dispatchRawDelta(available.y)) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
            if (source == NestedScrollSource.UserInput) Offset(0f, drag.dispatchRawDelta(available.y)) else Offset.Zero

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (available.y >= 0 || hiddenPx <= drag.anchors.minAnchor()) return Velocity.Zero
            onFling(available.y)
            return available
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            onFling(available.y)
            return available
        }
    }
}

@Composable
fun rememberMapSheetState(): MapSheetState {
    val density = LocalDensity.current
    return remember(density) { MapSheetState(density) }
}

/** [content] with the sheet over it; [sizes]: what it can be dragged to. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MapSheet(
    state: MapSheetState,
    sizes: Set<SheetSize>,
    smallPx: Float,
    halfPx: Float,
    sheetContent: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullPx = constraints.maxHeight.toFloat()
        val scope = rememberCoroutineScope()
        // before the first animation, which needs to know where to go
        remember(state, sizes, fullPx, smallPx, halfPx) { state.setSizes(sizes, fullPx, smallPx, halfPx) }
        content()
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                .fillMaxWidth()
                .height(maxHeight)
                .offset { IntOffset(0, state.hiddenPx.roundToInt()) }
                .nestedScroll(remember(state) { state.scrolling { v -> scope.launch { state.settle(v) } } })
                .anchoredDraggable(state.drag, Orientation.Vertical),
            shape = BottomSheetDefaults.ExpandedShape,
            color = BottomSheetDefaults.ContainerColor,
            shadowElevation = BottomSheetDefaults.Elevation,
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        // the handle can be tapped too, for who can't drag
                        .clickable(onClickLabel = stringResource(R.string.resize_sheet), role = Role.Button) {
                            scope.launch {
                                state.animateTo(if (state.size == SheetSize.HALF) SheetSize.FULL else SheetSize.HALF)
                            }
                        },
                ) { BottomSheetDefaults.DragHandle() }
                sheetContent()
            }
        }
    }
}
