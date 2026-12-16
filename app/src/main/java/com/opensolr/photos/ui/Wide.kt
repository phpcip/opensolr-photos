package com.opensolr.photos.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The widest a column of rows, text or buttons gets: past it, on a tablet, it stands in the middle and is never stretched from side to side. */
val READABLE = 840.dp

/** Takes the whole width it is given, with what it holds no wider than [max], in the middle. */
fun Modifier.readable(max: Dp = READABLE): Modifier = layout { m, c ->
    val limit = max.roundToPx()
    if (!c.hasBoundedWidth || c.maxWidth <= limit) {
        val p = m.measure(c)
        layout(p.width, p.height) { p.place(0, 0) }
    } else {
        val p = m.measure(c.copy(minWidth = minOf(c.minWidth, limit), maxWidth = limit))
        layout(c.maxWidth, p.height) { p.place((c.maxWidth - p.width) / 2, 0) }
    }
}

/** One line of text wider than its place is drawn smaller, whole, instead of cut at the edge. */
fun Modifier.shrinkToFit(): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    val width = if (c.hasBoundedWidth) minOf(p.width, c.maxWidth) else p.width
    val fit = if (p.width > width) width.toFloat() / p.width else 1f
    layout(width, p.height) {
        if (fit == 1f) p.place(0, 0)
        else p.placeWithLayer(0, 0) { scaleX = fit; scaleY = fit; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
    }
}

/** The room on each side of a list so its rows stay readable, while the whole width still scrolls it. */
@Composable
fun sides(max: Dp = READABLE, top: Dp = 0.dp, bottom: Dp = 0.dp, least: Dp = 0.dp): PaddingValues {
    val side = ((LocalConfiguration.current.screenWidthDp.dp - max) / 2).coerceAtLeast(0.dp) + least
    return PaddingValues(start = side, end = side, top = top, bottom = bottom)
}

/** [n] columns on a phone, as many as fit at [size] each on a wider screen. */
fun atLeast(n: Int, size: Dp) = object : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = ((availableSize + spacing) / (size.roundToPx() + spacing)).coerceAtLeast(n)
        val room = availableSize - spacing * (count - 1)
        return List(count) { room / count + if (it < room % count) 1 else 0 }
    }
}
