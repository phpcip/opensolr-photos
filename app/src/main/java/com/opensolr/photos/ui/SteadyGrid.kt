package com.opensolr.photos.ui

import android.view.Choreographer
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutPrefetchState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.foundation.lazy.layout.PrefetchRequest
import androidx.compose.foundation.lazy.layout.PrefetchRequestScope
import androidx.compose.foundation.lazy.layout.PrefetchScheduler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** A grid whose next rows are ready before they come in, however many photos a row has: built ahead a few cells at a time. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberSteadyGridState(): LazyGridState {
    val view = LocalView.current
    return rememberLazyGridState(prefetchStrategy = remember(view) { RowsAhead(CellsInTheRest(view)) })
}

/** The [ROWS] rows after the last one in view, or before the first, whichever way the list goes. */
@OptIn(ExperimentalFoundationApi::class)
private class RowsAhead(override val prefetchScheduler: PrefetchScheduler) : LazyGridPrefetchStrategy {
    private val asked = HashMap<Int, List<LazyLayoutPrefetchState.PrefetchHandle>>()
    private var down = true

    override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) {
        val seen = layoutInfo.visibleItemsInfo
        if (seen.isEmpty() || delta == 0f) return
        if ((delta < 0) != down) { down = delta < 0; forget { true } }
        val first = seen.first()
        val last = seen.last()
        forget { it in first.row..last.row }
        for (n in 1..ROWS) {
            val row = if (down) last.row + n else first.row - n
            // a row has at least one item, so this many are surely there
            if (row < 0 || (down && last.index + n >= layoutInfo.totalItemsCount) || row in asked) continue
            asked[row] = scheduleLinePrefetch(row)
        }
    }

    override fun LazyGridPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyGridLayoutInfo) {
        // the list jumped or changed: what was asked for rows now far away is of no use
        val seen = layoutInfo.visibleItemsInfo
        if (seen.isEmpty()) return forget { true }
        val near = (seen.first().row - ROWS)..(seen.last().row + ROWS)
        forget { it !in near }
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit

    private inline fun forget(which: (Int) -> Boolean) {
        val rows = asked.entries.iterator()
        while (rows.hasNext()) {
            val (row, cells) = rows.next()
            if (which(row)) { cells.forEach { it.cancel() }; rows.remove() }
        }
    }

    private companion object { const val ROWS = 3 }
}

/**
 * Compose builds ahead only what it expects to fit in what is left of a frame, and a photo's cell rarely does: the row was
 * then built whole, at once, as it came in. Here each drawn frame is followed by as many cells as fit in its rest, one at
 * least, and a late frame by none.
 */
@OptIn(ExperimentalFoundationApi::class)
private class CellsInTheRest(private val view: View) : PrefetchScheduler, PrefetchRequestScope, Choreographer.FrameCallback, Runnable {
    private val waiting = ArrayDeque<PrefetchRequest>()
    private var asked = false
    private var frameAt = 0L
    private var skipped = 0
    // what one cell takes on this device, followed as it goes
    private var cell = 1_000_000L

    override fun schedulePrefetch(prefetchRequest: PrefetchRequest) {
        waiting.addLast(prefetchRequest)
        ask()
    }

    private fun ask() {
        if (asked || waiting.isEmpty()) return
        asked = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        frameAt = frameTimeNanos
        // after the frame is measured and drawn
        view.post(this)
    }

    override fun run() {
        asked = false
        val frame = (1e9f / (view.display?.refreshRate ?: 60f)).toLong()
        val until = frameAt + frame - frame / 8
        var now = System.nanoTime()
        if (now < until || skipped >= MOST_SKIPPED) {
            skipped = 0
            var built = 0
            while (waiting.isNotEmpty() && (built == 0 || now + cell < until)) {
                if (!with(waiting.first()) { execute() }) waiting.removeFirst()
                val took = System.nanoTime() - now
                now += took
                // one no longer needed takes no time, so the next one goes in its place
                if (took > NOTHING_NANOS) { built++; cell = (cell * 3 + took) / 4 }
            }
        } else skipped++
        ask()
    }

    override fun availableTimeNanos(): Long = Long.MAX_VALUE

    private companion object {
        const val MOST_SKIPPED = 2
        const val NOTHING_NANOS = 100_000L
    }
}
