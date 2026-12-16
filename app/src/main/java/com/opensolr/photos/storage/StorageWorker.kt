package com.opensolr.photos.storage

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.opensolr.photos.AppText
import com.opensolr.photos.R
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.sync.Notifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import com.opensolr.photos.sync.RunTurns

class StorageWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val notice by lazy { com.opensolr.photos.sync.RunNotice(this, AppText.s(R.string.stg_title), com.opensolr.photos.MainActivity.DESTINATION_STORAGE) }

    // the work, with a watch beside it that speaks up in the notification when nothing moves
    override suspend fun doWork(): Result = kotlinx.coroutines.coroutineScope {
        val watch = launch { notice.watch() }
        try { kotlinx.coroutines.withContext(com.opensolr.photos.sync.Quiet.io) { work() } } finally { watch.cancel() }
    }

    private suspend fun work(): Result {
        val prefs = AppPrefs(applicationContext)
        if (prefs.storagePaused || prefs.session == null) return Result.success()
        // stopped again and again: left alone, said once, never round and round
        if (notice.triesUsedUp) { notice.gaveUp(); return Result.failure() }
        // a sync is at work: nothing waits in sight of the owner, the sync starts the backup when it is done
        if (com.opensolr.photos.sync.SyncWorker.running.get()) {
            owed.set(true)
            if (com.opensolr.photos.sync.SyncWorker.running.get()) return Result.success()
        }
        owed.set(false)
        if (!running.compareAndSet(false, true)) return Result.success()
        stopRequested.set(false)
        var ended = false
        var holding = false
        var turns = 0
        var again = false
        var follows = false
        // a run cut short is told apart at the next start of the app, which then carries it on
        val runState = applicationContext.getSharedPreferences(RUN_STATE, Context.MODE_PRIVATE)
        runState.edit().putBoolean("unfinished", true).apply()
        try {
            notice.began()
            // a sync goes first: nothing begins while one is under way
            RunTurns.takeForBackup { }
            holding = true
            notice.step(AppText.s(R.string.stg_deletions))
            runCatching { Deletions.push(applicationContext); Deletions.pull(applicationContext) }
            val told = com.opensolr.photos.sync.StepGate()
            val report = StorageEngine(applicationContext).run(
                turn = {
                    // a sync waits: it gets its turn here, and this run goes on from where it is when the sync is done
                    holding = false
                    RunTurns.lock.unlock()
                    turns++
                    RunTurns.takeForBackup { notice.hold() }
                    holding = true
                },
            ) { progress ->
                if (told.open(progress.phase)) setProgress(workDataOf(KEY_PHASE to progress.phase, KEY_DONE to progress.done, KEY_TOTAL to progress.total))
                notice.step(progress.phase, progress.done, progress.total, progress.detail)
            }
            ended = true
            prefs.storageReport = report
            com.opensolr.photos.sync.AllDone.backedUp(report)
            runState.edit().putBoolean("unfinished", false).apply()
            notice.step(AppText.s(R.string.stg_checking))
            val looked = runCatching { LocalFiles.refresh(applicationContext) }.isSuccess
            // what this run saw: a sync after it starts the backup again only when this changed
            if (report.status == "ok" && looked) runState.edit().putLong(KEY_SEEN, LocalFiles.stateStamp).apply()
            else runState.edit().remove(KEY_SEEN).apply()
            // originals still to come down: the run comes back by itself, and the notification says what it waits for
            val wanted = prefs.downloadAllOriginals
            val fails = if (report.status != "failed" || report.downloaded > 0) 0 else runState.getInt(KEY_FAILS, 0) + 1
            runState.edit().putInt(KEY_FAILS, fails).apply()
            when (report.status) {
                "waiting_battery" -> {
                    StorageScheduler.runLater(applicationContext, BATTERY_RETRY_MS)
                    if (wanted) notice.waiting(AppText.s(R.string.stg_rs_battery))
                }
                "waiting_wifi" -> {
                    StorageScheduler.runLater(applicationContext, NETWORK_RETRY_MS)
                    if (wanted) notice.waiting(AppText.s(R.string.stg_rs_wifi))
                }
                "failed" -> when {
                    // nothing came down in many tries one after another: it stops and says why
                    wanted && fails > MAX_FAILS -> notice.waiting(AppText.s(R.string.stg_download_failed) + ": " + report.message)
                    wanted -> {
                        val wait = minOf(FAIL_RETRY_MS, 30_000L shl minOf(fails, 6))
                        StorageScheduler.runLater(applicationContext, wait)
                        notice.retryingIn(report.message, wait)
                    }
                    report.uploaded + report.restored > 0 -> StorageScheduler.runLater(applicationContext, FAIL_RETRY_MS)
                }
            }
            // the originals brought into the synced folders are looked at by one sync, after all of them
            if (OwnWrites.any && !(wanted && report.status == "failed")) {
                OwnWrites.clear()
                follows = true
                com.opensolr.photos.sync.SyncScheduler.runNow(applicationContext)
            } else if (turns > 0 && report.status == "ok") again = true
            return Result.success(workDataOf(KEY_STATUS to report.status))
        } finally {
            if (holding) RunTurns.lock.unlock()
            running.set(false)
            // what a sync brought in the middle of this run is looked at now
            if (again && runCatching { StorageScheduler.needed(applicationContext) }.getOrDefault(false)) { follows = true; StorageScheduler.runNow(applicationContext) }
            // ended by the system, not by the owner and not by its own end: said, with the reason
            if (!ended && isStopped && !stopRequested.get()) notice.stopped()
            // the last of what was asked for: now it is done, and only now it is said
            if (!ended) com.opensolr.photos.sync.AllDone.forget()
            else if (!follows && !com.opensolr.photos.sync.SyncWorker.running.get()) com.opensolr.photos.sync.AllDone.take()?.let { notice.done(it.text, it.shownMs) }
            notice.ended()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = notice.info()

    companion object {
        const val KEY_PHASE = "phase"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_STATUS = "status"

        private const val BATTERY_RETRY_MS = 15 * 60 * 1000L
        private const val NETWORK_RETRY_MS = 30 * 60 * 1000L
        private const val FAIL_RETRY_MS = 30 * 60 * 1000L
        private const val KEY_FAILS = "fails"
        private const val MAX_FAILS = 12

        val running = AtomicBoolean(false)

        /** A backup was asked for while a sync was at work: the sync starts it when it ends. */
        val owed = AtomicBoolean(false)
        val stopRequested = AtomicBoolean(false)

        /** A sync waits for its turn: the run makes room after the files in hand. */
        val yieldRequested = AtomicBoolean(false)

        const val RUN_STATE = "storage_run"
        const val KEY_SEEN = "seen_stamp"
    }
}

data class StorageStatus(val running: Boolean, val queued: Boolean, val phase: String, val done: Int, val total: Int, val waiting: Boolean = false, val attempt: Int = 0, val nextAt: Long = 0L) {
    val busy: Boolean get() = running || queued
}

object StorageScheduler {

    private const val TAG = "opensolr-storage"
    private const val NOW = "opensolr-storage-now"
    private const val LATER = "opensolr-storage-later"
    private const val PERIODIC = "opensolr-storage-periodic"

    /** Wi-Fi (any unmetered network) unless the owner allowed mobile data. */
    fun network(context: Context): NetworkType =
        if (AppPrefs(context).useMobileData) NetworkType.CONNECTED else NetworkType.UNMETERED

    private fun constraints(context: Context) = Constraints.Builder().setRequiredNetworkType(network(context)).build()

    fun runNow(context: Context) {
        if (AppPrefs(context).storagePaused) return
        val request = OneTimeWorkRequestBuilder<StorageWorker>()
            .setConstraints(constraints(context))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG).addTag(NOW)
            .build()
        val manager = WorkManager.getInstance(context)
        // a run in progress is kept; one left waiting (a backoff after the app was killed mid-run) starts now
        Thread {
            val runningNow = runCatching { manager.getWorkInfosForUniqueWork(NOW).get().any { it.state == WorkInfo.State.RUNNING } }.getOrDefault(false)
            manager.enqueueUniqueWork(NOW, if (runningNow || StorageWorker.running.get()) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE, request)
        }.start()
    }

    /**
     * After a sync: whether the backup has anything to do. What it saw at its last run changed, a run did not end well,
     * or something waits to go up, come down or be removed; when in doubt, yes.
     */
    fun needed(context: Context): Boolean {
        val prefs = AppPrefs(context)
        if (prefs.storagePaused || prefs.session == null) return false
        if (prefs.storage == null) return true
        val runState = context.getSharedPreferences(StorageWorker.RUN_STATE, Context.MODE_PRIVATE)
        if (runState.getBoolean("unfinished", false)) return true
        if (prefs.storageReport?.status != "ok") return true
        if (!LocalFiles.ready.value || !runState.contains(StorageWorker.KEY_SEEN) || runState.getLong(StorageWorker.KEY_SEEN, 0L) != LocalFiles.stateStamp) return true
        if (Changed.any(context) || Changed.manifestOwed(context) || prefs.downloadAllOriginals) return true
        if (StorageEngine.manifestsDue(prefs)) return true
        val cache = com.opensolr.photos.data.PhotoCache.of(context)
        if (cache.deletedInRemote(1).isNotEmpty() || cache.anyWithoutBackupCopy()) return true
        val local = com.opensolr.photos.media.MediaScanner.scan(context, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(context))?.keys ?: return true
        return cache.restorePendingCount { id -> id !in local && !LocalFiles.has(id) } > 0
    }

    fun runLater(context: Context, delayMs: Long) {
        if (AppPrefs(context).storagePaused) return
        val request = OneTimeWorkRequestBuilder<StorageWorker>()
            .setConstraints(constraints(context))
            .setInitialDelay(delayMs.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG).addTag(LATER)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(LATER, ExistingWorkPolicy.REPLACE, request)
    }

    /** Once a day on its own, besides the run after every sync. */
    fun applySchedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<StorageWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints(context))
            .setInitialDelay(1, TimeUnit.DAYS)
            .addTag(TAG).addTag(PERIODIC)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun stopNow(context: Context, pause: Boolean) {
        if (pause) AppPrefs(context).storagePaused = true
        StorageWorker.stopRequested.set(true)
        val manager = WorkManager.getInstance(context)
        manager.cancelAllWorkByTag(NOW)
        manager.cancelAllWorkByTag(LATER)
    }

    suspend fun stopAndWait(context: Context, pause: Boolean, timeoutMs: Long = 90_000L) {
        stopNow(context, pause)
        val until = System.currentTimeMillis() + timeoutMs
        while (StorageWorker.running.get() && System.currentTimeMillis() < until) kotlinx.coroutines.delay(200)
    }

    fun resume(context: Context) {
        AppPrefs(context).storagePaused = false
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }

    fun status(context: Context): Flow<StorageStatus> =
        WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).combine(com.opensolr.photos.data.NetHold.held) { infos, held ->
            val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
            val waitingRun = infos.firstOrNull { it.state == WorkInfo.State.ENQUEUED && NOW in it.tags }
            val queuedNow = waitingRun != null
            StorageStatus(
                running = running != null,
                queued = queuedNow && !held,
                waiting = queuedNow && held,
                attempt = waitingRun?.runAttemptCount ?: 0,
                nextAt = waitingRun?.nextScheduleTimeMillis?.takeIf { it != Long.MAX_VALUE } ?: 0L,
                phase = running?.progress?.getString(StorageWorker.KEY_PHASE) ?: "",
                done = running?.progress?.getInt(StorageWorker.KEY_DONE, 0) ?: 0,
                total = running?.progress?.getInt(StorageWorker.KEY_TOTAL, 0) ?: 0,
            )
        }
}
