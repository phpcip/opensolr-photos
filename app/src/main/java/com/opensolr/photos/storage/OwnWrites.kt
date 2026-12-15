package com.opensolr.photos.storage

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

/**
 * The files a backup run is writing into the phone's folders, by their id on the phone: they are the library's own
 * photos coming back, not new ones, so none of them starts a sync. One sync looks at them all after the run.
 */
object OwnWrites {
    private val ids: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    fun add(mediaId: Long) { if (mediaId > 0) ids += mediaId }

    val any: Boolean get() = ids.isNotEmpty()

    fun clear() = ids.clear()

    /** Of what Android said changed, what is not this app's doing; null when all of it is. */
    fun foreign(uris: Collection<Uri>): List<Uri>? {
        if (ids.isEmpty()) return uris.toList()
        // a change told without naming the file comes with every file written: it says nothing of its own
        val named = uris.filter { uri -> uri.lastPathSegment?.toLongOrNull()?.let { it !in ids } ?: false }
        return named.ifEmpty { null }
    }
}
