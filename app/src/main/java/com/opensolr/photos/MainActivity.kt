package com.opensolr.photos

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.opensolr.photos.ui.AppRoot
import com.opensolr.photos.ui.AppViewModel
import com.opensolr.photos.ui.Screen
import com.opensolr.photos.ui.theme.OpensolrPhotosTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.opensolr.photos.ui.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 29) getSystemService(android.view.contentcapture.ContentCaptureManager::class.java)?.isContentCaptureEnabled = false
        handle(intent)
        setContent {
            OpensolrPhotosTheme {
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalHapticFeedback provides androidx.compose.runtime.remember(view) { com.opensolr.photos.ui.TapFeedback(view) },
                ) {
                    AppRoot(viewModel)
                    // composed after the screens, so with the keyboard up it answers back before any of them
                    com.opensolr.photos.ui.KeyboardBack()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppShown(true)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    override fun onStop() {
        viewModel.onAppShown(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_AUTH_CALLBACK)?.let {
            intent.removeExtra(EXTRA_AUTH_CALLBACK)
            viewModel.completeSignIn(Uri.parse(it))
        }
        intent.getStringExtra(EXTRA_DESTINATION)?.let {
            intent.removeExtra(EXTRA_DESTINATION)
            if (it == DESTINATION_SYNC) viewModel.openIfSignedIn(Screen.Sync)
            if (it == DESTINATION_STORAGE) viewModel.openIfSignedIn(Screen.Storage)
            if (it == DESTINATION_BACKUP) viewModel.openBackupSettings()
        }
    }

    companion object {
        const val EXTRA_AUTH_CALLBACK = "com.opensolr.photos.AUTH_CALLBACK"
        const val EXTRA_DESTINATION = "com.opensolr.photos.DESTINATION"
        const val DESTINATION_SYNC = "sync"
        const val DESTINATION_STORAGE = "storage"
        const val DESTINATION_BACKUP = "backup"
    }
}
