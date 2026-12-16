package com.opensolr.photos.sync

import com.opensolr.photos.R
import com.opensolr.photos.AppText
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.media.MediaScanner
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val notice by lazy { RunNotice(this, AppText.s(R.string.sy_syncing_photos), com.opensolr.photos.MainActivity.DESTINATION_SYNC) }

    // the work, with a watch beside it that speaks up in the notification when nothing moves
    override suspend fun doWork(): Result = kotlinx.coroutines.coroutineScope {
        val watch = launch { notice.watch() }
        try { kotlinx.coroutines.withContext(Quiet.io) { work() } } finally { watch.cancel() }
    }

    private suspend fun work(): Result {
        if (AppPrefs(applicationContext).syncPaused) return Result.success()
        // stopped again and again: left alone, said once, never round and round
        if (notice.triesUsedUp) { notice.gaveUp(); return Result.failure() }
        if (!running.compareAndSet(false, true)) return Result.success()
        stopRequested.set(false)
        var ended = false
        var sentAll = false
        // a watch run that found nothing of the owner's (a photo in another folder, too soon, waiting for Wi-Fi) starts nothing after it
        var synced = false
        var holding = false
        try {
            val prefs = AppPrefs(applicationContext)
            if (SyncScheduler.isWatchRun(tags)) {

                if (!touchesChosenFolders(prefs)) return Result.success()
                // new photos on mobile data with it switched off: said once, synced when Wi-Fi is back
                if (com.opensolr.photos.data.NetHold.heldNow(applicationContext)) {
                    Notifier.waitingWifi(applicationContext)
                    SyncScheduler.runNow(applicationContext)
                    return Result.success()
                }
                val since = System.currentTimeMillis() - prefs.lastWatchSyncAt
                if (since < SyncScheduler.WATCH_MIN_INTERVAL_MS) {
                    SyncScheduler.runLater(applicationContext, SyncScheduler.WATCH_MIN_INTERVAL_MS - since)
                    return Result.success()
                }
                prefs.lastWatchSyncAt = System.currentTimeMillis()
            }
            synced = true
            notice.began()
            // never beside the backup: it makes room after the file in hand, and the wait is said in the notification
            if (!RunTurns.lock.tryLock()) {
                notice.step(AppText.s(R.string.run_waiting_backup))
                RunTurns.takeForSync()
            }
            holding = true
            notice.step(AppText.s(R.string.stg_preparing))
            // deletions first: this phone's are told to the account, the other devices' are removed here
            notice.step(AppText.s(R.string.stg_deletions))
            runCatching { com.opensolr.photos.storage.Deletions.push(applicationContext); com.opensolr.photos.storage.Deletions.pull(applicationContext) }
            // and what the other devices changed in the index comes into this phone's copy before anything is sent
            notice.step(AppText.s(R.string.run_other_devices))
            runCatching { com.opensolr.photos.search.IndexChanges.pull(applicationContext) { done, all -> notice.step(AppText.s(R.string.run_other_devices), done, all) } }
            val told = StepGate()
            val engine = SyncEngine(applicationContext)
            val report = engine.run { progress ->
                if (told.open(progress.phase)) setProgress(workDataOf(KEY_PHASE to progress.phase, KEY_DONE to progress.done, KEY_TOTAL to progress.total))
                notice.step(progress.phase, progress.done, progress.total, progress.detail)
            }
            prefs.lastReport = report
            ended = true
            sentAll = report.status == "ok"

            // the account's hourly share is used up: it goes on by itself when there is room again, however many hours that takes
            if (report.status == "retry_later") {
                SyncScheduler.runLater(applicationContext, engine.retryAfterMs)
                notice.retryingIn(report.message, engine.retryAfterMs)
            }

            // a button was pressed: what came of it is said, also when there was nothing to do
            if (report.status == "ok" && SyncScheduler.isAsked(tags)) {
                val hidden = prefs.includePdfs && !com.opensolr.photos.ui.Actions.hasAllFilesAccess()
                AllDone.synced(report.outcome() + if (hidden) "\n" + AppText.s(R.string.sync_pdfs_hidden) else "", if (hidden) 0L else DONE_SHOWN_MS)
            }

            if (report.status == "waiting_battery") SyncScheduler.runLater(applicationContext, SyncScheduler.BATTERY_RETRY_MS)
            return Result.success(workDataOf(KEY_STATUS to report.status))
        } finally {
            if (holding) RunTurns.lock.unlock()
            running.set(false)
            // ended by the system, not by the owner and not by its own end: said, with the reason
            if (!ended && isStopped && !stopRequested.get()) notice.stopped()
            if (synced) runCatching { com.opensolr.photos.storage.LocalFiles.refresh(applicationContext) }
            val backup = synced && !AppPrefs(applicationContext).syncPaused && runCatching { com.opensolr.photos.storage.StorageScheduler.needed(applicationContext) }.getOrDefault(true)
            // said to be done only when nothing follows: else the backup says it, for both
            val storage = com.opensolr.photos.storage.StorageWorker
            if (!ended || stopRequested.get()) AllDone.forget()
            else if (!storage.running.get() && !storage.owed.get() && !(backup && !AppPrefs(applicationContext).storagePaused)) AllDone.take()?.let { notice.done(it.text, it.shownMs) }
            notice.ended()

            if (AppPrefs(applicationContext).session != null) SyncScheduler.watchMedia(applicationContext)
            if (synced) {
                if (sentAll && runCatching { com.opensolr.photos.search.EditRepository.leftBehind(applicationContext) }.getOrDefault(false)) SyncScheduler.runLater(applicationContext, 1000L)
                // after a sync: the people are learned and the newest photos named, nothing is read
                FaceWorker.next(applicationContext)
                // then the storage backend, only when it has something to do: restore what is missing, send what is new.
                // Not after Stop: nothing begins by itself then.
                if (backup) com.opensolr.photos.storage.StorageScheduler.runNow(applicationContext)
            }
            // a backup that came while this one was at work left at once: it begins now
            if (com.opensolr.photos.storage.StorageWorker.owed.getAndSet(false)) com.opensolr.photos.storage.StorageScheduler.runNow(applicationContext)
        }
    }

    private fun touchesChosenFolders(prefs: AppPrefs): Boolean {
        val uris = com.opensolr.photos.storage.OwnWrites.foreign(triggeredContentUris) ?: return false
        return MediaScanner.touchesFolders(applicationContext, uris, prefs.folders, prefs.folderStamp)
    }

    // expedited runs on Android 11 and older start as a foreground service with this
    override suspend fun getForegroundInfo(): ForegroundInfo = notice.info()

    companion object {
        const val KEY_PHASE = "phase"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_STATUS = "status"
        private const val DONE_SHOWN_MS = 20_000L

        val running = AtomicBoolean(false)

        val stopRequested = AtomicBoolean(false)
    }
}
