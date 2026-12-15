package com.opensolr.photos.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * The motor under every tap. A plain one (most tablets have it) knows none of the system's ready-made taps and drops
 * them without a sign: there each tap is a short run of the motor instead, long enough for it to be felt.
 */
internal object Motor {
    @Volatile
    private var plain: Boolean? = null

    private fun of(ctx: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)

    /** A motor that says it can play neither the ready-made effects nor the small primitives. */
    fun plain(ctx: Context): Boolean = plain ?: run {
        val v = of(ctx)
        val p = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && v != null && v.hasVibrator() &&
            v.areEffectsSupported(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK).all { it == Vibrator.VIBRATION_EFFECT_SUPPORT_NO } &&
            v.arePrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_CLICK).none { it }
        plain = p
        p
    }

    /** The motor run for [ms] milliseconds. */
    fun run(ctx: Context, ms: Long) {
        of(ctx)?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** The system's tap [constant]; on a plain motor a run as long as that tap is strong. */
    fun feel(view: View, constant: Int) {
        if (!plain(view.context)) { view.performHapticFeedback(constant); return }
        run(view.context, when (constant) {
            HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.CONFIRM -> 55L
            HapticFeedbackConstants.CONTEXT_CLICK, HapticFeedbackConstants.TOGGLE_ON, HapticFeedbackConstants.TOGGLE_OFF, HapticFeedbackConstants.SEGMENT_TICK -> 45L
            HapticFeedbackConstants.VIRTUAL_KEY -> 40L
            HapticFeedbackConstants.KEYBOARD_TAP -> 35L
            else -> 30L
        })
    }
}
