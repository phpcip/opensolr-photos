package com.opensolr.photos.ui

import android.view.Choreographer
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.PrefetchRequest
import androidx.compose.foundation.lazy.layout.PrefetchRequestScope
import androidx.compose.foundation.lazy.layout.PrefetchScheduler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** A grid whose next row is ready before it comes in: its cells are built ahead, one per frame, never a whole row in one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberSteadyGridState(): LazyGridState {
    val view = LocalView.current
    val ahead = remember(view) {
        val usual = LazyGridPrefetchStrategy()
        object : LazyGridPrefetchStrategy by usual {
            override val prefetchScheduler: PrefetchScheduler = OneCellPerFrame(view)
        }
    }
    return rememberLazyGridState(prefetchStrategy = ahead)
}

/**
 * Compose builds ahead only what it expects to fit in what is left of a frame, and a photo's cell rarely does: the row was
 * then built whole, at once, as it came in. Here each drawn frame is followed by one cell, and a late frame by none.
 */
@OptIn(ExperimentalFoundationApi::class)
private class OneCellPerFrame(private val view: View) : PrefetchScheduler, PrefetchRequestScope, Choreographer.FrameCallback, Runnable {
    private val waiting = ArrayDeque<PrefetchRequest>()
    private var asked = false
    private var frameAt = 0L
    private var skipped = 0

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
        val began = System.nanoTime()
        val frame = (1e9f / (view.display?.refreshRate ?: 60f)).toLong()
        if (began - frameAt < frame || skipped >= MOST_SKIPPED) {
            skipped = 0
            // one no longer needed takes no time, so the next one goes in its place
            while (waiting.isNotEmpty() && System.nanoTime() - began < NOTHING_NANOS) {
                if (!with(waiting.first()) { execute() }) waiting.removeFirst()
            }
        } else skipped++
        ask()
    }

    override fun availableTimeNanos(): Long = Long.MAX_VALUE

    private companion object {
        const val MOST_SKIPPED = 2
        const val NOTHING_NANOS = 300_000L
    }
}
