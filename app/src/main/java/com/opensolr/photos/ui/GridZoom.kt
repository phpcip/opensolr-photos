package com.opensolr.photos.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.opensolr.photos.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** How many pictures stand side by side at each size, from as many as fit to the largest. */
private fun columnsAt(level: Int, most: Int): Int = when (level) {
    0 -> most
    1 -> (most * 0.6f).roundToInt().coerceIn(minOf(2, most), most)
    else -> (most * 0.36f).roundToInt().coerceIn(1, most)
}

private fun Density.mostColumns(width: Int, gap: Int): Int = ((width + gap) / (SMALLEST.roundToPx() + gap)).coerceAtLeast(1)

private val SMALLEST: Dp = 112.dp
const val GRID_LEVELS = 3

/** The columns of the list at a size chosen with two fingers. */
data class SizedCells(val level: Int) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val n = columnsAt(level, mostColumns(availableSize, spacing))
        val room = availableSize - spacing * (n - 1)
        return List(n) { i -> room / n + if (i < room % n) 1 else 0 }
    }
}

/** The size of the pictures of the list: [level], and how far the fingers have stretched it on the way to another. */
@Stable
class GridZoom(first: Int, private val scope: CoroutineScope, private val keep: (Int) -> Unit) {
    var level by mutableIntStateOf(first.coerceIn(0, GRID_LEVELS - 1))
        private set
    internal var scale by mutableFloatStateOf(1f)
    internal var center by mutableStateOf(Offset.Zero)
    private var settling: Job? = null

    internal fun take() { settling?.cancel() }

    internal fun become(next: Int) { level = next }

    /** The fingers are off: what is left of the stretch goes, the size stays. */
    internal fun settle() {
        keep(level)
        settling?.cancel()
        settling = scope.launch { animate(scale, 1f, animationSpec = spring(stiffness = 500f)) { value, _ -> scale = value } }
    }
}

@Composable
fun rememberGridZoom(): GridZoom {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember { AppPrefs(context).let { prefs -> GridZoom(prefs.gridLevel, scope) { prefs.gridLevel = it } } }
}

/**
 * Two fingers apart make the pictures larger, together smaller: the list follows them, takes the next size when it is the
 * nearer one, and the picture under the fingers stays under them. [onLevel]: another size was taken.
 */
fun Modifier.pinchSizes(zoom: GridZoom, grid: LazyGridState, gap: Dp, side: Dp, onBegin: () -> Unit, onLevel: () -> Unit): Modifier = this
    .pointerInput(zoom, grid) {
        val gapPx = gap.roundToPx()
        fun cell(level: Int): Float {
            val width = size.width - 2 * side.roundToPx()
            val n = columnsAt(level, mostColumns(width, gapPx))
            return (width - gapPx * (n - 1)) / n.toFloat()
        }
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pinching = false
            var began = 0f
            var last = 0f
            var wanted = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val on = event.changes.filter { it.pressed }
                if (on.isEmpty()) { if (pinching) event.changes.forEach { it.consume() }; break }
                if (on.size >= 2) {
                    val apart = (on[0].position - on[1].position).getDistance().coerceAtLeast(1f)
                    if (began == 0f) began = apart
                    if (!pinching && abs(apart - began) > viewConfiguration.touchSlop) {
                        pinching = true
                        last = apart
                        zoom.take()
                        wanted = cell(zoom.level) * zoom.scale
                        onBegin()
                    }
                    if (pinching) {
                        wanted = (wanted * apart / last).coerceIn(cell(0) * 0.85f, cell(GRID_LEVELS - 1) * 1.15f)
                        last = apart
                        val center = (on[0].position + on[1].position) / 2f
                        val nearest = (0 until GRID_LEVELS).minBy { abs(ln(wanted / cell(it))) }
                        // a little past the middle between two sizes, so it does not flicker there
                        if (nearest != zoom.level && abs(ln(wanted / cell(zoom.level))) - abs(ln(wanted / cell(nearest))) > 0.08f) {
                            val items = grid.layoutInfo.visibleItemsInfo
                            val under = items.lastOrNull { it.offset.y <= center.y && it.offset.x <= center.x } ?: items.firstOrNull()
                            if (under != null) {
                                val share = ((center.y - under.offset.y) / under.size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val photo = under.size.width < size.width / 2 || abs(under.size.width - under.size.height) < 2
                                val height = if (photo) cell(nearest) else under.size.height.toFloat()
                                grid.requestScrollToItem(under.index, -(center.y - share * height).roundToInt())
                            }
                            zoom.become(nearest)
                            onLevel()
                        }
                        zoom.center = center
                        zoom.scale = wanted / cell(zoom.level)
                        event.changes.forEach { it.consume() }
                    }
                } else {
                    began = 0f
                    // one finger left of a pinch: it scrolls nothing
                    if (pinching) event.changes.forEach { it.consume() }
                }
            }
            if (pinching) zoom.settle()
        }
    }
    .clipToBounds()
    .graphicsLayer {
        val s = zoom.scale
        if (s != 1f) {
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(zoom.center.x / size.width.coerceAtLeast(1f), zoom.center.y / size.height.coerceAtLeast(1f))
        }
    }
