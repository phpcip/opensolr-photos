package com.opensolr.photos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.opensolr.photos.ui.theme.LocalPalette

/** The fast scroller's handle, as in Opensolr Mail: wide, with up and down marks, easy to find and to hold. */
@Composable
fun ScrollThumb(dragging: Boolean, alpha: Float, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val mark = if (dragging) p.onAccentFill else p.paper
    Box(
        modifier
            .size(width = SCROLL_THUMB_WIDTH, height = SCROLL_THUMB_HEIGHT)
            .alpha(alpha)
            .background(if (dragging) p.accentFill else p.ink, ThumbCorner)
            .border(1.dp, if (dragging) p.accentFill else p.paper, ThumbCorner),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = mark, modifier = Modifier.size(18.dp))
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = mark, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * The handle's opacity: full while the list moves or the handle is held, then it lingers a while before it fades,
 * so it is still there when the finger goes back for it. One timing for every scroller in the app.
 */
@Composable
fun scrollThumbAlpha(active: Boolean): Float {
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(active) }
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active) shown = true
        else { kotlinx.coroutines.delay(SCROLL_THUMB_LINGER_MS); shown = false }
    }
    val alpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = if (shown) 0 else 450),
        label = "scrollThumbAlpha",
    )
    return alpha
}

/**
 * Where the list goes while the handle is held. At an ordinary pace it goes with the handle, so the place on the screen
 * is the place in the library; a slow finger moves it less, to land on a day. What it falls behind that way it makes up
 * in the next ordinary move, and with the handle at either end it goes on by itself until the first or the last photo:
 * the finger never runs out of screen before the list runs out of photos. All in px along the handle's way.
 */
class FineDrag(private val dp: Float, private val from: Float, private val to: Float) {

    /** The finger moved [amount] px in [ms]; the handle under it is at [handle], the list at [at]. The list's new place. */
    fun move(at: Float, handle: Float, amount: Float, ms: Long): Float {
        if (amount == 0f) return at
        val speed = kotlin.math.abs(amount) / dp / ms.coerceAtLeast(1L) * 1000f
        val t = ((speed - SLOW) / (USUAL - SLOW)).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        val behind = (handle - at) * if (amount > 0) 1f else -1f
        val step = kotlin.math.abs(amount) * (FINEST + (1f - FINEST) * t)
        // behind the handle: an ordinary move closes the gap; ahead of it: it waits for the handle
        val go = if (behind > 0f) minOf(step + behind * CLOSING * t, maxOf(behind, step)) else if (behind < -2f * dp) step * 0.4f else step
        return (at + (if (amount > 0) go else -go)).coerceIn(from, to)
    }

    /** The handle rests against an end of its way: the list goes on towards it, [ms] later. */
    fun onward(at: Float, handle: Float, ms: Float): Float = when {
        handle >= to - dp -> (at + maxOf((to - at) * ms / 900f, dp * ms / 40f)).coerceAtMost(to)
        handle <= from + dp -> (at - maxOf((at - from) * ms / 900f, dp * ms / 40f)).coerceAtLeast(from)
        else -> at
    }

    private companion object {
        // dp a second: under the first the finger is choosing, over the second it is simply going somewhere
        const val SLOW = 25f
        const val USUAL = 220f
        const val FINEST = 0.3f
        const val CLOSING = 0.25f
    }
}

/** A tick for every day passed, told apart from the next one: closer than this they run into a buzz. */
const val SCROLL_TICK_GAP_MS = 115L

/** Where the handle is drawn while it is held: under the finger, always; let go, it glides to where the list really is. */
class HandleGrip {
    private val at = androidx.compose.runtime.mutableFloatStateOf(-1f)

    /** The share of the way down to draw the handle at; [list] is where the list is. */
    fun shown(list: Float): Float = if (at.floatValue >= 0f) at.floatValue else list

    fun hold(share: Float) { at.floatValue = share.coerceIn(0f, 1f) }

    suspend fun release(list: () -> Float) {
        val from = at.floatValue
        if (from < 0f) return
        try {
            androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(220)) { t, _ -> at.floatValue = from + (list() - from) * t }
        } finally { at.floatValue = -1f }
    }
}

private const val SCROLL_THUMB_LINGER_MS = 2000L

private val ThumbCorner = RoundedCornerShape(2.dp)

val SCROLL_THUMB_WIDTH = 28.dp
val SCROLL_THUMB_HEIGHT = 84.dp

/** The strip along the right edge that answers a drag. */
val SCROLL_TRACK = 48.dp
