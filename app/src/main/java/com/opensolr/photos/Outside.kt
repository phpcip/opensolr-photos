package com.opensolr.photos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher

/**
 * Everything another app of the device has to show (a browser, a file picker, a settings page) is opened from here: with
 * none installed or turned on to take it, the user is told, and the app goes on. Each returns whether it opened.
 */
object Outside {

    fun web(context: Context, url: String): Boolean = web(context, Uri.parse(url))

    fun web(context: Context, uri: Uri): Boolean =
        start(context, Intent(Intent.ACTION_VIEW, uri), if (uri.scheme == "http" || uri.scheme == "https") R.string.ac_no_browser else R.string.ac_no_app)

    fun start(context: Context, intent: Intent, missing: Int = R.string.ac_no_app): Boolean =
        guarded(context, missing) { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    /** A system screen that gives something back: the file picker, the photo picker, "save as". */
    fun <I> pick(context: Context, launcher: ActivityResultLauncher<I>, input: I): Boolean =
        guarded(context, R.string.ac_no_files) { launcher.launch(input) }

    private inline fun guarded(context: Context, missing: Int, open: () -> Unit): Boolean = try {
        open()
        true
    } catch (e: ActivityNotFoundException) {
        say(context, missing)
        false
    } catch (e: SecurityException) {
        say(context, missing)
        false
    }

    private fun say(context: Context, text: Int) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
}
