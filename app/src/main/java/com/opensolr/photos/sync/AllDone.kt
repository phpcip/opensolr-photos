package com.opensolr.photos.sync

import com.opensolr.photos.AppText
import com.opensolr.photos.R
import com.opensolr.photos.data.StorageReport
import com.opensolr.photos.ui.Actions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * What the owner asked for is done when nothing of it is left: a sync the backup follows says nothing, and whichever of
 * them ends last says what came of both, once.
 */
object AllDone {

    class Words(val text: String, val shownMs: Long)

    private var sync: String? = null
    private var shownMs = 0L
    private val backup = LinkedHashMap<Int, Int>()

    private val ends = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** The last word of what was asked, for the app's own screens. */
    val said: SharedFlow<String> = ends

    /** A sync the owner asked for ended well. */
    @Synchronized
    fun synced(outcome: String, forMs: Long) {
        sync = outcome
        shownMs = forMs
        backup.clear()
    }

    /** What a backup run after it did. */
    @Synchronized
    fun backedUp(report: StorageReport) {
        if (sync == null) return
        for ((what, n) in listOf(R.string.stg_n_uploaded to report.uploaded, R.string.stg_n_restored to report.restored + report.downloaded)) if (n > 0) backup[what] = (backup[what] ?: 0) + n
    }

    /** Nothing follows any more: the words to say, or null when nothing was asked for. */
    @Synchronized
    fun take(): Words? {
        val first = sync ?: return null
        val also = backup.map { (what, n) -> AppText.s(what, Actions.formatCount(n.toLong())) }
        // "Nothing to sync" beside thousands brought back would be wrong
        val parts = (if (also.isNotEmpty() && first == AppText.s(R.string.sync_nothing)) emptyList() else listOf(first)) + also
        sync = null
        backup.clear()
        return Words(parts.joinToString(" · "), shownMs).also { ends.tryEmit(it.text) }
    }

    /** Stopped, or it could not end: the reason is said elsewhere. */
    @Synchronized
    fun forget() { sync = null; backup.clear() }
}
