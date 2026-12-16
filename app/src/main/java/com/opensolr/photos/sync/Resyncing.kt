package com.opensolr.photos.sync

import com.opensolr.photos.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The photos asked to be read again and not answered yet: kept across starts, shown turning in the list, off one by one as their answers come. */
object Resyncing {

    private val waiting = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = waiting

    @Synchronized
    fun show(prefs: AppPrefs) { waiting.value = prefs.resyncIds }

    @Synchronized
    fun ask(prefs: AppPrefs, more: Collection<String>) {
        prefs.resyncIds = prefs.resyncIds + more
        waiting.value = prefs.resyncIds
    }

    @Synchronized
    fun done(prefs: AppPrefs, these: Collection<String>) {
        val now = prefs.resyncIds
        val left = now - these.toSet()
        if (left.size != now.size) prefs.resyncIds = left
        waiting.value = left
    }
}
