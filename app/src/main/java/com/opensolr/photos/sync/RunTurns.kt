package com.opensolr.photos.sync

import com.opensolr.photos.storage.StorageWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex

/**
 * The sync and the backup take turns: never at work side by side on the same phone and the same clone. The sync goes
 * first, always: the backup does not begin while one is under way, and one that comes meanwhile gets its turn between
 * two files, in the middle of the backup's run, which then goes on from the file it was at.
 */
object RunTurns {
    val lock = Mutex()

    private const val LOOK_MS = 250L

    /** For the sync: asks the backup to make room and takes the turn as soon as the file in hand is done. */
    suspend fun takeForSync() {
        while (!lock.tryLock()) {
            StorageWorker.yieldRequested.set(true)
            delay(LOOK_MS)
        }
    }

    /** For the backup: the turn once no sync is under way. [onWait] once, when there is one to wait for. */
    suspend fun takeForBackup(onWait: suspend () -> Unit) {
        var told = false
        while (true) {
            if (!SyncWorker.running.get() && lock.tryLock()) {
                StorageWorker.yieldRequested.set(false)
                return
            }
            if (!told) { told = true; onWait() }
            delay(LOOK_MS)
        }
    }
}
