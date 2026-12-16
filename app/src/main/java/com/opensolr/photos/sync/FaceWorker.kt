package com.opensolr.photos.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.opensolr.photos.data.AppPrefs
import com.opensolr.photos.data.PhotoCache
import com.opensolr.photos.media.FaceEngine
import com.opensolr.photos.media.MediaScanner
import com.opensolr.photos.media.PhotoReader
import com.opensolr.photos.search.EditRepository
import com.opensolr.photos.search.FaceMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Faces in the background, two jobs and nothing else, ever:
 *  - NAME, after every sync: the newest photos get the names of the people they match. A person is only ever
 *    the faces the owner named; no photo is read, only fingerprints already on the phone are compared.
 *  - SCAN_ALL, started by the owner from the Sync screen: every photo without faces in the index is read once,
 *    in short runs, with progress, stoppable, paused under 10% battery. The faces go to the index with
 *    the words path, so no phone reads them a second time.
 * New photos get their faces read when they are indexed (SyncEngine), one at a time, as they come.
 */
class FaceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = AppPrefs(ctx)
        if (prefs.session == null || prefs.folders.isEmpty()) return Result.success()
        val cache = PhotoCache.of(ctx)
        val edits = EditRepository(ctx)
        val local = MediaScanner.scan(ctx, prefs.folders, cache.aliases(), com.opensolr.photos.media.ScanOptions.of(ctx))?.filterValues { it.kind != com.opensolr.photos.media.Kind.PDF } ?: return Result.success()
        // faces read for these files under an earlier id are taken over first, so nothing named is dropped
        // which files have faces kept under another id: one read, then only those are taken over
        val owners = cache.faceOwners()
        val adopted = local.values.filter { p -> owners[p.mediaId]?.any { it != p.id } == true && cache.adoptFaces(p.id, p.mediaId) }.map { it.id }
        if (adopted.isNotEmpty()) { cache.queueActions(adopted, PhotoCache.ACTION_WORDS, PhotoCache.FACES); SyncScheduler.runNow(ctx) }
        cache.dropFacesExcept(local.keys)
        // once: faces read on another phone (kept in the clone's documents) that earlier versions dropped come back
        val sp = ctx.getSharedPreferences("faces", Context.MODE_PRIVATE)
        if (!sp.getBoolean(CLONE_FACES, false)) {
            cache.importAllFacesFromClone { id -> local[id]?.mediaId ?: 0L }
            sp.edit().putBoolean(CLONE_FACES, true).apply()
        }
        return if (inputData.getBoolean(SCAN_ALL, false)) scanAll(ctx, prefs, cache, edits, local.values) else learn(ctx, cache, edits, local.values)
    }

    private val title by lazy { com.opensolr.photos.AppText.s(com.opensolr.photos.R.string.run_faces) }

    // on the same one notification, while no sync and no backup is on it
    private fun say(ctx: Context, done: Int, total: Int, detail: String = "") {
        if (RunBoard.step(ctx, title, title, done, total, detail)) Notifier.show(ctx, RunBoard.notification(ctx, com.opensolr.photos.MainActivity.DESTINATION_SYNC))
    }

    private fun learn(ctx: Context, cache: PhotoCache, edits: EditRepository, photos: Collection<com.opensolr.photos.media.LocalPhoto>): Result {
        val undone = forgetGuesses(ctx, cache, edits)
        // people already on photos are put on their faces, on the phone only
        FaceMatcher.bindTagged(cache)
        // every photo with a face still unnamed is compared with the people known now: a name given once reaches all of them
        if (FaceMatcher.nameRecent(cache, edits, (undone + cache.photosWithUnnamedFaces()).distinct())) SyncScheduler.runNow(ctx)
        return Result.success()
    }

    private suspend fun scanAll(ctx: Context, prefs: AppPrefs, cache: PhotoCache, edits: EditRepository, photos: Collection<com.opensolr.photos.media.LocalPhoto>): Result {
        val read = cache.faceScannedSizes()
        val todo = photos.filter { read[it.id] != it.sizeBytes }.sortedByDescending { it.addedSec }
        val total = photos.size
        var done = total - todo.size
        _progress.value = Progress(true, done, total)
        try {
            if (todo.isEmpty()) return Result.success()
            forgetGuesses(ctx, cache, edits)
            val engine = FaceEngine.of(ctx)
            val people = FaceMatcher.people(cache)
            val until = System.currentTimeMillis() + RUN_MS
            for (photo in todo) {
                if (isStopped) return Result.success()
                if (System.currentTimeMillis() > until) { next(ctx, scanAll = true, continuation = true); return Result.success() }
                // under 10% battery the scan waits and comes back on its own
                if (com.opensolr.photos.ui.Actions.batteryPercent(ctx) < BATTERY_PAUSE_PERCENT) { nextLater(ctx); return Result.success() }
                val bitmap = try { PhotoReader.uprightBitmap(ctx, photo.uri, FaceEngine.READ_EDGE) } catch (e: Exception) { null }
                val faces = if (bitmap == null) emptyList() else try { engine.analyze(bitmap) } catch (e: Exception) { emptyList() } finally { bitmap.recycle() }
                // the names the file carries come first; the matcher only names what is left
                FaceMatcher.fromFile(ctx, cache, photo.uri, cache.putFaces(photo.id, photo.mediaId, photo.sizeBytes, faces))
                FaceMatcher.fromOriginal(ctx, cache, photo.id).takeIf { it.isNotEmpty() }?.let { edits.queueForAll(listOf(photo.id), null, false, it, false) }
                FaceMatcher.nameOnlyFace(cache, photo.id)
                val stored = cache.facesWithVectors(photo.id)
                // the people found go on the photo; the faces reach the index with the same words path, in batches
                FaceMatcher.autoName(cache, edits, photo.id, stored.map { it.first }, stored.map { it.second }, people)
                cache.queueAction(photo.id, PhotoCache.ACTION_WORDS, PhotoCache.FACES)
                done++
                _progress.value = Progress(true, done, total)
                setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
                say(ctx, done, total, photo.fileName)
            }
            SyncScheduler.runNow(ctx)
            return Result.success()
        } finally {
            if (isStopped || done >= total) _progress.value = Progress(false, done, total)
            val shown = RunBoard.leads(title)
            RunBoard.end(ctx, title)
            if (shown) Notifier.clearRun(ctx)
            if (!isStopped && done < total) SyncScheduler.runNow(ctx)
        }
    }

    /**
     * Once: people used to be guessed from the photos' tags, and those guesses named other faces in turn. All of
     * that goes; only faces the owner named stay. People the guesses put on photos are taken off again, and the
     * photos are returned so they can be named anew with the owner's faces. Empty when nothing was to undo.
     */
    private fun forgetGuesses(ctx: Context, cache: PhotoCache, edits: EditRepository): List<String> {
        val sp = ctx.getSharedPreferences("faces", Context.MODE_PRIVATE)
        if (sp.getBoolean(FORGOTTEN, false)) return emptyList()
        val undo = cache.autoWords()
        cache.clearAllLearned()
        // a new install guessed nothing: the names it just read from the index stay
        if (undo.isNotEmpty()) cache.clearAutoNames()
        cache.clearAutoWords()
        undo.forEach { (id, names) ->
            val gone = names.map { it.lowercase() }.toSet()
            val keep = (cache.doc(id)?.persons ?: cache.getEdits(id)?.persons ?: return@forEach).filter { it.lowercase() !in gone }
            edits.queueForAll(listOf(id), null, false, keep, true, auto = true)
        }
        sp.edit().putBoolean(FORGOTTEN, true).apply()
        return undo.keys.toList()
    }

    /** What the Sync screen shows while every photo is read. */
    data class Progress(val running: Boolean, val done: Int, val total: Int)

    companion object {
        private const val CLONE_FACES = "clone_faces_3241"
        private const val WORK_LEARN = "faces"
        private const val WORK_SCAN = "faces_all"
        private const val SCAN_ALL = "scan_all"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        private const val RUN_MS = 4 * 60 * 1000L
        private const val FORGOTTEN = "guesses_forgotten"

        private val _progress = MutableStateFlow(Progress(false, 0, 0))
        val progress: StateFlow<Progress> = _progress

        /** Every face job, queued or running, cancelled: the owner stopped everything. */
        fun cancelAll(context: Context) {
            val manager = WorkManager.getInstance(context)
            manager.cancelUniqueWork(WORK_LEARN)
            manager.cancelUniqueWork(WORK_SCAN)
            _progress.value = Progress(false, _progress.value.done, _progress.value.total)
        }

        /** After a sync: name the newest photos with the people known. Nothing is read. */
        private const val BATTERY_PAUSE_PERCENT = 10
        private const val BATTERY_RETRY_MS = 15 * 60 * 1000L

        private fun nextLater(context: Context) {
            val request = OneTimeWorkRequestBuilder<FaceWorker>()
                .setInputData(workDataOf(SCAN_ALL to true))
                .setInitialDelay(BATTERY_RETRY_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_SCAN, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun next(context: Context, scanAll: Boolean = false, continuation: Boolean = false) {
            if (AppPrefs(context).syncPaused) return
            if (!scanAll) {
                WorkManager.getInstance(context).enqueueUniqueWork(WORK_LEARN, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<FaceWorker>().build())
                return
            }
            val request = OneTimeWorkRequestBuilder<FaceWorker>()
                .setInputData(workDataOf(SCAN_ALL to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_SCAN, if (continuation) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, request)
        }

        /** The owner asked for every photo to be read: starts the scan. */
        fun scanAll(context: Context) {
            SyncScheduler.resume(context)
            _progress.value = Progress(true, _progress.value.done, _progress.value.total)
            next(context, scanAll = true)
        }

        fun stopScan(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_SCAN)
            _progress.value = Progress(false, _progress.value.done, _progress.value.total)
        }

        /** Whether a scan is queued or at work, read from WorkManager (the app may have been restarted). */
        fun scanning(context: Context): Boolean = runCatching {
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_SCAN).get()
                .any { it.state == androidx.work.WorkInfo.State.RUNNING || it.state == androidx.work.WorkInfo.State.ENQUEUED || it.state == androidx.work.WorkInfo.State.BLOCKED }
        }.getOrDefault(false)
    }
}
