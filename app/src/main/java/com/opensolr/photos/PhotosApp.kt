package com.opensolr.photos

import android.app.Application
import com.opensolr.photos.sync.Notifier
import org.osmdroid.config.Configuration
import java.io.File

class PhotosApp : Application(), coil.ImageLoaderFactory {

    override fun newImageLoader(): coil.ImageLoader = com.opensolr.photos.ui.Images.loader(this)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND || level in TRIM_MEMORY_RUNNING_LOW..TRIM_MEMORY_RUNNING_CRITICAL) com.opensolr.photos.ui.GridPictures.trim()
    }

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.opensolr.photos.ui.AppLanguage.wrap(base))
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        // the system reads what is on screen for its own smart features: refused. It is nobody's business what the
        // photos show, and it took more than half of the work of every frame of a scroll
        androidx.compose.ui.contentcapture.ContentCaptureManager.isEnabled = false
        AppText.init(this)
        Notifier.createChannels(this)
        // Every index request picks up a rotated password by itself; parallel 401s refresh once.
        com.opensolr.photos.net.SolrClient.credentials = { stale ->
            val prefs = com.opensolr.photos.data.AppPrefs(this)
            val current = prefs.connection
            if (current != null && current.indexName == stale.indexName && current.password != stale.password) current
            else if (current == null || current.indexName != stale.indexName) null
            else prefs.session?.let { com.opensolr.photos.index.IndexManager(this, prefs, com.opensolr.photos.net.OpensolrApi()).refreshConnection(it) }
        }

        // the photos only the backend has, for the grid; the daily storage run
        com.opensolr.photos.data.NetHold.start(this)
        com.opensolr.photos.data.AccountSettings.start(this)
        com.opensolr.photos.storage.CloudFiles.load(this)
        // which files are on this phone, looked up off the main thread
        Thread {
            // what an earlier run left behind goes before anything else reads the app's folders
            // a photo whose overwrite the app died in gets its own bytes back (only here: no edit runs yet)
            runCatching { com.opensolr.photos.media.PhotoEditor.restoreUnfinished(this) }
            runCatching { com.opensolr.photos.storage.Residue.sweep(this) }
            runCatching { com.opensolr.photos.storage.ClipThumbs.warm(this); com.opensolr.photos.ui.Thumbs.warm(this) }
            runCatching { com.opensolr.photos.storage.LocalFiles.refresh(this) }
            // what was deleted on the other devices goes from here as the app opens
            if (!com.opensolr.photos.data.NetHold.held.value) runCatching { kotlinx.coroutines.runBlocking { com.opensolr.photos.storage.Deletions.push(this@PhotosApp); com.opensolr.photos.storage.Deletions.pull(this@PhotosApp) } }
            // the account's settings, changed on another phone since this one last looked (not asked again within its own interval)
            runCatching { kotlinx.coroutines.runBlocking { com.opensolr.photos.data.AccountSettings.sync(this@PhotosApp) } }
        }.start()
        com.opensolr.photos.storage.StorageScheduler.applySchedule(this)
        // a backup or restore cut short (reinstall, killed app) carries on at once, never after a wait; one that ended is not run again only because the app started
        if (com.opensolr.photos.data.AppPrefs(this).storage != null && getSharedPreferences("storage_run", MODE_PRIVATE).getBoolean("unfinished", true)) {
            com.opensolr.photos.storage.StorageScheduler.runNow(this)
        }

        // a sync the system cut short goes on by itself, from where it was
        if (com.opensolr.photos.data.AppPrefs(this).session != null && getSharedPreferences(com.opensolr.photos.sync.SyncWorker.RUN_STATE, MODE_PRIVATE).getBoolean(com.opensolr.photos.sync.SyncWorker.KEY_UNFINISHED, false)) {
            com.opensolr.photos.sync.SyncScheduler.runNow(this)
        }

        Configuration.getInstance().apply {
            userAgentValue = "opensolr-photos/" + BuildConfig.VERSION_NAME
            osmdroidBasePath = File(filesDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid-tiles")
        }
    }
}
