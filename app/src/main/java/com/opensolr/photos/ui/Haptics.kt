package com.opensolr.photos.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Every touch the app answers is felt the same way: the phone's short tick, never a buzz. The names stay for the
 * callers; the feel is one.
 */
object Haptics {

    @Volatile
    var enabled: Boolean = true

    private fun play(view: View) {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun tick(view: View, strong: Boolean) = play(view)

    fun thud(view: View) = play(view)

    fun tap(view: View) = play(view)

    fun toggle(view: View, on: Boolean) = play(view)
}

/** What Compose plays by itself (a long press, a text handle moved) is the same tap. */
class TapFeedback(private val view: View) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Haptics.tap(view)
}
