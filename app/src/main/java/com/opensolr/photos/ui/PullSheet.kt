package com.opensolr.photos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.opensolr.photos.ui.theme.LocalPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * A sheet of the window it lies in, built beforehand and waiting under the screen: bringing it up only moves it, at
 * every frame and right under the finger. (A sheet of its own window is made whole, window and all, in the very frame
 * it has to start moving in.)
 */
@Stable
internal class PullSheet(private val scope: CoroutineScope, private val quick: Float) {
    /** How much of it stands over the bottom of the screen, in px. */
    val up = Animatable(0f)

    /** Its own height and the screen's, in px. */
    var full by mutableFloatStateOf(0f)
    var screen by mutableFloatStateOf(0f)

    /** Where it stops first: half the screen, or all of it when it is shorter. */
    val half: Float get() = min(full, screen / 2f)

    val open: Boolean by derivedStateOf { up.value > 0.5f }

    private var held = false
    private var want = 0f

    /** Asked for before it was measured: up as soon as it is. */
    private var due = false

    /** Where it stands, the finger's last move with it. */
    val at: Float get() = if (held) want else up.value

    /** The finger moved it by [px], up when above 0. */
    fun move(px: Float) {
        if (!held) { held = true; want = up.value }
        want = (want + px).coerceIn(0f, full)
        val to = want
        scope.launch { up.snapTo(to) }
    }

    /** It is to stand [px] over the bottom, the finger still on it. */
    fun moveTo(px: Float) = move(px - at)

    /** Let go at [speed] px a second, up when above 0: on to the next stop that way, or to the nearest one. */
    fun release(speed: Float, closed: () -> Unit) {
        val at = at
        val stops = listOf(0f, half, full).distinct()
        val to = when {
            speed > quick -> stops.firstOrNull { it > at + 1f } ?: full
            speed < -quick -> stops.lastOrNull { it < at - 1f } ?: 0f
            else -> stops.minByOrNull { abs(it - at) } ?: 0f
        }
        go(to, speed)
        if (to == 0f) closed()
    }

    fun show(speed: Float = 0f) {
        if (full <= 0f || screen <= 0f) { due = true; return }
        go(if (held && want > half) full else half, speed)
    }

    fun hide(speed: Float = 0f) = go(0f, speed)

    private fun go(to: Float, speed: Float) {
        held = false
        due = false
        scope.launch { up.animateTo(to, SETTLE, speed) }
    }

    /** Measured, or what it shows grew or shrank: it stays at the stop it was at. */
    fun resized(px: Float) {
        val was = full
        full = px
        if (due) return show()
        if (held || up.targetValue == 0f) return
        if (up.targetValue == was) go(if (was <= screen / 2f) half else px, 0f) else if (up.targetValue > px) go(px, 0f)
    }

    val resting: Boolean get() = !held && (up.value == 0f || up.value == half || up.value == full)

    private companion object {
        val SETTLE = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 500f, visibilityThreshold = 0.5f)
    }
}

@Composable
internal fun rememberPullSheet(): PullSheet {
    val scope = rememberCoroutineScope()
    val quick = with(LocalDensity.current) { QUICK.toPx() }
    return remember(scope, quick) { PullSheet(scope, quick) }
}

/** [sheet] over the window's content, with [content] in it; [onClosed] when the owner puts it away (back, a tap beside it, down). */
@Composable
internal fun BoxScope.PullSheetHost(sheet: PullSheet, topRoom: Dp, onClosed: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    fun close() { sheet.hide(); onClosed() }
    val drag = rememberDraggableState { sheet.move(-it) }
    val dragged = Modifier.draggable(drag, Orientation.Vertical, onDragStopped = { sheet.release(-it, onClosed) })
    Box(Modifier.matchParentSize().onSizeChanged { sheet.screen = it.height.toFloat(); sheet.resized(sheet.full) }) {
        if (sheet.open) {
            BackHandler { close() }
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind { drawRect(Color.Black, alpha = SHADE * (sheet.up.value / sheet.half.coerceAtLeast(1f)).coerceIn(0f, 1f)) }
                    .then(dragged)
                    .pointerInput(Unit) { detectTapGestures { close() } },
            )
        }
    }
    // the list inside goes first up to the sheet's full height, and the sheet goes down once the list is at its start
    val carry = remember(sheet, onClosed) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                val take = min(-available.y, sheet.full - sheet.at)
                if (take <= 0f) return Offset.Zero
                sheet.move(take)
                return Offset(0f, -take)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                sheet.move(-available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheet.resting) return Velocity.Zero
                val whole = sheet.at >= sheet.full
                sheet.release(-available.y, onClosed)
                return if (whole) Velocity.Zero else available
            }
        }
    }
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(top = topRoom)
            .widthIn(max = WIDEST)
            .fillMaxWidth()
            .onSizeChanged { sheet.resized(it.height.toFloat()) }
            .graphicsLayer { translationY = size.height - sheet.up.value }
            .background(p.paper, Corner)
            .nestedScroll(carry)
            .then(dragged)
            // a tap on it is never a tap on the photo under it
            .pointerInput(Unit) { detectTapGestures { } },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(vertical = 14.dp).size(36.dp, 4.dp).background(p.muted.copy(alpha = 0.5f), Corner))
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) { content() }
    }
}

private val Corner = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)

private const val SHADE = 0.32f

private val QUICK = 125.dp

private val WIDEST = 640.dp
