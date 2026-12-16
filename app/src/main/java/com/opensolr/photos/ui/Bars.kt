package com.opensolr.photos.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

// some phones tell a dialog that the system's bars have no height: never less room than this
private val TOP_AT_LEAST = 24.dp
private val BOTTOM_AT_LEAST = 28.dp

/** Clear of the bar under the screen, also where the phone reports none to this window. */
fun Modifier.clearOfNavBar(): Modifier = composed {
    padding(bottom = maxOf(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), BOTTOM_AT_LEAST))
}

/** Clear of the bar over the screen, also where the phone reports none to this window. */
fun Modifier.clearOfStatusBar(): Modifier = composed {
    padding(top = maxOf(WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), TOP_AT_LEAST))
}

/** The dialog's window on the whole screen, bars or no bars: the room for them is kept by what stands in it. */
@Composable
fun WholeScreenWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.let { w ->
            w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT, android.view.WindowManager.LayoutParams.MATCH_PARENT)
            val sdk = android.os.Build.VERSION.SDK_INT
            // beside a camera cut into the screen a window is moved under it, at its full height: its bottom would leave the screen
            if (sdk >= android.os.Build.VERSION_CODES.P) w.attributes = w.attributes.apply {
                layoutInDisplayCutoutMode = if (sdk >= android.os.Build.VERSION_CODES.R) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                if (sdk >= android.os.Build.VERSION_CODES.R) fitInsetsTypes = 0
            }
        }
        onDispose { }
    }
}
