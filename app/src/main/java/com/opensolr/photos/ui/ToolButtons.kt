package com.opensolr.photos.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.opensolr.photos.ui.theme.LocalPalette

/** One action of a [ToolButtons] dock; [icon] 0 for words alone, [accent] for the main one. */
class Tool(val label: String, @DrawableRes val icon: Int = 0, val enabled: Boolean = true, val accent: Boolean = false, val onClick: () -> Unit)

private val ICON = 17.dp
private val GAP = 6.dp
private val SIDE = 9.dp
private val SIDE_BARE = 7.dp
private val CellShape = RoundedCornerShape(16.dp)

@Composable
private fun wordsStyle(small: Boolean): TextStyle =
    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp, fontSize = if (small) 13.sp else 14.sp, lineHeight = if (small) 17.sp else 18.sp)

/**
 * Actions in one quiet glass dock, every cell one line high and no larger than what it says: a small icon with its
 * words beside it, or the words alone when that saves a row. What does not fit on one line takes as few
 * rows of the same dock as it can, each cell still as wide as its words.
 */
@Composable
fun ToolButtons(tools: List<Tool>, modifier: Modifier = Modifier) {
    if (tools.isEmpty()) return
    val p = LocalPalette.current
    val style = wordsStyle(small = false)
    val small = wordsStyle(small = true)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        val labels = tools.map { it.label to (it.icon != 0) }
        // whether the icons show, how many actions stand on each row, and how wide the widest row is
        val (icons, rows, widest) = remember(labels, width, density, style) {
            with(density) {
                val room = width.toPx()
                fun cells(full: Boolean) = labels.map { (words, icon) ->
                    measurer.measure(words, if (full) style else small, maxLines = 1).size.width + 2 +
                        ((if (full) SIDE * 2 else SIDE_BARE * 2) + (if (full && icon) ICON + GAP else 0.dp) + 4.dp).toPx()
                }
                val full = cells(true)
                val bare = cells(false)
                val withIcons = rowsWithin(full, room)
                val wordsOnly = rowsWithin(bare, room)
                val useIcons = withIcons.size <= wordsOnly.size
                val cells = if (useIcons) full else bare
                val fewest = if (useIcons) withIcons else wordsOnly
                // the same number of rows, evened out: the narrowest dock that still holds them
                var low = cells.max()
                var high = room
                repeat(12) { val mid = (low + high) / 2; if (rowsWithin(cells, mid).size <= fewest.size) high = mid else low = mid }
                val even = if (fewest.size == 1) fewest else rowsWithin(cells, high)
                var at = 0
                val most = even.maxOf { n -> cells.subList(at, at + n).sum().also { at += n } }
                Triple(useIcons, even, most.coerceAtMost(room).toDp())
            }
        }
        val words = if (icons) style else small
        if (rows.size == 1) {
            Dock(fill = false) { tools.forEach { ToolCell(it, words, icons) } }
            return@BoxWithConstraints
        }
        Column(Modifier.width(widest).liquidGlass()) {
            CompositionLocalProvider(LocalDock provides true) {
                var next = 0
                rows.forEachIndexed { r, n ->
                    val row = tools.subList(next, next + n)
                    next += n
                    if (r > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(p.hairline))
                    Dock(Modifier.fillMaxWidth(), fill = false, spread = true) { row.forEach { ToolCell(it, words, icons) } }
                }
            }
        }
    }
}

/** How many of [cells], in their order, go on each row no wider than [room]. */
private fun rowsWithin(cells: List<Float>, room: Float): List<Int> {
    val rows = mutableListOf<Int>()
    var used = 0f
    cells.forEach { c ->
        if (rows.isEmpty() || used + c > room) { rows += 1; used = c } else { rows[rows.size - 1]++; used += c }
    }
    return rows
}

/** One action of a dock in words; the main one is filled with the accent. */
@Composable
internal fun ToolCell(t: Tool, style: TextStyle = wordsStyle(small = false), icons: Boolean = true) {
    val p = LocalPalette.current
    val filled = t.accent && t.enabled
    val tint = when {
        !t.enabled && LocalDockOnPhoto.current -> Color.White.copy(alpha = 0.45f)
        !t.enabled -> p.muted.copy(alpha = 0.55f)
        filled -> p.onAccentFill
        LocalDockOnPhoto.current -> Color.White
        else -> p.ink
    }
    DockCell(
        Modifier.padding(2.dp).clip(CellShape).heightIn(min = 36.dp), enabled = t.enabled,
        wash = if (filled) p.accentFill else Color.Transparent, onClick = t.onClick,
    ) {
        Row(
            Modifier.padding(horizontal = if (icons) SIDE else SIDE_BARE, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icons && t.icon != 0) {
                Icon(painterResource(t.icon), contentDescription = null, tint = tint, modifier = Modifier.size(ICON))
                Spacer(Modifier.width(GAP))
            }
            Text(t.label, style = style, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
