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
 * How far the handle goes for a move of the finger. A slow finger moves it a little, to land on a day; a quick one takes
 * it as far as it goes itself, across the years. The list may fall behind the finger that way, so towards the end of the
 * screen it catches up: the first and the last photo are always within reach. The handle that is drawn stays under the
 * finger ([HandleGrip]); this is only where the list goes.
 */
class FineDrag(private val dp: Float, private val room: Float, private val from: Float, private val to: Float) {

    /** The new place of the handle, from [at]; [finger] is where the finger is now after moving [amount] px in [ms]. */
    fun move(at: Float, finger: Float, amount: Float, ms: Long): Float {
        if (amount == 0f) return at
        val speed = kotlin.math.abs(amount) / dp / ms.coerceAtLeast(1L) * 1000f
        val t = ((speed - SLOW) / (QUICK - SLOW)).coerceIn(0f, 1f)
        val gain = FINEST + (1f - FINEST) * t * t * (3f - 2f * t)
        val fingerLeft = (if (amount > 0) room - finger else finger).coerceAtLeast(1f)
        val handleLeft = (if (amount > 0) to - at else at - from).coerceAtLeast(0f)
        val near = (1f - fingerLeft / (EDGE * dp)).coerceIn(0f, 1f)
        val catchUp = (handleLeft / fingerLeft).coerceIn(1f, 12f)
        return (at + amount * (gain + (catchUp - gain) * near)).coerceIn(from, to)
    }

    private companion object {
        // dp a second: under the first the finger is choosing, over the second it is travelling
        const val SLOW = 50f
        const val QUICK = 900f
        const val FINEST = 0.12f
        const val EDGE = 110f
    }
}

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
