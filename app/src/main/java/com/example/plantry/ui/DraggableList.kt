package com.example.plantry.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * [items] one below the other, [spacing] apart. A long press picks one up (it lifts, with a haptic
 * tick) to drag it among the others, never past the first or last; the others make room. Dropping
 * it elsewhere calls [onMove] with its position and that of the item it was dropped next to.
 *
 * [content] gets a modifier with the TalkBack actions [moveUpLabel] and [moveDownLabel], for the
 * node TalkBack focuses.
 */
@Composable
fun <T> DraggableColumn(
    items: List<T>,
    onMove: (from: Int, to: Int) -> Unit,
    moveUpLabel: String,
    moveDownLabel: String,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    content: @Composable (item: T, actions: Modifier) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        DraggableItems(items, vertical = true, onMove, moveUpLabel, moveDownLabel, spacing, scroll = null, padding = 0.dp, MaterialTheme.shapes.medium, content)
    }
}

/**
 * [items] side by side, [spacing] apart and [padding] in from both ends, scrolling sideways. Dragged
 * like the items of [DraggableColumn], with [moveLeftLabel] and [moveRightLabel] for TalkBack; held
 * near an edge, the dragged item scrolls the row on. The lifted item's shadow takes [liftShape].
 */
@Composable
fun <T> DraggableRow(
    items: List<T>,
    onMove: (from: Int, to: Int) -> Unit,
    moveLeftLabel: String,
    moveRightLabel: String,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    padding: Dp = 0.dp,
    scroll: ScrollState = rememberScrollState(),
    liftShape: Shape = MaterialTheme.shapes.medium,
    content: @Composable (item: T, actions: Modifier) -> Unit,
) {
    Row(
        modifier
            .horizontalScroll(scroll)
            .padding(horizontal = padding),
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        DraggableItems(items, vertical = false, onMove, moveLeftLabel, moveRightLabel, spacing, scroll, padding, liftShape, content)
    }
}

/**
 * The items of [DraggableColumn] ([vertical]) or [DraggableRow], laid out by the caller. With
 * [scroll], the content [padding] in from its start, a drag held near an edge scrolls on.
 */
@Composable
private fun <T> DraggableItems(
    items: List<T>,
    vertical: Boolean,
    onMove: (from: Int, to: Int) -> Unit,
    moveBackLabel: String,
    moveOnLabel: String,
    spacing: Dp,
    scroll: ScrollState?,
    padding: Dp,
    liftShape: Shape,
    content: @Composable (item: T, actions: Modifier) -> Unit,
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val count by rememberUpdatedState(items.size)
    val sizes = remember { mutableStateMapOf<Int, Int>() }
    var dragged by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    // Where the finger is along the axis, within the dragged item.
    var pointer by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val spacingPx = with(density) { spacing.toPx() }
    val paddingPx = with(density) { padding.toPx() }
    val haptic = LocalHapticFeedback.current
    val target = dragged?.let { dropTarget(it, offset, count, spacingPx) { position -> sizes[position] ?: 0 } }

    /** How far the item at [position] can be dragged back and on: to the start of the first item and the end of the last. */
    fun bounds(position: Int): ClosedFloatingPointRange<Float> {
        val before = (0 until position).sumOf { (sizes[it] ?: 0) + spacingPx.toDouble() }
        val after = (position + 1 until count).sumOf { (sizes[it] ?: 0) + spacingPx.toDouble() }
        return -before.toFloat()..after.toFloat()
    }

    if (scroll != null) {
        val edge = with(density) { AUTO_SCROLL_EDGE.toPx() }
        val step = with(density) { AUTO_SCROLL_STEP.toPx() }
        LaunchedEffect(dragged) {
            val from = dragged ?: return@LaunchedEffect
            while (true) {
                withFrameNanos {}
                // The finger within the visible part of the scrolled content.
                val start = paddingPx - bounds(from).start
                val finger = start + offset + pointer - scroll.value
                val viewport = scroll.viewportSize
                val delta = when {
                    finger < edge -> -step
                    finger > viewport - edge -> step
                    else -> 0f
                }
                if (delta != 0f) {
                    // The content moves under the finger, so the item follows to stay with it.
                    val scrolled = scroll.scrollBy(delta)
                    offset = (offset + scrolled).coerceIn(bounds(from))
                }
            }
        }
    }

    items.forEachIndexed { position, item ->
        val from = dragged
        val isDragged = position == from
        // The others between the dragged item and its target move into the room it leaves.
        val shift = when {
            from == null || target == null || isDragged -> 0f
            position in from + 1..target -> -((sizes[from] ?: 0) + spacingPx)
            position in target until from -> (sizes[from] ?: 0) + spacingPx
            else -> 0f
        }
        val actions = Modifier.semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(moveBackLabel) { currentOnMove(position, position - 1); true }
                    .takeIf { position > 0 },
                CustomAccessibilityAction(moveOnLabel) { currentOnMove(position, position + 1); true }
                    .takeIf { position < items.lastIndex },
            )
        }
        val translation = if (isDragged) offset else shift
        Box(
            Modifier
                .onSizeChanged { sizes[position] = if (vertical) it.height else it.width }
                .zIndex(if (isDragged) 1f else 0f)
                .graphicsLayer { if (vertical) translationY = translation else translationX = translation }
                .then(
                    if (isDragged) {
                        Modifier
                            .shadow(8.dp, liftShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, liftShape)
                    } else {
                        Modifier
                    },
                )
                .pointerInput(position) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            dragged = position
                            offset = 0f
                            pointer = if (vertical) at.y else at.x
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            pointer = if (vertical) change.position.y else change.position.x
                            offset = (offset + if (vertical) amount.y else amount.x).coerceIn(bounds(position))
                        },
                        onDragEnd = {
                            val to = dropTarget(position, offset, count, spacingPx) { sizes[it] ?: 0 }
                            dragged = null
                            offset = 0f
                            if (to != position) currentOnMove(position, to)
                        },
                        onDragCancel = {
                            dragged = null
                            offset = 0f
                        },
                    )
                },
        ) {
            content(item, actions)
        }
    }
}

/** Near this close to an edge of a scrolling row, a dragged item scrolls it on by [AUTO_SCROLL_STEP] a frame. */
private val AUTO_SCROLL_EDGE = 48.dp
private val AUTO_SCROLL_STEP = 8.dp

/**
 * Where the item at [from], dragged by [offset] pixels, would drop among [count] items of [height]
 * and [spacing]: past each neighbour it is dragged over by more than half that neighbour.
 */
internal fun dropTarget(from: Int, offset: Float, count: Int, spacing: Float, height: (Int) -> Int): Int {
    var target = from
    var passed = 0f
    if (offset > 0) {
        while (target + 1 < count && offset > passed + (height(target + 1) + spacing) / 2) {
            passed += height(target + 1) + spacing
            target++
        }
    } else {
        while (target > 0 && -offset > passed + (height(target - 1) + spacing) / 2) {
            passed += height(target - 1) + spacing
            target--
        }
    }
    return target
}
