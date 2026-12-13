package com.opensolr.photos.sync

import kotlinx.coroutines.sync.Mutex

/** The sync and the backup take turns: never at work side by side on the same phone and the same clone. */
object RunTurns {
    val lock = Mutex()
}
