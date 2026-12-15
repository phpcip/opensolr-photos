package com.opensolr.photos.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** A photo fills the screen: whatever opens over it (details, tags, a question) leaves the status bar hidden, as the photo does. */
val LocalFullScreen = staticCompositionLocalOf { false }

/** Every sheet and question is a window of its own, and a window says for itself whether the status bar is there. */
@Composable
fun KeepFullScreen() {
    if (!LocalFullScreen.current) return
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
    }
}
